package com.limelight.nvstream.http;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.limelight.LimeLog;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.X509TrustManager;

import android.util.Base64;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Redeems one StarCore LAN pairing invitation without using GameStream PIN entry. */
public final class QrPairing {
    public static final String PREFIX = "scpair1:";
    private static final String PROOF_DOMAIN = "StarCore QR pairing v1\n";
    private static final String HEX = "0123456789abcdef";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    public enum Reason { INVALID_CODE, CERTIFICATE, INVITE_REJECTED, LOCAL_ONLY, FAILED }

    public static final class Rejected extends IOException {
        public final Reason reason;

        Rejected(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }
    }

    private final String host;
    private final int port;
    private final byte[] fingerprint;
    private final String token;

    private QrPairing(String host, int port, byte[] fingerprint, String token) {
        this.host = host;
        this.port = port;
        this.fingerprint = fingerprint;
        this.token = token;
    }

    public static QrPairing parse(String code) throws IOException {
        if (code == null || code.length() > 512 || !code.startsWith(PREFIX)) {
            throw new Rejected(Reason.INVALID_CODE);
        }
        try {
            JsonObject object = JsonParser.parseString(code.substring(PREFIX.length())).getAsJsonObject();
            String host = object.get("host").getAsString();
            String port = object.get("port").getAsString();
            String fingerprint = object.get("fingerprint").getAsString();
            String token = object.get("token").getAsString();
            if (!isSupportedHostAddress(host) || !port.matches("[0-9]{1,5}") ||
                    !fingerprint.matches("[0-9a-fA-F]{64}") || !token.matches("[0-9a-fA-F]{64}")) {
                throw new Rejected(Reason.INVALID_CODE);
            }
            int basePort = Integer.parseInt(port);
            if (basePort < 1019 || basePort > 65514) {
                throw new Rejected(Reason.INVALID_CODE);
            }
            byte[] digest = new byte[32];
            for (int i = 0; i < digest.length; i++) {
                digest[i] = (byte) Integer.parseInt(fingerprint.substring(2 * i, 2 * i + 2), 16);
            }
            return new QrPairing(host, basePort, digest, token);
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NullPointerException error) {
            throw new Rejected(Reason.INVALID_CODE);
        }
    }

    private static boolean isSupportedHostAddress(String host) {
        if (host.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) {
            String[] octets = host.split("\\.");
            for (String value : octets) {
                if (Integer.parseInt(value) > 255 || (value.length() > 1 && value.startsWith("0"))) {
                    return false;
                }
            }
            int first = Integer.parseInt(octets[0]);
            int second = Integer.parseInt(octets[1]);
            return first == 10 || (first == 172 && second >= 16 && second <= 31) ||
                    (first == 192 && second == 168) || (first == 169 && second == 254) ||
                    (first == 100 && second >= 64 && second <= 127);
        }
        if (!host.contains(":") || !host.matches("[0-9a-fA-F:]{2,39}")) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(host);
            if (!(address instanceof Inet6Address) ||
                    address.isAnyLocalAddress() ||
                    address.isLoopbackAddress() ||
                    address.isLinkLocalAddress() ||
                    address.isMulticastAddress() ||
                    address.isSiteLocalAddress()) {
                return false;
            }
            byte[] bytes = address.getAddress();
            if (bytes.length != 16) {
                return false;
            }
            boolean isUla = (bytes[0] & 0xfe) == 0xfc;
            boolean isGlobalUnicast = (bytes[0] & 0xe0) == 0x20;
            return isUla || isGlobalUnicast;
        } catch (IOException ignored) {
            return false;
        }
    }

    public ComputerDetails pair(LimelightCryptoProvider crypto, String uniqueId, String deviceName)
            throws IOException, org.xmlpull.v1.XmlPullParserException {
        X509Certificate hostCertificate;
        try {
            HostTrust trust = new HostTrust();
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(null, new X509TrustManager[]{trust}, null);
            OkHttpClient client = new OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
                    .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                    .callTimeout(8, TimeUnit.SECONDS)
                    .sslSocketFactory(tls.getSocketFactory(), trust)
                    // The certificate fingerprint in the invitation identifies the host in place of DNS.
                    .hostnameVerifier((hostname, session) -> {
                        try {
                            Certificate[] chain = session.getPeerCertificates();
                            return chain.length > 0 && chain[0] instanceof X509Certificate &&
                                    matchesFingerprint((X509Certificate) chain[0]);
                        } catch (SSLPeerUnverifiedException | CertificateException error) {
                            return false;
                        }
                    })
                    .build();
            JsonObject payload = new JsonObject();
            payload.addProperty("token", token);
            payload.addProperty("name", deviceName);
            payload.addProperty("certificate", "-----BEGIN CERTIFICATE-----\n" +
                    Base64.encodeToString(crypto.getClientCertificate().getEncoded(), Base64.DEFAULT) +
                    "-----END CERTIFICATE-----\n");
            Signature proof = Signature.getInstance("EC".equals(crypto.getClientPrivateKey().getAlgorithm())
                    ? "SHA256withECDSA" : "SHA256withRSA");
            proof.initSign(crypto.getClientPrivateKey());
            proof.update((PROOF_DOMAIN + token).getBytes(StandardCharsets.UTF_8));
            payload.addProperty("proof", hex(proof.sign()));

            HttpUrl url = new HttpUrl.Builder().scheme("https").host(host).port(port + 1)
                    .addPathSegments("api/pairing/qr/redeem").build();
            Request request = new Request.Builder().url(url)
                    .post(RequestBody.create(payload.toString(), JSON)).build();
            try (Response response = client.newCall(request).execute()) {
                ResponseBody body = response.body();
                if (body == null || body.source().request(8193)) {
                    throw new Rejected(Reason.FAILED);
                }
                JsonObject result = JsonParser.parseString(body.source().readUtf8()).getAsJsonObject();
                if (!response.isSuccessful() || !result.has("status") || !result.get("status").getAsBoolean()) {
                    String error = result.has("error") ? result.get("error").getAsString() : "";
                    throw new Rejected("invalid_invite".equals(error) ? Reason.INVITE_REJECTED
                            : "local_only".equals(error) ? Reason.LOCAL_ONLY : Reason.FAILED);
                }
                hostCertificate = trust.getVerifiedCertificate();
                LimeLog.info("StarCore QR pairing: invitation accepted");
            }
        } catch (SSLHandshakeException error) {
            if (error.getCause() instanceof CertificateException) {
                throw new Rejected(Reason.CERTIFICATE);
            }
            throw error;
        } catch (GeneralSecurityException | JsonParseException | IllegalStateException | UnsupportedOperationException error) {
            throw new Rejected(Reason.FAILED);
        }

        ComputerDetails.AddressTuple address = new ComputerDetails.AddressTuple(host, port);
        NvHTTP http = new NvHTTP(address, port - 5, uniqueId, hostCertificate, crypto);
        ComputerDetails details = http.getVerifiedPairedComputer();
        applyPairedAddress(details, address);
        details.serverCert = hostCertificate;
        return details;
    }

    static void applyPairedAddress(ComputerDetails details, ComputerDetails.AddressTuple address) {
        details.activeAddress = address;
        details.manualAddress = address;
        if (address.address.contains(":") && details.ipv6Address == null) {
            details.ipv6Address = address;
        }
    }

    /** Retains the leaf accepted by the QR pin even when OkHttp's cleaned peer chain is empty. */
    final class HostTrust implements X509TrustManager {
        private volatile X509Certificate verifiedCertificate;

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String auth) throws CertificateException {
            throw new CertificateException("Client trust is unavailable");
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String auth) throws CertificateException {
            if (chain == null || chain.length == 0 || !matchesFingerprint(chain[0])) {
                throw new CertificateException("StarCore QR certificate mismatch");
            }
            chain[0].checkValidity();
            verifiedCertificate = chain[0];
        }

        X509Certificate getVerifiedCertificate() throws Rejected {
            X509Certificate certificate = verifiedCertificate;
            if (certificate == null) {
                throw new Rejected(Reason.CERTIFICATE);
            }
            return certificate;
        }
    }

    private boolean matchesFingerprint(X509Certificate certificate) throws CertificateException {
        try {
            return MessageDigest.isEqual(fingerprint,
                    MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
        } catch (GeneralSecurityException error) {
            throw new CertificateException(error);
        }
    }

    private static String hex(byte[] data) {
        StringBuilder result = new StringBuilder(data.length * 2);
        for (byte item : data) {
            result.append(HEX.charAt((item & 0xff) >>> 4)).append(HEX.charAt(item & 0x0f));
        }
        return result.toString();
    }
}

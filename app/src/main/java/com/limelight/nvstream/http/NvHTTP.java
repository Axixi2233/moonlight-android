package com.limelight.nvstream.http;

import android.os.Build;
import android.text.TextUtils;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyManagementException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.LinkedList;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Map;
import java.util.Stack;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509KeyManager;
import javax.net.ssl.X509TrustManager;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

import com.limelight.BuildConfig;
import com.limelight.LimeLog;
import com.limelight.nvstream.ConnectionContext;
import com.limelight.nvstream.http.PairingManager.PairState;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.utils.RazerUtils;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import okhttp3.ConnectionPool;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;


public class NvHTTP {
    private String uniqueId;
    private PairingManager pm;

    private static final int CLIPBOARD_MAX_TEXT_BYTES = 64 * 1024;
    private static final MediaType CLIPBOARD_TEXT = MediaType.get("text/plain; charset=utf-8");
    private static final int FILE_TRANSFER_CHUNK_SIZE = 128 * 1024;
    private static final MediaType FILE_TRANSFER_BINARY = MediaType.get("application/octet-stream");

    private static final int DEFAULT_HTTPS_PORT = 47984;
    public static final int DEFAULT_HTTP_PORT = 47989;
    public static final int SHORT_CONNECTION_TIMEOUT = 3000;
    public static final int LONG_CONNECTION_TIMEOUT = 5000;
    public static final int READ_TIMEOUT = 7000;

    // Print URL and content to logcat on debug builds
    private static boolean verbose = BuildConfig.DEBUG;

    private HttpUrl baseUrlHttp;

    private int httpsPort;
    
    private OkHttpClient httpClientLongConnectTimeout;
    private OkHttpClient httpClientLongConnectNoReadTimeout;
    private OkHttpClient httpClientShortConnectTimeout;

    private X509TrustManager defaultTrustManager;
    private X509TrustManager trustManager;
    private X509KeyManager keyManager;
    private volatile X509Certificate serverCert;
    private X509Certificate pairedExtensionServerCert;
    private OkHttpClient pairedExtensionClient;

    private String clientName;

    public void setClientName(String clientName) {
        this.clientName = clientName;
    }

    void setServerCert(X509Certificate serverCert) {
        this.serverCert = serverCert;
    }

    private static X509TrustManager getDefaultTrustManager() {
        try {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);

            for (TrustManager tm : tmf.getTrustManagers()) {
                if (tm instanceof X509TrustManager) {
                    return (X509TrustManager) tm;
                }
            }
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        } catch (KeyStoreException e) {
            throw new RuntimeException(e);
        }

        throw new IllegalStateException("No X509 trust manager found");
    }

    private void initializeHttpState(final LimelightCryptoProvider cryptoProvider) {
        keyManager = new X509KeyManager() {
            public String chooseClientAlias(String[] keyTypes,
                    Principal[] issuers, Socket socket) { return "Limelight-RSA"; }
            public String chooseServerAlias(String keyType, Principal[] issuers,
                    Socket socket) { return null; }
            public X509Certificate[] getCertificateChain(String alias) {
                return new X509Certificate[] {cryptoProvider.getClientCertificate()};
            }
            public String[] getClientAliases(String keyType, Principal[] issuers) { return null; }
            public PrivateKey getPrivateKey(String alias) {
                return cryptoProvider.getClientPrivateKey();
            }
            public String[] getServerAliases(String keyType, Principal[] issuers) { return null; }
        };

        defaultTrustManager = getDefaultTrustManager();
        trustManager = new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
            public void checkClientTrusted(X509Certificate[] certs, String authType) {
                throw new IllegalStateException("Should never be called");
            }
            public void checkServerTrusted(X509Certificate[] certs, String authType) throws CertificateException {
                try {
                    // Try the default trust manager first to allow pairing with certificates
                    // that chain up to a trusted root CA. This will raise CertificateException
                    // if the certificate is not trusted (expected for GFE's self-signed certs).
                    defaultTrustManager.checkServerTrusted(certs, authType);
                } catch (CertificateException e) {
                    // Check the server certificate if we've paired to this host
                    if (certs.length == 1 && NvHTTP.this.serverCert != null) {
                        if (!certs[0].equals(NvHTTP.this.serverCert)) {
                            throw new CertificateException("Certificate mismatch");
                        }
                    }
                    else {
                        // The cert chain doesn't look like a self-signed cert or we don't have
                        // a certificate pinned, so re-throw the original validation error.
                        throw e;
                    }
                }
            }
        };

        HostnameVerifier hv = new HostnameVerifier() {
            public boolean verify(String hostname, SSLSession session) {
                try {
                    Certificate[] certificates = session.getPeerCertificates();
                    if (certificates.length == 1 && certificates[0].equals(NvHTTP.this.serverCert)) {
                        // Allow any hostname if it's our pinned cert
                        return true;
                    }
                } catch (SSLPeerUnverifiedException e) {
                    e.printStackTrace();
                }

                // Fall back to default HostnameVerifier for validating CA-issued certs
                return HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session);
            }
        };

        httpClientLongConnectTimeout = new OkHttpClient.Builder()
                .connectionPool(new ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
                .hostnameVerifier(hv)
                .readTimeout(READ_TIMEOUT, TimeUnit.MILLISECONDS)
                .connectTimeout(LONG_CONNECTION_TIMEOUT, TimeUnit.MILLISECONDS)
                .proxy(Proxy.NO_PROXY)
                .build();

        httpClientShortConnectTimeout = httpClientLongConnectTimeout.newBuilder()
                .connectTimeout(SHORT_CONNECTION_TIMEOUT, TimeUnit.MILLISECONDS)
                .build();

        httpClientLongConnectNoReadTimeout = httpClientLongConnectTimeout.newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build();
    }

    public HttpUrl getHttpsUrl(boolean likelyOnline) throws IOException {
        if (httpsPort == 0) {
            // Fetch the HTTPS port if we don't have it already
            httpsPort = getHttpsPort(openHttpConnectionToString(likelyOnline ? httpClientLongConnectTimeout : httpClientShortConnectTimeout,
                    baseUrlHttp, "serverinfo"));
        }

        return new HttpUrl.Builder().scheme("https").host(baseUrlHttp.host()).port(httpsPort).build();
    }
    
    public NvHTTP(ComputerDetails.AddressTuple address, int httpsPort, String uniqueId, X509Certificate serverCert, LimelightCryptoProvider cryptoProvider) throws IOException {
        // Use the same UID for all Moonlight clients so we can quit games
        // started by other Moonlight clients.
        this.uniqueId = "0123456789ABCDEF";

        this.serverCert = serverCert;

        initializeHttpState(cryptoProvider);

        this.httpsPort = httpsPort;

        try {
            // If this is an IPv4-mapped IPv6 address, OkHTTP will choke on it if it's
            // in IPv6 form, because InetAddress.getByName() will return an Inet4Address
            // for what OkHTTP thinks is an IPv6 address. Normalize it into IPv4 form
            // to avoid triggering this bug.
            String addressString = address.address;
            if (addressString.contains(":") && addressString.contains(".")) {
                InetAddress addr = InetAddress.getByName(addressString);
                if (addr instanceof Inet4Address) {
                    addressString = ((Inet4Address)addr).getHostAddress();
                }
            }

            this.baseUrlHttp = new HttpUrl.Builder()
                    .scheme("http")
                    .host(addressString)
                    .port(address.port)
                    .build();
        } catch (IllegalArgumentException e) {
            // Encapsulate IllegalArgumentException into IOException for callers to handle more easily
            throw new IOException(e);
        }

        this.pm = new PairingManager(this, cryptoProvider);
    }

    static String getXmlString(Reader r, String tagname, boolean throwIfMissing) throws XmlPullParserException, IOException {
        return getXmlString(r, tagname, throwIfMissing, true);
    }

    private static String getXmlString(Reader r, String tagname, boolean throwIfMissing, boolean verifyStatus)
            throws XmlPullParserException, IOException {
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XmlPullParser xpp = factory.newPullParser();

        xpp.setInput(r);
        int eventType = xpp.getEventType();
        Stack<String> currentTag = new Stack<String>();
        
        while (eventType != XmlPullParser.END_DOCUMENT) {
            switch (eventType) {
            case (XmlPullParser.START_TAG):
                if (verifyStatus && xpp.getName().equals("root")) {
                    verifyResponseStatus(xpp);
                }
                currentTag.push(xpp.getName());
                break;
            case (XmlPullParser.END_TAG):
                currentTag.pop();
                break;
            case (XmlPullParser.TEXT):
                if (currentTag.peek().equals(tagname)) {
                    return xpp.getText();
                }
                break;
            }
            eventType = xpp.next();
        }

        if (throwIfMissing) {
            // We throw an XmlPullParserException here for ease of handling in all the various callers.
            // We could also throw an IOException, but some callers expect those in cases where the
            // host may not be reachable. We want to distinguish unreachable hosts vs. hosts that
            // are returning garbage XML to us, so we use XmlPullParserException instead.
            throw new XmlPullParserException("Missing mandatory field in host response: "+tagname);
        }

        return null;
    }

    static String getXmlString(String str, String tagname, boolean throwIfMissing) throws XmlPullParserException, IOException {
        return getXmlString(new StringReader(str), tagname, throwIfMissing);
    }
    
    private static void verifyResponseStatus(XmlPullParser xpp) throws HostHttpResponseException {
        // We use Long.parseLong() because in rare cases GFE can send back a status code of
        // 0xFFFFFFFF, which will cause Integer.parseInt() to throw a NumberFormatException due
        // to exceeding Integer.MAX_VALUE. We'll get the desired error code of -1 by just casting
        // the resulting long into an int.
        int statusCode = (int)Long.parseLong(xpp.getAttributeValue(XmlPullParser.NO_NAMESPACE, "status_code"));
        if (statusCode != 200) {
            String statusMsg = xpp.getAttributeValue(XmlPullParser.NO_NAMESPACE, "status_message");
            if (statusCode == -1 && "Invalid".equals(statusMsg)) {
                // Special case handling an audio capture error which GFE doesn't
                // provide any useful status message for.
                statusCode = 418;
                statusMsg = "Missing audio capture device. Reinstall GeForce Experience.";
            }
            throw new HostHttpResponseException(statusCode, statusMsg);
        }
    }
    
    public String getServerInfo(boolean likelyOnline) throws IOException, XmlPullParserException {
        String resp;

        // If we believe the PC is online, give it a little extra time to respond
        OkHttpClient client = likelyOnline ? httpClientLongConnectTimeout : httpClientShortConnectTimeout;
        
        //
        // TODO: Shield Hub uses HTTP for this and is able to get an accurate PairStatus with HTTP.
        // For some reason, we always see PairStatus is 0 over HTTP and only 1 over HTTPS. It looks
        // like there are extra request headers required to make this stuff work over HTTP.
        //

        // When we have a pinned cert, use HTTPS to fetch serverinfo and fall back on cert mismatch
        if (serverCert != null) {
            try {
                try {
                    resp = openHttpConnectionToString(client, getHttpsUrl(likelyOnline), "serverinfo");
                } catch (SSLHandshakeException e) {
                    // Detect if we failed due to a server cert mismatch
                    if (e.getCause() instanceof CertificateException) {
                        // Jump to the GfeHttpResponseException exception handler to retry
                        // over HTTP which will allow us to pair again to update the cert
                        throw new HostHttpResponseException(401, "Server certificate mismatch");
                    }
                    else {
                        throw e;
                    }
                }

                // This will throw an exception if the request came back with a failure status.
                // We want this because it will throw us into the HTTP case if the client is unpaired.
                getServerVersion(resp);
            }
            catch (HostHttpResponseException e) {
                if (e.getErrorCode() == 401) {
                    // Cert validation error - fall back to HTTP
                    return openHttpConnectionToString(client, baseUrlHttp, "serverinfo");
                }

                // If it's not a cert validation error, throw it
                throw e;
            }

            return resp;
        }
        else {
            // No pinned cert, so use HTTP
            return openHttpConnectionToString(client, baseUrlHttp, "serverinfo");
        }
    }

    private static ComputerDetails.AddressTuple makeTuple(String address, int port) {
        if (address == null) {
            return null;
        }

        return new ComputerDetails.AddressTuple(address, port);
    }

    public ComputerDetails getComputerDetails(String serverInfo) throws IOException, XmlPullParserException {
        ComputerDetails details = new ComputerDetails();

        details.name = getXmlString(serverInfo, "hostname", false);
        if (details.name == null || details.name.isEmpty()) {
            details.name = "UNKNOWN";
        }

        // UUID is mandatory to determine which machine is responding
        details.uuid = getXmlString(serverInfo, "uniqueid", true);

        details.httpsPort = getHttpsPort(serverInfo);

        details.macAddress = getXmlString(serverInfo, "mac", false);

        // FIXME: Do we want to use the current port?
        details.localAddress = makeTuple(getXmlString(serverInfo, "LocalIP", false), baseUrlHttp.port());

        // This is missing on on recent GFE versions, but it's present on Sunshine
        details.externalPort = getExternalPort(serverInfo);
        details.remoteAddress = makeTuple(getXmlString(serverInfo, "ExternalIP", false), details.externalPort);

        details.pairState = getPairState(serverInfo);
        details.runningGameId = getCurrentGame(serverInfo);

        // The MJOLNIR codename was used by GFE but never by any third-party server
        details.nvidiaServer = getXmlString(serverInfo, "state", true).contains("MJOLNIR");

        parseStarCoreIdentity(serverInfo, details);

        // We could reach it so it's online
        details.state = ComputerDetails.State.ONLINE;

        return details;
    }

    static void parseStarCoreIdentity(String serverInfo, ComputerDetails details)
            throws IOException, XmlPullParserException {
        details.hostPlatform = HostPlatform.fromWireValue(
                getXmlString(serverInfo, "StarCorePlatform", false));
        String version = getXmlString(serverInfo, "StarCoreVersion", false);
        if (version != null) {
            version = version.trim();
        }
        details.starCoreVersion = (version == null || version.isEmpty()) ? null : version;
        details.starCoreTouchFeedbackVersion = parseTouchFeedbackVersion(
                getXmlString(serverInfo, "StarCoreTouchFeedbackVersion", false));
        details.hasServerInfoIdentity = true;
    }

    static int parseTouchFeedbackVersion(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int version = Integer.parseInt(raw.trim());
            return Math.max(0, version);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
    
    /** Confirm pairing over GameStream HTTPS without falling back to HTTP. */
    public ComputerDetails getVerifiedPairedComputer() throws IOException, XmlPullParserException {
        HttpUrl url = getCompleteUrl(getHttpsUrl(true), "serverinfo", null);
        try (Response response = getPairedExtensionClient().newCall(new Request.Builder().url(url).build()).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("Pairing verification failed");
            }
            ComputerDetails details = getComputerDetails(new String(readFileTransferPayload(body, 64 * 1024),
                    StandardCharsets.UTF_8));
            if (details.uuid == null || details.uuid.isEmpty() || details.pairState != PairState.PAIRED) {
                throw new IOException("Host has not confirmed pairing");
            }
            details.serverCert = serverCert;
            return details;
        }
    }

    public ComputerDetails getComputerDetails(boolean likelyOnline) throws IOException, XmlPullParserException {
        return getComputerDetails(getServerInfo(likelyOnline));
    }

    // This hack is Android-specific but we do it on all platforms
    // because it doesn't really matter
    private OkHttpClient performAndroidTlsHack(OkHttpClient client) {
        // Doing this each time we create a socket is required
        // to avoid the SSLv3 fallback that causes connection failures
        try {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(new KeyManager[] { keyManager }, new TrustManager[] { trustManager }, new SecureRandom());
            return client.newBuilder().sslSocketFactory(sc.getSocketFactory(), trustManager).build();
        } catch (NoSuchAlgorithmException | KeyManagementException e) {
            throw new RuntimeException(e);
        }
    }

    private HttpUrl getCompleteUrl(HttpUrl baseUrl, String path, String query) {

        if(TextUtils.isEmpty(clientName)){
            return baseUrl.newBuilder()
                    .addPathSegment(path)
                    .query(query)
                    .addQueryParameter("uniqueid", uniqueId)
                    .addQueryParameter("uuid", UUID.randomUUID().toString())
                    .build();
        }
        return baseUrl.newBuilder()
                .addPathSegment(path)
                .query(query)
                .addQueryParameter("uniqueid", uniqueId)
                .addQueryParameter("uuid", UUID.randomUUID().toString())
                .addQueryParameter("clientname", clientName)
                .build();
    }

    private ResponseBody openHttpConnection(OkHttpClient client, HttpUrl baseUrl, String path) throws IOException {
        return openHttpConnection(client, baseUrl, path, null);
    }

    // Read timeout should be enabled for any HTTP query that requires no outside action
    // on the GFE server. Examples of queries that DO require outside action are launch, resume, and quit.
    // The initial pair query does require outside action (user entering a PIN) but subsequent pairing
    // queries do not.
    private ResponseBody openHttpConnection(OkHttpClient client, HttpUrl baseUrl, String path, String query) throws IOException {
        HttpUrl completeUrl = getCompleteUrl(baseUrl, path, query);
        Request request = new Request.Builder().url(completeUrl).get().build();
        Response response = performAndroidTlsHack(client).newCall(request).execute();

        ResponseBody body = response.body();
        
        if (response.isSuccessful()) {
            return body;
        }
        
        // Unsuccessful, so close the response body
        if (body != null) {
            body.close();
        }
        
        if (response.code() == 404) {
            throw new FileNotFoundException(completeUrl.toString());
        }
        else {
            throw new HostHttpResponseException(response.code(), response.message());
        }
    }

    private String openHttpConnectionToString(OkHttpClient client, HttpUrl baseUrl, String path) throws IOException {
        return openHttpConnectionToString(client, baseUrl, path, null);
    }

    private String openHttpConnectionToString(OkHttpClient client, HttpUrl baseUrl, String path, String query) throws IOException {
        try {
            ResponseBody resp = openHttpConnection(client, baseUrl, path, query);
            String respString = resp.string();
            resp.close();

            if (verbose && !path.equals("serverinfo")) {
                if (path.equals("launch") || path.equals("resume")) {
                    // Requests include streaming keys; responses may contain the USB/IP session credential.
                    LimeLog.info("Paired " + path + " response received");
                } else {
                    LimeLog.info(getCompleteUrl(baseUrl, path, query)+" -> "+respString);
                }
            }

            return respString;
        } catch (IOException e) {
            if (verbose && !path.equals("serverinfo")) {
                if (path.equals("launch") || path.equals("resume")) {
                    LimeLog.warning("Paired " + path + " request failed: " + e.getClass().getSimpleName());
                } else {
                    LimeLog.warning(getCompleteUrl(baseUrl, path, query)+" -> "+e.getMessage());
                }
                e.printStackTrace();
            }
            
            throw e;
        }
    }

    public String getServerVersion(String serverInfo) throws XmlPullParserException, IOException {
        // appversion is present in all supported GFE versions
        return getXmlString(serverInfo, "appversion", true);
    }

    public PairingManager.PairState getPairState() throws IOException, XmlPullParserException {
        return getPairState(getServerInfo(true));
    }

    public PairingManager.PairState getPairState(String serverInfo) throws IOException, XmlPullParserException {
        // appversion is present in all supported GFE versions
        return NvHTTP.getXmlString(serverInfo, "PairStatus", true).equals("1") ?
                PairState.PAIRED : PairState.NOT_PAIRED;
    }
    
    public long getMaxLumaPixelsH264(String serverInfo) throws XmlPullParserException, IOException {
        // MaxLumaPixelsH264 wasn't present on old GFE versions
        String str = getXmlString(serverInfo, "MaxLumaPixelsH264", false);
        if (str != null) {
            return Long.parseLong(str);
        } else {
            return 0;
        }
    }
    
    public long getMaxLumaPixelsHEVC(String serverInfo) throws XmlPullParserException, IOException {
        // MaxLumaPixelsHEVC wasn't present on old GFE versions
        String str = getXmlString(serverInfo, "MaxLumaPixelsHEVC", false);
        if (str != null) {
            return Long.parseLong(str);
        } else {
            return 0;
        }
    }

    // Possible meaning of bits
    // Bit 0: H.264 Baseline
    // Bit 1: H.264 High
    // ----
    // Bit 8: HEVC Main
    // Bit 9: HEVC Main10
    // Bit 10: HEVC Main10 4:4:4
    // Bit 11: ???
    public long getServerCodecModeSupport(String serverInfo) throws XmlPullParserException, IOException {
        // ServerCodecModeSupport wasn't present on old GFE versions
        String str = getXmlString(serverInfo, "ServerCodecModeSupport", false);
        if (str != null) {
            return Long.parseLong(str);
        } else {
            return 0;
        }
    }
    
    public String getGpuType(String serverInfo) throws XmlPullParserException, IOException {
        // ServerCodecModeSupport wasn't present on old GFE versions
        return getXmlString(serverInfo, "gputype", false);
    }

    public String getGfeVersion(String serverInfo) throws XmlPullParserException, IOException {
        // ServerCodecModeSupport wasn't present on old GFE versions
        return getXmlString(serverInfo, "GfeVersion", false);
    }
    
    public boolean supports4K(String serverInfo) throws XmlPullParserException, IOException {
        // Only allow 4K on GFE 3.x. GfeVersion wasn't present on very old versions of GFE.
        String gfeVersionStr = getXmlString(serverInfo, "GfeVersion", false);
        if (gfeVersionStr == null || gfeVersionStr.startsWith("2.")) {
            return false;
        }

        return true;
    }

    public int getCurrentGame(String serverInfo) throws IOException, XmlPullParserException {
        // GFE 2.8 started keeping currentgame set to the last game played. As a result, it no longer
        // has the semantics that its name would indicate. To contain the effects of this change as much
        // as possible, we'll force the current game to zero if the server isn't in a streaming session.
        if (getXmlString(serverInfo, "state", true).endsWith("_SERVER_BUSY")) {
            return Integer.parseInt(getXmlString(serverInfo, "currentgame", true));
        }
        else {
            return 0;
        }
    }

    public int getHttpsPort(String serverInfo) {
        try {
            return Integer.parseInt(getXmlString(serverInfo, "HttpsPort", true));
        } catch (XmlPullParserException e) {
            e.printStackTrace();
            return DEFAULT_HTTPS_PORT;
        } catch (IOException e) {
            e.printStackTrace();
            return DEFAULT_HTTPS_PORT;
        }
    }

    public int getExternalPort(String serverInfo) {
        // This is an extension which is not present in GFE. It is present for Sunshine to be able
        // to support dynamic HTTP WAN ports without requiring the user to manually enter the port.
        try {
            return Integer.parseInt(getXmlString(serverInfo, "ExternalPort", true));
        } catch (XmlPullParserException e) {
            // Expected on non-Sunshine servers
            return baseUrlHttp.port();
        } catch (IOException e) {
            e.printStackTrace();
            return baseUrlHttp.port();
        }
    }

    /**
     * Get an app by ID
     * @param appId The ID of the app
     * @see #getAppByName(String) for alternative.
     * @return app details, or null if no app with that ID exists
     */
    public NvApp getAppById(int appId) throws IOException, XmlPullParserException {
        LinkedList<NvApp> appList = getAppList();
        for (NvApp appFromList : appList) {
            if (appFromList.getAppId() == appId) {
                return appFromList;
            }
        }
        return null;
    }

    /**
     * Get an app by name
     * NOTE: It is perfectly valid for multiple apps to have the same name,
     * this function will only return the first one it finds.
     * Consider using getAppById instead.
     * @param appName The name of the app
     * @see #getAppById(int) for alternative.
     * @return app details, or null if no app with that name exists
     */
    public NvApp getAppByName(String appName) throws IOException, XmlPullParserException {
        LinkedList<NvApp> appList = getAppList();
        for (NvApp appFromList : appList) {
            if (appFromList.getAppName().equalsIgnoreCase(appName)) {
                return appFromList;
            }
        }
        return null;
    }

    public PairingManager getPairingManager() {
        return pm;
    }
    
    public static LinkedList<NvApp> getAppListByReader(Reader r) throws XmlPullParserException, IOException {
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XmlPullParser xpp = factory.newPullParser();

        xpp.setInput(r);
        int eventType = xpp.getEventType();
        LinkedList<NvApp> appList = new LinkedList<NvApp>();
        Stack<String> currentTag = new Stack<String>();
        boolean rootTerminated = false;

        while (eventType != XmlPullParser.END_DOCUMENT) {
            switch (eventType) {
            case (XmlPullParser.START_TAG):
                if (xpp.getName().equals("root")) {
                    verifyResponseStatus(xpp);
                }
                currentTag.push(xpp.getName());
                if (xpp.getName().equals("App")) {
                    appList.addLast(new NvApp());
                }
                break;
            case (XmlPullParser.END_TAG):
                currentTag.pop();
                if (xpp.getName().equals("root")) {
                    rootTerminated = true;
                }
                break;
            case (XmlPullParser.TEXT):
                NvApp app = appList.getLast();
                if (currentTag.peek().equals("AppTitle")) {
                    app.setAppName(xpp.getText());
                } else if (currentTag.peek().equals("ID")) {
                    app.setAppId(xpp.getText());
                } else if (currentTag.peek().equals("IsHdrSupported")) {
                    app.setHdrSupported(xpp.getText().equals("1"));
                }else if (currentTag.peek().equals("CustomImagePath")) {//兼容雷蛇
                    app.setCustomImagePath(xpp.getText());
                }
                break;
            }
            eventType = xpp.next();
        }
        
        // Throw a malformed XML exception if we've not seen the root tag ended
        if (!rootTerminated) {
            throw new XmlPullParserException("Malformed XML: Root tag was not terminated");
        }
        
        // Ensure that all apps in the list are initialized
        ListIterator<NvApp> i = appList.listIterator();
        while (i.hasNext()) {
            NvApp app = i.next();
            
            // Remove uninitialized apps
            if (!app.isInitialized()) {
                LimeLog.warning("GFE returned incomplete app: "+app.getAppId()+" "+app.getAppName());
                i.remove();
            }
        }
        
        return appList;
    }
    
    public String getAppListRaw() throws IOException {
        return openHttpConnectionToString(httpClientLongConnectTimeout, getHttpsUrl(true), "applist");
    }
    
    public LinkedList<NvApp> getAppList() throws HostHttpResponseException, IOException, XmlPullParserException {
        if (verbose) {
            // Use the raw function so the app list is printed
            return getAppListByReader(new StringReader(getAppListRaw()));
        }
        else {
            try (final ResponseBody resp = openHttpConnection(httpClientLongConnectTimeout, getHttpsUrl(true), "applist")) {
                return getAppListByReader(new InputStreamReader(resp.byteStream()));
            }
        }
    }

    String executePairingCommand(String additionalArguments, boolean enableReadTimeout) throws HostHttpResponseException, IOException {
        return openHttpConnectionToString(enableReadTimeout ? httpClientLongConnectTimeout : httpClientLongConnectNoReadTimeout,
                baseUrlHttp, "pair", "devicename=roth&updateState=1&" + additionalArguments);
    }

    String executePairingChallenge() throws HostHttpResponseException, IOException {
        return openHttpConnectionToString(httpClientLongConnectTimeout, getHttpsUrl(true),
                "pair", "devicename=roth&updateState=1&phrase=pairchallenge");
    }

    public void unpair() throws IOException {
        openHttpConnectionToString(httpClientLongConnectTimeout, baseUrlHttp, "unpair");
    }
    
    public InputStream getBoxArt(NvApp app) throws IOException {
        ResponseBody resp = openHttpConnection(httpClientLongConnectTimeout, getHttpsUrl(true), "appasset", "appid=" + app.getAppId() + "&AssetType=2&AssetIdx=0");
        return resp.byteStream();
    }
    
    public int getServerMajorVersion(String serverInfo) throws XmlPullParserException, IOException {
        return getServerAppVersionQuad(serverInfo)[0];
    }
    
    public int[] getServerAppVersionQuad(String serverInfo) throws XmlPullParserException, IOException {
        String serverVersion = getServerVersion(serverInfo);
        if (serverVersion == null) {
            throw new IllegalArgumentException("Missing server version field");
        }
        String[] serverVersionSplit = serverVersion.split("\\.");
        if (serverVersionSplit.length != 4) {
            throw new IllegalArgumentException("Malformed server version field: "+serverVersion);
        }
        int[] ret = new int[serverVersionSplit.length];
        for (int i = 0; i < ret.length; i++) {
            ret[i] = Integer.parseInt(serverVersionSplit[i]);
        }
        return ret;
    }

    final private static char[] hexArray = "0123456789ABCDEF".toCharArray();
    private static String bytesToHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        for ( int j = 0; j < bytes.length; j++ ) {
            int v = bytes[j] & 0xFF;
            hexChars[j * 2] = hexArray[v >>> 4];
            hexChars[j * 2 + 1] = hexArray[v & 0x0F];
        }
        return new String(hexChars);
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null || (hex.length() & 1) != 0) {
            throw new IllegalArgumentException("Invalid hex string length");
        }

        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int high = Character.digit(hex.charAt(i * 2), 16);
            int low = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("Invalid hex string character");
            }
            bytes[i] = (byte) ((high << 4) | low);
        }
        return bytes;
    }
    
    public boolean launchApp(ConnectionContext context, String verb, int appId, boolean enableHdr) throws IOException, XmlPullParserException {
        // Using an FPS value over 60 causes SOPS to default to 720p60,
        // so force it to 0 to ensure the correct resolution is set. We
        // used to use 60 here but that locked the frame rate to 60 FPS
        // on GFE 3.20.3.
        int fps = context.isNvidiaServerSoftware && context.streamConfig.getLaunchRefreshRate() > 60 ?
                0 : context.streamConfig.getLaunchRefreshRate();

        boolean enableSops = context.streamConfig.getSops();
        if (context.isNvidiaServerSoftware) {
            // Using an unsupported resolution (not 720p, 1080p, or 4K) causes
            // GFE to force SOPS to 720p60. This is fine for < 720p resolutions like
            // 360p or 480p, but it is not ideal for 1440p and other resolutions.
            // When we detect an unsupported resolution, disable SOPS unless it's under 720p.
            // FIXME: Detect support resolutions using the serverinfo response, not a hardcoded list
            if (context.negotiatedWidth * context.negotiatedHeight > 1280 * 720 &&
                    context.negotiatedWidth * context.negotiatedHeight != 1920 * 1080 &&
                    context.negotiatedWidth * context.negotiatedHeight != 3840 * 2160) {
                LimeLog.info("Disabling SOPS due to non-standard resolution: "+context.negotiatedWidth+"x"+context.negotiatedHeight);
                enableSops = false;
            }
        }

        String xmlStr = openHttpConnectionToString(httpClientLongConnectNoReadTimeout, getHttpsUrl(true), verb,
            "appid=" + appId +
            "&mode=" + context.negotiatedWidth + "x" + context.negotiatedHeight + "x" + fps +
            "&additionalStates=1&sops=" + (enableSops ? 1 : 0) +
            "&rikey="+bytesToHex(context.riKey.getEncoded()) +
            "&rikeyid="+context.riKeyId +
            (!enableHdr ? "" : "&hdrMode=1&clientHdrCapVersion=0&clientHdrCapSupportedFlagsInUint32=0&clientHdrCapMetaDataId=NV_STATIC_METADATA_TYPE_1&clientHdrCapDisplayData=0x0x0x0x0x0x0x0x0x0x0") +
            "&localAudioPlayMode=" + (context.streamConfig.getPlayLocalAudio() ? 1 : 0) +
            "&surroundAudioInfo=" + context.streamConfig.getAudioConfiguration().getSurroundAudioInfo() +
            "&remoteControllersBitmap=" + context.streamConfig.getAttachedGamepadMask() +
            "&gcmap=" + context.streamConfig.getAttachedGamepadMask() +
            "&gcpersist="+(context.streamConfig.getPersistGamepadsAfterDisconnect() ? 1 : 0) +
             usbIpLaunchQuery(context.streamConfig.getUsbIpMode()) +
             RazerUtils.getUrlParams(context.streamConfig)+
            MoonBridge.getLaunchUrlQueryParameters());
        if ((verb.equals("launch") && !getXmlString(xmlStr, "gamesession", true).equals("0") ||
                (verb.equals("resume") && !getXmlString(xmlStr, "resume", true).equals("0")))) {
            // sessionUrl0 will be missing for older GFE versions
            context.rtspSessionUrl = getXmlString(xmlStr, "sessionUrl0", false);
            context.usbIpImportHost = context.streamConfig.getUsbIpMode()
                    ? getXmlString(xmlStr, "axiUsbIpHost", false) : null;
            context.usbIpTlsToken = null;
            if (context.streamConfig.getUsbIpMode() && "1".equals(getXmlString(xmlStr, "axiUsbIpTls", false))) {
                String credential = getXmlString(xmlStr, "axiUsbIpToken", false);
                context.usbIpTlsToken = credential == null ? "" : credential;
            }
            return true;
        }
        else {
            return false;
        }
    }
    
    public boolean quitApp() throws IOException, XmlPullParserException {
        return quitApp(false);
    }

    public boolean quitApp(boolean boundedRead) throws IOException, XmlPullParserException {
        OkHttpClient client = boundedRead ? httpClientLongConnectTimeout : httpClientLongConnectNoReadTimeout;
        String xmlStr = openHttpConnectionToString(client, getHttpsUrl(true), "cancel");
        if (getXmlString(xmlStr, "cancel", true).equals("0")) {
            return false;
        }

        // Newer GFE versions will just return success even if quitting fails
        // if we're not the original requestor.
        if (getCurrentGame(getServerInfo(true)) != 0) {
            // Generate a synthetic GfeResponseException letting the caller know
            // that they can't kill someone else's stream.
            throw new HostHttpResponseException(599, "");
        }

        return true;
    }

    /** Keep unsupported/older hosts compatible by advertising only an explicit enabled preference. */
    static String usbIpLaunchQuery(boolean enabled) {
        return enabled ? "&usbipMode=1&usbipTls=1" : "";
    }


    /** Query or update the PC displays using this paired client's pinned HTTPS connection. */
    public org.json.JSONObject requestDisplays(org.json.JSONObject operation) throws IOException, org.json.JSONException {
        HttpUrl url = getCompleteUrl(getHttpsUrl(true), "display-devices", null);
        Request.Builder builder = new Request.Builder().url(url);
        if (operation != null) {
            builder.post(okhttp3.RequestBody.create(okhttp3.MediaType.parse("application/json"), operation.toString()));
        }
        try (Response response = performAndroidTlsHack(httpClientLongConnectTimeout).newCall(builder.build()).execute()) {
            if (!response.isSuccessful()) {
                throw HostDisplayApiUnavailableException.forStatus(response.code());
            }
            if (response.body() == null) {
                throw new IOException("主机返回空的显示器管理响应");
            }
            String payload = response.body().string();
            if (payload.trim().startsWith("<")) {
                try {
                    // Older Sunshine responds HTTP 200 with an XML root status_code of 404.
                    getXmlString(payload, "devices", false);
                } catch (HostHttpResponseException error) {
                    IOException classified = HostDisplayApiUnavailableException.forStatus(error.getErrorCode());
                    classified.initCause(error);
                    throw classified;
                } catch (XmlPullParserException | NumberFormatException error) {
                    throw new IOException("主机返回无效的显示器管理响应", error);
                }
            }
            return new org.json.JSONObject(payload);
        }
    }


    /**
     * Reads the paired PC clipboard when text is null, or writes UTF-8 plain text otherwise.
     * A successful write returns null. The paired host authorizes both actions against the active stream.
     */
    public String requestClipboard(String text) throws IOException {
        OkHttpClient client = getPairedExtensionClient();
        HttpUrl url = getCompleteUrl(getHttpsUrl(true), "clipboard", null);
        Request request = buildClipboardRequest(url, text);
        try {
            return requestClipboardOnce(client, request, text != null);
        } catch (IOException error) {
            if (text != null || Thread.currentThread().isInterrupted() || !isFileTransferDisconnect(error)) {
                throw error;
            }
            client.connectionPool().evictAll();
            return requestClipboardOnce(client, request, false);
        }
    }

    private static String requestClipboardOnce(OkHttpClient client, Request request, boolean writing) throws IOException {
        try (Response response = client.newCall(request).execute()) {
            return readClipboardResponse(response, writing);
        }
    }

    static Request buildClipboardRequest(HttpUrl url, String text) throws IOException {
        Request.Builder request = new Request.Builder().url(url).header("Cache-Control", "no-store");
        if (text == null) {
            return request.build();
        }
        if (text.length() > CLIPBOARD_MAX_TEXT_BYTES) {
            throw new HostFileTransferException(413, "clipboard_too_large");
        }
        if (text.isEmpty() || text.indexOf('\0') >= 0 || !StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
            throw new HostFileTransferException(400, "clipboard_invalid_text");
        }
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > CLIPBOARD_MAX_TEXT_BYTES) {
            throw new HostFileTransferException(413, "clipboard_too_large");
        }
        return request.post(RequestBody.create(bytes, CLIPBOARD_TEXT)).build();
    }

    static String readClipboardResponse(Response response, boolean writing) throws IOException {
        if (writing && response.code() == 204) {
            return null;
        }
        ResponseBody body = response.body();
        MediaType type = body == null ? null : body.contentType();
        if (!writing && response.code() == 200 && type != null &&
                "text".equals(type.type()) && "plain".equals(type.subtype())) {
            byte[] bytes = readFileTransferPayload(body, CLIPBOARD_MAX_TEXT_BYTES);
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.isEmpty() || text.indexOf('\0') >= 0) {
                throw new HostFileTransferException(400, "clipboard_invalid_text");
            }
            return text;
        }
        // Reuse the paired extension's HTTP/legacy GameStream XML error handling.
        readFileTransferResponse(response, "clipboard");
        throw new IOException("Unexpected clipboard response");
    }

    /** Receives the connection failure immediately before a safe read is retried. */
    public interface FileTransferRetryListener {
        void onRetry(IOException failure);
    }

    /**
     * Sends a request to the paired StarCore file-transfer endpoint using its pinned TLS certificate.
     * A null body selects GET, while a non-null body, including an empty byte array, selects POST.
     */
    public byte[] requestFileTransfer(String action, Map<String, String> arguments, byte[] postBody,
                                      FileTransferRetryListener retryListener) throws IOException {
        long started = System.nanoTime();
        try {
            OkHttpClient client = getPairedExtensionClient();
            HttpUrl url = getCompleteUrl(getHttpsUrl(true), "file-transfer", null);
            Request request = buildFileTransferRequest(url, action, arguments, postBody);
            return executeFileTransferRequest(client, request, action, retryListener);
        } catch (IOException error) {
            String detail = error instanceof HostFileTransferException
                    ? "HTTP " + ((HostFileTransferException) error).getStatusCode()
                    : error.getClass().getSimpleName();
            if (error.getCause() != null) {
                detail += " (" + error.getCause().getClass().getSimpleName() + ")";
            }
            LimeLog.warning("StarCore file transfer " + action + " failed after " +
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) + " ms: " + detail);
            if (isFileTransferDisconnect(error) || error instanceof SocketTimeoutException) {
                throw new FileTransferConnectionException(error);
            }
            throw error;
        }
    }

    /** Retry one interrupted read from its original position using the same paired TLS client. */
    static byte[] executeFileTransferRequest(OkHttpClient client, Request request, String action,
                                             FileTransferRetryListener retryListener) throws IOException {
        try {
            return requestFileTransferOnce(client, request, action);
        } catch (IOException error) {
            if (!"GET".equals(request.method()) || Thread.currentThread().isInterrupted()
                    || !isFileTransferDisconnect(error)) {
                throw error;
            }
            retryListener.onRetry(error);
            client.connectionPool().evictAll();
            return requestFileTransferOnce(client, request, action);
        }
    }

    private static byte[] requestFileTransferOnce(OkHttpClient client, Request request, String action)
            throws IOException {
        try (Response response = client.newCall(request).execute()) {
            return readFileTransferResponse(response, action);
        }
    }

    private static boolean isFileTransferDisconnect(IOException error) {
        if (error instanceof SSLHandshakeException || error instanceof SSLPeerUnverifiedException) {
            return false;
        }
        return error instanceof SSLException || error instanceof SocketException
                || error instanceof EOFException || error.getCause() instanceof EOFException
                || (error instanceof ProtocolException && "unexpected end of stream".equals(error.getMessage()));
    }

    /** Retire pooled sockets before the GameStream HTTPS server's five-second idle timeout. */
    static ConnectionPool newFileTransferConnectionPool() {
        return new ConnectionPool(1, 3, TimeUnit.SECONDS);
    }

    private synchronized OkHttpClient getPairedExtensionClient() throws IOException {
        final X509Certificate pairedCert = serverCert;
        if (pairedCert == null) {
            throw new HostFileTransferException(401, "unpaired");
        }
        if (pairedExtensionClient != null && pairedCert.equals(pairedExtensionServerCert)) {
            return pairedExtensionClient;
        }

        X509TrustManager pinnedTrust = new X509TrustManager() {
            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                throw new CertificateException("Client trust is not supported");
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                if (chain == null || chain.length == 0 || !pairedCert.equals(chain[0])) {
                    throw new CertificateException("Paired host certificate mismatch");
                }
            }
        };
        pairedExtensionClient = httpClientLongConnectTimeout.newBuilder()
                .sslSocketFactory(new FileTransferTlsSocketFactory(keyManager, pinnedTrust), pinnedTrust)
                .hostnameVerifier((hostname, session) -> {
                    try {
                        Certificate[] chain = session.getPeerCertificates();
                        return chain.length != 0 && pairedCert.equals(chain[0]);
                    } catch (SSLPeerUnverifiedException e) {
                        return false;
                    }
                })
                .connectionPool(newFileTransferConnectionPool())
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .callTimeout(15, TimeUnit.SECONDS)
                .build();
        pairedExtensionServerCert = pairedCert;
        return pairedExtensionClient;
    }

    /** Encode file paths, names and other arguments as individual query parameters. */
    static Request buildFileTransferRequest(HttpUrl url, String action, Map<String, String> arguments,
                                            byte[] postBody) throws IOException {
        HttpUrl.Builder target = url.newBuilder().addQueryParameter("action", action);
        if (arguments != null) {
            for (Map.Entry<String, String> argument : arguments.entrySet()) {
                if (url.queryParameterNames().contains(argument.getKey()) || "action".equals(argument.getKey())) {
                    throw new IOException("Invalid file transfer argument");
                }
                target.addQueryParameter(argument.getKey(), argument.getValue());
            }
        }
        Request.Builder builder = new Request.Builder().url(target.build());
        if (postBody != null) {
            if (postBody.length > FILE_TRANSFER_CHUNK_SIZE) {
                throw new IOException("File transfer chunk exceeds the size limit");
            }
            builder.post(RequestBody.create(postBody, FILE_TRANSFER_BINARY));
        }
        return builder.build();
    }

    /** Bound the response after decompression and preserve octet-stream data without text decoding. */
    static byte[] readFileTransferResponse(Response response, String action) throws IOException {
        ResponseBody body = response.body();
        if (body == null) {
            if (!response.isSuccessful()) {
                throw fileTransferError(response.code(), null);
            }
            throw new IOException("Host returned no file transfer data");
        }

        boolean reading = "read".equals(action);
        boolean octetStream = body.contentType() != null
                && "application".equals(body.contentType().type())
                && "octet-stream".equals(body.contentType().subtype());
        int limit = !response.isSuccessful() ? 16 * 1024
                : reading ? FILE_TRANSFER_CHUNK_SIZE : 512 * 1024;
        byte[] payload = readFileTransferPayload(body, limit);
        if (response.isSuccessful() && reading && octetStream) {
            return payload;
        }

        String text = new String(payload, StandardCharsets.UTF_8).trim();
        if (text.startsWith("<")) {
            try {
                // Older Sunshine responds to unrecognized endpoints with a GameStream XML status.
                getXmlString(text, "file-transfer", false);
            } catch (HostHttpResponseException e) {
                throw fileTransferError(e.getErrorCode(), null);
            } catch (XmlPullParserException | NumberFormatException e) {
                if (response.isSuccessful()) {
                    throw new IOException("Host returned an invalid file transfer response", e);
                }
            }
        }
        if (!response.isSuccessful()) {
            String reason = null;
            try {
                JsonElement json = JsonParser.parseString(text);
                if (json.isJsonObject()) {
                    JsonElement error = json.getAsJsonObject().get("error");
                    if (error != null && error.isJsonPrimitive() && error.getAsJsonPrimitive().isString()) {
                        reason = error.getAsString();
                    }
                }
            } catch (JsonParseException ignored) {
                // Plain HTTP status is sufficient to report unrecognized host responses.
            }
            throw fileTransferError(response.code(), reason);
        }
        if (reading || !text.startsWith("{")) {
            throw new IOException("Host returned an invalid file transfer response");
        }
        return payload;
    }

    private static HostFileTransferException fileTransferError(int code, String reason) {
        if (reason == null || reason.isEmpty()) {
            reason = code == 404 || code == 405 || code == 501 ? "unsupported" : "http_error";
        }
        return new HostFileTransferException(code, reason);
    }

    private static byte[] readFileTransferPayload(ResponseBody body, int limit) throws IOException {
        if (body.contentLength() > limit) {
            throw new IOException("Host file transfer response exceeds the size limit");
        }
        try (InputStream input = body.byteStream();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) {
                if (length > limit - output.size()) {
                    throw new IOException("Host file transfer response exceeds the size limit");
                }
                output.write(buffer, 0, length);
            }
            return output.toByteArray();
        }
    }

    /** Distinguishes a missing microphone endpoint from a StarCore session that cannot use it. */
    static boolean parseMicUplinkEnabled(String xml) throws IOException, XmlPullParserException {
        String enabled;
        try {
            enabled = getXmlString(xml, "axiMicEnabled", false);
        } catch (HostHttpResponseException error) {
            if (HostMicUplinkUnavailableException.isMissingStatus(error.getErrorCode()) &&
                    getXmlString(new StringReader(xml), "axiMicEnabled", false, false) == null) {
                throw new HostMicUplinkUnavailableException();
            }
            throw error;
        }
        if (enabled == null) {
            throw new HostMicUplinkUnavailableException();
        }
        return "1".equals(enabled);
    }

    public boolean requestMicUplink(ConnectionContext context) throws IOException, XmlPullParserException {
        HttpUrl url = getHttpsUrl(true);
        String xmlStr;
        try {
            xmlStr = openHttpConnectionToString(httpClientLongConnectTimeout, url, "mic-uplink", "uniqueid=" + uniqueId);
        } catch (FileNotFoundException error) {
            throw new HostMicUplinkUnavailableException();
        } catch (HostHttpResponseException error) {
            if (HostMicUplinkUnavailableException.isMissingStatus(error.getErrorCode())) {
                throw new HostMicUplinkUnavailableException();
            }
            throw error;
        }

        context.negotiatedMicUplinkEnabled = parseMicUplinkEnabled(xmlStr);
        if (!context.negotiatedMicUplinkEnabled) {
            context.negotiatedMicPort = 0;
            context.negotiatedMicSessionId = 0;
            context.negotiatedMicCodec = null;
            context.negotiatedMicSampleRate = 0;
            context.negotiatedMicChannels = 0;
            context.negotiatedMicFrameMs = 0;
            context.negotiatedMicToken = null;
            return false;
        }

        try {
            String rawTokenHex = getXmlString(xmlStr, "axiMicToken", true);
            context.negotiatedMicPort = Integer.parseInt(getXmlString(xmlStr, "axiMicPort", true));
            context.negotiatedMicSessionId = Integer.parseUnsignedInt(getXmlString(xmlStr, "axiMicSessionId", true));
            context.negotiatedMicCodec = getXmlString(xmlStr, "axiMicCodec", true);
            context.negotiatedMicSampleRate = Integer.parseInt(getXmlString(xmlStr, "axiMicSampleRate", true));
            context.negotiatedMicChannels = Integer.parseInt(getXmlString(xmlStr, "axiMicChannels", true));
            context.negotiatedMicFrameMs = Integer.parseInt(getXmlString(xmlStr, "axiMicFrameMs", true));
            context.negotiatedMicToken = hexToBytes(rawTokenHex);

            LimeLog.info("Parsed /mic-uplink response: sessionId=" +
                    Integer.toUnsignedString(context.negotiatedMicSessionId) +
                    " port=" + context.negotiatedMicPort +
                    " codec=" + context.negotiatedMicCodec +
                    " sampleRate=" + context.negotiatedMicSampleRate +
                    " channels=" + context.negotiatedMicChannels +
                    " frameMs=" + context.negotiatedMicFrameMs +
                    " rawTokenPrefix=" + tokenPrefixHex(rawTokenHex, 8) +
                    " parsedTokenPrefix=" + tokenPrefixHex(context.negotiatedMicToken, 4));
        }
        catch (IllegalArgumentException e) {
            throw new XmlPullParserException("Invalid mic-uplink fields in host response: " + e.getMessage());
        }

        return true;
    }

    private static String tokenPrefixHex(String tokenHex, int maxChars) {
        if (tokenHex == null) {
            return "null";
        }

        int count = Math.min(maxChars, tokenHex.length());
        return tokenHex.substring(0, count).toUpperCase(Locale.ENGLISH);
    }

    private static String tokenPrefixHex(byte[] token, int byteCount) {
        if (token == null) {
            return "null";
        }

        int count = Math.min(byteCount, token.length);
        final char[] lut = "0123456789ABCDEF".toCharArray();
        char[] chars = new char[count * 2];
        for (int i = 0; i < count; i++) {
            int value = token[i] & 0xFF;
            chars[i * 2] = lut[value >>> 4];
            chars[i * 2 + 1] = lut[value & 0x0F];
        }
        return new String(chars);
    }
}

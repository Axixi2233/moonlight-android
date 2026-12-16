package com.limelight.nvstream.http;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class QrPairingTest {
    private static final char[] HEX_DIGITS = new char[64];

    static {
        Arrays.fill(HEX_DIGITS, 'a');
    }

    private static String invitation(String host, int port, String fingerprint) {
        return "scpair1:{\"host\":\"" + host + "\",\"port\":" + port +
                ",\"fingerprint\":\"" + fingerprint + "\",\"token\":\"" + new String(HEX_DIGITS) + "\"}";
    }

    private static X509Certificate hostCertificate(long startOffset, long endOffset) throws Exception {
        KeyPairGenerator keys = KeyPairGenerator.getInstance("EC");
        keys.initialize(256);
        KeyPair key = keys.generateKeyPair();
        long now = System.currentTimeMillis();
        X500Name host = new X500Name("CN=StarCore QR test");
        return new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(
                host, BigInteger.ONE, new Date(now + startOffset), new Date(now + endOffset), host, key.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withECDSA").build(key.getPrivate())));
    }

    private static QrPairing.HostTrust hostTrust(X509Certificate expected) throws Exception {
        StringBuilder digest = new StringBuilder(64);
        for (byte part : MessageDigest.getInstance("SHA-256").digest(expected.getEncoded())) {
            digest.append(String.format("%02x", part & 0xff));
        }
        return QrPairing.parse(invitation("192.168.0.14", 47989, digest.toString())).new HostTrust();
    }

    @Test
    public void keepsVerifiedLeafWithoutReadingAnOkHttpResponseHandshake() throws Exception {
        X509Certificate leaf = hostCertificate(-60000, 60000);
        QrPairing.HostTrust trust = hostTrust(leaf);
        assertEquals(QrPairing.Reason.CERTIFICATE,
                assertThrows(QrPairing.Rejected.class, trust::getVerifiedCertificate).reason);
        trust.checkServerTrusted(new X509Certificate[] {leaf}, "EC");
        assertSame(leaf, trust.getVerifiedCertificate());
    }

    @Test
    public void doesNotCaptureUnexpectedOrExpiredCertificates() throws Exception {
        X509Certificate leaf = hostCertificate(-60000, 60000);
        X509Certificate expired = hostCertificate(-120000, -60000);
        QrPairing.HostTrust trust = hostTrust(leaf);
        assertThrows(CertificateException.class, () -> trust.checkServerTrusted(new X509Certificate[0], "EC"));
        assertThrows(CertificateException.class, () -> trust.checkServerTrusted(new X509Certificate[] {expired}, "EC"));
        assertThrows(QrPairing.Rejected.class, trust::getVerifiedCertificate);

        QrPairing.HostTrust expiredTrust = hostTrust(expired);
        assertThrows(CertificateException.class,
                () -> expiredTrust.checkServerTrusted(new X509Certificate[] {expired}, "EC"));
        assertThrows(QrPairing.Rejected.class, expiredTrust::getVerifiedCertificate);
    }

    @Test
    public void acceptsPrivateIpv4AndUnicastIpv6WithCustomPorts() throws IOException {
        String digest = new String(HEX_DIGITS);
        assertNotNull(QrPairing.parse(invitation("192.168.0.14", 47989, digest)));
        assertNotNull(QrPairing.parse(invitation("fd00:1::2", 48989, digest)));
        assertNotNull(QrPairing.parse(invitation("240e:390:1234:5678::10", 47989, digest)));
        assertNotNull(QrPairing.parse(invitation("2001:db8::1", 48989, digest)));
    }

    @Test
    public void rejectsExternalIpv4OrInvalidIpv6Targets() {
        String digest = new String(HEX_DIGITS);
        for (String host : new String[] {
                "127.0.0.1", "8.8.8.8", "example.invalid",
                "::", "::1", "fe80::1", "fe80::1%wlan0", "ff02::1", "fec0::1",
                "::ffff:192.168.0.14", "[240e::1]",
                "192.168.0.1@8.8.8.8", "192.168.0.256", "192.168.0.01"
        }) {
            QrPairing.Rejected error = assertThrows(QrPairing.Rejected.class,
                    () -> QrPairing.parse(invitation(host, 47989, digest)));
            assertEquals(QrPairing.Reason.INVALID_CODE, error.reason);
        }
    }

    @Test
    public void recordsIpv6AddressWhenPairingOverIpv6() {
        ComputerDetails ipv6Host = new ComputerDetails();
        ComputerDetails.AddressTuple v6 = new ComputerDetails.AddressTuple("240e:390:1234:5678::10", 47989);
        QrPairing.applyPairedAddress(ipv6Host, v6);
        assertEquals(v6, ipv6Host.activeAddress);
        assertEquals(v6, ipv6Host.manualAddress);
        assertEquals(v6, ipv6Host.ipv6Address);

        ComputerDetails ipv4Host = new ComputerDetails();
        ComputerDetails.AddressTuple v4 = new ComputerDetails.AddressTuple("192.168.0.14", 47989);
        QrPairing.applyPairedAddress(ipv4Host, v4);
        assertEquals(v4, ipv4Host.activeAddress);
        assertEquals(v4, ipv4Host.manualAddress);
        assertNull(ipv4Host.ipv6Address);
    }

    @Test
    public void distinguishesRemotePlayAndMalformedPairingCodes() {
        assertThrows(QrPairing.Rejected.class, () -> QrPairing.parse("mpr1:other"));
        assertThrows(QrPairing.Rejected.class, () -> QrPairing.parse("scpair1:{}"));
        assertThrows(QrPairing.Rejected.class, () -> QrPairing.parse(invitation("192.168.0.14", 65535, new String(HEX_DIGITS))));
        assertThrows(QrPairing.Rejected.class, () -> QrPairing.parse(invitation("192.168.0.14", 47989, "not-a-fingerprint")));
    }
}

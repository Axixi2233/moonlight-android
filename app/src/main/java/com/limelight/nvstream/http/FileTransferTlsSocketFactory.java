package com.limelight.nvstream.http;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Applies GameStream's fresh TLS context workaround to each new file-transfer socket.
 * Keep the factory identity stable so OkHttp can still pool an open, verified connection.
 */
final class FileTransferTlsSocketFactory extends SSLSocketFactory {
    private final KeyManager identity;
    private final X509TrustManager pinnedTrust;
    private final SSLSocketFactory defaults;

    FileTransferTlsSocketFactory(KeyManager identity, X509TrustManager pinnedTrust) throws IOException {
        this.identity = identity;
        this.pinnedTrust = pinnedTrust;
        defaults = newDelegate();
    }

    private SSLSocketFactory newDelegate() throws IOException {
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(new KeyManager[]{identity}, new TrustManager[]{pinnedTrust}, null);
            return context.getSocketFactory();
        } catch (GeneralSecurityException error) {
            throw new IOException("Unable to initialize paired file transfer", error);
        }
    }

    @Override public String[] getDefaultCipherSuites() {
        return defaults.getDefaultCipherSuites();
    }

    @Override public String[] getSupportedCipherSuites() {
        return defaults.getSupportedCipherSuites();
    }

    @Override public Socket createSocket() throws IOException {
        return newDelegate().createSocket();
    }

    @Override public Socket createSocket(Socket socket, String host, int port, boolean autoClose) throws IOException {
        return newDelegate().createSocket(socket, host, port, autoClose);
    }

    @Override public Socket createSocket(String host, int port) throws IOException {
        return newDelegate().createSocket(host, port);
    }

    @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
        return newDelegate().createSocket(host, port, local, localPort);
    }

    @Override public Socket createSocket(InetAddress host, int port) throws IOException {
        return newDelegate().createSocket(host, port);
    }

    @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException {
        return newDelegate().createSocket(host, port, local, localPort);
    }
}

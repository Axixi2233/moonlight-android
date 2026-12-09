package com.limelight.nvstream;

import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.HostPlatform;

import java.security.cert.X509Certificate;

import javax.crypto.SecretKey;

public class ConnectionContext {
    public ComputerDetails.AddressTuple serverAddress;
    public int httpsPort;
    public boolean isNvidiaServerSoftware;
    public volatile HostPlatform hostPlatform = HostPlatform.UNKNOWN;
    public volatile String starCoreVersion;
    public volatile int starCoreTouchFeedbackVersion;
    public X509Certificate serverCert;
    public StreamConfiguration streamConfig;
    public NvConnectionListener connListener;
    public SecretKey riKey;
    public int riKeyId;
    
    // This is the version quad from the appversion tag of /serverinfo
    public String serverAppVersion;
    public String serverGfeVersion;
    public int serverCodecModeSupport;

    // This is the sessionUrl0 tag from /resume and /launch
    public String rtspSessionUrl;
    /** USB/IP import source advertised by the paired host after a successful launch/resume. */
    public volatile String usbIpImportHost;
    /** Null means legacy LAN transport; non-null is negotiated TLS and must pass token validation. */
    public volatile String usbIpTlsToken;

    public boolean negotiatedMicUplinkEnabled;
    public int negotiatedMicPort;
    public int negotiatedMicSessionId;
    public String negotiatedMicCodec;
    public int negotiatedMicSampleRate;
    public int negotiatedMicChannels;
    public int negotiatedMicFrameMs;
    public byte[] negotiatedMicToken;
    
    public int negotiatedWidth, negotiatedHeight;
    public boolean negotiatedHdr;

    public int negotiatedRemoteStreaming;
    public int negotiatedPacketSize;

    public int videoCapabilities;
}

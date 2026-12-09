package com.limelight.nvstream.http;

import java.util.Locale;

/**
 * Host operating system platform advertised by StarCore/Sunshine {@code /serverinfo}.
 */
public enum HostPlatform {
    WINDOWS("windows"),
    MACOS("macos"),
    LINUX("linux"),
    ANDROID("android"),
    HARMONYOS("harmonyos"),
    UNKNOWN("unknown");

    private final String wireValue;

    HostPlatform(String wireValue) {
        this.wireValue = wireValue;
    }

    public String getWireValue() {
        return wireValue;
    }

    public boolean isMacOs() {
        return this == MACOS;
    }

    public boolean isMobile() {
        return this == ANDROID || this == HARMONYOS;
    }

    public boolean isDesktop() {
        return !isMobile();
    }

    public static HostPlatform fromWireValue(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (HostPlatform platform : values()) {
            if (platform.wireValue.equals(normalized)) {
                return platform;
            }
        }
        return UNKNOWN;
    }
}

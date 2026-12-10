package com.limelight.vulkan;

import android.content.Context;
import android.os.Build;

import com.limelight.BuildConfig;
import com.limelight.LimeLog;
import com.limelight.framegen.NoOpVulkanVideoBackend;
import com.limelight.framegen.VulkanVideoBackend;

import java.lang.reflect.Constructor;

public final class OptionalVulkanVideoLoader {
    private static final String PROVIDER_CLASS = "com.axi.framegen.VulkanFrameGenProvider";

    private OptionalVulkanVideoLoader() {
    }

    public static boolean isModuleIncluded() {
        return BuildConfig.HAS_VULKAN_FRAMEGEN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;
    }

    public static VulkanVideoBackend load(Context context) {
        if (!BuildConfig.HAS_VULKAN_FRAMEGEN) {
            LimeLog.info("Optional Vulkan framegen module not included");
            return NoOpVulkanVideoBackend.INSTANCE;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            LimeLog.info("Optional Vulkan framegen requires Android 8.0+");
            return NoOpVulkanVideoBackend.INSTANCE;
        }

        try {
            Class<?> providerClass = Class.forName(PROVIDER_CLASS);
            if (!VulkanVideoBackend.class.isAssignableFrom(providerClass)) {
                LimeLog.warning("Optional Vulkan framegen provider has an incompatible API");
                return NoOpVulkanVideoBackend.INSTANCE;
            }

            Constructor<?> constructor = providerClass.getConstructor(Context.class);
            VulkanVideoBackend backend = (VulkanVideoBackend) constructor.newInstance(
                    context.getApplicationContext());
            if (!backend.isAvailable()) {
                LimeLog.warning("Optional Vulkan framegen provider reported unavailable");
                return NoOpVulkanVideoBackend.INSTANCE;
            }
            return backend;
        }
        catch (ReflectiveOperationException | LinkageError error) {
            LimeLog.warning("Optional Vulkan framegen provider unavailable: " + error.getMessage());
            return NoOpVulkanVideoBackend.INSTANCE;
        }
    }
}

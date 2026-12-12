package net.starclient.mixin;

//? if >=26.3 {
/*
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDebugOptions;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.VulkanPhysicalDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import net.starclient.StartupOptimizer;
import net.starclient.module.UpscalerCapabilities;
import net.starclient.module.VulkanDlssBridge;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2;
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@Mixin(VulkanBackend.class)
public abstract class VulkanBackendMixin {

    private static final String[] DLSS_DEVICE_EXTENSIONS = {
            "VK_NVX_binary_import",
            "VK_NVX_image_view_handle",
            "VK_KHR_push_descriptor",
            "VK_NV_optical_flow"
    };

    @Inject(
            method = "checkBackendAvailable()Lcom/mojang/renderpearl/api/device/BackendCreationException;",
            at = @At("HEAD")
    )
    private static void starclient$initStreamlineBeforeCheck(CallbackInfoReturnable<BackendCreationException> cir) {
        VulkanDlssBridge.initBeforeVulkanInstance();
    }
    */
    //?}

    //? if >=26.4 {
    /*
    @Inject(
            method = "createDevice(Ljava/lang/String;ILcom/mojang/renderpearl/api/device/GpuDebugOptions;)Lcom/mojang/renderpearl/api/device/GpuDevice;",
            at = @At("HEAD")
    )
    private void starclient$initStreamlineBeforeDevice(
            String appName,
            int appVersion,
            GpuDebugOptions debugOptions,
            CallbackInfoReturnable<GpuDevice> cir) {
        VulkanDlssBridge.initBeforeVulkanInstance();
    }

    @Inject(
            method = "createDevice(Ljava/lang/String;ILcom/mojang/renderpearl/api/device/GpuDebugOptions;)Lcom/mojang/renderpearl/api/device/GpuDevice;",
            at = @At("RETURN")
    )
    private void starclient$notifyStreamlineDeviceCreated(
            String appName,
            int appVersion,
            GpuDebugOptions debugOptions,
            CallbackInfoReturnable<GpuDevice> cir) {
        VulkanDlssBridge.onVulkanDeviceCreated(cir.getReturnValue());
    }
    */
    //?} elif >=26.3 {
    /*
    @Inject(
            method = "createDevice(Lcom/mojang/renderpearl/api/device/GpuDebugOptions;)Lcom/mojang/renderpearl/api/device/GpuDevice;",
            at = @At("HEAD")
    )
    private void starclient$initStreamlineBeforeDevice(
            GpuDebugOptions debugOptions,
            CallbackInfoReturnable<GpuDevice> cir) {
        VulkanDlssBridge.initBeforeVulkanInstance();
    }

    @Inject(
            method = "createDevice(Lcom/mojang/renderpearl/api/device/GpuDebugOptions;)Lcom/mojang/renderpearl/api/device/GpuDevice;",
            at = @At("RETURN")
    )
    private void starclient$notifyStreamlineDeviceCreated(
            GpuDebugOptions debugOptions,
            CallbackInfoReturnable<GpuDevice> cir) {
        VulkanDlssBridge.onVulkanDeviceCreated(cir.getReturnValue());
    }
    */
    //?}

    //? if >=26.3 {
    /*
    @ModifyVariable(
            method = "createDevice(Lcom/mojang/renderpearl/backend/vulkan/init/FeatureSet;Lcom/mojang/renderpearl/backend/vulkan/VulkanPhysicalDevice;)Lorg/lwjgl/vulkan/VkDevice;",
            at = @At("HEAD"),
            ordinal = 0,
            argsOnly = true
    )
    private static FeatureSet starclient$appendDlssVulkanExtensions(
            FeatureSet featureSet,
            @Local(argsOnly = true) VulkanPhysicalDevice physicalDevice) {
        if (featureSet == null || physicalDevice == null || !StartupOptimizer.shouldPreInitDlss()) {
            return featureSet;
        }
        String vendor = physicalDevice.vendorName() != null ? physicalDevice.vendorName().toLowerCase(Locale.ROOT) : "";
        String devName = physicalDevice.deviceName() != null ? physicalDevice.deviceName().toLowerCase(Locale.ROOT) : "";
        if (!vendor.contains("nvidia") && !devName.contains("nvidia") && !devName.contains("geforce") && !devName.contains("rtx")) {
            return featureSet;
        }
        if (!UpscalerCapabilities.hasAnyDlssBinaryOnDisk()) {
            return featureSet;
        }
        Set<String> extraExts = new HashSet<>();
        for (String ext : DLSS_DEVICE_EXTENSIONS) {
            try {
                if (physicalDevice.hasDeviceExtension(ext)) {
                    extraExts.add(ext);
                }
            } catch (Throwable ignored) {
            }
        }
        Set<VulkanFeature> extraFeats = new HashSet<>();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceVulkan12Features vk12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default();
            VkPhysicalDeviceFeatures2 f2 = VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(vk12.address());
            VK11.vkGetPhysicalDeviceFeatures2(physicalDevice.vkPhysicalDevice(), f2);
            if (vk12.bufferDeviceAddress()) {
                extraFeats.add(new VulkanFeature(VulkanFeatureSets.VK12_FEATURES_STRUCT, "bufferDeviceAddress", VkPhysicalDeviceVulkan12Features.BUFFERDEVICEADDRESS));
            }
            if (vk12.descriptorIndexing()) {
                extraFeats.add(new VulkanFeature(VulkanFeatureSets.VK12_FEATURES_STRUCT, "descriptorIndexing", VkPhysicalDeviceVulkan12Features.DESCRIPTORINDEXING));
            }
        } catch (Throwable ignored) {
        }
        if (extraExts.isEmpty() && extraFeats.isEmpty()) {
            return featureSet;
        }
        return featureSet.composite(new FeatureSet("starclient_dlss", extraExts, extraFeats));
    }
}
*/
//?} else {
import com.mojang.blaze3d.shaders.GpuDebugOptions;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.systems.BackendCreationException;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.vulkan.VulkanBackend;
import com.mojang.blaze3d.vulkan.VulkanPhysicalDevice;
import com.mojang.blaze3d.vulkan.init.VulkanFeature;
import net.starclient.StartupOptimizer;
import net.starclient.module.UpscalerCapabilities;
import net.starclient.module.VulkanDlssBridge;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2;
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;

/**
 * When running on Minecraft 26.2's {@link VulkanBackend} with an NVIDIA GPU and DLSS runtime DLLs
 * present, enables supported NVIDIA/Streamline Vulkan device extensions during device creation.
 */
@Mixin(VulkanBackend.class)
public abstract class VulkanBackendMixin {

    private static final String[] DLSS_DEVICE_EXTENSIONS = {
            "VK_NVX_binary_import",
            "VK_NVX_image_view_handle",
            "VK_KHR_push_descriptor",
            "VK_NV_optical_flow"
    };

    @Inject(
            method = "checkBackendAvailable()Lcom/mojang/blaze3d/systems/BackendCreationException;",
            at = @At("HEAD")
    )
    private static void starclient$initStreamlineBeforeCheck(CallbackInfoReturnable<BackendCreationException> cir) {
        VulkanDlssBridge.initBeforeVulkanInstance();
    }

    @Inject(
            method = "createDevice(JLcom/mojang/blaze3d/shaders/ShaderSource;Lcom/mojang/blaze3d/shaders/GpuDebugOptions;Ljava/lang/Runnable;)Lcom/mojang/blaze3d/systems/GpuDevice;",
            at = @At("HEAD")
    )
    private void starclient$initStreamlineBeforeDevice(
            long windowHandle,
            ShaderSource shaderSource,
            GpuDebugOptions debugOptions,
            Runnable onError,
            CallbackInfoReturnable<GpuDevice> cir) {
        VulkanDlssBridge.initBeforeVulkanInstance();
    }

    @Inject(
            method = "createDevice(JLcom/mojang/blaze3d/shaders/ShaderSource;Lcom/mojang/blaze3d/shaders/GpuDebugOptions;Ljava/lang/Runnable;)Lcom/mojang/blaze3d/systems/GpuDevice;",
            at = @At("RETURN")
    )
    private void starclient$notifyStreamlineDeviceCreated(
            long windowHandle,
            ShaderSource shaderSource,
            GpuDebugOptions debugOptions,
            Runnable onError,
            CallbackInfoReturnable<GpuDevice> cir) {
        VulkanDlssBridge.onVulkanDeviceCreated(cir.getReturnValue());
    }

    @Inject(
            method = "createDevice(Ljava/util/Collection;Lcom/mojang/blaze3d/vulkan/VulkanPhysicalDevice;Ljava/util/Set;)Lorg/lwjgl/vulkan/VkDevice;",
            at = @At("HEAD")
    )
    private static void starclient$appendDlssVulkanExtensions(
            Collection<String> extensions,
            VulkanPhysicalDevice physicalDevice,
            Set<VulkanFeature> features,
            CallbackInfoReturnable<VkDevice> cir) {
        if (extensions == null || physicalDevice == null || !StartupOptimizer.shouldPreInitDlss()) {
            return;
        }
        String vendor = physicalDevice.vendorName() != null ? physicalDevice.vendorName().toLowerCase(Locale.ROOT) : "";
        String devName = physicalDevice.deviceName() != null ? physicalDevice.deviceName().toLowerCase(Locale.ROOT) : "";
        if (!vendor.contains("nvidia") && !devName.contains("nvidia") && !devName.contains("geforce") && !devName.contains("rtx")) {
            return;
        }
        if (!UpscalerCapabilities.hasAnyDlssBinaryOnDisk()) {
            return;
        }
        for (String ext : DLSS_DEVICE_EXTENSIONS) {
            try {
                if (physicalDevice.hasDeviceExtension(ext)) {
                    extensions.add(ext);
                }
            } catch (Throwable ignored) {
            }
        }
        if (features != null) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkPhysicalDeviceVulkan12Features vk12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default();
                VkPhysicalDeviceFeatures2 f2 = VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(vk12.address());
                VK11.vkGetPhysicalDeviceFeatures2(physicalDevice.vkPhysicalDevice(), f2);
                if (vk12.bufferDeviceAddress()) {
                    features.add(new VulkanFeature(VulkanBackend.VK12_FEATURES_STRUCT, "bufferDeviceAddress", VkPhysicalDeviceVulkan12Features.BUFFERDEVICEADDRESS));
                }
                if (vk12.descriptorIndexing()) {
                    features.add(new VulkanFeature(VulkanBackend.VK12_FEATURES_STRUCT, "descriptorIndexing", VkPhysicalDeviceVulkan12Features.DESCRIPTORINDEXING));
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
//?}

package net.starclient.mixin;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.vulkan.VulkanConst;
import net.starclient.module.VulkanDlssBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds {@code VK_IMAGE_USAGE_STORAGE_BIT} when creating the DLSS output render target so
 * NVIDIA Streamline / NGX compute shaders can write upscaled output directly into the {@code VkImage}.
 */
@Mixin(VulkanConst.class)
public abstract class VulkanConstMixin {

    private static final int VK_IMAGE_USAGE_STORAGE_BIT = 0x00000008;

    @Inject(method = "textureUsageToVk(ILcom/mojang/blaze3d/GpuFormat;)I", at = @At("RETURN"), cancellable = true)
    private static void starclient$appendStorageUsageForDlssOut(
            int usage,
            GpuFormat format,
            CallbackInfoReturnable<Integer> cir) {
        if (VulkanDlssBridge.isCreatingStorageTexture() && format != null && format.hasColorAspect()) {
            cir.setReturnValue(cir.getReturnValue() | VK_IMAGE_USAGE_STORAGE_BIT);
        }
    }
}

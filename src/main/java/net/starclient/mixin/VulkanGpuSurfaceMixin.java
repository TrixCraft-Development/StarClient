package net.starclient.mixin;

//? if >=26.3 {
/*
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSurface;
*/
//?} else {
import com.mojang.blaze3d.vulkan.VulkanGpuSurface;
//?}
import it.unimi.dsi.fastutil.longs.LongList;
import net.starclient.module.VulkanDlssBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Emits Streamline PCL present markers and swapchain metadata around {@link VulkanGpuSurface#present()}
 * for Vulkan DLSS Frame Generation and Reflex frame pacing.
 */
@Mixin(VulkanGpuSurface.class)
public abstract class VulkanGpuSurfaceMixin {

    @Shadow
    private int swapchainImageFormat;

    @Shadow
    private int swapchainWidth;

    @Shadow
    private int swapchainHeight;

    @Shadow
    private LongList swapchainImages;

    @Inject(method = "present()V", at = @At("HEAD"))
    private void starclient$onBeforePresent(CallbackInfo ci) {
        int count = this.swapchainImages != null && !this.swapchainImages.isEmpty()
                ? this.swapchainImages.size()
                : 3;
        VulkanDlssBridge.updateSwapchainInfo(this.swapchainWidth, this.swapchainHeight, this.swapchainImageFormat, count);
        VulkanDlssBridge.onBeforePresent();
    }

    @Inject(method = "present()V", at = @At("RETURN"))
    private void starclient$onAfterPresent(CallbackInfo ci) {
        VulkanDlssBridge.onAfterPresent();
    }
}

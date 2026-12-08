package net.starclient.mixin;

//? if >=26.3 {
/*
import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
*/
//?} else {
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.GpuDeviceBackend;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes {@code GpuDevice.backend} so Star Client can inspect OpenGL vs Vulkan device instances
 * cleanly at runtime.
 */
//? if >=26.3 {
/*
@Mixin(FrontendGpuDevice.class)
*/
//?} else {
@Mixin(GpuDevice.class)
//?}
public interface GpuDeviceAccessor {
    @Accessor("backend")
    GpuDeviceBackend starclient$getBackend();
}

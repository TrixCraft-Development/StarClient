package net.starclient.mixin;

import com.mojang.blaze3d.vulkan.VulkanGpuTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the backing VMA allocation handle on {@link VulkanGpuTexture} so {@code VulkanDlssBridge}
 * can query {@code VkDeviceMemory} via {@code Vma.vmaGetAllocationInfo} for Streamline resources.
 */
@Mixin(VulkanGpuTexture.class)
public interface VulkanGpuTextureAccessor {
    @Accessor("vmaAllocation")
    long starclient$getVmaAllocation();
}

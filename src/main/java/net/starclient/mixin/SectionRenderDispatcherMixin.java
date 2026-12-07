package net.starclient.mixin;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.starclient.module.ChunkUploadPacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Measures GPU terrain buffer upload duration for Performance Engine 4.0's adaptive Chunk Upload Pacer.
 */
@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherMixin {

    @Unique
    private long starclient$uploadStartNs = 0L;

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("HEAD"))
    private void starclient$beforeUploadTerrainBuffers(CallbackInfo ci) {
        this.starclient$uploadStartNs = System.nanoTime();
    }

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("RETURN"))
    private void starclient$afterUploadTerrainBuffers(CallbackInfo ci) {
        if (this.starclient$uploadStartNs > 0L) {
            ChunkUploadPacer.recordGpuUploadNs(System.nanoTime() - this.starclient$uploadStartNs);
            this.starclient$uploadStartNs = 0L;
        }
    }
}

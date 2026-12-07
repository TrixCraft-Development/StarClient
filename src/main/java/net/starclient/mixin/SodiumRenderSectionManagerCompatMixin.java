package net.starclient.mixin;

import net.starclient.module.ChunkUploadPacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional runtime compatibility hook for Sodium 0.9.2+ chunk uploads.
 * Guarded by {@link StarMixinPlugin} so it only loads when Sodium and its expected classes exist.
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class SodiumRenderSectionManagerCompatMixin {

    @Unique
    private long starclient$sodiumUploadStartNs = 0L;

    @Inject(method = "uploadChunks", at = @At("HEAD"), cancellable = true, require = 0)
    private void starclient$beforeSodiumUploadChunks(CallbackInfo ci) {
        if (ChunkUploadPacer.shouldDeferSodiumUpload()) {
            this.starclient$sodiumUploadStartNs = 0L;
            ci.cancel();
            return;
        }
        this.starclient$sodiumUploadStartNs = System.nanoTime();
    }

    @Inject(method = "uploadChunks", at = @At("RETURN"), require = 0)
    private void starclient$afterSodiumUploadChunks(CallbackInfo ci) {
        if (this.starclient$sodiumUploadStartNs > 0L) {
            ChunkUploadPacer.recordGpuUploadNs(System.nanoTime() - this.starclient$sodiumUploadStartNs);
            this.starclient$sodiumUploadStartNs = 0L;
        }
    }
}

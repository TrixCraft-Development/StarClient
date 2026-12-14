package net.starclient.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.starclient.StartupOptimizer;
import net.starclient.module.ClientProfiler;
import net.starclient.module.PerformanceState;
import net.starclient.module.SoundMufflerState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Initializes OpenAL asynchronously during splash startup when enabled, scales muffled sound
 * volumes, and culls distant or over-budget ambient/world sounds before OpenAL allocation.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {

    @Shadow
    private boolean loaded;

    @Shadow
    @Final
    private Map<SoundInstance, ?> instanceToChannel;

    @Shadow
    protected abstract void loadLibrary();

    @Unique
    private volatile CompletableFuture<Void> starclient$pendingLoad;

    @Unique
    private boolean starclient$initialLoadDone = false;

    @Redirect(
            method = "reload",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;loadLibrary()V")
    )
    private void starclient$asyncInitialSoundLoad(SoundEngine instance) {
        boolean firstLoad = !this.starclient$initialLoadDone;
        this.starclient$initialLoadDone = true;
        if (firstLoad && StartupOptimizer.isAsyncSoundEngineInit()) {
            StartupOptimizer.markSoundInitStart(true);
            CompletableFuture<Void> future = new CompletableFuture<>();
            this.starclient$pendingLoad = future;
            StartupOptimizer.submitBackgroundTask("soundengine-openal-init", () -> {
                try {
                    this.loadLibrary();
                } finally {
                    StartupOptimizer.markSoundInitDone();
                    future.complete(null);
                }
            });
            return;
        }
        if (firstLoad) {
            StartupOptimizer.markSoundInitStart(false);
        }
        try {
            this.loadLibrary();
        } finally {
            if (firstLoad) {
                StartupOptimizer.markSoundInitDone();
            }
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void starclient$skipTickWhileOpenAlWarming(boolean paused, CallbackInfo ci) {
        CompletableFuture<Void> pending = this.starclient$pendingLoad;
        if (!this.loaded && pending != null && !pending.isDone()) {
            ci.cancel();
        }
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void starclient$awaitPendingLoadOnDestroy(CallbackInfo ci) {
        CompletableFuture<Void> pending = this.starclient$pendingLoad;
        if (pending != null && !pending.isDone()) {
            try {
                pending.get(3, TimeUnit.SECONDS);
            } catch (Exception ignored) {
            }
        }
    }

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
            at = @At("HEAD"), cancellable = true)
    private void starclient$guardPlayWhileOpenAlWarming(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        CompletableFuture<Void> pending = this.starclient$pendingLoad;
        if (!this.loaded && pending != null && !pending.isDone()) {
            if (!StartupOptimizer.isTitleScreenReached()) {
                cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
                return;
            }
            try {
                pending.get(1500, TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
                if (!this.loaded) {
                    cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
                }
            }
        }
    }

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"),
            cancellable = true)
    private void starclient$cullDistantOrBudgetSounds(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        int active = this.instanceToChannel != null ? this.instanceToChannel.size() : 0;
        if (PerformanceState.shouldCullSound(sound, active)) {
            ClientProfiler.incSoundsCulled();
            cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        }
    }

    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
            at = @At("RETURN"), cancellable = true)
    private void starclient$scaleMuffledSoundVolume(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        float original = cir.getReturnValueF();
        float scaled = SoundMufflerState.scaleVolumeIfMuffled(sound, original);
        if (scaled != original) {
            cir.setReturnValue(scaled);
        }
    }
}

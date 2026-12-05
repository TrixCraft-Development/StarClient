package net.starclient.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.starclient.module.ClientProfiler;
import net.starclient.module.PerformanceState;
import net.starclient.module.SoundMufflerState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Scales volume of sounds muffled by the "Sound Muffler" module and culls distant or
 * over-budget ambient/world sounds before OpenAL source allocation.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {

    @Shadow
    @Final
    private Map<SoundInstance, ?> instanceToChannel;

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

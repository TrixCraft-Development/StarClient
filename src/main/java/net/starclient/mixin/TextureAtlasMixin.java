package net.starclient.mixin;

import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.starclient.module.ClientProfiler;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Throttles animated TextureAtlas sprite frame uploads when Smart Animated Textures
 * is active (automatically skipped by StarMixinPlugin when Sodium is installed).
 */
@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin {

    @Shadow
    @Final
    private Identifier location;

    @Shadow
    private List<?> animatedTexturesStates;

    @Inject(method = "cycleAnimationFrames", at = @At("HEAD"), cancellable = true)
    private void starclient$throttleAtlasAnimations(CallbackInfo ci) {
        if (PerformanceState.shouldSkipAtlasAnimationTick(this.location)) {
            int count = this.animatedTexturesStates != null ? this.animatedTexturesStates.size() : 1;
            ClientProfiler.incSpritesSkipped(count);
            ci.cancel();
        }
    }
}

package net.starclient.mixin;

import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional runtime compatibility hook for Sodium 0.9.2+.
 * Guarded by {@link StarMixinPlugin} so it only loads when Sodium and its expected classes exist.
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
public abstract class SodiumWorldRendererCompatMixin {

    @Inject(method = "setupTerrain", at = @At("HEAD"), require = 0)
    private void starclient$beforeSodiumSetupTerrain(CallbackInfo ci) {
        SeamlessRenderDistanceState.onSodiumSetupTerrainHead(this);
    }
}

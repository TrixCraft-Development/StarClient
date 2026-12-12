package net.starclient.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.starclient.module.FogCustomizerState;
import net.starclient.module.PerformanceState;
import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {

    @Inject(method = "getFogType", at = @At("RETURN"), cancellable = true)
    private void starclient$overrideFluidFogType(Camera camera, CallbackInfoReturnable<FogType> cir) {
        if (FogCustomizerState.shouldReplaceFluidFogType(cir.getReturnValue())) {
            cir.setReturnValue(FogType.ATMOSPHERIC);
        }
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    //? if >=26.4 {
    /*
    private void starclient$customizeFog(Camera camera, int renderDistanceInChunks, DeltaTracker deltaTracker,
                                         float darkenWorldAmount, ClientLevel level, boolean isFoggy,
                                         CallbackInfoReturnable<FogData> cir) {
    */
    //?} else {
    private void starclient$customizeFog(Camera camera, int renderDistanceInChunks, DeltaTracker deltaTracker,
                                         float darkenWorldAmount, ClientLevel level,
                                         CallbackInfoReturnable<FogData> cir) {
    //?}
        FogData data = cir.getReturnValue();
        SeamlessRenderDistanceState.applySmoothFog(camera, renderDistanceInChunks, data);
        FogCustomizerState.modifyFog(camera, data);
        PerformanceState.captureFogData(data);
    }
}

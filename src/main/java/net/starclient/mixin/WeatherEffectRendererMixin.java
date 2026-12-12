package net.starclient.mixin;

import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public class WeatherEffectRendererMixin {

    //? if >=26.4 {
    /*
    @Inject(
            method = {
                    "prepare",
                    "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/oit/OitStage;)V"
            },
            at = @At("HEAD"),
            cancellable = true
    )
    private void starclient$disableWeatherRendering(CallbackInfo ci) {
        if (PerformanceState.isDisableWeatherRender() || PerformanceState.isHideShelteredWeather()) {
            ci.cancel();
        }
    }
    */
    //?} elif >=26.3 {
    /*
    @Inject(
            method = {
                    "prepare",
                    "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
                    "renderOit"
            },
            at = @At("HEAD"),
            cancellable = true
    )
    private void starclient$disableWeatherRendering(CallbackInfo ci) {
        if (PerformanceState.isDisableWeatherRender() || PerformanceState.isHideShelteredWeather()) {
            ci.cancel();
        }
    }
    */
    //?} else {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void starclient$disableWeatherRendering(
            Vec3 cameraPos,
            WeatherRenderState renderState,
            CallbackInfo ci) {
        if (PerformanceState.isDisableWeatherRender() || PerformanceState.isHideShelteredWeather()) {
            ci.cancel();
        }
    }
    //?}
}

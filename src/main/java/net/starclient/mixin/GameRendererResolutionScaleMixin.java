package net.starclient.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.state.GameRenderState;
import net.starclient.module.ClientProfiler;
import net.starclient.module.ResolutionScaleState;
import net.starclient.module.VulkanDlssBridge;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wraps {@code GameRenderer.renderLevel(...)} with {@link ResolutionScaleState} so the 3D world
 * (including Sodium &amp; Distant Horizons) renders at the scaled internal resolution and is upscaled
 * (FSR 1.0 / CAS / Linear / Nearest / Vulkan DLSS) back to native resolution before HUD/UI rendering.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererResolutionScaleMixin {

    @Shadow
    @Final
    private RenderTarget mainRenderTarget;

    @Shadow
    @Final
    private GlobalSettingsUniform globalSettingsUniform;

    @Shadow
    @Final
    private GameRenderState gameRenderState;

    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private long starclient$worldRenderStartNs = 0L;

    //? if >=26.3 {
    /*
    @Inject(
            method = "render()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void starclient$beginScaledWorldRender(CallbackInfo ci) {
        this.starclient$worldRenderStartNs = System.nanoTime();
        if (ResolutionScaleState.beginScaledWorldRender(
                this.mainRenderTarget,
                this.gameRenderState.guiRenderState.clearColorOverride,
                this.gameRenderState.levelRenderState.cameraRenderState)) {
            long gameTime = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();
            boolean rgss = this.gameRenderState.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS;
            this.globalSettingsUniform.update(
                    ResolutionScaleState.getScaledWidth(),
                    ResolutionScaleState.getScaledHeight(),
                    this.gameRenderState.optionsRenderState.glintStrength,
                    gameTime,
                    this.minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false),
                    this.gameRenderState.optionsRenderState.menuBackgroundBlurriness,
                    this.gameRenderState.levelRenderState.cameraRenderState.pos,
                    rgss
            );
        }
    }

    @Inject(
            method = "render()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V",
                    shift = At.Shift.AFTER
            )
    )
    private void starclient$endScaledWorldRender(CallbackInfo ci) {
        if (this.starclient$worldRenderStartNs > 0L) {
            ClientProfiler.recordWorldRenderNs(System.nanoTime() - this.starclient$worldRenderStartNs);
            this.starclient$worldRenderStartNs = 0L;
        }
        if (!ResolutionScaleState.isSwapActive()) {
            return;
        }
        ResolutionScaleState.endScaledWorldRender(
                this.mainRenderTarget,
                true,
                this.gameRenderState.levelRenderState.cameraRenderState);
        long gameTime = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();
        boolean rgss = this.gameRenderState.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS;
        this.globalSettingsUniform.update(
                this.gameRenderState.windowRenderState.width,
                this.gameRenderState.windowRenderState.height,
                this.gameRenderState.optionsRenderState.glintStrength,
                gameTime,
                this.minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false),
                this.gameRenderState.optionsRenderState.menuBackgroundBlurriness,
                this.gameRenderState.levelRenderState.cameraRenderState.pos,
                rgss
        );
    }

    @Inject(method = "render()V", at = @At("RETURN"))
    private void starclient$safetyRestoreScaledRender(CallbackInfo ci) {
        if (ResolutionScaleState.isSwapActive()) {
            ResolutionScaleState.endScaledWorldRender(
                    this.mainRenderTarget,
                    false,
                    this.gameRenderState.levelRenderState.cameraRenderState);
        }
    }
    */
    //?} else {
    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void starclient$beginScaledWorldRender(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        this.starclient$worldRenderStartNs = System.nanoTime();
        if (ResolutionScaleState.beginScaledWorldRender(
                this.mainRenderTarget,
                this.gameRenderState.guiRenderState.clearColorOverride,
                this.gameRenderState.levelRenderState.cameraRenderState)) {
            long gameTime = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();
            boolean rgss = this.gameRenderState.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS;
            this.globalSettingsUniform.update(
                    ResolutionScaleState.getScaledWidth(),
                    ResolutionScaleState.getScaledHeight(),
                    this.gameRenderState.optionsRenderState.glintStrength,
                    gameTime,
                    deltaTracker,
                    this.gameRenderState.optionsRenderState.menuBackgroundBlurriness,
                    this.gameRenderState.levelRenderState.cameraRenderState.pos,
                    rgss
            );
        }
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void starclient$endScaledWorldRender(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (this.starclient$worldRenderStartNs > 0L) {
            ClientProfiler.recordWorldRenderNs(System.nanoTime() - this.starclient$worldRenderStartNs);
            this.starclient$worldRenderStartNs = 0L;
        }
        if (!ResolutionScaleState.isSwapActive()) {
            return;
        }
        ResolutionScaleState.endScaledWorldRender(
                this.mainRenderTarget,
                true,
                this.gameRenderState.levelRenderState.cameraRenderState);
        long gameTime = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();
        boolean rgss = this.gameRenderState.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS;
        this.globalSettingsUniform.update(
                this.gameRenderState.windowRenderState.width,
                this.gameRenderState.windowRenderState.height,
                this.gameRenderState.optionsRenderState.glintStrength,
                gameTime,
                deltaTracker,
                this.gameRenderState.optionsRenderState.menuBackgroundBlurriness,
                this.gameRenderState.levelRenderState.cameraRenderState.pos,
                rgss
        );
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void starclient$safetyRestoreScaledRender(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (ResolutionScaleState.isSwapActive()) {
            ResolutionScaleState.endScaledWorldRender(
                    this.mainRenderTarget,
                    false,
                    this.gameRenderState.levelRenderState.cameraRenderState);
        }
    }
    //?}

    @Inject(method = "close", at = @At("HEAD"))
    private void starclient$disposeResolutionScale(CallbackInfo ci) {
        ResolutionScaleState.dispose();
        VulkanDlssBridge.shutdown();
    }
}

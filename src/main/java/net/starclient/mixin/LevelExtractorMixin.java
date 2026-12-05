package net.starclient.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {

    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private LevelRenderer levelRenderer;
    @Shadow private ClientLevel level;
    @Shadow private SectionUpdateTracker sectionUpdateTracker;
    @Shadow private int lastViewDistance;
    @Shadow private boolean shouldInvalidateCompiledGeometry;

    @Inject(method = "extract", at = @At("HEAD"))
    private void starclient$handleSeamlessRenderDistance(
            DeltaTracker deltaTracker, Camera camera, float deltaPartialTick, CallbackInfo ci) {
        SeamlessRenderDistanceState.LevelExtractorResult result =
                SeamlessRenderDistanceState.handleLevelExtractorHead(
                        this.minecraft,
                        this.level,
                        this.levelRenderer,
                        this.sectionUpdateTracker,
                        camera,
                        this.lastViewDistance,
                        this.shouldInvalidateCompiledGeometry);
        if (result == null) {
            return;
        }
        switch (result.action) {
            case SKIP_ALL_CHANGED_ONLY -> {
                if (this.minecraft != null && this.minecraft.options != null) {
                    this.lastViewDistance = this.minecraft.options.getEffectiveRenderDistance();
                }
            }
            case REPLACED_VANILLA -> {
                if (result.newTracker != null) {
                    this.sectionUpdateTracker = result.newTracker;
                }
                if (this.minecraft != null && this.minecraft.options != null) {
                    this.lastViewDistance = this.minecraft.options.getEffectiveRenderDistance();
                }
            }
            case FORCE_ALL_CHANGED -> ((LevelExtractor) (Object) this).allChanged();
            case PASSTHROUGH -> {}
        }
    }
}

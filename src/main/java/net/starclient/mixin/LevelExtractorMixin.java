package net.starclient.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.starclient.module.ChunkUploadPacer;
import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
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
        ChunkUploadPacer.beginExtractFrame(camera != null ? camera.blockPosition() : null);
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

    @Redirect(
            method = "extract",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/SectionUpdateTracker;getDirtyState(J)Lnet/minecraft/client/SectionUpdateTracker$SectionDirtyState;"
            )
    )
    private SectionUpdateTracker.SectionDirtyState starclient$paceSectionExtraction(
            SectionUpdateTracker tracker, long sectionNode) {
        SectionUpdateTracker.SectionDirtyState state = tracker.getDirtyState(sectionNode);
        if (state == null || !state.isDirty()) {
            return state;
        }
        if (!ChunkUploadPacer.shouldExtractSection(sectionNode, state.isDirtyFromPlayer())) {
            return null;
        }
        return state;
    }

    @Inject(method = "extract", at = @At("RETURN"))
    private void starclient$endSectionExtractBudget(
            DeltaTracker deltaTracker, Camera camera, float deltaPartialTick, CallbackInfo ci) {
        ChunkUploadPacer.endExtractFrame();
    }
}

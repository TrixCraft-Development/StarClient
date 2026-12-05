package net.starclient.mixin;

import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SectionOcclusionGraph.class)
public abstract class SectionOcclusionGraphMixin {

    @Redirect(
            method = {"isInViewDistance", "initializeQueueForFullUpdate", "getRelativeFrom"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ViewArea;getViewDistance()I")
    )
    private int starclient$clampDrawDistanceToGraceTarget(ViewArea viewArea) {
        return SeamlessRenderDistanceState.getEffectiveVanillaDrawDistance(viewArea.getViewDistance());
    }
}

package net.starclient.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Culls hidden interior faces between adjacent identical half-transparent blocks (ice, stained glass, slime/honey).
 * Automatically disabled by StarMixinPlugin when Sodium is installed.
 */
@Mixin(HalfTransparentBlock.class)
public abstract class HalfTransparentBlockMixin {

    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true)
    private void starclient$cullInnerHalfTransparentFaces(
            BlockState state,
            BlockState adjacentState,
            Direction side,
            CallbackInfoReturnable<Boolean> cir) {
        if (PerformanceState.isExpandedFaceCulling() && adjacentState.is(state.getBlock())) {
            cir.setReturnValue(true);
        }
    }
}

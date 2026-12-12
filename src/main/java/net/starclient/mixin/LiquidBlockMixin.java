package net.starclient.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Culls submerged interior side/bottom faces between matching adjacent fluid blocks.
 * Automatically disabled by StarMixinPlugin when Sodium is installed.
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {

    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true)
    private void starclient$cullInnerLiquidFaces(
            BlockState state,
            BlockState adjacentState,
            Direction side,
            CallbackInfoReturnable<Boolean> cir) {
        //? if >=26.4 {
        /*
        if (PerformanceState.isExpandedFaceCulling()
                && side != Direction.UP
                && (adjacentState.getFluidState().getType() == state.getFluidState().getType()
                        || (adjacentState.canOcclude() && adjacentState.isSolidRender()))) {
            cir.setReturnValue(true);
        }
        */
        //?} else {
        if (PerformanceState.isExpandedFaceCulling()
                && side != Direction.UP
                && (adjacentState.getFluidState().getType().isSame(state.getFluidState().getType())
                        || (adjacentState.canOcclude() && adjacentState.isSolidRender()))) {
            cir.setReturnValue(true);
        }
        //?}
    }
}

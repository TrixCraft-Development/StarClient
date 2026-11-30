package net.starclient.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LeavesBlock.class)
public abstract class LeavesBlockMixin {

    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true)
    private void starclient$cullInnerLeafFaces(
            BlockState state,
            BlockState adjacentState,
            Direction side,
            CallbackInfoReturnable<Boolean> cir) {
        if (PerformanceState.isSmartLeafCulling() && adjacentState.getBlock() instanceof LeavesBlock) {
            cir.setReturnValue(true);
        }
    }
}

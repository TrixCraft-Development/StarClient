package net.starclient.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Throttles client-side visual BlockEntity animation ticks (chests, bells, enchanting tables, etc.)
 * beyond distance thresholds while strictly never touching integrated/server-side tickers.
 */
@Mixin(Level.class)
public abstract class LevelMixin {

    @Redirect(
            method = "tickBlockEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/entity/TickingBlockEntity;tick()V"
            )
    )
    private void starclient$throttleClientBlockEntityTick(TickingBlockEntity ticker) {
        Level self = (Level) (Object) this;
        if (self.isClientSide() && PerformanceState.shouldThrottleBlockEntityTick(ticker)) {
            return;
        }
        ticker.tick();
    }
}

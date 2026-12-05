package net.starclient.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Throttles client-side animation/interpolation ticks for distant or occluded non-player entities.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

    @Redirect(
            method = "tickNonPassenger",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;tick()V"
            )
    )
    private void starclient$throttleDistantClientEntityTick(Entity entity) {
        if (PerformanceState.shouldThrottleEntityTick(entity)) {
            return;
        }
        entity.tick();
    }
}

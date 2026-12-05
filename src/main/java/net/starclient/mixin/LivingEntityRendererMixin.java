package net.starclient.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Simplifies limb animation updates on distant non-player mobs when opt-in Simplified Distant Mobs is enabled.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("RETURN")
    )
    private void starclient$simplifyDistantMobAnimation(T entity, S state, float partialTicks, CallbackInfo ci) {
        if (PerformanceState.shouldSimplifyDistantMob(state)) {
            state.walkAnimationSpeed = 0.0F;
            state.walkAnimationPos = 0.0F;
        }
    }
}

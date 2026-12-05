package net.starclient.mixin;

import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.renderer.culling.Frustum;
import net.starclient.module.ClientProfiler;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Extends particle frustum checks with fog-distance and behind-walls DDA occlusion culling
 * before particle quad geometry is extracted.
 */
@Mixin(QuadParticleGroup.class)
public abstract class QuadParticleGroupMixin {

    @Redirect(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/culling/Frustum;pointInFrustum(DDD)Z"
            )
    )
    private boolean starclient$frustumAndOcclusionCullParticle(Frustum frustum, double x, double y, double z) {
        if (!frustum.pointInFrustum(x, y, z)) {
            ClientProfiler.incParticlesCulled();
            return false;
        }
        if (PerformanceState.shouldCullRenderedParticle(x, y, z)) {
            ClientProfiler.incParticlesCulled();
            return false;
        }
        return true;
    }
}

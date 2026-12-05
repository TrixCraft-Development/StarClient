package net.starclient.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.starclient.module.ClientProfiler;
import net.starclient.module.OldAnimationsState;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.Queue;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {

    @Shadow
    @Final
    private Map<ParticleRenderType, ParticleGroup<?>> particles;

    @Shadow
    @Final
    private Queue<Particle> particlesToAdd;

    @Shadow
    private <T extends ParticleOptions> Particle makeParticle(
            T options,
            double x,
            double y,
            double z,
            double xa,
            double ya,
            double za) {
        return null;
    }

    @Unique
    private boolean starclient$insideCreateParticle;

    @Unique
    private int starclient$activeParticleCount;

    @Inject(method = "tick", at = @At("RETURN"))
    private void starclient$updateActiveParticleCount(CallbackInfo ci) {
        int count = 0;
        for (ParticleGroup<?> group : this.particles.values()) {
            count += group.size();
        }
        this.starclient$activeParticleCount = count;
    }

    @Inject(method = "clearParticles", at = @At("RETURN"))
    private void starclient$resetParticleCount(CallbackInfo ci) {
        this.starclient$activeParticleCount = 0;
    }

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void starclient$filterParticleCreationHead(
            ParticleOptions options,
            double x,
            double y,
            double z,
            double xa,
            double ya,
            double za,
            CallbackInfoReturnable<Particle> cir) {
        if (options != null && OldAnimationsState.isDisableSweep() && options.getType() == ParticleTypes.SWEEP_ATTACK) {
            cir.setReturnValue(null);
            return;
        }
        int totalActive = this.starclient$activeParticleCount + this.particlesToAdd.size();
        if (PerformanceState.shouldSkipParticle(options, totalActive)) {
            ClientProfiler.incParticlesCulled();
            ParticleType<?> type = options.getType();
            if (type == ParticleTypes.FIREWORK || type == ParticleTypes.FLASH) {
                // FireworkParticles$Starter dereferences the returned spark particle without a null check
                cir.setReturnValue(this.makeParticle(options, x, y, z, xa, ya, za));
            } else {
                // Avoid allocating and initializing discarded Particle instances for all normal particle types
                cir.setReturnValue(null);
            }
            return;
        }
        this.starclient$insideCreateParticle = true;
    }

    @Inject(method = "createParticle", at = @At("RETURN"))
    private void starclient$filterParticleCreationReturn(
            ParticleOptions options,
            double x,
            double y,
            double z,
            double xa,
            double ya,
            double za,
            CallbackInfoReturnable<Particle> cir) {
        this.starclient$insideCreateParticle = false;
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void starclient$filterDirectParticleAdd(Particle p, CallbackInfo ci) {
        int totalActive = this.starclient$activeParticleCount + this.particlesToAdd.size();
        if (!this.starclient$insideCreateParticle && PerformanceState.shouldSkipDirectParticle(p, totalActive)) {
            ClientProfiler.incParticlesCulled();
            ci.cancel();
        }
    }
}

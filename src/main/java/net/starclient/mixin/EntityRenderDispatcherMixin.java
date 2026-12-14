package net.starclient.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {

    @Inject(method = "prepare", at = @At("HEAD"))
    private void starclient$beginPerformanceFrame(Camera camera, Entity crosshairTarget, CallbackInfo ci) {
        if (camera != null) {
            Vec3 pos = camera.position();
            PerformanceState.beginFrame(Minecraft.getInstance(), pos.x, pos.y, pos.z);
        }
    }

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    //? if >=26.3 {
    /*
    private <E extends Entity> void starclient$cullEntityByDistance(
            E entity,
            Frustum culler,
            double camX,
            double camY,
            double camZ,
            float partialTicks,
            CallbackInfoReturnable<Boolean> cir) {
    */
    //?} else {
    private <E extends Entity> void starclient$cullEntityByDistance(
            E entity,
            Frustum culler,
            double camX,
            double camY,
            double camZ,
            CallbackInfoReturnable<Boolean> cir) {
    //?}
        if (PerformanceState.shouldSkipEntity(entity, camX, camY, camZ)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private <E extends Entity> void starclient$simplifyDistantRenderState(
            E entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
        PerformanceState.simplifyDistantRenderState(entity, cir.getReturnValue());
    }
}

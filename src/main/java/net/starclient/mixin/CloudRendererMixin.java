package net.starclient.mixin;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public class CloudRendererMixin {

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private CloudStatus starclient$forceFastClouds(CloudStatus cloudStatus) {
        if (PerformanceState.isFastClouds() && cloudStatus == CloudStatus.FANCY) {
            return CloudStatus.FAST;
        }
        return cloudStatus;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void starclient$disableCloudRendering(
            int color,
            CloudStatus cloudStatus,
            float bottomY,
            int range,
            Vec3 cameraPosition,
            long gameTime,
            float partialTicks,
            CallbackInfo ci) {
        if (PerformanceState.isDisableClouds()) {
            ci.cancel();
        }
    }
}

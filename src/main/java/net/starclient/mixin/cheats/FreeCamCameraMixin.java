package net.starclient.mixin.cheats;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.starclient.cheats.FreeCamState;
import net.starclient.mixin.CameraInvoker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class FreeCamCameraMixin {

    @Inject(method = "update(Lnet/minecraft/client/DeltaTracker;)V", at = @At("TAIL"))
    private void freeCamCameraOverride(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!FreeCamState.isActive()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (!FreeCamState.isInitialized()) {
            if (player == null) return;
            FreeCamState.setPosition(player.getX(), player.getY() + player.getEyeHeight(), player.getZ());
            FreeCamState.setRotation(player.getYRot(), player.getXRot());
            FreeCamState.setInitialized(true);
        }
        CameraInvoker invoker = (CameraInvoker) this;
        invoker.starclient$setPosition(FreeCamState.getX(), FreeCamState.getY(), FreeCamState.getZ());
        invoker.starclient$setRotation(FreeCamState.getYaw(), FreeCamState.getPitch());
    }
}

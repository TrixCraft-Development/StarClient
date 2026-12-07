package net.starclient.mixin;

import net.minecraft.client.FramerateLimiter;
import net.starclient.module.SmartFramePacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Minecraft's coarse FPS-cap sleep with {@link SmartFramePacer} when active.
 */
@Mixin(FramerateLimiter.class)
public abstract class FramerateLimiterMixin {

    @Inject(method = "limitDisplayFPS", at = @At("HEAD"), cancellable = true)
    private static void starclient$paceDisplayFps(int framerateLimit, CallbackInfo ci) {
        if (SmartFramePacer.shouldHandleLimit(framerateLimit)) {
            SmartFramePacer.paceFrame(framerateLimit);
            ci.cancel();
        }
    }
}

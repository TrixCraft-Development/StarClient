package net.starclient.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.starclient.module.PerformanceState;
import net.starclient.module.SmartFramePacer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public class FramerateLimitTrackerMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private long latestInputTime;

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void starclient$applySmartFramerateCaps(CallbackInfoReturnable<Integer> cir) {
        if (this.minecraft == null || !PerformanceState.isEnabled()) {
            SmartFramePacer.setPowerSaveCapActive(false);
            return;
        }
        int bestLimit = cir.getReturnValue();
        boolean powerSave = false;

        // 1. Unfocused / Alt-Tabbed Window Cap
        if (PerformanceState.isLimitUnfocusedFps() && !this.minecraft.isWindowActive()) {
            bestLimit = Math.min(bestLimit, PerformanceState.getUnfocusedFpsLimit());
            powerSave = true;
        }

        // 2. Title Screen & Paused Menu Cap
        if (PerformanceState.isLimitMenuFps()) {
            boolean inTitleOrOutOfLevelMenu = this.minecraft.level == null;
            boolean inPausedSingleplayer = this.minecraft.level != null
                    && this.minecraft.isLocalServer()
                    && this.minecraft.isPaused();
            if (inTitleOrOutOfLevelMenu || inPausedSingleplayer) {
                bestLimit = Math.min(bestLimit, PerformanceState.getMenuFpsLimit());
                powerSave = true;
            }
        }

        // 3. AFK / Idle Cap (based on Minecraft's native latestInputTime)
        if (PerformanceState.isLimitAfkFps() && this.latestInputTime > 0L) {
            long idleMs = Util.getMillis() - this.latestInputTime;
            if (idleMs >= PerformanceState.getAfkDelayMs()) {
                bestLimit = Math.min(bestLimit, PerformanceState.getAfkFpsLimit());
                powerSave = true;
            }
        }

        SmartFramePacer.setPowerSaveCapActive(powerSave);
        if (!powerSave) {
            bestLimit = SmartFramePacer.computeVrrAutoCap(this.minecraft, bestLimit);
        }

        if (bestLimit < cir.getReturnValue()) {
            cir.setReturnValue(Math.max(5, bestLimit));
        }
    }
}

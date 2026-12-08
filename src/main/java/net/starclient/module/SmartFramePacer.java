package net.starclient.module;

import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.concurrent.locks.LockSupport;

/**
 * Dynamic Frame-Pacer &amp; Reflex-Style Input Latency Reducer ("Auto-Reflex").
 * <p>
 * Replaces coarse FPS-cap sleep jitter with a microsecond hybrid sleep + spin-wait pacer,
 * trims render-queue buildup when GPU-bound, supports optional VRR auto-capping ({@code Hz - 3}),
 * and yields automatically when DLSS Frame Generation or unfocused/menu/AFK caps are active.
 */
public final class SmartFramePacer {
    private static final long MIN_SPIN_MARGIN_NS = 1_100_000L;
    private static final long MAX_SPIN_MARGIN_NS = 2_500_000L;
    private static final long MAX_OVERSHOOT_EMA_NS = 2_000_000L;
    private static final long REFLEX_MAX_TRIM_NS = 450_000L;

    private static volatile boolean powerSaveCapActive = false;
    private static volatile boolean vrrCapApplied = false;
    private static volatile int activeVrrCap = 0;
    private static volatile int detectedRefreshHz = 0;
    private static volatile boolean activelyPacing = false;
    private static volatile String statusSummary = "Off";

    private static long nextDeadlineNs = 0L;
    private static long lastPacedFrameNs = 0L;
    private static int lastLimit = 0;
    private static long avgOvershootNs = 200_000L;

    private SmartFramePacer() {
    }

    public static void setPowerSaveCapActive(boolean active) {
        powerSaveCapActive = active;
    }

    public static int computeVrrAutoCap(Minecraft mc, int currentLimit) {
        if (mc == null || !PerformanceState.isEnabled() || !PerformanceState.isSmartFramePacerEnabled()
                || !PerformanceState.isVrrAutoCapEnabled()) {
            vrrCapApplied = false;
            activeVrrCap = 0;
            return currentLimit;
        }
        if (powerSaveCapActive || mc.level == null || ResolutionScaleState.isDlssFrameGenActive()) {
            vrrCapApplied = false;
            activeVrrCap = 0;
            return currentLimit;
        }
        if (mc.options != null && mc.options.enableVsync().get()) {
            vrrCapApplied = false;
            activeVrrCap = 0;
            return currentLimit;
        }
        //? if >=26.3 {
        /*
        var vm = mc.getWindow() != null ? mc.getWindow().getActiveVideoMode() : null;
        int hz = vm != null ? Math.round(vm.getRefreshRate()) : 0;
        */
        //?} else {
        int hz = mc.getWindow() != null ? mc.getWindow().getRefreshRate() : 0;
        //?}
        if (hz >= 60 && hz <= 540) {
            detectedRefreshHz = hz;
            int vrr = Math.max(57, hz - 3);
            if (vrr < currentLimit) {
                vrrCapApplied = true;
                activeVrrCap = vrr;
                return vrr;
            }
        }
        vrrCapApplied = false;
        activeVrrCap = 0;
        return currentLimit;
    }

    public static boolean shouldHandleLimit(int limit) {
        if (!PerformanceState.isEnabled() || !PerformanceState.isSmartFramePacerEnabled()) {
            resetTransient("Off");
            return false;
        }
        if (powerSaveCapActive) {
            resetTransient("Yielded (Idle Cap)");
            return false;
        }
        if (ResolutionScaleState.isDlssFrameGenActive()) {
            resetTransient("Yielded (DLSS FG)");
            return false;
        }
        if (limit <= 10 || limit >= 260) {
            resetTransient(limit >= 260 ? "Uncapped" : "Off");
            return false;
        }
        return true;
    }

    public static void paceFrame(int limit) {
        long targetIntervalNs = 1_000_000_000L / Math.max(10, limit);
        long now = System.nanoTime();
        boolean reanchored = false;

        if (limit != lastLimit || nextDeadlineNs == 0L || (now - nextDeadlineNs) > (long) (targetIntervalNs * 1.5)) {
            nextDeadlineNs = now + targetIntervalNs;
            reanchored = true;
        } else {
            nextDeadlineNs += targetIntervalNs;
        }

        // Reflex-style queue trim: if GPU-bound with heavy present wait, release slightly ahead to avoid queue pileup
        long reflexTrimNs = 0L;
        double targetMs = targetIntervalNs / 1_000_000.0;
        if (FrameTimeGovernor.getBottleneck() == FrameTimeGovernor.BottleneckType.GPU_BOUND
                && ClientProfiler.getEmaPresentWaitMs() > targetMs * 0.45) {
            reflexTrimNs = Math.min(REFLEX_MAX_TRIM_NS, targetIntervalNs / 8L);
        }
        long deadlineNs = nextDeadlineNs - reflexTrimNs;

        while (true) {
            long remaining = deadlineNs - System.nanoTime();
            if (remaining <= 0L || Thread.interrupted()) {
                break;
            }
            long spinMargin = Math.clamp(avgOvershootNs + MIN_SPIN_MARGIN_NS, MIN_SPIN_MARGIN_NS, MAX_SPIN_MARGIN_NS);
            if (remaining > spinMargin) {
                long sleepNs = remaining - spinMargin;
                long beforeSleep = System.nanoTime();
                LockSupport.parkNanos(sleepNs);
                long overshoot = (System.nanoTime() - beforeSleep) - sleepNs;
                if (overshoot > 0L && overshoot < 25_000_000L) {
                    avgOvershootNs = Math.min(MAX_OVERSHOOT_EMA_NS,
                            Math.round(avgOvershootNs * 0.90 + overshoot * 0.10));
                }
            } else {
                Thread.onSpinWait();
            }
        }

        long endNow = System.nanoTime();
        if (!reanchored && lastPacedFrameNs > 0L) {
            long actualInterval = endNow - lastPacedFrameNs;
            ClientProfiler.recordPacerJitterNs(Math.abs(actualInterval - targetIntervalNs));
        }

        lastPacedFrameNs = endNow;
        lastLimit = limit;
        activelyPacing = true;
        if (vrrCapApplied && activeVrrCap > 0) {
            statusSummary = "VRR " + activeVrrCap + "Hz";
        } else {
            statusSummary = "Active (" + limit + " FPS)";
        }
    }

    private static void resetTransient(String label) {
        activelyPacing = false;
        nextDeadlineNs = 0L;
        lastPacedFrameNs = 0L;
        lastLimit = 0;
        statusSummary = label;
    }

    public static boolean isActivelyPacing() {
        return activelyPacing;
    }

    public static boolean isVrrCapApplied() {
        return vrrCapApplied;
    }

    public static int getActiveVrrCap() {
        return activeVrrCap;
    }

    public static int getDetectedRefreshHz() {
        return detectedRefreshHz;
    }

    public static String getStatusSummary() {
        String base = statusSummary;
        if (activelyPacing) {
            return String.format(Locale.US, "%s ±%.2fms", base, ClientProfiler.getEmaPacerJitterMs());
        }
        return base;
    }
}

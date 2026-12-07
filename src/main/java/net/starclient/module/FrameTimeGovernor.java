package net.starclient.module;

import net.minecraft.client.Minecraft;

/**
 * Unified Closed-Loop CPU-vs-GPU Bottleneck Governor (Performance Engine 4.0).
 * <p>
 * Measures real nanosecond CPU prep vs. world/GPU/present phase timings from {@link ClientProfiler}
 * and coordinates only user-enabled adaptive knobs in a strict bottleneck-aware cascade:
 * <ul>
 *   <li><b>GPU-bound</b>: steps 3D Resolution Scale / FSR / DLSS first (preserving render distance),
 *       then entity/particle budgets, then Seamless RD / Distant Horizons.</li>
 *   <li><b>CPU-bound</b>: tightens entity/particle/block-entity culling budgets first, then
 *       Seamless Render Distance, then Distant Horizons LODs (preserving 100% native sharpness).</li>
 *   <li><b>Shielded</b>: freezes all step changes while {@link MicroStutterShield} is active.</li>
 * </ul>
 */
public final class FrameTimeGovernor {
    public enum BottleneckType {
        BALANCED("OK"),
        GPU_BOUND("GPU"),
        CPU_BOUND("CPU"),
        STUTTER_GC("GC"),
        STUTTER_CHUNK("CHUNK"),
        SHIELDED("SHIELD");

        private final String badgeText;

        BottleneckType(String badgeText) {
            this.badgeText = badgeText;
        }

        public String getBadgeText() {
            return badgeText;
        }
    }

    private static final int HYSTERESIS_SAMPLES = 3; // 3 * 200ms = 600ms

    private static volatile BottleneckType currentBottleneck = BottleneckType.BALANCED;
    private static BottleneckType pendingBottleneck = BottleneckType.BALANCED;
    private static int pendingStreak = 0;

    private static volatile String activeActionText = "Nominal";
    private static volatile double lastCpuSplitMs = 0.0;
    private static volatile double lastGpuSplitMs = 0.0;
    private static volatile double lastTargetMs = 16.67;

    private static long lastPressureMs = 0L;
    private static long lastRecoveryStepMs = 0L;
    private static long lastShieldReleaseStepMs = 0L;
    private static int tickCounter = 0;

    private FrameTimeGovernor() {
    }

    public static void onClientTick(Minecraft client) {
        MicroStutterShield.onClientTick(client);

        if (!PerformanceState.isEnabled() || !PerformanceState.isFrameTimeGovernorEnabled()
                || client == null || client.level == null
                || !client.isWindowActive() || client.gui.screen() != null) {
            currentBottleneck = BottleneckType.BALANCED;
            pendingBottleneck = BottleneckType.BALANCED;
            pendingStreak = 0;
            activeActionText = "Idle";
            DistantHorizonsBridge.setShieldPaused(false);
            return;
        }

        boolean shielded = MicroStutterShield.isActive();
        DistantHorizonsBridge.setShieldPaused(shielded);
        if (shielded) {
            currentBottleneck = BottleneckType.SHIELDED;
            pendingBottleneck = BottleneckType.SHIELDED;
            pendingStreak = 0;
            activeActionText = "SHIELD · " + MicroStutterShield.getShortReason();
            lastShieldReleaseStepMs = System.currentTimeMillis();
            return;
        }

        tickCounter++;
        if ((tickCounter & 3) != 0) {
            return; // Run closed-loop step evaluation at 5 Hz
        }

        long now = System.currentTimeMillis();
        double targetFps = Math.clamp(PerformanceState.getTargetFps(), 30.0, 240.0);
        double targetMs = 1000.0 / targetFps;
        lastTargetMs = targetMs;

        double tickMs = ClientProfiler.getEmaCpuTickMs();
        double renderMs = ClientProfiler.getEmaCpuRenderMs();
        double worldMs = ClientProfiler.getEmaWorldRenderMs();
        double presentMs = ClientProfiler.getEmaPresentWaitMs();
        double activeMs = ClientProfiler.getEmaActiveWorkMs();
        double chunkUploadMs = ClientProfiler.getEmaChunkUploadMs();
        double low1Ms = ClientProfiler.getLow1FrameMs();

        double nonWorldRenderCpu = Math.max(0.0, renderMs - worldMs);
        double cpuApproxMs = tickMs + nonWorldRenderCpu + chunkUploadMs;
        double gpuApproxMs = worldMs + presentMs;
        lastCpuSplitMs = cpuApproxMs;
        lastGpuSplitMs = gpuApproxMs;

        BottleneckType raw = classifyBottleneck(
                now, targetMs, activeMs, low1Ms, tickMs, worldMs, presentMs, chunkUploadMs);

        if (raw != currentBottleneck) {
            if (raw == pendingBottleneck) {
                pendingStreak++;
                if (pendingStreak >= HYSTERESIS_SAMPLES) {
                    currentBottleneck = raw;
                    pendingStreak = 0;
                }
            } else {
                pendingBottleneck = raw;
                pendingStreak = 1;
            }
        } else {
            pendingBottleneck = raw;
            pendingStreak = 0;
        }

        // Brief post-shield pause before allowing governor recovery/step changes
        if (now - lastShieldReleaseStepMs < 800L) {
            activeActionText = "Resuming";
            return;
        }

        boolean overBudget = activeMs > targetMs * 1.05 || (low1Ms > 0.0 && low1Ms > targetMs * 1.42);
        boolean plentyHeadroom = activeMs < targetMs * 0.82 && (low1Ms <= 0.0 || low1Ms < targetMs * 1.15);

        if (overBudget) {
            lastPressureMs = now;
            applyPressureCascade(client, now, targetMs, activeMs);
        } else if (plentyHeadroom && (now - lastPressureMs) >= 2200L && (now - lastRecoveryStepMs) >= 1500L) {
            applyRecoveryCascade(client, now);
        }

        refreshActionSummary(client);
    }

    private static BottleneckType classifyBottleneck(long nowMs, double targetMs, double activeMs,
                                                     double low1Ms, double tickMs, double worldMs,
                                                     double presentMs, double chunkUploadMs) {
        if ((nowMs - ClientProfiler.getLastGcPauseDetectedMs()) < 2500L && low1Ms > targetMs * 1.35) {
            return BottleneckType.STUTTER_GC;
        }
        if (chunkUploadMs > 3.5 && low1Ms > targetMs * 1.25) {
            return BottleneckType.STUTTER_CHUNK;
        }
        if (activeMs < targetMs * 0.88 && (low1Ms <= 0.0 || low1Ms < targetMs * 1.22)) {
            return BottleneckType.BALANCED;
        }

        double denom = Math.max(0.25, activeMs);
        double gpuUtil = ClientProfiler.getGpuUtilPct();
        double presentRatio = presentMs / denom;
        double cpuHeavyRatio = (tickMs + chunkUploadMs) / denom;
        double worldRatio = worldMs / denom;

        if (gpuUtil >= 80.0 || presentRatio >= 0.30 || (worldRatio >= 0.72 && cpuHeavyRatio < 0.25)) {
            return BottleneckType.GPU_BOUND;
        }
        return BottleneckType.CPU_BOUND;
    }

    private static void applyPressureCascade(Minecraft client, long now, double targetMs, double activeMs) {
        BottleneckType type = currentBottleneck;
        boolean severe = activeMs > targetMs * 1.35;
        int minDh = PerformanceState.getMinDhDist();
        int maxDh = PerformanceState.getMaxDhDist();
        boolean pauseDhGen = PerformanceState.isPauseDhGenUnderLoad();

        if (type == BottleneckType.GPU_BOUND) {
            // 1. GPU-bound -> 3D Resolution Scale / FSR / DLSS first
            if (ResolutionScaleState.isGovernorControllable()
                    && ResolutionScaleState.getActiveScalePercent() > ResolutionScaleState.getMinScalePercent()) {
                int delta = severe ? -10 : -5;
                if (ResolutionScaleState.stepScaleByGovernor(delta, 1500L)) {
                    activeActionText = "GPU -> " + ResolutionScaleState.getActiveScalePercent() + "% Res";
                }
                return;
            }
            // 2. Entity / particle / shadow culling budgets
            if (PerformanceState.isAdaptiveFpsEnabled() && PerformanceState.getAdaptiveScale() > 0.45) {
                double step = severe ? -0.08 : -0.05;
                if (PerformanceState.stepAdaptiveScaleByGovernor(step, 500L)) {
                    activeActionText = "GPU -> Cull " + Math.round(PerformanceState.getAdaptiveScale() * 100.0) + "%";
                }
                return;
            }
            // 3. Seamless Dynamic Render Distance
            if (PerformanceState.isDynamicRenderDistEnabled()
                    && PerformanceState.stepDynamicRdByGovernor(client, -1)) {
                int rd = client.options != null ? client.options.renderDistance().get() : 0;
                activeActionText = "GPU -> RD " + rd;
                return;
            }
            // 4. Adaptive Distant Horizons
            if (PerformanceState.isAdaptiveDhEnabled()
                    && DistantHorizonsBridge.stepByGovernor(client, -16, true, minDh, maxDh, pauseDhGen)) {
                activeActionText = "GPU -> DH " + DistantHorizonsBridge.getCurrentAppliedRadius() + "ch";
            }
            return;
        }

        // CPU-bound / Chunk-stutter / GC-pressure -> protect 100% native sharpness first
        // 1. Entity / particle / block-entity culling down to 0.60
        if (PerformanceState.isAdaptiveFpsEnabled() && PerformanceState.getAdaptiveScale() > 0.60) {
            double step = severe ? -0.08 : -0.06;
            if (PerformanceState.stepAdaptiveScaleByGovernor(step, 500L)) {
                activeActionText = "CPU -> Cull " + Math.round(PerformanceState.getAdaptiveScale() * 100.0) + "%";
            }
            return;
        }
        // 2. Seamless Dynamic Render Distance
        if (PerformanceState.isDynamicRenderDistEnabled()
                && PerformanceState.stepDynamicRdByGovernor(client, -1)) {
            int rd = client.options != null ? client.options.renderDistance().get() : 0;
            activeActionText = "CPU -> RD " + rd;
            return;
        }
        // 3. Adaptive Distant Horizons
        if (PerformanceState.isAdaptiveDhEnabled()
                && DistantHorizonsBridge.stepByGovernor(client, -16, true, minDh, maxDh, pauseDhGen)) {
            activeActionText = "CPU -> DH " + DistantHorizonsBridge.getCurrentAppliedRadius() + "ch";
            return;
        }
        // 4. Deeper adaptive culling down to 0.45
        if (PerformanceState.isAdaptiveFpsEnabled() && PerformanceState.getAdaptiveScale() > 0.45) {
            if (PerformanceState.stepAdaptiveScaleByGovernor(-0.05, 500L)) {
                activeActionText = "CPU -> Cull " + Math.round(PerformanceState.getAdaptiveScale() * 100.0) + "%";
            }
            return;
        }
        // 5. Last resort: gentle Resolution Scale step if severely over budget
        if (activeMs > targetMs * 1.25 && ResolutionScaleState.isGovernorControllable()
                && ResolutionScaleState.getActiveScalePercent() > ResolutionScaleState.getMinScalePercent()) {
            if (ResolutionScaleState.stepScaleByGovernor(-5, 1800L)) {
                activeActionText = "CPU -> " + ResolutionScaleState.getActiveScalePercent() + "% Res";
            }
        }
    }

    private static void applyRecoveryCascade(Minecraft client, long now) {
        // Recover one knob per step so Resolution, Culling, RD, and DH never oscillate together
        if (ResolutionScaleState.isGovernorControllable()
                && ResolutionScaleState.getActiveScalePercent() < ResolutionScaleState.getMaxScalePercent()) {
            if (ResolutionScaleState.stepScaleByGovernor(5, 1500L)) {
                lastRecoveryStepMs = now;
                activeActionText = "Recover -> " + ResolutionScaleState.getActiveScalePercent() + "% Res";
            }
            return;
        }
        if (PerformanceState.isAdaptiveFpsEnabled() && PerformanceState.getAdaptiveScale() < 0.999) {
            if (PerformanceState.stepAdaptiveScaleByGovernor(0.04, 600L)) {
                lastRecoveryStepMs = now;
                activeActionText = "Recover -> Cull " + Math.round(PerformanceState.getAdaptiveScale() * 100.0) + "%";
            }
            return;
        }
        if (PerformanceState.isDynamicRenderDistEnabled()
                && PerformanceState.stepDynamicRdByGovernor(client, 1)) {
            lastRecoveryStepMs = now;
            int rd = client.options != null ? client.options.renderDistance().get() : 0;
            activeActionText = "Recover -> RD " + rd;
            return;
        }
        if (PerformanceState.isAdaptiveDhEnabled()) {
            int minDh = PerformanceState.getMinDhDist();
            int maxDh = PerformanceState.getMaxDhDist();
            boolean pauseDhGen = PerformanceState.isPauseDhGenUnderLoad();
            if (DistantHorizonsBridge.stepByGovernor(client, 16, false, minDh, maxDh, pauseDhGen)) {
                lastRecoveryStepMs = now;
                activeActionText = "Recover -> DH " + DistantHorizonsBridge.getCurrentAppliedRadius() + "ch";
            }
        }
    }

    private static void refreshActionSummary(Minecraft client) {
        String tag = currentBottleneck.getBadgeText();
        if (ResolutionScaleState.isGovernorControllable()
                && ResolutionScaleState.getActiveScalePercent() < ResolutionScaleState.getMaxScalePercent()) {
            activeActionText = tag + " -> " + ResolutionScaleState.getActiveScalePercent() + "% Res";
            return;
        }
        if (PerformanceState.isAdaptiveFpsEnabled() && PerformanceState.getAdaptiveScale() < 0.98) {
            activeActionText = tag + " -> Cull " + Math.round(PerformanceState.getAdaptiveScale() * 100.0) + "%";
            return;
        }
        if (PerformanceState.isDynamicRenderDistEnabled() && client != null && client.options != null) {
            int curRd = client.options.renderDistance().get();
            int baseRd = PerformanceState.getDynamicRdBaseline();
            if (baseRd > 0 && curRd < baseRd) {
                activeActionText = tag + " -> RD " + curRd;
                return;
            }
        }
        if (PerformanceState.isAdaptiveDhEnabled() && DistantHorizonsBridge.getCurrentAppliedRadius() > 0) {
            int dh = DistantHorizonsBridge.getCurrentAppliedRadius();
            if (dh < PerformanceState.getMaxDhDist()) {
                activeActionText = tag + " -> DH " + dh + "ch";
                return;
            }
        }
        if (currentBottleneck == BottleneckType.BALANCED) {
            activeActionText = "Nominal";
        } else {
            activeActionText = tag + " Pressure";
        }
    }

    public static BottleneckType getBottleneck() {
        return currentBottleneck;
    }

    public static String getActiveActionText() {
        return activeActionText;
    }

    public static double getLastCpuSplitMs() {
        return lastCpuSplitMs;
    }

    public static double getLastGpuSplitMs() {
        return lastGpuSplitMs;
    }

    public static double getLastTargetMs() {
        return lastTargetMs;
    }
}

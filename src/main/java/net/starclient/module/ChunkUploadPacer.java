package net.starclient.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/**
 * Adaptive Frame-Budgeted Chunk Upload &amp; Compile Pacer.
 * <p>
 * Dynamically scales per-frame section extraction &amp; upload budgets between ~1.5 ms (under heavy load)
 * and ~4.0 ms (when frame headroom is high), always letting nearby chunks and player block-edit
 * updates pass immediately while pacing distant traversal rebuilds across frames.
 * Works across both Vanilla MC 26.2 and Sodium 0.9.2+.
 */
public final class ChunkUploadPacer {
    public static final double MIN_BUDGET_MS = 1.5;
    public static final double MAX_BUDGET_MS = 4.0;
    private static final double NEARBY_DIST_SQ = 768.0; // ~27.7 blocks (matches MC 26.2 compileSections threshold)
    private static final double UPLOAD_EMA_ALPHA = 0.15;

    private static int camBlockX = 0;
    private static int camBlockY = 0;
    private static int camBlockZ = 0;
    private static boolean hasCamPos = false;

    private static long extractBudgetNs = 4_000_000L;
    private static long lastCheckNs = 0L;
    private static long extractSpentNs = 0L;
    private static int nonUrgentAllowedThisFrame = 0;
    private static int nonUrgentDeferredThisFrame = 0;
    private static int consecutiveFullDeferFrames = 0;
    private static int sodiumConsecutiveSkips = 0;

    private static volatile long lastPlayerBlockEditMs = 0L;
    private static volatile double currentBudgetMs = MAX_BUDGET_MS;
    private static volatile double emaUploadMs = 0.0;
    private static volatile boolean pacingActive = false;

    private ChunkUploadPacer() {
    }

    public static void markPlayerBlockEdit() {
        lastPlayerBlockEditMs = System.currentTimeMillis();
    }

    public static void beginExtractFrame(BlockPos camPos) {
        if (camPos != null) {
            camBlockX = camPos.getX();
            camBlockY = camPos.getY();
            camBlockZ = camPos.getZ();
            hasCamPos = true;
        } else {
            hasCamPos = false;
        }

        double targetFps = Math.clamp(PerformanceState.getTargetFps(), 30.0, 240.0);
        double targetFrameMs = 1000.0 / targetFps;
        double activeMs = ClientProfiler.getEmaActiveWorkMs();
        double loadRatio = targetFrameMs > 0.1 ? (activeMs / targetFrameMs) : 0.0;

        double budgetMs;
        if (loadRatio <= 0.60) {
            budgetMs = MAX_BUDGET_MS;
        } else if (loadRatio >= 0.90) {
            budgetMs = MIN_BUDGET_MS;
        } else {
            double t = (loadRatio - 0.60) / 0.30;
            budgetMs = MAX_BUDGET_MS - t * (MAX_BUDGET_MS - MIN_BUDGET_MS);
        }

        double rampFactor = MicroStutterShield.getReleaseRampFactor();
        double effectiveMs = budgetMs * rampFactor - (emaUploadMs * 0.5);
        if (!MicroStutterShield.isActive()) {
            effectiveMs = Math.max(0.45, effectiveMs);
        } else {
            effectiveMs = 0.0;
        }

        currentBudgetMs = Math.clamp(budgetMs, MIN_BUDGET_MS, MAX_BUDGET_MS);
        extractBudgetNs = Math.round(effectiveMs * 1_000_000.0);
        extractSpentNs = 0L;
        lastCheckNs = System.nanoTime();
        nonUrgentAllowedThisFrame = 0;
        nonUrgentDeferredThisFrame = 0;
    }

    public static boolean shouldExtractSection(long sectionNode, boolean dirtyFromPlayer) {
        if (!PerformanceState.isEnabled() || !PerformanceState.isChunkUploadPacerEnabled()) {
            return true;
        }
        if (dirtyFromPlayer) {
            ClientProfiler.incChunkUrgent();
            return true;
        }

        if (hasCamPos) {
            int cx = SectionPos.sectionToBlockCoord(SectionPos.x(sectionNode)) + 8;
            int cy = SectionPos.sectionToBlockCoord(SectionPos.y(sectionNode)) + 8;
            int cz = SectionPos.sectionToBlockCoord(SectionPos.z(sectionNode)) + 8;
            double dx = cx - camBlockX;
            double dy = cy - camBlockY;
            double dz = cz - camBlockZ;
            if ((dx * dx + dy * dy + dz * dz) < NEARBY_DIST_SQ) {
                ClientProfiler.incChunkUrgent();
                return true;
            }
        }

        if (MicroStutterShield.isActive()) {
            nonUrgentDeferredThisFrame++;
            ClientProfiler.incChunkDeferred();
            return false;
        }

        long nowNs = System.nanoTime();
        long stepNs = Math.clamp(nowNs - lastCheckNs, 0L, 10_000_000L);
        extractSpentNs += stepNs;
        lastCheckNs = nowNs;

        if (extractSpentNs >= extractBudgetNs) {
            if (nonUrgentAllowedThisFrame == 0 && consecutiveFullDeferFrames >= 8) {
                nonUrgentAllowedThisFrame++;
                ClientProfiler.incChunkAllowed();
                return true;
            }
            nonUrgentDeferredThisFrame++;
            ClientProfiler.incChunkDeferred();
            return false;
        }

        nonUrgentAllowedThisFrame++;
        ClientProfiler.incChunkAllowed();
        return true;
    }

    public static void endExtractFrame() {
        if (nonUrgentDeferredThisFrame > 0 && nonUrgentAllowedThisFrame == 0) {
            consecutiveFullDeferFrames = Math.min(100, consecutiveFullDeferFrames + 1);
        } else {
            consecutiveFullDeferFrames = 0;
        }
        pacingActive = PerformanceState.isEnabled()
                && PerformanceState.isChunkUploadPacerEnabled()
                && (nonUrgentDeferredThisFrame > 0 || MicroStutterShield.isActive());
    }

    public static void recordGpuUploadNs(long ns) {
        if (ns < 0L || ns > 2_000_000_000L) {
            return;
        }
        double ms = ns / 1_000_000.0;
        emaUploadMs = emaUploadMs == 0.0 ? ms : (emaUploadMs * (1.0 - UPLOAD_EMA_ALPHA) + ms * UPLOAD_EMA_ALPHA);
        ClientProfiler.recordChunkUploadNs(ns);
    }

    public static boolean shouldDeferSodiumUpload() {
        if (!PerformanceState.isEnabled() || !PerformanceState.isChunkUploadPacerEnabled()) {
            sodiumConsecutiveSkips = 0;
            pacingActive = false;
            return false;
        }

        if (System.currentTimeMillis() - lastPlayerBlockEditMs < 500L) {
            sodiumConsecutiveSkips = 0;
            return false;
        }

        if (MicroStutterShield.isActive()) {
            if (sodiumConsecutiveSkips < 20) {
                sodiumConsecutiveSkips++;
                pacingActive = true;
                ClientProfiler.incChunkDeferred();
                return true;
            }
            sodiumConsecutiveSkips = 0;
            return false;
        }

        if (emaUploadMs > currentBudgetMs * 1.15 && sodiumConsecutiveSkips < 1) {
            sodiumConsecutiveSkips++;
            pacingActive = true;
            ClientProfiler.incChunkDeferred();
            return true;
        }

        sodiumConsecutiveSkips = 0;
        pacingActive = false;
        return false;
    }

    public static double getCurrentBudgetMs() {
        return currentBudgetMs;
    }

    public static double getEmaUploadMs() {
        return emaUploadMs;
    }

    public static boolean isPacingActive() {
        return pacingActive;
    }
}

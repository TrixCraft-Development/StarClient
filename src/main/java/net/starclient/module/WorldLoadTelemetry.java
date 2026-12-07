package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.MinecraftServer;
import net.starclient.gui.ToastNotificationManager;

import java.util.Locale;

/**
 * Tracks exact phase-by-phase nanosecond timings for world creation, loading, spawn search,
 * initial chunk preparation, and client mesh readiness.
 */
public final class WorldLoadTelemetry {
    private static volatile long loadStartNs = 0L;
    private static volatile long createLevelsStartNs = 0L;
    private static volatile long spawnSearchStartNs = 0L;
    private static volatile long prepareLevelsStartNs = 0L;
    private static volatile long prepareLevelsEndNs = 0L;

    private static volatile double createLevelsMs = 0.0;
    private static volatile double spawnSearchMs = 0.0;
    private static volatile double prepareLevelsMs = 0.0;
    private static volatile double clientReadyMs = 0.0;
    private static volatile double totalPlayableMs = 0.0;

    private static volatile double lastCreateWorldOpenMs = -1.0;
    private static volatile boolean lastCreateWorldCacheHit = false;
    private static volatile boolean lastCreateWorldCacheReadyOnClick = false;

    private static volatile String lastWorldName = "";
    private static volatile int rampInitialRd = 0;
    private static volatile int rampTargetRd = 0;
    private static volatile boolean fastEntryUsed = false;

    private static volatile boolean awaitingFirstPlayableFrame = false;
    private static ClientLevel seenClientLevel = null;

    private WorldLoadTelemetry() {
    }

    public static void onServerLoadStart(MinecraftServer server) {
        long now = System.nanoTime();
        loadStartNs = now;
        createLevelsStartNs = now;
        spawnSearchStartNs = 0L;
        prepareLevelsStartNs = 0L;
        prepareLevelsEndNs = 0L;

        createLevelsMs = 0.0;
        spawnSearchMs = 0.0;
        prepareLevelsMs = 0.0;
        clientReadyMs = 0.0;
        totalPlayableMs = 0.0;
        rampInitialRd = 0;
        rampTargetRd = 0;
        fastEntryUsed = false;
        awaitingFirstPlayableFrame = true;

        if (server != null && server.getWorldData() != null) {
            lastWorldName = server.getWorldData().getLevelName();
        } else {
            lastWorldName = "World";
        }
    }

    public static void onCreateLevelsEnd() {
        if (createLevelsStartNs > 0L) {
            createLevelsMs = (System.nanoTime() - createLevelsStartNs) / 1_000_000.0;
            createLevelsStartNs = 0L;
        }
    }

    public static void onSpawnSearchStart() {
        spawnSearchStartNs = System.nanoTime();
    }

    public static void onSpawnSearchEnd() {
        if (spawnSearchStartNs > 0L) {
            spawnSearchMs += (System.nanoTime() - spawnSearchStartNs) / 1_000_000.0;
            spawnSearchStartNs = 0L;
        }
    }

    public static void onPrepareLevelsStart() {
        prepareLevelsStartNs = System.nanoTime();
    }

    public static void onPrepareLevelsEnd() {
        long now = System.nanoTime();
        prepareLevelsEndNs = now;
        if (prepareLevelsStartNs > 0L) {
            prepareLevelsMs = (now - prepareLevelsStartNs) / 1_000_000.0;
            prepareLevelsStartNs = 0L;
        }
    }

    public static void markFastEntryUsed() {
        fastEntryUsed = true;
    }

    public static void recordRampIn(int initialRd, int targetRd) {
        rampInitialRd = initialRd;
        rampTargetRd = targetRd;
    }

    public static void recordCreateWorldCacheHit(boolean readyOnClick) {
        lastCreateWorldCacheHit = true;
        lastCreateWorldCacheReadyOnClick = readyOnClick;
    }

    public static void recordCreateWorldCacheMiss() {
        lastCreateWorldCacheHit = false;
        lastCreateWorldCacheReadyOnClick = false;
    }

    public static void recordCreateWorldOpenMs(double elapsedMs) {
        lastCreateWorldOpenMs = Math.max(0.0, elapsedMs);
    }

    public static void onClientTick(Minecraft client) {
        if (client == null || client.level == null) {
            seenClientLevel = null;
            return;
        }
        if (client.level != seenClientLevel) {
            seenClientLevel = client.level;
            if (!awaitingFirstPlayableFrame) {
                // Multiplayer or direct client join without IntegratedServer loadLevel
                loadStartNs = System.nanoTime();
                prepareLevelsEndNs = loadStartNs;
                createLevelsMs = 0.0;
                spawnSearchMs = 0.0;
                prepareLevelsMs = 0.0;
                clientReadyMs = 0.0;
                totalPlayableMs = 0.0;
                fastEntryUsed = false;
                lastWorldName = client.getCurrentServer() != null ? client.getCurrentServer().name : "World";
                awaitingFirstPlayableFrame = true;
            }
        }
        if (awaitingFirstPlayableFrame && client.player != null && client.gui.screen() == null) {
            awaitingFirstPlayableFrame = false;
            long now = System.nanoTime();
            if (prepareLevelsEndNs > 0L && now >= prepareLevelsEndNs) {
                clientReadyMs = (now - prepareLevelsEndNs) / 1_000_000.0;
            }
            if (loadStartNs > 0L && now >= loadStartNs) {
                totalPlayableMs = (now - loadStartNs) / 1_000_000.0;
            }

            if (PerformanceState.isWorldLoadToastEnabled() && totalPlayableMs > 20.0) {
                String title = String.format(Locale.US, "World Ready in %.2fs", totalPlayableMs / 1000.0);
                StringBuilder sub = new StringBuilder();
                if (spawnSearchMs > 1.0) {
                    sub.append(String.format(Locale.US, "Spawn %.2fs", spawnSearchMs / 1000.0));
                }
                if (prepareLevelsMs > 1.0) {
                    if (!sub.isEmpty()) sub.append(" • ");
                    sub.append(String.format(Locale.US, "Chunks %.2fs", prepareLevelsMs / 1000.0));
                }
                if (rampInitialRd > 0 && rampTargetRd > rampInitialRd) {
                    if (!sub.isEmpty()) sub.append(" • ");
                    sub.append("RD ").append(rampInitialRd).append("→").append(rampTargetRd);
                }
                if (sub.isEmpty()) {
                    sub.append(fastEntryUsed ? "Fast Entry Active" : "Ready");
                }
                ToastNotificationManager.pushToast("world:ready", title, sub.toString(),
                        fastEntryUsed ? "FAST" : "WLD", 0xFF34D399, 3200L);
            }
        }
    }

    public static String getProfilerSummary() {
        if (!PerformanceState.isSmartWorldEngineEnabled()) {
            return "Off (Vanilla)";
        }
        if (totalPlayableMs <= 0.0) {
            return "Idle";
        }
        if (spawnSearchMs > 1.0 || prepareLevelsMs > 1.0) {
            return String.format(Locale.US, "%.2fs (Spn %.2f · Chk %.2f)",
                    totalPlayableMs / 1000.0, spawnSearchMs / 1000.0, prepareLevelsMs / 1000.0);
        }
        return String.format(Locale.US, "%.2fs", totalPlayableMs / 1000.0);
    }

    public static double getTotalPlayableMs() { return totalPlayableMs; }
    public static double getCreateLevelsMs() { return createLevelsMs; }
    public static double getSpawnSearchMs() { return spawnSearchMs; }
    public static double getPrepareLevelsMs() { return prepareLevelsMs; }
    public static double getClientReadyMs() { return clientReadyMs; }
    public static double getLastCreateWorldOpenMs() { return lastCreateWorldOpenMs; }
    public static boolean isLastCreateWorldCacheHit() { return lastCreateWorldCacheHit; }
    public static boolean isLastCreateWorldCacheReadyOnClick() { return lastCreateWorldCacheReadyOnClick; }
    public static String getLastWorldName() { return lastWorldName; }
}

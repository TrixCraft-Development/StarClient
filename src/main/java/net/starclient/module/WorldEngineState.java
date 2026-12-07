package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkLoadCounter;
import net.minecraft.server.level.ServerLevel;

/**
 * Central coordinator for Smart World Engine runtime state:
 * <ul>
 *   <li>Balanced Fast World-Entry (exact spawn chunk + immediate safe ring check)</li>
 *   <li>Join RD Ramp-In (6–8 initial RD -&gt; user RD at +2 ch/sec via Seamless RD, never mutating options)</li>
 * </ul>
 */
public final class WorldEngineState {
    private static final long RAMP_STEP_INTERVAL_MS = 500L; // +1 chunk every 500ms = +2 ch/s

    private static ClientLevel trackedLevel = null;
    private static volatile boolean rampActive = false;
    private static volatile int rampCurrentRd = 0;
    private static volatile int rampTargetRd = 0;
    private static long lastRampStepMs = 0L;
    private static int lastObservedUserRd = -1;

    private WorldEngineState() {
    }

    public static void onClientTick(Minecraft client) {
        ChunkGenThreadManager.onClientTick(client);
        AsyncWorldSaveManager.onClientTick();

        if (client == null || client.level == null || client.options == null) {
            trackedLevel = null;
            rampActive = false;
            rampCurrentRd = 0;
            rampTargetRd = 0;
            lastObservedUserRd = -1;
            WorldLoadTelemetry.onClientTick(client);
            return;
        }

        if (!PerformanceState.isJoinRdRampInEnabled()) {
            rampActive = false;
            trackedLevel = client.level;
            WorldLoadTelemetry.onClientTick(client);
            return;
        }

        int userRd = client.options.renderDistance().get();
        if (client.level != trackedLevel) {
            trackedLevel = client.level;
            int initRd = Math.clamp(PerformanceState.getInitialJoinRd(), 4, 12);
            lastObservedUserRd = userRd;
            if (userRd > initRd) {
                rampCurrentRd = initRd;
                rampTargetRd = userRd;
                rampActive = true;
                lastRampStepMs = System.currentTimeMillis();
                WorldLoadTelemetry.recordRampIn(initRd, userRd);
            } else {
                rampActive = false;
                rampCurrentRd = userRd;
                rampTargetRd = userRd;
            }
        } else if (rampActive) {
            if (userRd != lastObservedUserRd) {
                // Respect immediate manual Render Distance edits
                rampActive = false;
                lastObservedUserRd = userRd;
            } else {
                long now = System.currentTimeMillis();
                if (now - lastRampStepMs >= RAMP_STEP_INTERVAL_MS) {
                    lastRampStepMs = now;
                    int next = Math.min(rampTargetRd, rampCurrentRd + 1);
                    rampCurrentRd = next;
                    if (next >= rampTargetRd) {
                        rampActive = false;
                    }
                }
            }
        }

        WorldLoadTelemetry.onClientTick(client);
    }

    public static int applyRampInToEffectiveRd(int vanillaEffectiveRd) {
        if (!rampActive || !PerformanceState.isJoinRdRampInEnabled()) {
            return vanillaEffectiveRd;
        }
        int cur = rampCurrentRd;
        if (cur <= 0 || cur >= vanillaEffectiveRd) {
            return vanillaEffectiveRd;
        }
        return cur;
    }

    /**
     * Exits {@code MinecraftServer.prepareLevels} early once the exact spawn chunk is loaded
     * AND at least the immediate safe spawn ring (~25% of initial tickets, min 25 chunks) is ready.
     */
    public static boolean shouldFinishPrepareLevelsEarly(MinecraftServer server, ChunkLoadCounter counter, int pending) {
        if (server == null || counter == null || !PerformanceState.isFastWorldEntryEnabled()) {
            return false;
        }
        if (pending <= 0) {
            return true;
        }

        int total = counter.totalChunks();
        if (total <= 0) {
            return false;
        }
        int ready = Math.max(0, total - pending);
        int minReady = Math.min(total, Math.max(25, (int) Math.ceil(total * 0.25)));
        if (ready < minReady) {
            return false;
        }

        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return false;
        }
        BlockPos spawnPos = server.getRespawnData() != null ? server.getRespawnData().pos() : BlockPos.ZERO;
        int spawnCx = spawnPos.getX() >> 4;
        int spawnCz = spawnPos.getZ() >> 4;
        if (overworld.getChunkSource().getChunkNow(spawnCx, spawnCz) == null) {
            return false;
        }

        WorldLoadTelemetry.markFastEntryUsed();
        return true;
    }

    public static boolean isRampActive() {
        return rampActive;
    }

    public static int getRampCurrentRd() {
        return rampCurrentRd;
    }

    public static int getRampTargetRd() {
        return rampTargetRd;
    }
}

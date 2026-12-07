package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/**
 * Tracks active server session telemetry (estimated TPS, session duration,
 * ring-buffered ping/TPS history, EMA jitter, inbound packet silence for freeze
 * detection, and last connected server data).
 */
public final class ServerSessionTracker {
    public enum ConnectionHealth {
        EXCELLENT("Excellent", 0xFF34D399),
        GOOD("Good", 0xFF38BDF8),
        UNSTABLE("Unstable", 0xFFFACC15),
        LAGGING("Lagging", 0xFFFB923C),
        FROZEN("Frozen", 0xFFF87171);

        private final String label;
        private final int color;

        ConnectionHealth(String label, int color) {
            this.label = label;
            this.color = color;
        }

        public String label() {
            return label;
        }

        public int color() {
            return color;
        }
    }

    private static final int HISTORY_CAP = 64;
    private static final long TELEMETRY_SAMPLE_INTERVAL_MS = 500L;
    private static final long FREEZE_THRESHOLD_MS = 2000L;

    private static long sessionStartMillis = System.currentTimeMillis();
    private static long lastTimePacketNanos = 0L;
    private static long lastServerGameTime = -1L;
    private static double estimatedTps = 20.0;
    private static ServerData lastServerData;

    private static final int[] pingHistory = new int[HISTORY_CAP];
    private static final float[] tpsHistory = new float[HISTORY_CAP];
    private static int pingWriteIdx = 0;
    private static int pingCount = 0;
    private static int tpsWriteIdx = 0;
    private static int tpsCount = 0;
    private static int lastMeasuredPing = -1;
    private static double emaJitterMs = 0.0;
    private static volatile long lastInboundPacketMs = 0L;
    private static long lastSampleWallMs = 0L;
    private static int metaPingSaveCounter = 0;

    private ServerSessionTracker() {
    }

    public static void onSessionJoined(ServerData serverData) {
        long now = System.currentTimeMillis();
        sessionStartMillis = now;
        lastTimePacketNanos = 0L;
        lastServerGameTime = -1L;
        estimatedTps = 20.0;
        lastMeasuredPing = -1;
        emaJitterMs = 0.0;
        pingWriteIdx = 0;
        pingCount = 0;
        tpsWriteIdx = 0;
        tpsCount = 0;
        lastInboundPacketMs = now;
        lastSampleWallMs = 0L;
        metaPingSaveCounter = 0;
        if (serverData != null) {
            lastServerData = serverData;
            ServerMetadataManager.recordServerJoined(serverData.ip);
        }
        AutoRespawnReconnectState.onServerConnected(serverData);
    }

    public static void onInboundPacket() {
        lastInboundPacketMs = System.currentTimeMillis();
    }

    public static void sampleClientTick(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.player.connection == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (lastSampleWallMs > 0L && now - lastSampleWallMs < TELEMETRY_SAMPLE_INTERVAL_MS) {
            return;
        }
        lastSampleWallMs = now;

        var playerInfo = client.player.connection.getPlayerInfo(client.player.getUUID());
        if (playerInfo != null) {
            int ping = Math.max(0, playerInfo.getLatency());
            if (lastMeasuredPing >= 0) {
                double delta = Math.abs(ping - lastMeasuredPing);
                emaJitterMs = emaJitterMs * 0.75 + delta * 0.25;
            }
            lastMeasuredPing = ping;
            pingHistory[pingWriteIdx] = ping;
            pingWriteIdx = (pingWriteIdx + 1) % HISTORY_CAP;
            if (pingCount < HISTORY_CAP) {
                pingCount++;
            }
            if (!client.isLocalServer() && lastServerData != null && ping > 0) {
                metaPingSaveCounter++;
                if ((metaPingSaveCounter & 3) == 0) {
                    ServerMetadataManager.recordPingSample(lastServerData.ip, ping);
                }
            }
        }

        float tps = (float) getEstimatedTps(client);
        tpsHistory[tpsWriteIdx] = tps;
        tpsWriteIdx = (tpsWriteIdx + 1) % HISTORY_CAP;
        if (tpsCount < HISTORY_CAP) {
            tpsCount++;
        }
    }

    public static long getInboundSilenceMs(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.isLocalServer()) {
            return 0L;
        }
        if (lastInboundPacketMs <= 0L) {
            return 0L;
        }
        return Math.max(0L, System.currentTimeMillis() - lastInboundPacketMs);
    }

    public static boolean isServerFrozen(Minecraft client) {
        return getInboundSilenceMs(client) >= FREEZE_THRESHOLD_MS;
    }

    public static int getJitterMs() {
        return (int) Math.round(emaJitterMs);
    }

    public static int getLastMeasuredPing() {
        return Math.max(0, lastMeasuredPing);
    }

    public static ConnectionHealth getConnectionHealth(Minecraft client) {
        if (isServerFrozen(client)) {
            return ConnectionHealth.FROZEN;
        }
        if (client != null && client.isLocalServer()) {
            return ConnectionHealth.EXCELLENT;
        }
        int ping = Math.max(0, lastMeasuredPing);
        int jitter = getJitterMs();
        double tps = getEstimatedTps(client);
        if (tps < 14.0 || ping >= 250 || jitter >= 80) {
            return ConnectionHealth.LAGGING;
        }
        if (tps < 17.5 || ping >= 140 || jitter >= 35) {
            return ConnectionHealth.UNSTABLE;
        }
        if (tps < 19.2 || ping >= 75 || jitter >= 15) {
            return ConnectionHealth.GOOD;
        }
        return ConnectionHealth.EXCELLENT;
    }

    public static int copyRecentPings(int[] out, int maxCount) {
        if (out == null || out.length == 0 || maxCount <= 0 || pingCount <= 0) {
            return 0;
        }
        int count = Math.min(Math.min(maxCount, out.length), pingCount);
        int start = (pingWriteIdx - count + HISTORY_CAP) % HISTORY_CAP;
        for (int i = 0; i < count; i++) {
            out[i] = pingHistory[(start + i) % HISTORY_CAP];
        }
        return count;
    }

    public static int copyRecentTps(float[] out, int maxCount) {
        if (out == null || out.length == 0 || maxCount <= 0 || tpsCount <= 0) {
            return 0;
        }
        int count = Math.min(Math.min(maxCount, out.length), tpsCount);
        int start = (tpsWriteIdx - count + HISTORY_CAP) % HISTORY_CAP;
        for (int i = 0; i < count; i++) {
            out[i] = tpsHistory[(start + i) % HISTORY_CAP];
        }
        return count;
    }

    public static void setLastServerData(ServerData serverData) {
        if (serverData != null) {
            lastServerData = serverData;
        }
    }

    public static ServerData getLastServerData() {
        return lastServerData;
    }

    public static void onTimePacket(long gameTime) {
        long now = System.nanoTime();
        if (lastTimePacketNanos > 0L && lastServerGameTime >= 0L) {
            long deltaTicks = gameTime - lastServerGameTime;
            double deltaSec = (now - lastTimePacketNanos) / 1_000_000_000.0;
            if (deltaTicks > 0 && deltaTicks <= 100 && deltaSec > 0.05 && deltaSec < 10.0) {
                double sampleTps = Math.clamp(deltaTicks / deltaSec, 0.0, 20.0);
                estimatedTps = estimatedTps * 0.7 + sampleTps * 0.3;
            }
        }
        lastTimePacketNanos = now;
        lastServerGameTime = gameTime;
    }

    public static double getEstimatedTps(Minecraft client) {
        if (client != null && client.isLocalServer()) {
            return 20.0;
        }
        if (lastTimePacketNanos > 0L) {
            double sinceLastSec = (System.nanoTime() - lastTimePacketNanos) / 1_000_000_000.0;
            if (sinceLastSec > 3.0) {
                // Server hasn't sent a time packet in >3s (lag spike)
                return Math.clamp(20.0 / sinceLastSec, 0.0, 20.0);
            }
        }
        return Math.clamp(estimatedTps, 0.0, 20.0);
    }

    public static String getFormattedSessionDuration() {
        long elapsedSec = Math.max(0L, (System.currentTimeMillis() - sessionStartMillis) / 1000L);
        long hours = elapsedSec / 3600L;
        long minutes = (elapsedSec % 3600L) / 60L;
        long seconds = elapsedSec % 60L;
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }
}

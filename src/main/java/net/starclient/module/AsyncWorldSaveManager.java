package net.starclient.module;

import net.minecraft.client.server.IntegratedServer;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.mixin.MinecraftServerAccessor;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Safe Async Background World Save &amp; Instant Quit manager.
 * <p>
 * Detaches the shutting-down {@link IntegratedServer} onto a background watcher when exiting
 * singleplayer so the player returns to the Title Screen immediately, while tracking active
 * {@code levelId} locks so re-opening/editing/deleting that world or closing Minecraft waits
 * safely for flush completion. Automatically yields when FastQuit is installed or toggled off.
 */
public final class AsyncWorldSaveManager {
    private static final class SavingEntry {
        final IntegratedServer server;
        final String worldName;
        final long startMs;

        SavingEntry(IntegratedServer server, String worldName, long startMs) {
            this.server = server;
            this.worldName = worldName;
            this.startMs = startMs;
        }
    }

    private static final Object LOCK = new Object();
    private static final ConcurrentHashMap<String, SavingEntry> SAVING_WORLDS = new ConcurrentHashMap<>();

    private static volatile double lastCompletedSaveMs = -1.0;
    private static volatile String lastSavedWorldName = "";

    private AsyncWorldSaveManager() {
    }

    public static void onClientTick() {
        // Hook reserved for future UI polling; watcher threads already manage state & toasts
    }

    /**
     * Detaches {@code server} for background shutdown &amp; save if enabled and not handled by FastQuit.
     *
     * @return {@code true} if detached asynchronously (Minecraft should stop blocking),
     * {@code false} to fall back to vanilla's blocking save loop.
     */
    public static boolean detachSavingServer(IntegratedServer server) {
        if (server == null || server.isShutdown() || !PerformanceState.isAsyncWorldSaveEnabled()) {
            return false;
        }

        String levelId;
        try {
            var access = ((MinecraftServerAccessor) server).starclient$getStorageSource();
            levelId = access != null ? access.getLevelId() : null;
        } catch (Throwable ignored) {
            levelId = null;
        }
        if (levelId == null || levelId.isEmpty()) {
            return false;
        }

        String worldName = (server.getWorldData() != null && server.getWorldData().getLevelName() != null)
                ? server.getWorldData().getLevelName()
                : levelId;
        long startMs = System.currentTimeMillis();
        SavingEntry entry = new SavingEntry(server, worldName, startMs);
        SAVING_WORLDS.put(levelId, entry);

        ToastNotificationManager.pushToast(
                "world:save:" + levelId,
                "Saving World in Background",
                worldName + " — safe to continue",
                "SAVE",
                0xFF38BDF8,
                2600L
        );

        final String trackedId = levelId;
        Thread watcher = new Thread(() -> {
            try {
                while (!server.isShutdown()) {
                    Thread.sleep(35L);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } finally {
                double elapsedMs = Math.max(0.0, (double) (System.currentTimeMillis() - startMs));
                synchronized (LOCK) {
                    SAVING_WORLDS.remove(trackedId, entry);
                    lastCompletedSaveMs = elapsedMs;
                    lastSavedWorldName = worldName;
                    LOCK.notifyAll();
                }
                ToastNotificationManager.pushToast(
                        "world:save:" + trackedId,
                        "World Saved",
                        String.format(Locale.US, "%s flushed in %.2fs", worldName, elapsedMs / 1000.0),
                        "SAVED",
                        0xFF34D399,
                        2500L
                );
            }
        }, "StarClient-AsyncSave-" + levelId);
        watcher.setDaemon(true);
        watcher.start();
        return true;
    }

    /**
     * Blocks only if {@code levelId} is currently finishing an async background save.
     */
    public static void waitForWorldSave(String levelId) {
        if (levelId == null || !SAVING_WORLDS.containsKey(levelId)) {
            return;
        }
        synchronized (LOCK) {
            while (true) {
                SavingEntry entry = SAVING_WORLDS.get(levelId);
                if (entry == null || entry.server.isShutdown()) {
                    SAVING_WORLDS.remove(levelId);
                    break;
                }
                try {
                    LOCK.wait(50L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /**
     * Waits until all background world saves finish (called during client shutdown).
     */
    public static void waitForAllSaves() {
        if (SAVING_WORLDS.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            long deadlineMs = System.currentTimeMillis() + 30_000L;
            while (!SAVING_WORLDS.isEmpty() && System.currentTimeMillis() < deadlineMs) {
                boolean anyRunning = false;
                for (SavingEntry e : SAVING_WORLDS.values()) {
                    if (!e.server.isShutdown()) {
                        anyRunning = true;
                        break;
                    }
                }
                if (!anyRunning) {
                    SAVING_WORLDS.clear();
                    break;
                }
                try {
                    LOCK.wait(50L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    public static int getActiveSaveCount() {
        return SAVING_WORLDS.size();
    }

    public static String getStatusSummary() {
        if (PerformanceModCompat.HAS_FASTQUIT) {
            return "FastQuit Active";
        }
        if (!PerformanceState.isAsyncWorldSaveConfigured()) {
            return "Off (Vanilla)";
        }
        int active = SAVING_WORLDS.size();
        if (active > 0) {
            return "Saving " + active + (active == 1 ? " world..." : " worlds...");
        }
        if (lastCompletedSaveMs >= 0.0) {
            return String.format(Locale.US, "Idle (last %.2fs)", lastCompletedSaveMs / 1000.0);
        }
        return "Ready";
    }
}

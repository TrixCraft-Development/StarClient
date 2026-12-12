package net.starclient.module;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.DataPackReloadCookie;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.starclient.mixin.CreateWorldScreenInvoker;

import java.util.concurrent.CompletableFuture;

/**
 * Low-priority background pre-warmer for "Create New World" datapacks &amp; worldgen registries.
 * <p>
 * Triggered on opening {@code SelectWorldScreen} (Singleplayer list) so there is zero Title Screen
 * or Multiplayer overhead. Automatically yields/clears when disabled for pure vanilla behavior.
 */
public final class CreateWorldPrewarmer {
    private static final long CACHE_TTL_MS = 300_000L; // 5 minutes
    private static final Object LOCK = new Object();

    private static volatile CompletableFuture<WorldCreationContext> cachedFuture = null;
    private static volatile long cachedTimestampMs = 0L;
    private static volatile String statusLabel = "Idle";

    private CreateWorldPrewarmer() {
    }

    public static void startPrewarmIfNeeded(Minecraft mc) {
        if (mc == null || FabricLoader.getInstance().isDevelopmentEnvironment() || !PerformanceState.isPreWarmCreateWorldEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            if (cachedFuture != null && !cachedFuture.isCompletedExceptionally()
                    && (now - cachedTimestampMs) < CACHE_TTL_MS) {
                return;
            }
            try {
                PackRepository packRepo = new PackRepository(new ServerPacksSource(mc.directoryValidator()));
                WorldLoader.InitConfig initConfig = CreateWorldScreenInvoker.starclient$createDefaultLoadConfig(
                        packRepo, WorldDataConfiguration.DEFAULT);
                statusLabel = "Warming...";
                cachedTimestampMs = now;

                CompletableFuture<WorldCreationContext> future = WorldLoader.load(
                        initConfig,
                        dataLoadContext -> {
                            WorldGenSettings settings = new WorldGenSettings(
                                    WorldOptions.defaultWithRandomSeed(),
                                    //? if >=26.3 {
                                    /*
                                    WorldPresets.createNormalWorldDimensions(dataLoadContext.datapackWorldRegistries()));
                                    */
                                    //?} else {
                                    WorldPresets.createNormalWorldDimensions(dataLoadContext.datapackWorldgen()));
                                    //?}
                            return new WorldLoader.DataLoadOutput<>(
                                    new DataPackReloadCookie(settings, dataLoadContext.dataConfiguration()),
                                    dataLoadContext.datapackDimensions());
                        },
                        (resourceManager, serverResources, registries, cookie) -> {
                            resourceManager.close();
                            return new WorldCreationContext(
                                    cookie.worldGenSettings(),
                                    registries,
                                    serverResources,
                                    cookie.dataConfiguration());
                        },
                        Util.backgroundExecutor(),
                        mc
                );

                future.whenComplete((ctx, err) -> {
                    synchronized (LOCK) {
                        if (cachedFuture == future) {
                            if (err != null || ctx == null) {
                                cachedFuture = null;
                                statusLabel = "Idle";
                            } else {
                                statusLabel = "Ready";
                            }
                        }
                    }
                });
                cachedFuture = future;
            } catch (Throwable t) {
                cachedFuture = null;
                statusLabel = "Idle";
            }
        }
    }

    public static CompletableFuture<WorldCreationContext> claimIfAvailable(ResourceKey<WorldPreset> preset) {
        if (!PerformanceState.isPreWarmCreateWorldEnabled()
                || FabricLoader.getInstance().isDevelopmentEnvironment()
                || (preset != null && !WorldPresets.NORMAL.equals(preset))) {
            WorldLoadTelemetry.recordCreateWorldCacheMiss();
            return null;
        }
        CompletableFuture<WorldCreationContext> claimed;
        synchronized (LOCK) {
            claimed = cachedFuture;
            cachedFuture = null;
        }
        if (claimed == null || claimed.isCompletedExceptionally()) {
            WorldLoadTelemetry.recordCreateWorldCacheMiss();
            statusLabel = "Idle";
            return null;
        }
        boolean readyNow = claimed.isDone();
        WorldLoadTelemetry.recordCreateWorldCacheHit(readyNow);
        statusLabel = readyNow ? "Hit (Instant)" : "Hit (In-Flight)";
        return claimed.thenApply(ctx -> ctx.withOptions(old -> WorldOptions.defaultWithRandomSeed()));
    }

    public static void returnUnused(WorldCreationContext ctx) {
        if (ctx == null || !PerformanceState.isPreWarmCreateWorldEnabled()) {
            return;
        }
        synchronized (LOCK) {
            if (cachedFuture == null) {
                cachedFuture = CompletableFuture.completedFuture(ctx);
                cachedTimestampMs = System.currentTimeMillis();
                statusLabel = "Ready (Reused)";
            }
        }
    }

    public static void invalidate() {
        synchronized (LOCK) {
            cachedFuture = null;
            cachedTimestampMs = 0L;
            statusLabel = "Idle";
        }
    }

    public static String getStatusSummary() {
        if (!PerformanceState.isPreWarmCreateWorldEnabled()) {
            return "Off (Vanilla)";
        }
        double openMs = WorldLoadTelemetry.getLastCreateWorldOpenMs();
        if (openMs >= 0.0 && ("Hit (Instant)".equals(statusLabel) || "Hit (In-Flight)".equals(statusLabel))) {
            return String.format(java.util.Locale.US, "%s (%dms)", statusLabel, Math.round(openMs));
        }
        return statusLabel;
    }
}

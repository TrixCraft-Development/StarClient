package net.starclient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Early-boot configuration peek, background task coordinator, and startup timing
 * diagnostics for Star Client.
 * <p>
 * Safe to call before {@link StarClient#onInitializeClient()} or {@code Minecraft} construction
 * because config peeking relies only on {@link FabricLoader#getGameDir()} and standard Java NIO/Gson.
 */
public final class StartupOptimizer {
    private static final Logger LOGGER = LoggerFactory.getLogger("StarClient/Startup");
    private static final long CLASS_LOAD_NS = System.nanoTime();

    private static final String[] DEFERRED_GUI_CLASSES = {
            "net.starclient.gui.StatsViewRenderer",
            "net.starclient.gui.StatsViewRenderer$StatSection",
            "net.starclient.gui.StatsViewRenderer$StatCard",
            "net.starclient.gui.StatsViewRenderer$ModalStat",
            "net.starclient.gui.StatsViewRenderer$StatsTab",
            "net.starclient.gui.ProfilesViewRenderer",
            "net.starclient.gui.ProfilesViewRenderer$FocusedInput",
            "net.starclient.config.ClientProfile",
            "net.starclient.config.ProfileManager",
            "net.starclient.config.ProfileManager$SavedServerInfo",
            "net.starclient.gui.CosmeticsScreen",
            "net.starclient.gui.ClickGuiScreen"
    };

    // Peeked startup settings (populated once lazily before StarClient/Minecraft init)
    private static volatile boolean configPeeked = false;
    private static volatile boolean peekAsyncDfu = true;
    private static volatile boolean peekAsyncSoundEngine = true;
    private static volatile boolean peekSkipUnusedDlss = true;
    private static volatile boolean peekDeferNonEssentialInit = true;
    private static volatile boolean peekTimingDiagnostics = true;
    private static volatile boolean peekAdaptiveChunkGenThreads = true;
    private static volatile boolean dlssConfiguredAtStartup = false;

    // Background daemon executor & post-window queue
    private static volatile ExecutorService bgExecutor;
    private static final Object EXECUTOR_LOCK = new Object();
    private static final AtomicInteger BG_THREAD_ID = new AtomicInteger(1);
    private static final Queue<Runnable> POST_WINDOW_TASKS = new ConcurrentLinkedQueue<>();
    private static final AtomicBoolean WINDOW_OPENED = new AtomicBoolean(false);
    private static final AtomicBoolean GUI_PRELOAD_SCHEDULED = new AtomicBoolean(false);
    private static final AtomicBoolean TITLE_SCREEN_LOGGED = new AtomicBoolean(false);

    // High-resolution startup phase timings (nanoseconds)
    private static volatile long mainStartNs = CLASS_LOAD_NS;
    private static volatile long windowOpenedNs = 0L;
    private static volatile long resourceReloadDoneNs = 0L;
    private static volatile long dfuStartNs = 0L;
    private static volatile long dfuDoneNs = 0L;
    private static volatile boolean dfuAsync = false;
    private static volatile long soundInitStartNs = 0L;
    private static volatile long soundInitDoneNs = 0L;
    private static volatile boolean soundInitAsync = false;
    private static volatile boolean streamlineSkipped = false;
    private static final AtomicLong STREAMLINE_TOTAL_NS = new AtomicLong(0L);
    private static volatile long starClientInitNs = 0L;
    private static volatile long asyncManagersStartNs = 0L;
    private static volatile long asyncManagersDoneNs = 0L;
    private static volatile long configLoadNs = 0L;
    private static volatile long titleReachedNs = 0L;
    private static volatile String detectedAotMode = detectAotModeInternal();
    private static volatile boolean detectedCompactHeaders = detectCompactHeadersInternal();

    public record PhaseEntry(String name, double ms, String badge, boolean slow) {}

    public record StartupReport(
            double totalMs,
            double preWindowMs,
            double resourceReloadMs,
            double dfuMs,
            boolean dfuAsync,
            double soundMs,
            boolean soundAsync,
            double streamlineMs,
            boolean streamlineSkipped,
            double starInitMs,
            double asyncManagersMs,
            double configLoadMs,
            String aotMode,
            boolean compactHeaders,
            boolean asyncDfuSetting,
            boolean asyncSoundSetting,
            List<PhaseEntry> phases
    ) {}

    private StartupOptimizer() {
    }

    public static void ensureConfigPeeked() {
        if (configPeeked) {
            return;
        }
        synchronized (StartupOptimizer.class) {
            if (configPeeked) {
                return;
            }
            try {
                Path gameDir = FabricLoader.getInstance().getGameDir();
                if (gameDir == null) {
                    gameDir = Path.of(".");
                }
                Path cfgDir = gameDir.resolve(StarClient.CONFIG_FOLDER);
                Path primary = cfgDir.resolve("client_config.json");
                Path backup = cfgDir.resolve("client_config.json.bak");

                JsonObject root = tryParseJsonObject(primary);
                if (root == null) {
                    root = tryParseJsonObject(backup);
                }
                if (root != null) {
                    if (root.has("clientSettings") && root.get("clientSettings").isJsonObject()) {
                        JsonObject cs = root.getAsJsonObject("clientSettings");
                        peekAsyncDfu = readBool(cs, "Async DataFixer Startup", true);
                        peekAsyncSoundEngine = readBool(cs, "Async SoundEngine Init", true);
                        peekSkipUnusedDlss = readBool(cs, "Skip Unused DLSS Pre-Init", true);
                        peekDeferNonEssentialInit = readBool(cs, "Defer Non-Essential Client Init", true);
                        peekTimingDiagnostics = readBool(cs, "Startup Timing Diagnostics", true);
                    }
                    if (root.has("modules") && root.get("modules").isJsonObject()) {
                        JsonObject mods = root.getAsJsonObject("modules");
                        if (mods.has("Resolution Scale") && mods.get("Resolution Scale").isJsonObject()) {
                            JsonObject resMod = mods.getAsJsonObject("Resolution Scale");
                            boolean enabled = readBool(resMod, "enabled", false);
                            boolean dlssSelected = false;
                            boolean fgSelected = false;
                            if (resMod.has("settings") && resMod.get("settings").isJsonObject()) {
                                JsonObject rs = resMod.getAsJsonObject("settings");
                                if (rs.has("Upscaler") && rs.get("Upscaler").isJsonPrimitive()) {
                                    dlssSelected = "DLSS Super Resolution".equals(rs.get("Upscaler").getAsString());
                                }
                                fgSelected = readBool(rs, "DLSS Frame Generation (Experimental)", false);
                            }
                            dlssConfiguredAtStartup = enabled && (dlssSelected || fgSelected);
                        }
                        if (mods.has("Performance") && mods.get("Performance").isJsonObject()) {
                            JsonObject perfMod = mods.getAsJsonObject("Performance");
                            boolean perfEnabled = readBool(perfMod, "enabled", true);
                            boolean worldEngEnabled = true;
                            boolean adaptiveThreadsEnabled = true;
                            if (perfMod.has("settings") && perfMod.get("settings").isJsonObject()) {
                                JsonObject ps = perfMod.getAsJsonObject("settings");
                                worldEngEnabled = readBool(ps, "Smart World Engine", true);
                                adaptiveThreadsEnabled = readBool(ps, "Adaptive Chunk-Gen Threads", true);
                            }
                            peekAdaptiveChunkGenThreads = perfEnabled && worldEngEnabled && adaptiveThreadsEnabled;
                        }
                    }
                }
            } catch (Throwable ignored) {
                // Keep safe defaults
            } finally {
                configPeeked = true;
            }
        }
    }

    private static JsonObject tryParseJsonObject(Path path) {
        try {
            if (path == null || !Files.isRegularFile(path) || Files.size(path) <= 0L) {
                return null;
            }
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement elem = JsonParser.parseString(raw);
            return elem != null && elem.isJsonObject() ? elem.getAsJsonObject() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean readBool(JsonObject obj, String key, boolean fallback) {
        if (obj == null || !obj.has(key)) {
            return fallback;
        }
        try {
            JsonElement el = obj.get(key);
            if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean()) {
                return el.getAsBoolean();
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    public static boolean isAsyncDataFixerStartup() {
        ensureConfigPeeked();
        return peekAsyncDfu;
    }

    public static boolean isAsyncSoundEngineInit() {
        ensureConfigPeeked();
        return peekAsyncSoundEngine;
    }

    public static boolean isWindowOpened() {
        return WINDOW_OPENED.get();
    }

    public static boolean isTitleScreenReached() {
        return TITLE_SCREEN_LOGGED.get();
    }

    public static boolean isSkipUnusedDlssPreInit() {
        ensureConfigPeeked();
        return peekSkipUnusedDlss;
    }

    public static boolean isDeferNonEssentialClientInit() {
        ensureConfigPeeked();
        return peekDeferNonEssentialInit;
    }

    public static boolean shouldPreInitDlss() {
        ensureConfigPeeked();
        return !peekSkipUnusedDlss || dlssConfiguredAtStartup;
    }

    public static boolean isAdaptiveChunkGenThreadsPeeked() {
        ensureConfigPeeked();
        return peekAdaptiveChunkGenThreads;
    }

    public static boolean isStartupTimingDiagnostics() {
        try {
            StarClient sc = StarClient.getInstance();
            if (sc != null && sc.getClientSettings() != null) {
                return sc.getClientSettings().isStartupTimingDiagnostics();
            }
        } catch (Throwable ignored) {
        }
        ensureConfigPeeked();
        return peekTimingDiagnostics;
    }

    public static void submitBackgroundTask(String name, Runnable task) {
        if (task == null) {
            return;
        }
        getBgExecutor().submit(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                LOGGER.warn("Background startup task '{}' failed: {}", name, t.toString());
            }
        });
    }

    public static void registerPostWindowTask(Runnable task) {
        if (task == null) {
            return;
        }
        if (WINDOW_OPENED.get()) {
            submitBackgroundTask("post-window-task", task);
        } else {
            POST_WINDOW_TASKS.add(task);
            // Re-check in case window opened concurrently while enqueuing
            if (WINDOW_OPENED.get()) {
                drainPostWindowTasks();
            }
        }
    }

    public static void scheduleDeferredGuiPreload() {
        if (!GUI_PRELOAD_SCHEDULED.compareAndSet(false, true)) {
            return;
        }
        registerPostWindowTask(() -> {
            ClassLoader cl = StartupOptimizer.class.getClassLoader();
            for (String className : DEFERRED_GUI_CLASSES) {
                try {
                    Class.forName(className, true, cl);
                } catch (Throwable t) {
                    LOGGER.warn("Deferred GUI preload failed for {}: {}", className, t.toString());
                }
            }
        });
    }

    public static void markMainStart() {
        mainStartNs = System.nanoTime();
        ensureConfigPeeked();
    }

    public static void markDfuStart(boolean async) {
        dfuStartNs = System.nanoTime();
        dfuAsync = async;
    }

    public static void markDfuCompleted() {
        if (dfuDoneNs == 0L) {
            dfuDoneNs = System.nanoTime();
        }
    }

    public static void recordStreamlineSkipped() {
        streamlineSkipped = true;
    }

    public static void addStreamlineNs(long elapsedNs) {
        if (elapsedNs > 0L) {
            STREAMLINE_TOTAL_NS.addAndGet(elapsedNs);
        }
    }

    public static void recordStarClientInitNs(long elapsedNs) {
        if (elapsedNs > 0L) {
            starClientInitNs = elapsedNs;
        }
    }

    public static void markAsyncManagersStart() {
        asyncManagersStartNs = System.nanoTime();
    }

    public static void markAsyncManagersDone() {
        if (asyncManagersDoneNs == 0L) {
            asyncManagersDoneNs = System.nanoTime();
        }
    }

    public static void markSoundInitStart(boolean async) {
        if (soundInitStartNs == 0L) {
            soundInitStartNs = System.nanoTime();
            soundInitAsync = async;
        }
    }

    public static void markSoundInitDone() {
        if (soundInitDoneNs == 0L && soundInitStartNs > 0L) {
            soundInitDoneNs = System.nanoTime();
        }
    }

    public static void markResourceReloadDone() {
        if (resourceReloadDoneNs == 0L) {
            resourceReloadDoneNs = System.nanoTime();
        }
    }

    public static void recordConfigLoadNs(long elapsedNs) {
        if (elapsedNs > 0L) {
            configLoadNs = elapsedNs;
        }
    }

    public static void markWindowOpened() {
        if (WINDOW_OPENED.compareAndSet(false, true)) {
            windowOpenedNs = System.nanoTime();
            drainPostWindowTasks();
        }
    }

    public static void markTitleScreenReached() {
        if (TITLE_SCREEN_LOGGED.get() || !TITLE_SCREEN_LOGGED.compareAndSet(false, true)) {
            return;
        }
        titleReachedNs = System.nanoTime();
        if (!isStartupTimingDiagnostics()) {
            return;
        }
        long nowNs = titleReachedNs;
        double preWindowMs = windowOpenedNs > 0L ? toMs(windowOpenedNs - mainStartNs) : 0.0;
        double totalMs = toMs(nowNs - mainStartNs);
        double resReloadMs = (resourceReloadDoneNs > 0L && windowOpenedNs > 0L && resourceReloadDoneNs > windowOpenedNs)
                ? toMs(resourceReloadDoneNs - windowOpenedNs)
                : Math.max(0.0, totalMs - preWindowMs);
        double starInitMs = toMs(starClientInitNs);
        double cfgLoadMs = toMs(configLoadNs);

        String dfuSummary;
        if (dfuStartNs <= 0L) {
            dfuSummary = "not triggered";
        } else if (dfuDoneNs > 0L) {
            dfuSummary = String.format(Locale.ROOT, "%s %.1f ms",
                    dfuAsync ? "completed in" : "sync",
                    toMs(dfuDoneNs - dfuStartNs));
        } else {
            dfuSummary = String.format(Locale.ROOT, "still warming in bg (%.1f ms elapsed)",
                    toMs(nowNs - dfuStartNs));
        }

        String soundSummary;
        if (soundInitStartNs <= 0L) {
            soundSummary = "not initialized";
        } else if (soundInitDoneNs > 0L) {
            soundSummary = String.format(Locale.ROOT, "%s %.1f ms",
                    soundInitAsync ? "async" : "sync",
                    toMs(soundInitDoneNs - soundInitStartNs));
        } else {
            soundSummary = String.format(Locale.ROOT, "async warming (%.1f ms)",
                    toMs(nowNs - soundInitStartNs));
        }

        String streamlineSummary = streamlineSkipped && STREAMLINE_TOTAL_NS.get() == 0L
                ? "skipped (DLSS unused)"
                : String.format(Locale.ROOT, "%.1f ms", toMs(STREAMLINE_TOTAL_NS.get()));

        LOGGER.info(
                "Startup Timing Summary | Pre-Window: {} ms | DataFixer (bg): {} | Vulkan/Streamline: {} | StarClient Init: {} ms | Config Load: {} ms | Total to Title Screen: {} ms | Resource Reload: {} ms | SoundEngine: {} | AOT: {}",
                fmt(preWindowMs),
                dfuSummary,
                streamlineSummary,
                fmt(starInitMs),
                fmt(cfgLoadMs),
                fmt(totalMs),
                fmt(resReloadMs),
                soundSummary,
                detectedAotMode
        );
    }

    public static StartupReport getStartupReport() {
        long refEnd = titleReachedNs > 0L ? titleReachedNs : System.nanoTime();
        double totalMs = toMs(refEnd - mainStartNs);
        double preWindowMs = windowOpenedNs > 0L ? toMs(windowOpenedNs - mainStartNs) : 0.0;
        double resReloadMs = (resourceReloadDoneNs > 0L && windowOpenedNs > 0L && resourceReloadDoneNs > windowOpenedNs)
                ? toMs(resourceReloadDoneNs - windowOpenedNs)
                : Math.max(0.0, totalMs - preWindowMs);
        double dfuMs = (dfuStartNs > 0L)
                ? toMs((dfuDoneNs > 0L ? dfuDoneNs : refEnd) - dfuStartNs)
                : 0.0;
        double soundMs = (soundInitStartNs > 0L)
                ? toMs((soundInitDoneNs > 0L ? soundInitDoneNs : refEnd) - soundInitStartNs)
                : 0.0;
        double streamlineMs = toMs(STREAMLINE_TOTAL_NS.get());
        double starInitMs = toMs(starClientInitNs);
        double asyncMgrMs = (asyncManagersStartNs > 0L)
                ? toMs((asyncManagersDoneNs > 0L ? asyncManagersDoneNs : refEnd) - asyncManagersStartNs)
                : 0.0;
        double cfgLoadMs = toMs(configLoadNs);

        double maxPhase = Math.max(1.0, Math.max(preWindowMs, Math.max(resReloadMs, Math.max(dfuMs, Math.max(soundMs, starInitMs)))));
        List<PhaseEntry> phases = new ArrayList<>();
        phases.add(new PhaseEntry("JVM + Window", preWindowMs, detectedAotMode.equals("active") ? "AOT" : "Cold", preWindowMs >= maxPhase * 0.85));
        phases.add(new PhaseEntry("Resource & Atlas Reload", resReloadMs, "Assets", resReloadMs >= maxPhase * 0.85));
        phases.add(new PhaseEntry("DataFixer Graph", dfuMs, dfuAsync ? "Async" : "Sync", dfuMs > 1200.0 && !dfuAsync));
        phases.add(new PhaseEntry("SoundEngine (OpenAL)", soundMs, soundInitAsync ? "Async" : "Sync", soundMs > 600.0 && !soundInitAsync));
        phases.add(new PhaseEntry("StarClient Init", starInitMs, peekDeferNonEssentialInit ? "Deferred" : "Eager", starInitMs > 300.0));
        phases.add(new PhaseEntry("Async Managers I/O", asyncMgrMs, "BG Pool", false));
        phases.add(new PhaseEntry("Config Load", cfgLoadMs, "JSON", cfgLoadMs > 150.0));
        phases.add(new PhaseEntry("Streamline / DLSS", streamlineMs, streamlineSkipped ? "Skipped" : "Loaded", streamlineMs > 400.0));

        return new StartupReport(
                totalMs,
                preWindowMs,
                resReloadMs,
                dfuMs,
                dfuAsync,
                soundMs,
                soundInitAsync,
                streamlineMs,
                streamlineSkipped,
                starInitMs,
                asyncMgrMs,
                cfgLoadMs,
                detectedAotMode,
                detectedCompactHeaders,
                peekAsyncDfu,
                peekAsyncSoundEngine,
                phases
        );
    }

    private static String detectAotModeInternal() {
        String prop = System.getProperty("starclient.aot.mode", "");
        if (!prop.isBlank()) {
            return prop.trim().toLowerCase(Locale.ROOT);
        }
        try {
            for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if (arg.startsWith("-XX:AOTCacheOutput=") || "-XX:AOTMode=record".equals(arg)) return "training";
                if (arg.startsWith("-XX:AOTCache=")) return "active";
            }
        } catch (Throwable ignored) {
        }
        return "off";
    }

    private static boolean detectCompactHeadersInternal() {
        try {
            for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if ("-XX:+UseCompactObjectHeaders".equals(arg)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void drainPostWindowTasks() {
        Runnable task;
        while ((task = POST_WINDOW_TASKS.poll()) != null) {
            submitBackgroundTask("post-window-init", task);
        }
    }

    private static ExecutorService getBgExecutor() {
        ExecutorService exec = bgExecutor;
        if (exec != null) {
            return exec;
        }
        synchronized (EXECUTOR_LOCK) {
            if (bgExecutor == null) {
                bgExecutor = Executors.newFixedThreadPool(2, r -> {
                    Thread t = new Thread(r, "starclient-startup-bg-" + BG_THREAD_ID.getAndIncrement());
                    t.setDaemon(true);
                    t.setPriority(Thread.MIN_PRIORITY);
                    return t;
                });
            }
            return bgExecutor;
        }
    }

    private static double toMs(long nanos) {
        return Math.max(0.0, nanos / 1_000_000.0);
    }

    private static String fmt(double ms) {
        return String.format(Locale.ROOT, "%.1f", ms);
    }
}

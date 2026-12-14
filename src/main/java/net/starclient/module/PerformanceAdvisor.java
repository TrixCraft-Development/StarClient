package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.NumberSetting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Rule-based 1-Click Auto-Tune Advisor inspecting live Profiler, FrameTimeGovernor,
 * LagInspector, Companion Mod, and Startup telemetry to suggest concrete fixes.
 * <p>
 * Never mutates settings automatically during {@link #analyze(Minecraft)}; changes are applied
 * only when the player explicitly confirms in the UI via {@link #applyAll(List)}.
 */
public final class PerformanceAdvisor {

    public record Recommendation(
            String title,
            String reason,
            String impactTag,
            boolean applicable,
            Runnable applyAction
    ) {}

    private PerformanceAdvisor() {}

    public static List<Recommendation> analyze(Minecraft mc) {
        List<Recommendation> recs = new ArrayList<>();
        Module perfMod = PerformanceState.getModule();
        FrameTimeGovernor.BottleneckType bottleneck = FrameTimeGovernor.getBottleneck();
        LagInspectorManager.ScanSnapshot snap = LagInspectorManager.getLatest();
        ClientSettings cs = StarClient.getInstance() != null ? StarClient.getInstance().getClientSettings() : null;

        // 1. Performance master module disabled
        if (perfMod != null && !perfMod.isEnabled()) {
            recs.add(new Recommendation(
                    "Enable Performance Module",
                    "Master Performance engine is currently disabled; culling, Engine 4.0 pacer, and Engine 5.0 trim are inactive.",
                    "HIGH FPS",
                    true,
                    () -> perfMod.setEnabled(true)
            ));
        }

        // 2. CPU-bound or dense entity hotspot
        boolean heavyEntities = snap != null && snap.totalEntities() > 160;
        if (bottleneck == FrameTimeGovernor.BottleneckType.CPU_BOUND || heavyEntities) {
            boolean throttleOff = !PerformanceState.isDistantRenderStateThrottleEnabled();
            double maxEntDist = getNum(perfMod, "Max Entity Distance", 64.0);
            if (throttleOff || maxEntDist > 48.0) {
                recs.add(new Recommendation(
                        "Tighten Distant Entities & Render-State Throttle",
                        heavyEntities
                                ? String.format(Locale.US, "%d loaded entities detected nearby; cap Max Entity Dist to 48m & enable Render-State Throttle.", snap.totalEntities())
                                : "CPU frame time bottleneck detected; simplifying distant entity states & capping distance reduces draw prep.",
                        "CPU",
                        true,
                        () -> {
                            setBool(perfMod, "Distant Render-State Throttle", true);
                            if (maxEntDist > 48.0) {
                                setNum(perfMod, "Max Entity Distance", 48.0);
                            }
                        }
                ));
            }
            if (!getBool(perfMod, "Simplified Distant Mobs", false)) {
                recs.add(new Recommendation(
                        "Enable Simplified Distant Mobs",
                        "Reduces skeletal/armor/layer updates on mobs beyond 24m while keeping nearby combat mobs untouched.",
                        "CPU",
                        true,
                        () -> setBool(perfMod, "Simplified Distant Mobs", true)
                ));
            }
        }

        // 3. GPU-bound -> Resolution Scale (yield gracefully when Iris shaders are active)
        if (bottleneck == FrameTimeGovernor.BottleneckType.GPU_BOUND || ClientProfiler.getGpuUtilPct() > 92.0) {
            if (PerformanceModCompat.HAS_IRIS) {
                recs.add(new Recommendation(
                        "Iris Shaders GPU Load Detected",
                        "Lower Iris shadow resolution / shadow distance in Shader Settings (Resolution Scale yields to Iris shader buffers).",
                        "TIP",
                        false,
                        null
                ));
            } else if (!ResolutionScaleState.isEnabled()) {
                Module resMod = ResolutionScaleState.getModule();
                if (resMod != null) {
                    recs.add(new Recommendation(
                            "Enable Auto Dynamic Resolution Scale (FSR 1.0)",
                            "GPU bottleneck detected; FSR 1.0 dynamic scaling keeps HUD/text at 100% native while scaling 3D world resolution smoothly.",
                            "GPU",
                            true,
                            () -> {
                                resMod.setEnabled(true);
                                setMode(resMod, "Mode", "Auto Dynamic");
                                setMode(resMod, "Upscaler", ResolutionScaleState.UPSCALER_FSR1);
                            }
                    ));
                }
            }
        }

        // 4. Chunk upload spikes
        if ((bottleneck == FrameTimeGovernor.BottleneckType.STUTTER_CHUNK || ClientProfiler.getChunksDeferredPerSec() > 0)
                && (!getBool(perfMod, "Frame-Time Governor", true) || !getBool(perfMod, "Chunk Upload Pacer", true))) {
            recs.add(new Recommendation(
                    "Enable Frame-Time Governor & Chunk Pacer",
                    "Prevents chunk mesh upload bursts from exceeding your per-frame millisecond budget.",
                    "SMOOTH",
                    true,
                    () -> {
                        setBool(perfMod, "Frame-Time Governor", true);
                        setBool(perfMod, "Chunk Upload Pacer", true);
                    }
            ));
        }

        // 5. Auto memory trim on world exit / dimension transfer
        if (!PerformanceState.isAutoTrimMemoryEnabled()) {
            recs.add(new Recommendation(
                    "Enable Auto-Trim Memory on World Exit",
                    "Releases unused animated cape/wing GPU textures when disconnecting or changing dimensions.",
                    "RAM/VRAM",
                    true,
                    () -> setBool(perfMod, "Auto-Trim Memory on World Exit", true)
            ));
        }

        // 6. GC / Stutter advisory (Launcher flag tip, non-mutating)
        if (!ClientProfiler.isLowLatencyGc()
                && (ClientProfiler.getWorstGcPauseMs() > 25 || ClientProfiler.getStutters33Ms60s() > 4)) {
            recs.add(new Recommendation(
                    "Use Java 25 Generational ZGC + AOT Fast-Boot",
                    String.format(Locale.US, "Detected %s with max %dms pauses. Switch GC Preset to ZGC in Launcher Profile Settings.",
                            ClientProfiler.getGcName(), ClientProfiler.getWorstGcPauseMs()),
                    "JVM TIP",
                    false,
                    null
            ));
        }

        // 7. Startup optimizers disabled
        StartupOptimizer.StartupReport bootReport = StartupOptimizer.getStartupReport();
        if (cs != null && (!cs.isAsyncDataFixerStartup() || !cs.isAsyncSoundEngineInit() || !cs.isDeferNonEssentialClientInit())) {
            recs.add(new Recommendation(
                    "Enable Async Boot & SoundEngine Optimizers",
                    String.format(Locale.US, "Last boot took %.0f ms; enabling Async DFU, Async SoundEngine, and Deferred Init speeds up next launch.",
                            bootReport.totalMs()),
                    "BOOT",
                    true,
                    () -> {
                        cs.setAsyncDataFixerStartup(true);
                        cs.setAsyncSoundEngineInit(true);
                        cs.setDeferNonEssentialClientInit(true);
                    }
            ));
        }

        if (recs.isEmpty()) {
            recs.add(new Recommendation(
                    "Optimal Performance Configuration Active",
                    "No bottlenecks or disabled Engine 4.5 / 5.0 / Startup optimizations detected right now.",
                    "OK",
                    false,
                    null
            ));
        }
        return recs;
    }

    public static int applyAll(List<Recommendation> recommendations) {
        if (recommendations == null || recommendations.isEmpty()) {
            return 0;
        }
        int applied = 0;
        for (Recommendation rec : recommendations) {
            if (rec != null && rec.applicable() && rec.applyAction() != null) {
                try {
                    rec.applyAction().run();
                    applied++;
                } catch (Throwable ignored) {
                }
            }
        }
        if (applied > 0) {
            try {
                if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
                    StarClient.getInstance().getConfigManager().saveConfig();
                }
            } catch (Throwable ignored) {
            }
            ToastNotificationManager.pushToast(
                    "perf:autotune",
                    "Auto-Tune Applied",
                    applied + " performance recommendation" + (applied == 1 ? "" : "s") + " applied & saved",
                    "TUNED",
                    0xFF34D399,
                    3200L
            );
        }
        return applied;
    }

    private static boolean getBool(Module mod, String name, boolean fallback) {
        return mod != null && mod.getSetting(name) instanceof BooleanSetting bs ? bs.getValue() : fallback;
    }

    private static double getNum(Module mod, String name, double fallback) {
        return mod != null && mod.getSetting(name) instanceof NumberSetting ns ? ns.getValue() : fallback;
    }

    private static void setBool(Module mod, String name, boolean val) {
        if (mod != null && mod.getSetting(name) instanceof BooleanSetting bs && bs.getValue() != val) {
            bs.setValue(val);
        }
    }

    private static void setNum(Module mod, String name, double val) {
        if (mod != null && mod.getSetting(name) instanceof NumberSetting ns && ns.getValue() != val) {
            ns.setValue(val);
        }
    }

    private static void setMode(Module mod, String name, String val) {
        if (mod != null && mod.getSetting(name) instanceof ModeSetting ms && !val.equals(ms.getValue())) {
            ms.setValue(val);
        }
    }
}

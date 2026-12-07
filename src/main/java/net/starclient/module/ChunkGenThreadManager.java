package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.starclient.StartupOptimizer;

/**
 * Adaptive Chunk-Gen Thread Bursting &amp; Priority Manager.
 * <p>
 * During world load/creation, boosts {@code Worker-Main-*} threads to full priority
 * to saturate cores; once in-world, lowers background chunk-gen priority so the Render thread
 * never starves during traversal or combat (especially when {@code CPU-BOUND} or shielded).
 * Automatically yields thread-count sizing when C2ME, ModernFix, or {@code max.bg.threads} is active.
 */
public final class ChunkGenThreadManager {
    public enum PriorityMode {
        VANILLA("Vanilla"),
        BURST("Burst (P5)"),
        GAMEPLAY("Gameplay (P2)"),
        YIELD("Yield (P1)");

        private final String label;

        PriorityMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private static volatile PriorityMode currentMode = PriorityMode.VANILLA;
    private static volatile boolean inLoadingBurst = false;
    private static volatile int configuredMaxThreads = -1;
    private static volatile boolean threadSizingYielded = false;
    private static long lastScanMs = 0L;
    private static Thread[] threadScratch = new Thread[128];

    private ChunkGenThreadManager() {
    }

    public static int computeStandaloneMaxThreads() {
        if (!StartupOptimizer.isAdaptiveChunkGenThreadsPeeked()) {
            return -1;
        }
        if (System.getProperty("max.bg.threads") != null
                || PerformanceModCompat.HAS_C2ME
                || PerformanceModCompat.HAS_MODERNFIX) {
            threadSizingYielded = true;
            return -1;
        }
        int cpus = Runtime.getRuntime().availableProcessors();
        if (cpus < 8) {
            return -1;
        }
        int reserve = cpus >= 12 ? 3 : 2;
        int target = Math.max(4, cpus - reserve);
        configuredMaxThreads = target;
        return target;
    }

    public static void enterLoadingBurst() {
        inLoadingBurst = true;
        if (PerformanceState.isAdaptiveChunkGenThreadsEnabled()) {
            currentMode = PriorityMode.BURST;
            applyWorkerPriority(Thread.NORM_PRIORITY);
        }
    }

    public static void exitLoadingBurst() {
        inLoadingBurst = false;
    }

    public static void onClientTick(Minecraft client) {
        if (!PerformanceState.isAdaptiveChunkGenThreadsEnabled()) {
            if (currentMode != PriorityMode.VANILLA) {
                applyWorkerPriority(Thread.NORM_PRIORITY);
                currentMode = PriorityMode.VANILLA;
            }
            return;
        }

        PriorityMode targetMode;
        int targetPriority;
        if (inLoadingBurst || WorldEngineState.isRampActive() || client == null || client.level == null) {
            targetMode = PriorityMode.BURST;
            targetPriority = Thread.NORM_PRIORITY; // 5
        } else if (MicroStutterShield.isActive()
                || FrameTimeGovernor.getBottleneck() == FrameTimeGovernor.BottleneckType.CPU_BOUND) {
            targetMode = PriorityMode.YIELD;
            targetPriority = Thread.MIN_PRIORITY; // 1
        } else {
            targetMode = PriorityMode.GAMEPLAY;
            targetPriority = Thread.MIN_PRIORITY + 1; // 2
        }

        long now = System.currentTimeMillis();
        if (targetMode != currentMode || (now - lastScanMs) >= 5000L) {
            applyWorkerPriority(targetPriority);
            currentMode = targetMode;
            lastScanMs = now;
        }
    }

    private static synchronized void applyWorkerPriority(int priority) {
        try {
            ThreadGroup root = Thread.currentThread().getThreadGroup();
            while (root != null && root.getParent() != null) {
                root = root.getParent();
            }
            if (root == null) {
                return;
            }
            int count = root.enumerate(threadScratch, true);
            while (count >= threadScratch.length && threadScratch.length < 2048) {
                threadScratch = new Thread[threadScratch.length * 2];
                count = root.enumerate(threadScratch, true);
            }
            int clamped = Math.clamp(priority, Thread.MIN_PRIORITY, Thread.MAX_PRIORITY);
            for (int i = 0; i < count; i++) {
                Thread t = threadScratch[i];
                if (t != null) {
                    String name = t.getName();
                    if (name != null && name.startsWith("Worker-Main-")) {
                        if (t.getPriority() != clamped) {
                            t.setPriority(clamped);
                        }
                    }
                    threadScratch[i] = null;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static PriorityMode getCurrentMode() {
        return currentMode;
    }

    public static int getConfiguredMaxThreads() {
        return configuredMaxThreads;
    }

    public static boolean isThreadSizingYielded() {
        return threadSizingYielded || PerformanceModCompat.HAS_C2ME || PerformanceModCompat.HAS_MODERNFIX;
    }

    public static String getStatusSummary() {
        if (!PerformanceState.isAdaptiveChunkGenThreadsEnabled()) {
            return "Off (Vanilla)";
        }
        String base = currentMode.getLabel();
        if (PerformanceModCompat.HAS_C2ME) {
            return base + " · C2ME";
        }
        if (PerformanceModCompat.HAS_MODERNFIX) {
            return base + " · ModFix";
        }
        if (configuredMaxThreads > 0) {
            return base + " (" + configuredMaxThreads + "t)";
        }
        return base;
    }
}

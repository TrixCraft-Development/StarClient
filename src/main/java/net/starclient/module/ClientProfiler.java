package net.starclient.module;

import net.minecraft.client.Minecraft;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Zero-allocation client-side frame-time, subsystem EMA, GC pause & stutter diagnostics,
 * allocation rate, and live Performance Engine 3.0/3.5 cull-counter tracker displayed inside
 * {@code LagInspectorScreen} ("Client Profiler" tab).
 */
public final class ClientProfiler {
    private static final int FRAME_HISTORY_SIZE = 240;
    private static final double EMA_ALPHA = 0.08;
    private static final double PHASE_EMA_ALPHA = 0.12;

    private static final long[] frameTimesNs = new long[FRAME_HISTORY_SIZE];
    private static final long[] sortedScratch = new long[FRAME_HISTORY_SIZE];
    private static int frameWriteIdx = 0;
    private static int frameSamples = 0;
    private static long frameStartNs = 0L;
    private static long renderBeginNs = 0L;
    private static long renderEndNs = 0L;
    private static long presentEndNs = 0L;

    // Cached summary stats (refreshed ~4x/sec)
    private static long lastSummaryUpdateMs = 0L;
    private static double cachedAvgFrameMs = 0.0;
    private static double cachedAvgFps = 0.0;
    private static double cachedLow1Fps = 0.0;
    private static double cachedLow1FrameMs = 0.0;
    private static volatile double cachedGpuUtilPct = 0.0;
    private static volatile long lastGcPauseDetectedMs = 0L;

    // Engine 4.0 Phase-split EMAs (milliseconds)
    private static double emaCpuTickMs = 0.0;
    private static double emaCpuRenderMs = 0.0;
    private static double emaWorldRenderMs = 0.0;
    private static double emaPresentWaitMs = 0.0;
    private static double emaActiveWorkMs = 0.0;
    private static double emaChunkUploadMs = 0.0;
    private static double emaFrameLimiterMs = 0.0;
    private static double emaPacerJitterMs = 0.0;

    // Engine 4.0 Chunk Pacer counters (/sec)
    private static long accChunksDeferred = 0L;
    private static long accChunksAllowed = 0L;
    private static long accChunksUrgent = 0L;
    private static long perSecChunksDeferred = 0L;
    private static long perSecChunksAllowed = 0L;
    private static long perSecChunksUrgent = 0L;

    // Heap / GC allocation tracker (positive delta MB/s)
    private static long lastMemCheckMs = 0L;
    private static long lastUsedMemBytes = 0L;
    private static double cachedAllocMbPerSec = 0.0;
    private static long cachedUsedMb = 0L;
    private static long cachedMaxMb = 0L;

    // Subsystem EMA & Peak timings (microseconds)
    private static double emaHudUs = 0.0;
    private static double peakHudUs = 0.0;

    private static double emaModuleTickUs = 0.0;
    private static double peakModuleTickUs = 0.0;

    private static double emaScannersUs = 0.0;
    private static double peakScannersUs = 0.0;

    private static double emaOverlays3dUs = 0.0;
    private static double peakOverlays3dUs = 0.0;

    private static double emaCosmeticsUs = 0.0;
    private static double peakCosmeticsUs = 0.0;

    // Live Performance Engine 3.0 counters (accumulated over 1s window, then snapshotted)
    private static long accEntDist = 0L;
    private static long accEntOccl = 0L;
    private static long accEntCluster = 0L;
    private static long accBeCulled = 0L;
    private static long accParticlesCulled = 0L;
    private static long accSpritesSkipped = 0L;
    private static long accSoundsCulled = 0L;

    private static long lastCounterRollMs = 0L;
    private static long perSecEntDist = 0L;
    private static long perSecEntOccl = 0L;
    private static long perSecEntCluster = 0L;
    private static long perSecBeCulled = 0L;
    private static long perSecParticlesCulled = 0L;
    private static long perSecSpritesSkipped = 0L;
    private static long perSecSoundsCulled = 0L;
    private static long accPlayerLayersCulled = 0L;
    private static long perSecPlayerLayersCulled = 0L;
    private static long accRenderStatesThrottled = 0L;
    private static long perSecRenderStatesThrottled = 0L;

    // 60-second rolling stutter & GC pause telemetry
    private static final int DIAG_WINDOW_SEC = 60;
    private static final int[] stutter33Buckets = new int[DIAG_WINDOW_SEC];
    private static final int[] stutter50Buckets = new int[DIAG_WINDOW_SEC];
    private static final int[] gcCountBuckets = new int[DIAG_WINDOW_SEC];
    private static final long[] gcMaxMsBuckets = new long[DIAG_WINDOW_SEC];
    private static int diagBucketIdx = 0;
    private static int curSecStutter33 = 0;
    private static int curSecStutter50 = 0;
    private static long lastGcCollectionCount = -1L;
    private static long lastGcCollectionTimeMs = -1L;
    private static long lastGcIdSeen = -1L;
    private static int cachedGcPausesPerMin = 0;
    private static long cachedWorstGcPauseMs = 0L;
    private static int cachedStutters33 = 0;
    private static int cachedStutters50 = 0;
    private static String detectedGcName = null;
    private static boolean lastGcReflectionChecked = false;
    private static Method getLastGcInfoMethod = null;
    private static Method gcInfoGetDurationMethod = null;
    private static Method gcInfoGetIdMethod = null;

    private ClientProfiler() {}

    public static void onFrameStart() {
        frameStartNs = System.nanoTime();
        renderBeginNs = 0L;
        renderEndNs = 0L;
        presentEndNs = 0L;
    }

    public static void onRenderBegin() {
        long start = frameStartNs;
        if (start == 0L) return;
        long now = System.nanoTime();
        renderBeginNs = now;
        long dt = now - start;
        if (dt >= 0L && dt < 2_000_000_000L) {
            emaCpuTickMs = updatePhaseEma(emaCpuTickMs, dt / 1_000_000.0);
        }
    }

    public static void onRenderEnd() {
        long rStart = renderBeginNs;
        if (rStart == 0L) return;
        long now = System.nanoTime();
        renderEndNs = now;
        long dt = now - rStart;
        if (dt >= 0L && dt < 2_000_000_000L) {
            emaCpuRenderMs = updatePhaseEma(emaCpuRenderMs, dt / 1_000_000.0);
        }
    }

    public static void onPresentEnd() {
        long rEnd = renderEndNs;
        long fStart = frameStartNs;
        long now = System.nanoTime();
        presentEndNs = now;
        if (rEnd > 0L) {
            long waitNs = now - rEnd;
            if (waitNs >= 0L && waitNs < 2_000_000_000L) {
                emaPresentWaitMs = updatePhaseEma(emaPresentWaitMs, waitNs / 1_000_000.0);
            }
        }
        if (fStart > 0L) {
            long activeNs = now - fStart;
            if (activeNs >= 0L && activeNs < 2_000_000_000L) {
                emaActiveWorkMs = updatePhaseEma(emaActiveWorkMs, activeNs / 1_000_000.0);
            }
        }
    }

    public static void sampleGpuUtil(Minecraft mc) {
        if (mc == null) return;
        double util = mc.getGpuUtilization();
        if (Double.isFinite(util) && util > 0.0) {
            cachedGpuUtilPct = Math.clamp(util, 0.0, 100.0);
        } else if (mc.level == null) {
            cachedGpuUtilPct = 0.0;
        }
    }

    public static void onFrameEnd() {
        long start = frameStartNs;
        if (start == 0L) return;
        long now = System.nanoTime();
        long elapsed = now - start;
        if (elapsed <= 0L || elapsed > 2_000_000_000L) return;

        long pEnd = presentEndNs;
        if (pEnd > start && now >= pEnd) {
            long limNs = now - pEnd;
            if (limNs < 2_000_000_000L) {
                emaFrameLimiterMs = updatePhaseEma(emaFrameLimiterMs, limNs / 1_000_000.0);
            }
        }

        frameTimesNs[frameWriteIdx] = elapsed;
        frameWriteIdx = (frameWriteIdx + 1) % FRAME_HISTORY_SIZE;
        if (frameSamples < FRAME_HISTORY_SIZE) {
            frameSamples++;
        }
        if (elapsed > 33_333_333L) {
            curSecStutter33++;
            if (elapsed > 50_000_000L) {
                curSecStutter50++;
            }
        }

        long nowMs = System.currentTimeMillis();
        if (nowMs - lastSummaryUpdateMs >= 250L) {
            lastSummaryUpdateMs = nowMs;
            recomputeFrameStats();
        }
        if (nowMs - lastMemCheckMs >= 1000L) {
            updateHeapStats(nowMs);
        }
        if (nowMs - lastCounterRollMs >= 1000L) {
            rollCullCounters(nowMs);
        }
    }

    private static void recomputeFrameStats() {
        int n = frameSamples;
        if (n <= 0) return;

        long sumNs = 0L;
        for (int i = 0; i < n; i++) {
            long dt = frameTimesNs[i];
            sumNs += dt;
            sortedScratch[i] = dt;
        }
        Arrays.sort(sortedScratch, 0, n);

        double avgNs = (double) sumNs / n;
        cachedAvgFrameMs = avgNs / 1_000_000.0;
        cachedAvgFps = avgNs > 1.0 ? (1_000_000_000.0 / avgNs) : 0.0;

        int lowIdx = Math.max(0, Math.min(n - 1, (int) Math.ceil(n * 0.99) - 1));
        long low1Ns = sortedScratch[lowIdx];
        cachedLow1FrameMs = low1Ns > 0L ? (low1Ns / 1_000_000.0) : 0.0;
        cachedLow1Fps = low1Ns > 1L ? (1_000_000_000.0 / (double) low1Ns) : 0.0;
    }

    /**
     * Zero-GC copy of recent chronological frame times in milliseconds (oldest -&gt; newest).
     */
    public static int copyRecentFrameMs(float[] dest, int maxCount) {
        if (dest == null || dest.length == 0 || maxCount <= 0) return 0;
        int n = Math.min(frameSamples, Math.min(maxCount, dest.length));
        if (n <= 0) return 0;
        int startIdx = (frameWriteIdx - n + FRAME_HISTORY_SIZE) % FRAME_HISTORY_SIZE;
        for (int i = 0; i < n; i++) {
            long ns = frameTimesNs[(startIdx + i) % FRAME_HISTORY_SIZE];
            dest[i] = ns > 0L ? (ns / 1_000_000.0F) : 0.0F;
        }
        return n;
    }

    private static double updatePhaseEma(double current, double sample) {
        return current == 0.0 ? sample : (current * (1.0 - PHASE_EMA_ALPHA) + sample * PHASE_EMA_ALPHA);
    }

    private static void updateHeapStats(long nowMs) {
        Runtime rt = Runtime.getRuntime();
        long total = rt.totalMemory();
        long free = rt.freeMemory();
        long used = Math.max(0L, total - free);
        long max = rt.maxMemory();

        cachedUsedMb = used / (1024L * 1024L);
        cachedMaxMb = max / (1024L * 1024L);

        if (lastMemCheckMs > 0L) {
            double dtSec = Math.max(0.2, (nowMs - lastMemCheckMs) / 1000.0);
            long delta = used - lastUsedMemBytes;
            if (delta >= 0L) {
                double mbSec = (delta / (1024.0 * 1024.0)) / dtSec;
                cachedAllocMbPerSec = cachedAllocMbPerSec == 0.0
                        ? mbSec
                        : (cachedAllocMbPerSec * 0.55 + mbSec * 0.45);
            }
        }
        lastUsedMemBytes = used;
        lastMemCheckMs = nowMs;

        if (PerformanceState.isGcDiagnosticsEnabled()) {
            pollGcAndRollDiagnostics();
        }
    }

    private static void pollGcAndRollDiagnostics() {
        List<GarbageCollectorMXBean> gcs = ManagementFactory.getGarbageCollectorMXBeans();
        if (detectedGcName == null) {
            detectedGcName = classifyGcName(gcs);
        }

        long totalCount = 0L;
        long totalTimeMs = 0L;
        long exactWorstMs = 0L;
        for (int i = 0; i < gcs.size(); i++) {
            GarbageCollectorMXBean gc = gcs.get(i);
            long c = gc.getCollectionCount();
            long t = gc.getCollectionTime();
            if (c > 0) totalCount += c;
            if (t > 0) totalTimeMs += t;
            long d = tryReadLastGcDurationMs(gc);
            if (d > exactWorstMs) exactWorstMs = d;
        }

        int secPauses = 0;
        long secWorstMs = 0L;
        if (lastGcCollectionCount >= 0L) {
            long dCount = Math.max(0L, totalCount - lastGcCollectionCount);
            long dTime = Math.max(0L, totalTimeMs - lastGcCollectionTimeMs);
            if (dCount > 0L) {
                secPauses = (int) Math.min(Integer.MAX_VALUE, dCount);
                secWorstMs = exactWorstMs > 0L ? exactWorstMs : Math.max(1L, dTime / dCount);
                if (secWorstMs >= 15L) {
                    lastGcPauseDetectedMs = System.currentTimeMillis();
                }
            }
        }
        lastGcCollectionCount = totalCount;
        lastGcCollectionTimeMs = totalTimeMs;

        diagBucketIdx = (diagBucketIdx + 1) % DIAG_WINDOW_SEC;
        stutter33Buckets[diagBucketIdx] = curSecStutter33;
        stutter50Buckets[diagBucketIdx] = curSecStutter50;
        gcCountBuckets[diagBucketIdx] = secPauses;
        gcMaxMsBuckets[diagBucketIdx] = secWorstMs;
        curSecStutter33 = 0;
        curSecStutter50 = 0;

        int sum33 = 0;
        int sum50 = 0;
        int sumGc = 0;
        long worstGc = 0L;
        for (int i = 0; i < DIAG_WINDOW_SEC; i++) {
            sum33 += stutter33Buckets[i];
            sum50 += stutter50Buckets[i];
            sumGc += gcCountBuckets[i];
            if (gcMaxMsBuckets[i] > worstGc) worstGc = gcMaxMsBuckets[i];
        }
        cachedStutters33 = sum33;
        cachedStutters50 = sum50;
        cachedGcPausesPerMin = sumGc;
        cachedWorstGcPauseMs = worstGc;
    }

    private static long tryReadLastGcDurationMs(GarbageCollectorMXBean gc) {
        try {
            if (!lastGcReflectionChecked) {
                lastGcReflectionChecked = true;
                Class<?> sunGc = Class.forName("com.sun.management.GarbageCollectorMXBean");
                getLastGcInfoMethod = sunGc.getMethod("getLastGcInfo");
                Class<?> gcInfoCls = Class.forName("com.sun.management.GcInfo");
                gcInfoGetDurationMethod = gcInfoCls.getMethod("getDuration");
                gcInfoGetIdMethod = gcInfoCls.getMethod("getId");
            }
            if (getLastGcInfoMethod == null || !getLastGcInfoMethod.getDeclaringClass().isInstance(gc)) {
                return 0L;
            }
            Object info = getLastGcInfoMethod.invoke(gc);
            if (info == null) return 0L;
            long id = ((Number) gcInfoGetIdMethod.invoke(info)).longValue();
            if (id <= lastGcIdSeen) return 0L;
            lastGcIdSeen = id;
            return ((Number) gcInfoGetDurationMethod.invoke(info)).longValue();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static String classifyGcName(List<GarbageCollectorMXBean> gcs) {
        for (GarbageCollectorMXBean gc : gcs) {
            String n = gc.getName().toLowerCase(Locale.ROOT);
            if (n.contains("zgc")) return "ZGC";
            if (n.contains("shenandoah")) return "Shenandoah";
            if (n.contains("g1")) return "G1GC";
            if (n.contains("parallel")) return "Parallel";
            if (n.contains("serial")) return "Serial";
        }
        return "JVM GC";
    }

    private static void rollCullCounters(long nowMs) {
        if (lastCounterRollMs == 0L) {
            lastCounterRollMs = nowMs;
            return;
        }
        double sec = Math.max(0.25, (nowMs - lastCounterRollMs) / 1000.0);
        perSecEntDist = Math.round(accEntDist / sec);
        perSecEntOccl = Math.round(accEntOccl / sec);
        perSecEntCluster = Math.round(accEntCluster / sec);
        perSecBeCulled = Math.round(accBeCulled / sec);
        perSecParticlesCulled = Math.round(accParticlesCulled / sec);
        perSecSpritesSkipped = Math.round(accSpritesSkipped / sec);
        perSecSoundsCulled = Math.round(accSoundsCulled / sec);
        perSecPlayerLayersCulled = Math.round(accPlayerLayersCulled / sec);
        perSecRenderStatesThrottled = Math.round(accRenderStatesThrottled / sec);
        perSecChunksDeferred = Math.round(accChunksDeferred / sec);
        perSecChunksAllowed = Math.round(accChunksAllowed / sec);
        perSecChunksUrgent = Math.round(accChunksUrgent / sec);

        accEntDist = 0L;
        accEntOccl = 0L;
        accEntCluster = 0L;
        accBeCulled = 0L;
        accParticlesCulled = 0L;
        accSpritesSkipped = 0L;
        accSoundsCulled = 0L;
        accPlayerLayersCulled = 0L;
        accRenderStatesThrottled = 0L;
        accChunksDeferred = 0L;
        accChunksAllowed = 0L;
        accChunksUrgent = 0L;
        lastCounterRollMs = nowMs;

        // Slowly decay peaks so historical spikes fade out naturally
        peakHudUs *= 0.92;
        peakModuleTickUs *= 0.92;
        peakScannersUs *= 0.92;
        peakOverlays3dUs *= 0.92;
        peakCosmeticsUs *= 0.92;
    }

    public static void recordHudNs(long ns) {
        double us = ns / 1000.0;
        emaHudUs = emaHudUs == 0.0 ? us : (emaHudUs * (1.0 - EMA_ALPHA) + us * EMA_ALPHA);
        if (us > peakHudUs) peakHudUs = us;
    }

    public static void recordModuleTickNs(long ns) {
        double us = ns / 1000.0;
        emaModuleTickUs = emaModuleTickUs == 0.0 ? us : (emaModuleTickUs * (1.0 - EMA_ALPHA) + us * EMA_ALPHA);
        if (us > peakModuleTickUs) peakModuleTickUs = us;
    }

    public static void recordScannersNs(long ns) {
        double us = ns / 1000.0;
        emaScannersUs = emaScannersUs == 0.0 ? us : (emaScannersUs * (1.0 - EMA_ALPHA) + us * EMA_ALPHA);
        if (us > peakScannersUs) peakScannersUs = us;
    }

    public static void recordOverlays3dNs(long ns) {
        double us = ns / 1000.0;
        emaOverlays3dUs = emaOverlays3dUs == 0.0 ? us : (emaOverlays3dUs * (1.0 - EMA_ALPHA) + us * EMA_ALPHA);
        if (us > peakOverlays3dUs) peakOverlays3dUs = us;
    }

    public static void recordCosmeticsNs(long ns) {
        double us = ns / 1000.0;
        emaCosmeticsUs = emaCosmeticsUs == 0.0 ? us : (emaCosmeticsUs * (1.0 - EMA_ALPHA) + us * EMA_ALPHA);
        if (us > peakCosmeticsUs) peakCosmeticsUs = us;
    }

    public static void incEntityCulledDistance() { accEntDist++; }
    public static void incEntityCulledOcclusion() { accEntOccl++; }
    public static void incEntityCulledCluster() { accEntCluster++; }
    public static void incBlockEntityCulled() { accBeCulled++; }
    public static void incParticlesCulled() { accParticlesCulled++; }
    public static void incSpritesSkipped(int count) { accSpritesSkipped += Math.max(1, count); }
    public static void incSoundsCulled() { accSoundsCulled++; }
    public static void incPlayerLayersCulled() { accPlayerLayersCulled++; }
    public static void incRenderStatesThrottled() { accRenderStatesThrottled++; }
    public static void incChunkDeferred() { accChunksDeferred++; }
    public static void incChunkAllowed() { accChunksAllowed++; }
    public static void incChunkUrgent() { accChunksUrgent++; }

    public static void recordWorldRenderNs(long ns) {
        if (ns >= 0L && ns < 2_000_000_000L) {
            emaWorldRenderMs = updatePhaseEma(emaWorldRenderMs, ns / 1_000_000.0);
        }
    }

    public static void recordChunkUploadNs(long ns) {
        if (ns >= 0L && ns < 2_000_000_000L) {
            emaChunkUploadMs = updatePhaseEma(emaChunkUploadMs, ns / 1_000_000.0);
        }
    }

    public static void recordPacerJitterNs(long ns) {
        if (ns >= 0L && ns < 100_000_000L) {
            emaPacerJitterMs = updatePhaseEma(emaPacerJitterMs, ns / 1_000_000.0);
        }
    }

    public static double getAvgFrameMs() { return cachedAvgFrameMs; }
    public static double getAvgFps() { return cachedAvgFps; }
    public static double getLow1Fps() { return cachedLow1Fps; }
    public static double getLow1FrameMs() { return cachedLow1FrameMs; }
    public static double getGpuUtilPct() { return cachedGpuUtilPct; }
    public static long getLastGcPauseDetectedMs() { return lastGcPauseDetectedMs; }
    public static double getEmaCpuTickMs() { return emaCpuTickMs; }
    public static double getEmaCpuRenderMs() { return emaCpuRenderMs; }
    public static double getEmaWorldRenderMs() { return emaWorldRenderMs; }
    public static double getEmaPresentWaitMs() { return emaPresentWaitMs; }
    public static double getEmaActiveWorkMs() { return emaActiveWorkMs; }
    public static double getEmaChunkUploadMs() { return emaChunkUploadMs; }
    public static double getEmaFrameLimiterMs() { return emaFrameLimiterMs; }
    public static double getEmaPacerJitterMs() { return emaPacerJitterMs; }
    public static long getChunksDeferredPerSec() { return perSecChunksDeferred; }
    public static long getChunksAllowedPerSec() { return perSecChunksAllowed; }
    public static long getChunksUrgentPerSec() { return perSecChunksUrgent; }
    public static double getAllocMbPerSec() { return cachedAllocMbPerSec; }
    public static long getUsedMb() { return cachedUsedMb; }
    public static long getMaxMb() { return cachedMaxMb; }

    public static double getEmaHudMs() { return emaHudUs / 1000.0; }
    public static double getPeakHudMs() { return peakHudUs / 1000.0; }
    public static double getEmaModuleTickMs() { return emaModuleTickUs / 1000.0; }
    public static double getPeakModuleTickMs() { return peakModuleTickUs / 1000.0; }
    public static double getEmaScannersMs() { return emaScannersUs / 1000.0; }
    public static double getPeakScannersMs() { return peakScannersUs / 1000.0; }
    public static double getEmaOverlays3dMs() { return emaOverlays3dUs / 1000.0; }
    public static double getPeakOverlays3dMs() { return peakOverlays3dUs / 1000.0; }
    public static double getEmaCosmeticsMs() { return emaCosmeticsUs / 1000.0; }
    public static double getPeakCosmeticsMs() { return peakCosmeticsUs / 1000.0; }

    public static long getEntitiesCulledPerSec() { return perSecEntDist + perSecEntOccl + perSecEntCluster; }
    public static long getEntitiesDistPerSec() { return perSecEntDist; }
    public static long getEntitiesOcclPerSec() { return perSecEntOccl; }
    public static long getEntitiesClusterPerSec() { return perSecEntCluster; }
    public static long getBlockEntitiesCulledPerSec() { return perSecBeCulled; }
    public static long getParticlesCulledPerSec() { return perSecParticlesCulled; }
    public static long getSpritesSkippedPerSec() { return perSecSpritesSkipped; }
    public static long getSoundsCulledPerSec() { return perSecSoundsCulled; }
    public static long getPlayerLayersCulledPerSec() { return perSecPlayerLayersCulled; }
    public static long getRenderStatesThrottledPerSec() { return perSecRenderStatesThrottled; }

    public static String getGcName() { return detectedGcName != null ? detectedGcName : "JVM GC"; }
    public static boolean isLowLatencyGc() {
        String n = getGcName();
        return "ZGC".equals(n) || "Shenandoah".equals(n);
    }
    public static int getGcPausesPerMin() { return cachedGcPausesPerMin; }
    public static long getWorstGcPauseMs() { return cachedWorstGcPauseMs; }
    public static int getStutters33Ms60s() { return cachedStutters33; }
    public static int getStutters50Ms60s() { return cachedStutters50; }

    public static String getRecommendedZgcFlags() {
        long maxMb = cachedMaxMb > 0L ? cachedMaxMb : (Runtime.getRuntime().maxMemory() / (1024L * 1024L));
        int xmxGb = (int) Math.clamp(Math.round(maxMb / 1024.0), 4, 12);
        int xmsGb = Math.max(2, Math.min(4, xmxGb));
        return "-XX:+UseZGC -XX:+UseCompactObjectHeaders -Xms" + xmsGb + "G -Xmx" + xmxGb + "G";
    }
}

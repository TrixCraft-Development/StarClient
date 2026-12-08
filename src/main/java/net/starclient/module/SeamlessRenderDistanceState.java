package net.starclient.module;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.SectionPos;
import net.starclient.mixin.LevelRendererAccessor;
import net.starclient.mixin.RenderSectionInvoker;
import net.starclient.mixin.ViewAreaAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Controller for Seamless Render Distance across both Vanilla MC 26.2 and Sodium 0.9.2+.
 * <p>
 * Keeps inner compiled chunk geometry intact across render-distance changes, retains hidden
 * outer-ring buffers during a configurable grace period on shrink, debounces server view-distance
 * sync accordingly, and smoothly interpolates terrain fog boundaries.
 */
public final class SeamlessRenderDistanceState {
    private static final Logger LOGGER = LoggerFactory.getLogger("StarClient/SeamlessRD");
    private static final boolean HAS_SODIUM = detectSodium();

    // Fog exponential smoothing time constant (~0.48s to 95% settle)
    private static final double FOG_TAU_SECONDS = 0.16;

    // Reflection handles for Sodium 0.9.2+ compatibility (guarded against future API changes)
    private static boolean sodiumReflectionInit = false;
    private static volatile boolean sodiumCompatFailed = false;
    private static Field swrRenderDistanceField;
    private static Field swrRsmField;
    private static Field rsmRenderDistanceField;
    private static Method rsmBeforeSectionUpdates;
    private static Method rsmMarkGraphDirty;

    // World & toggle tracking
    private static ClientLevel lastLevel;
    private static volatile boolean seamlessActive = false;
    private static boolean wasSeamlessEnabled = false;

    // Effective render distance (controls draw distance, Vanilla ViewArea allocation, and fog)
    private static volatile int desiredEffectiveDistance = -1;
    private static volatile int allocatedEffectiveDistance = -1;
    private static long effectiveShrinkDeadlineMs = 0L;

    // Option render distance (controls IntegratedServer / multiplayer ClientInformation sync)
    private static volatile int desiredOptionDistance = -1;
    private static volatile int allocatedOptionDistance = -1;
    private static long optionShrinkDeadlineMs = 0L;

    // Fog smoothing state
    private static float smoothedFogDistance = -1.0F;
    private static long lastFogUpdateNs = 0L;

    public enum ResizeAction {
        PASSTHROUGH,
        SKIP_ALL_CHANGED_ONLY,
        REPLACED_VANILLA,
        FORCE_ALL_CHANGED
    }

    public static final class LevelExtractorResult {
        public final ResizeAction action;
        public final SectionUpdateTracker newTracker;

        private LevelExtractorResult(ResizeAction action, SectionUpdateTracker newTracker) {
            this.action = action;
            this.newTracker = newTracker;
        }
    }

    private static final LevelExtractorResult RES_PASSTHROUGH = new LevelExtractorResult(ResizeAction.PASSTHROUGH, null);
    private static final LevelExtractorResult RES_SKIP_ONLY = new LevelExtractorResult(ResizeAction.SKIP_ALL_CHANGED_ONLY, null);
    private static final LevelExtractorResult RES_FORCE_ALL_CHANGED = new LevelExtractorResult(ResizeAction.FORCE_ALL_CHANGED, null);

    private SeamlessRenderDistanceState() {}

    private static boolean detectSodium() {
        try {
            return FabricLoader.getInstance().isModLoaded("sodium");
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isActiveForSodium() {
        return seamlessActive && HAS_SODIUM && !sodiumCompatFailed;
    }

    public static boolean isActiveForVanilla() {
        return seamlessActive && !HAS_SODIUM;
    }

    /**
     * Ticked once per client tick (including while paused/in Video Settings) to advance
     * grace-buffer timers, reset on world change, and broadcast expired shrink updates.
     */
    public static void onClientTick(Minecraft client) {
        if (client == null || client.level == null || client.options == null) {
            resetAll();
            return;
        }
        if (client.level != lastLevel) {
            resetAll();
            lastLevel = client.level;
        }

        boolean enabled = PerformanceState.isSeamlessRenderDistanceEnabled();
        seamlessActive = enabled;
        if (!enabled) {
            if (wasSeamlessEnabled) {
                commitOnDisable(client);
                wasSeamlessEnabled = false;
            }
            return;
        }
        wasSeamlessEnabled = true;

        updateDistances(client,
                client.options.getEffectiveRenderDistance(),
                client.options.renderDistance().get());
    }

    /**
     * Called at {@code @At("HEAD")} of {@code SodiumWorldRenderer.setupTerrain(...)}.
     * Updates Sodium's internal render distance and marks the occlusion graph dirty so Sodium
     * resizes incrementally instead of executing {@code reload()}.
     */
    public static void onSodiumSetupTerrainHead(Object sodiumWorldRenderer) {
        if (sodiumWorldRenderer == null || !HAS_SODIUM || sodiumCompatFailed) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.level == null) {
            return;
        }
        if (mc.level != lastLevel) {
            resetAll();
            lastLevel = mc.level;
        }
        boolean enabled = PerformanceState.isSeamlessRenderDistanceEnabled();
        seamlessActive = enabled;
        if (!enabled) {
            return;
        }

        int desired = mc.options.getEffectiveRenderDistance();
        if (desired <= 0) {
            return;
        }
        updateDistances(mc, desired, mc.options.renderDistance().get());

        if (!ensureSodiumReflection()) {
            return;
        }
        try {
            int swrRd = swrRenderDistanceField.getInt(sodiumWorldRenderer);
            Object rsm = swrRsmField.get(sodiumWorldRenderer);
            if (rsm == null || swrRd <= 0) {
                return;
            }
            if (desired != swrRd) {
                swrRenderDistanceField.setInt(sodiumWorldRenderer, desired);
                rsmRenderDistanceField.setInt(rsm, desired);
                rsmBeforeSectionUpdates.invoke(rsm);
                rsmMarkGraphDirty.invoke(rsm);
            }
        } catch (Throwable t) {
            sodiumCompatFailed = true;
            LOGGER.warn("Disabled Sodium seamless render-distance hook; falling back to standard reload.", t);
        }
    }

    /**
     * Intercepts {@code LevelExtractor.extract(...)} before it checks {@code lastViewDistance}.
     * On Sodium, suppresses redundant {@code allChanged()} so {@code reload()} is skipped; on
     * Vanilla, either clamps occlusion draw distance during the grace window or incrementally
     * migrates compiled {@code SectionMesh} references into a resized {@code ViewArea}.
     */
    public static LevelExtractorResult handleLevelExtractorHead(
            Minecraft mc,
            ClientLevel level,
            LevelRenderer levelRenderer,
            SectionUpdateTracker currentTracker,
            Camera camera,
            int lastViewDistance,
            boolean shouldInvalidateCompiledGeometry) {
        if (level == null || mc == null || mc.options == null || levelRenderer == null
                || lastViewDistance <= 0 || shouldInvalidateCompiledGeometry) {
            return RES_PASSTHROUGH;
        }
        if (level != lastLevel) {
            resetAll();
            lastLevel = level;
            return RES_PASSTHROUGH;
        }

        int desired = mc.options.getEffectiveRenderDistance();
        boolean enabled = PerformanceState.isSeamlessRenderDistanceEnabled();
        seamlessActive = enabled;

        if (!enabled) {
            if (!HAS_SODIUM) {
                ViewArea va = levelRenderer.viewArea();
                if (va != null && va.getViewDistance() != desired && lastViewDistance == desired) {
                    return RES_FORCE_ALL_CHANGED;
                }
            }
            return RES_PASSTHROUGH;
        }

        updateDistances(mc, desired, mc.options.renderDistance().get());

        if (HAS_SODIUM) {
            if (isActiveForSodium() && desired != lastViewDistance) {
                return RES_SKIP_ONLY;
            }
            return RES_PASSTHROUGH;
        }

        ViewArea oldViewArea = levelRenderer.viewArea();
        SectionRenderDispatcher dispatcher = levelRenderer.sectionRenderDispatcher();
        if (oldViewArea == null || dispatcher == null || currentTracker == null || camera == null) {
            return RES_PASSTHROUGH;
        }

        int targetAlloc = allocatedEffectiveDistance > 0 ? allocatedEffectiveDistance : desired;
        if (oldViewArea.getViewDistance() == targetAlloc) {
            if (desired != lastViewDistance) {
                levelRenderer.sectionOcclusionGraph().invalidate();
                return RES_SKIP_ONLY;
            }
            return RES_PASSTHROUGH;
        }

        return performVanillaIncrementalResize(
                level, levelRenderer, oldViewArea, dispatcher, currentTracker, camera, targetAlloc);
    }

    private static LevelExtractorResult performVanillaIncrementalResize(
            ClientLevel level,
            LevelRenderer levelRenderer,
            ViewArea oldViewArea,
            SectionRenderDispatcher dispatcher,
            SectionUpdateTracker currentTracker,
            Camera camera,
            int targetAlloc) {
        try {
            SectionPos camSection = SectionPos.of(camera.position());
            SectionUpdateTracker newTracker = new SectionUpdateTracker(level, targetAlloc);
            newTracker.repositionCamera(camSection);

            Iterable<SectionRenderDispatcher.RenderSection> oldSections =
                    ((ViewAreaAccessor) oldViewArea).starclient$getSections();
            Long2ObjectOpenHashMap<SectionRenderDispatcher.RenderSection> oldByNode =
                    new Long2ObjectOpenHashMap<>(Math.max(64, oldViewArea.size()));
            for (SectionRenderDispatcher.RenderSection oldSec : oldSections) {
                if (oldSec != null) {
                    oldByNode.put(oldSec.getSectionNode(), oldSec);
                }
            }

            ViewArea newViewArea = new ViewArea(
                    dispatcher,
                    level.getMinY(),
                    level.getMaxY(),
                    level.getMinSectionY(),
                    level.getMaxSectionY(),
                    targetAlloc,
                    levelRenderer.sectionOcclusionGraph());
            newViewArea.repositionCamera(camSection);

            Iterable<SectionRenderDispatcher.RenderSection> newSections =
                    ((ViewAreaAccessor) newViewArea).starclient$getSections();

            dispatcher.lock();
            try {
                for (SectionRenderDispatcher.RenderSection oldSec : oldByNode.values()) {
                    ((RenderSectionInvoker) oldSec).starclient$cancelTasks();
                }
                for (SectionRenderDispatcher.RenderSection newSec : newSections) {
                    if (newSec == null) {
                        continue;
                    }
                    long node = newSec.getSectionNode();
                    SectionRenderDispatcher.RenderSection oldSec = oldByNode.get(node);
                    if (oldSec == null) {
                        continue;
                    }
                    SectionMesh mesh = oldSec.sectionMesh.getAndSet(CompiledSectionMesh.UNCOMPILED);
                    if (mesh != null && mesh != CompiledSectionMesh.UNCOMPILED) {
                        newSec.sectionMesh.set(mesh);
                        //? if <26.3 {
                        newSec.setWasPreviouslyEmpty(oldSec.wasPreviouslyEmpty());
                        newSec.setFadeDuration(0L);
                        //?}

                        SectionUpdateTracker.SectionDirtyState oldDirty = currentTracker.getDirtyState(node);
                        SectionUpdateTracker.SectionDirtyState newDirty = newTracker.getDirtyState(node);
                        if (newDirty != null) {
                            if (oldDirty != null && oldDirty.isDirty()) {
                                newDirty.setDirty(oldDirty.isDirtyFromPlayer());
                            } else {
                                newDirty.setNotDirty();
                            }
                        }
                    }
                }
            } finally {
                dispatcher.unlock();
            }

            ((LevelRendererAccessor) levelRenderer).starclient$setViewArea(newViewArea);
            levelRenderer.sectionOcclusionGraph().waitAndReset(newViewArea);
            levelRenderer.clearVisibleSections();
            oldViewArea.releaseAllBuffers();

            return new LevelExtractorResult(ResizeAction.REPLACED_VANILLA, newTracker);
        } catch (Throwable t) {
            LOGGER.warn("Incremental Vanilla ViewArea resize failed; falling back to standard reload.", t);
            return RES_PASSTHROUGH;
        }
    }

    /**
     * Used by {@code SectionOcclusionGraphMixin} to clamp the Vanilla draw radius to
     * {@code desiredEffectiveDistance} while outer-ring meshes stay warm in the grace cache.
     */
    public static int getEffectiveVanillaDrawDistance(int viewAreaDistance) {
        if (!seamlessActive || HAS_SODIUM) {
            return viewAreaDistance;
        }
        int desired = desiredEffectiveDistance;
        return (desired > 0 && desired < viewAreaDistance) ? desired : viewAreaDistance;
    }

    /**
     * Used by {@code IntegratedServerMixin} and {@code OptionsMixin} to delay shrinking the server
     * view distance until the grace buffer expires, while growing notifies immediately.
     */
    public static int getServerSyncDistance(int currentOptionDistance) {
        if (!seamlessActive) {
            return currentOptionDistance;
        }
        int alloc = allocatedOptionDistance;
        return alloc > currentOptionDistance ? alloc : currentOptionDistance;
    }

    /**
     * Smoothly interpolates render-distance fog edges across steps so rapid dynamic or manual
     * changes never snap the horizon abruptly.
     */
    public static void applySmoothFog(Camera camera, int renderDistanceInChunks, FogData data) {
        if (data == null || renderDistanceInChunks <= 0) {
            return;
        }
        if (!PerformanceState.isSeamlessRenderDistanceEnabled()) {
            smoothedFogDistance = renderDistanceInChunks;
            lastFogUpdateNs = System.nanoTime();
            return;
        }

        float target = desiredEffectiveDistance > 0
                ? (float) desiredEffectiveDistance
                : (float) renderDistanceInChunks;
        long nowNs = System.nanoTime();
        if (smoothedFogDistance <= 0.0F || lastFogUpdateNs == 0L) {
            smoothedFogDistance = target;
        } else {
            double dt = Math.min(0.1, Math.max(0.0, (nowNs - lastFogUpdateNs) * 1.0e-9));
            float alpha = (float) (1.0 - Math.exp(-dt / FOG_TAU_SECONDS));
            smoothedFogDistance += (target - smoothedFogDistance) * alpha;
            if (Math.abs(target - smoothedFogDistance) < 0.02F) {
                smoothedFogDistance = target;
            }
        }
        lastFogUpdateNs = nowNs;

        float scale = smoothedFogDistance / (float) renderDistanceInChunks;
        if (Math.abs(scale - 1.0F) > 0.002F) {
            data.renderDistanceStart *= scale;
            data.renderDistanceEnd *= scale;
            data.skyEnd *= scale;
        }
    }

    private static void updateDistances(Minecraft client, int effDist, int optDist) {
        long now = System.currentTimeMillis();
        long graceMs = PerformanceState.getChunkCacheGraceSeconds() * 1000L;

        if (allocatedEffectiveDistance <= 0) {
            desiredEffectiveDistance = effDist;
            allocatedEffectiveDistance = effDist;
            effectiveShrinkDeadlineMs = 0L;
        } else {
            desiredEffectiveDistance = effDist;
            if (effDist > allocatedEffectiveDistance) {
                allocatedEffectiveDistance = effDist;
                effectiveShrinkDeadlineMs = 0L;
            } else if (effDist == allocatedEffectiveDistance) {
                effectiveShrinkDeadlineMs = 0L;
            } else {
                if (graceMs <= 0L) {
                    allocatedEffectiveDistance = effDist;
                    effectiveShrinkDeadlineMs = 0L;
                } else if (effectiveShrinkDeadlineMs == 0L) {
                    effectiveShrinkDeadlineMs = now + graceMs;
                } else if (now >= effectiveShrinkDeadlineMs) {
                    allocatedEffectiveDistance = effDist;
                    effectiveShrinkDeadlineMs = 0L;
                }
            }
        }

        int prevAllocatedOpt = allocatedOptionDistance;
        if (allocatedOptionDistance <= 0) {
            desiredOptionDistance = optDist;
            allocatedOptionDistance = optDist;
            optionShrinkDeadlineMs = 0L;
        } else {
            desiredOptionDistance = optDist;
            if (optDist > allocatedOptionDistance) {
                allocatedOptionDistance = optDist;
                optionShrinkDeadlineMs = 0L;
            } else if (optDist == allocatedOptionDistance) {
                optionShrinkDeadlineMs = 0L;
            } else {
                if (graceMs <= 0L) {
                    allocatedOptionDistance = optDist;
                    optionShrinkDeadlineMs = 0L;
                } else if (optionShrinkDeadlineMs == 0L) {
                    optionShrinkDeadlineMs = now + graceMs;
                } else if (now >= optionShrinkDeadlineMs) {
                    allocatedOptionDistance = optDist;
                    optionShrinkDeadlineMs = 0L;
                }
            }
        }

        if (prevAllocatedOpt > 0 && allocatedOptionDistance != prevAllocatedOpt
                && client.getSingleplayerServer() == null && client.player != null) {
            client.options.broadcastOptions();
        }
    }

    private static void commitOnDisable(Minecraft client) {
        boolean optShrank = desiredOptionDistance > 0 && allocatedOptionDistance != desiredOptionDistance;
        allocatedOptionDistance = desiredOptionDistance;
        allocatedEffectiveDistance = desiredEffectiveDistance;
        effectiveShrinkDeadlineMs = 0L;
        optionShrinkDeadlineMs = 0L;
        smoothedFogDistance = -1.0F;
        lastFogUpdateNs = 0L;

        if (optShrank && client.getSingleplayerServer() == null && client.player != null) {
            client.options.broadcastOptions();
        }
        if (!HAS_SODIUM && client.levelRenderer != null) {
            client.levelRenderer.sectionOcclusionGraph().invalidate();
        }
    }

    private static void resetAll() {
        lastLevel = null;
        seamlessActive = false;
        wasSeamlessEnabled = false;
        desiredEffectiveDistance = -1;
        allocatedEffectiveDistance = -1;
        effectiveShrinkDeadlineMs = 0L;
        desiredOptionDistance = -1;
        allocatedOptionDistance = -1;
        optionShrinkDeadlineMs = 0L;
        smoothedFogDistance = -1.0F;
        lastFogUpdateNs = 0L;
    }

    private static boolean ensureSodiumReflection() {
        if (sodiumReflectionInit) {
            return !sodiumCompatFailed;
        }
        sodiumReflectionInit = true;
        try {
            ClassLoader cl = SeamlessRenderDistanceState.class.getClassLoader();
            Class<?> swrClass = Class.forName(
                    "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", false, cl);
            Class<?> rsmClass = Class.forName(
                    "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", false, cl);

            Field swrRd = swrClass.getDeclaredField("renderDistance");
            swrRd.setAccessible(true);
            Field swrRsm = swrClass.getDeclaredField("renderSectionManager");
            swrRsm.setAccessible(true);

            Field rsmRd = rsmClass.getDeclaredField("renderDistance");
            rsmRd.setAccessible(true);
            Method beforeUpdates = rsmClass.getDeclaredMethod("beforeSectionUpdates");
            beforeUpdates.setAccessible(true);
            Method markDirty = rsmClass.getDeclaredMethod("markGraphDirty");
            markDirty.setAccessible(true);

            swrRenderDistanceField = swrRd;
            swrRsmField = swrRsm;
            rsmRenderDistanceField = rsmRd;
            rsmBeforeSectionUpdates = beforeUpdates;
            rsmMarkGraphDirty = markDirty;
            return true;
        } catch (Throwable t) {
            sodiumCompatFailed = true;
            LOGGER.warn("Incompatible Sodium version for Seamless Render Distance; using standard reload.", t);
            return false;
        }
    }
}

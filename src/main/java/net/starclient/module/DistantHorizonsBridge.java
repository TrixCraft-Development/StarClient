package net.starclient.module;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Optional, zero-hard-dependency reflection bridge for Distant Horizons ({@code DhApi.Delayed.configs}).
 * <p>
 * Allows Performance Engine 3.5 to dynamically step DH's LOD chunk render radius down/up and
 * temporarily pause background distant chunk generation under FPS pressure — then always restores
 * the player's original DH configuration when disabled, leaving a world, or shutting down.
 */
public final class DistantHorizonsBridge {
    private static boolean apiProbed = false;
    private static boolean apiAvailable = false;

    private static Field delayedConfigsField;
    private static Object cachedConfigsRoot;

    // Config value handles (IDhApiConfigValue)
    private static Object lodRadiusConfig;
    private static Object distantGenConfig;
    private static Method cfgGetValueMethod;
    private static Method cfgSetValueMethod;
    private static Method cfgClearValueMethod;

    // Saved originals & override tracking
    private static Integer savedOriginalRadius = null;
    private static Boolean savedOriginalGenEnabled = null;
    private static int currentAppliedRadius = -1;
    private static boolean genCurrentlyPaused = false;
    private static boolean shieldPausedGen = false;
    private static long lastRadiusStepMs = 0L;
    private static long lastGenToggleMs = 0L;

    private DistantHorizonsBridge() {
    }

    public static void update(Minecraft client, boolean enabled,
                              double smoothedFps, double targetFps,
                              int minRadius, int maxRadius, boolean pauseGenUnderLoad) {
        if (!PerformanceModCompat.HAS_DISTANT_HORIZONS || !enabled || client == null || client.level == null) {
            restore();
            return;
        }
        if (!ensureHandles()) {
            return;
        }

        long now = System.currentTimeMillis();

        // 1. LOD Render Distance Radius Stepping
        if (lodRadiusConfig != null) {
            Integer curVal = readInt(lodRadiusConfig);
            if (curVal != null) {
                if (savedOriginalRadius == null) {
                    savedOriginalRadius = curVal;
                    currentAppliedRadius = curVal;
                }
                int lo = Math.clamp(minRadius, 32, 256);
                int hi = Math.clamp(maxRadius, lo, 512);
                int cur = curVal;

                if (now - lastRadiusStepMs >= 4000L) {
                    int next = cur;
                    if (cur > hi) {
                        next = Math.max(lo, cur - 16);
                    } else if (cur < lo) {
                        next = Math.min(hi, cur + 16);
                    } else if (smoothedFps < targetFps * 0.85 && cur > lo) {
                        next = Math.max(lo, cur - 16);
                    } else if (smoothedFps > targetFps * 1.12 && cur < hi) {
                        next = Math.min(hi, cur + 16);
                    }

                    if (next != cur) {
                        if (writeValue(lodRadiusConfig, Integer.valueOf(next))) {
                            currentAppliedRadius = next;
                            lastRadiusStepMs = now;
                        }
                    } else {
                        currentAppliedRadius = cur;
                    }
                }
            }
        }

        // 2. Background Distant World Generation Pausing
        if (distantGenConfig != null) {
            if (!pauseGenUnderLoad) {
                if (genCurrentlyPaused) {
                    restoreGenOnly();
                }
            } else {
                Boolean curGen = readBool(distantGenConfig);
                if (savedOriginalGenEnabled == null && curGen != null) {
                    savedOriginalGenEnabled = curGen;
                }
                if (Boolean.TRUE.equals(savedOriginalGenEnabled) && (now - lastGenToggleMs) >= 3000L) {
                    if (!genCurrentlyPaused && smoothedFps < targetFps * 0.88) {
                        if (writeValue(distantGenConfig, Boolean.FALSE)) {
                            genCurrentlyPaused = true;
                            lastGenToggleMs = now;
                        }
                    } else if (genCurrentlyPaused && smoothedFps > targetFps * 1.05) {
                        restoreGenOnly();
                        lastGenToggleMs = now;
                    }
                }
            }
        }
    }

    public static boolean stepByGovernor(Minecraft client, int deltaRadius, boolean pauseGen,
                                         int minRadius, int maxRadius, boolean allowPauseGen) {
        if (!PerformanceModCompat.HAS_DISTANT_HORIZONS || client == null || client.level == null) {
            restore();
            return false;
        }
        if (!ensureHandles()) {
            return false;
        }

        long now = System.currentTimeMillis();
        boolean changed = false;

        if (lodRadiusConfig != null) {
            Integer curVal = readInt(lodRadiusConfig);
            if (curVal != null) {
                if (savedOriginalRadius == null) {
                    savedOriginalRadius = curVal;
                    currentAppliedRadius = curVal;
                }
                int lo = Math.clamp(minRadius, 32, 256);
                int hi = Math.clamp(maxRadius, lo, 512);
                int cur = curVal;
                if (now - lastRadiusStepMs >= 4000L) {
                    int next = Math.clamp(cur + deltaRadius, lo, hi);
                    if (next != cur && writeValue(lodRadiusConfig, Integer.valueOf(next))) {
                        currentAppliedRadius = next;
                        lastRadiusStepMs = now;
                        changed = true;
                    } else {
                        currentAppliedRadius = cur;
                    }
                }
            }
        }

        if (distantGenConfig != null) {
            if (!allowPauseGen) {
                if (genCurrentlyPaused) {
                    restoreGenOnly();
                }
            } else {
                Boolean curGen = readBool(distantGenConfig);
                if (savedOriginalGenEnabled == null && curGen != null) {
                    savedOriginalGenEnabled = curGen;
                }
                if (Boolean.TRUE.equals(savedOriginalGenEnabled) && (now - lastGenToggleMs) >= 3000L) {
                    if (pauseGen && !genCurrentlyPaused) {
                        if (writeValue(distantGenConfig, Boolean.FALSE)) {
                            genCurrentlyPaused = true;
                            lastGenToggleMs = now;
                            changed = true;
                        }
                    } else if (!pauseGen && genCurrentlyPaused && !shieldPausedGen) {
                        restoreGenOnly();
                        lastGenToggleMs = now;
                    }
                }
            }
        }

        return changed;
    }

    public static void setShieldPaused(boolean paused) {
        if (!PerformanceModCompat.HAS_DISTANT_HORIZONS || !PerformanceState.isEnabled()
                || !PerformanceState.isAdaptiveDhEnabled() || !PerformanceState.isPauseDhGenUnderLoad()) {
            if (shieldPausedGen) {
                shieldPausedGen = false;
                restoreGenOnly();
            }
            return;
        }
        if (paused == shieldPausedGen) {
            return;
        }
        if (!ensureHandles() || distantGenConfig == null) {
            shieldPausedGen = false;
            return;
        }
        shieldPausedGen = paused;
        if (paused) {
            Boolean curGen = readBool(distantGenConfig);
            if (savedOriginalGenEnabled == null && curGen != null) {
                savedOriginalGenEnabled = curGen;
            }
            if (Boolean.TRUE.equals(savedOriginalGenEnabled) && !genCurrentlyPaused) {
                if (writeValue(distantGenConfig, Boolean.FALSE)) {
                    genCurrentlyPaused = true;
                }
            }
        } else {
            restoreGenOnly();
        }
    }

    public static int getCurrentAppliedRadius() {
        return currentAppliedRadius;
    }

    public static void restore() {
        shieldPausedGen = false;
        if (lodRadiusConfig != null && savedOriginalRadius != null) {
            if (!clearValue(lodRadiusConfig)) {
                writeValue(lodRadiusConfig, savedOriginalRadius);
            }
            savedOriginalRadius = null;
            currentAppliedRadius = -1;
        }
        restoreGenOnly();
        savedOriginalGenEnabled = null;
    }

    private static void restoreGenOnly() {
        if (distantGenConfig != null && genCurrentlyPaused) {
            if (!clearValue(distantGenConfig) && savedOriginalGenEnabled != null) {
                writeValue(distantGenConfig, savedOriginalGenEnabled);
            }
        }
        genCurrentlyPaused = false;
    }

    public static String getStatusSummary() {
        if (!PerformanceModCompat.HAS_DISTANT_HORIZONS) {
            return "Not installed";
        }
        if (savedOriginalRadius == null && !genCurrentlyPaused) {
            return "Idle";
        }
        String rStr = currentAppliedRadius > 0 ? (currentAppliedRadius + " ch") : "Active";
        return genCurrentlyPaused ? (rStr + " (Gen Paused)") : rStr;
    }

    private static boolean ensureHandles() {
        if (!PerformanceModCompat.HAS_DISTANT_HORIZONS) {
            return false;
        }
        if (!apiProbed) {
            apiProbed = true;
            try {
                Class<?> delayedCls = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
                delayedConfigsField = delayedCls.getField("configs");
                Class<?> cfgValCls = Class.forName("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiConfigValue");
                cfgGetValueMethod = cfgValCls.getMethod("getValue");
                cfgSetValueMethod = cfgValCls.getMethod("setValue", Object.class);
                try {
                    cfgClearValueMethod = cfgValCls.getMethod("clearValue");
                } catch (Throwable ignored) {
                    cfgClearValueMethod = null;
                }
                apiAvailable = true;
            } catch (Throwable ignored) {
                apiAvailable = false;
            }
        }
        if (!apiAvailable || delayedConfigsField == null) {
            return false;
        }

        try {
            Object root = delayedConfigsField.get(null);
            if (root == null) {
                return false;
            }
            if (root != cachedConfigsRoot) {
                cachedConfigsRoot = root;
                lodRadiusConfig = resolveConfigHandle(root,
                        new String[]{"graphics"},
                        new String[]{"chunkRenderDistance", "lodChunkRenderDistanceRadius", "renderDistance"});
                if (lodRadiusConfig == null) {
                    lodRadiusConfig = deepSearchConfigHandle(root,
                            new String[]{"graphics", "quality", "rendering", "advancedGraphics"},
                            new String[]{"chunkRenderDistance", "lodChunkRenderDistanceRadius", "renderDistance"});
                }
                distantGenConfig = deepSearchConfigHandle(root,
                        new String[]{"worldGenerator", "worldGeneration", "common"},
                        new String[]{"enableDistantGeneration", "distantGeneration"});
            }
            return lodRadiusConfig != null || distantGenConfig != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object resolveConfigHandle(Object root, String[] branchMethods, String[] leafMethods) {
        if (root == null) return null;
        for (String b : branchMethods) {
            Object branch = invokeNoArg(root, b);
            if (branch != null) {
                for (String leaf : leafMethods) {
                    Object val = invokeNoArg(branch, leaf);
                    if (val != null) return val;
                }
            }
        }
        return null;
    }

    private static Object deepSearchConfigHandle(Object root, String[] branchMethods, String[] leafMethods) {
        if (root == null) return null;
        for (String b : branchMethods) {
            Object branch = invokeNoArg(root, b);
            if (branch == null) continue;
            for (String leaf : leafMethods) {
                Object direct = invokeNoArg(branch, leaf);
                if (direct != null) return direct;
            }
            for (Method m : branch.getClass().getMethods()) {
                if (m.getParameterCount() != 0 || m.getReturnType().isPrimitive()) continue;
                String mn = m.getName();
                if ("getClass".equals(mn) || "toString".equals(mn)) continue;
                try {
                    Object sub = m.invoke(branch);
                    if (sub == null) continue;
                    for (String leaf : leafMethods) {
                        Object nested = invokeNoArg(sub, leaf);
                        if (nested != null) return nested;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static Object invokeNoArg(Object target, String name) {
        if (target == null) return null;
        try {
            Method m = target.getClass().getMethod(name);
            return m.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Integer readInt(Object handle) {
        try {
            Object v = cfgGetValueMethod.invoke(handle);
            return v instanceof Number n ? n.intValue() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Boolean readBool(Object handle) {
        try {
            Object v = cfgGetValueMethod.invoke(handle);
            return v instanceof Boolean b ? b : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean writeValue(Object handle, Object val) {
        try {
            cfgSetValueMethod.invoke(handle, val);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean clearValue(Object handle) {
        if (cfgClearValueMethod == null) return false;
        try {
            cfgClearValueMethod.invoke(handle);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}

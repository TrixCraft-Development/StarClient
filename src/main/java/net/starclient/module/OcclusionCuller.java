package net.starclient.module;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Zero-allocation 3D DDA voxel occlusion culler and spatial item/XP cluster limiter.
 * <p>
 * Runs safely on the client render thread using O(1) generation-stamped primitive hash
 * tables and a per-frame raycast budget so massive storage rooms and mob farms never
 * spike frame times or cause GC churn.
 */
public final class OcclusionCuller {
    private static final int ENTITY_CACHE_SIZE = 2048; // power of 2
    private static final int ENTITY_CACHE_MASK = ENTITY_CACHE_SIZE - 1;

    private static final int BE_CACHE_SIZE = 4096; // power of 2
    private static final int BE_CACHE_MASK = BE_CACHE_SIZE - 1;

    private static final int PARTICLE_CACHE_SIZE = 2048; // power of 2
    private static final int PARTICLE_CACHE_MASK = PARTICLE_CACHE_SIZE - 1;

    private static final int CLUSTER_TABLE_SIZE = 1024; // power of 2
    private static final int CLUSTER_TABLE_MASK = CLUSTER_TABLE_SIZE - 1;

    private static final int MAX_FRESH_RAYCASTS_PER_FRAME = 72;
    private static final int MAX_PARTICLE_RAYCASTS_PER_FRAME = 96;
    private static final long CACHE_TTL_MS = 100L;
    private static final int MAX_DDA_STEPS = 96;

    // Entity occlusion cache (open-addressed primitive table)
    private static final int[] entIds = new int[ENTITY_CACHE_SIZE];
    private static final int[] entGen = new int[ENTITY_CACHE_SIZE];
    private static final long[] entTime = new long[ENTITY_CACHE_SIZE];
    private static final boolean[] entOccluded = new boolean[ENTITY_CACHE_SIZE];

    // BlockEntity occlusion cache
    private static final long[] beKeys = new long[BE_CACHE_SIZE];
    private static final int[] beGen = new int[BE_CACHE_SIZE];
    private static final long[] beTime = new long[BE_CACHE_SIZE];
    private static final boolean[] beOccluded = new boolean[BE_CACHE_SIZE];

    // Quantized 1x1x1 block occlusion cache for particles (zero-alloc across dense particle clouds)
    private static final long[] particleKeys = new long[PARTICLE_CACHE_SIZE];
    private static final int[] particleGen = new int[PARTICLE_CACHE_SIZE];
    private static final long[] particleTime = new long[PARTICLE_CACHE_SIZE];
    private static final boolean[] particleOccluded = new boolean[PARTICLE_CACHE_SIZE];

    // Per-frame spatial cluster counter (O(1) reset via clusterFrameGen++)
    private static final long[] clusterKeys = new long[CLUSTER_TABLE_SIZE];
    private static final int[] clusterGen = new int[CLUSTER_TABLE_SIZE];
    private static final int[] clusterCounts = new int[CLUSTER_TABLE_SIZE];

    // Reusable cursor for DDA stepping (main render thread only)
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();

    private static int cacheGeneration = 1;
    private static int clusterFrameGen = 1;
    private static int freshRaycastsThisFrame = 0;
    private static int freshParticleRaycastsThisFrame = 0;
    private static long frameNowMs = 0L;
    private static boolean cameraInsideSolidBlock = false;

    private static double lastInvalidationCamX = Double.NaN;
    private static double lastInvalidationCamY = Double.NaN;
    private static double lastInvalidationCamZ = Double.NaN;
    private static ClientLevel lastLevel = null;

    private OcclusionCuller() {}

    /**
     * Called once at the beginning of each world render frame from {@code EntityRenderDispatcher.prepare}.
     */
    public static void beginFrame(ClientLevel level, double camX, double camY, double camZ) {
        frameNowMs = System.currentTimeMillis();
        freshRaycastsThisFrame = 0;
        freshParticleRaycastsThisFrame = 0;

        // O(1) reset of per-frame item/XP spatial clusters
        clusterFrameGen++;
        if (clusterFrameGen == Integer.MAX_VALUE) {
            clusterFrameGen = 1;
            java.util.Arrays.fill(clusterGen, 0);
        }

        if (level == null) {
            cameraInsideSolidBlock = false;
            lastLevel = null;
            return;
        }

        // Invalidate occlusion cache on world change or meaningful camera translation
        boolean worldChanged = level != lastLevel;
        double dx = camX - lastInvalidationCamX;
        double dy = camY - lastInvalidationCamY;
        double dz = camZ - lastInvalidationCamZ;
        boolean movedFar = Double.isNaN(lastInvalidationCamX) || (dx * dx + dy * dy + dz * dz) > 0.42;

        if (worldChanged || movedFar) {
            lastLevel = level;
            lastInvalidationCamX = camX;
            lastInvalidationCamY = camY;
            lastInvalidationCamZ = camZ;
            invalidateCache();
        }

        // Never cull anything if the camera itself is inside a solid opaque block (e.g., freecam clipping)
        CURSOR.set(Mth.floor(camX), Mth.floor(camY), Mth.floor(camZ));
        BlockState camState = level.getBlockState(CURSOR);
        cameraInsideSolidBlock = isOpaqueOccluder(camState);
    }

    public static void clearWorld() {
        lastLevel = null;
        cameraInsideSolidBlock = false;
        lastInvalidationCamX = Double.NaN;
        lastInvalidationCamY = Double.NaN;
        lastInvalidationCamZ = Double.NaN;
        invalidateCache();
    }

    public static void invalidateCache() {
        cacheGeneration++;
        if (cacheGeneration == Integer.MAX_VALUE) {
            cacheGeneration = 1;
            java.util.Arrays.fill(entGen, 0);
            java.util.Arrays.fill(beGen, 0);
            java.util.Arrays.fill(particleGen, 0);
        }
    }

    /**
     * Checks whether a world-space particle position is hidden behind solid opaque blocks,
     * caching results per 1x1x1 block cell with a strict per-frame raycast budget.
     */
    public static boolean isPointOccluded(ClientLevel level, double camX, double camY, double camZ,
                                          double px, double py, double pz) {
        if (level == null || cameraInsideSolidBlock) {
            return false;
        }
        int bx = Mth.floor(px);
        int by = Mth.floor(py);
        int bz = Mth.floor(pz);
        long key = BlockPos.asLong(bx, by, bz);
        int slot = mix64(key) & PARTICLE_CACHE_MASK;
        int curGen = cacheGeneration;
        long now = frameNowMs;

        int emptyIdx = -1;
        for (int probe = 0; probe < 4; probe++) {
            int idx = (slot + probe) & PARTICLE_CACHE_MASK;
            if (particleGen[idx] == curGen && particleKeys[idx] == key) {
                if (now - particleTime[idx] <= CACHE_TTL_MS) {
                    return particleOccluded[idx];
                }
                emptyIdx = idx;
                break;
            }
            if (emptyIdx < 0 && particleGen[idx] != curGen) {
                emptyIdx = idx;
            }
        }

        if (freshParticleRaycastsThisFrame >= MAX_PARTICLE_RAYCASTS_PER_FRAME) {
            return false;
        }
        freshParticleRaycastsThisFrame++;

        boolean occluded = isRayBlocked(level, camX, camY, camZ, bx + 0.5, by + 0.5, bz + 0.5);
        int storeIdx = emptyIdx >= 0 ? emptyIdx : slot;
        particleGen[storeIdx] = curGen;
        particleKeys[storeIdx] = key;
        particleTime[storeIdx] = now;
        particleOccluded[storeIdx] = occluded;
        return occluded;
    }

    /**
     * Increments the spatial cell counter for a dropped item or XP orb and returns {@code true}
     * if the cell has already exceeded {@code maxPerCell}.
     */
    public static boolean exceedClusterLimit(double x, double y, double z, boolean isXpOrb, int maxPerCell) {
        if (maxPerCell <= 0) {
            return false;
        }
        // 2x2x2 block spatial cells packed into a single long key
        long cx = (Mth.floor(x) >> 1) & 0x1FFFFFL;
        long cy = (Mth.floor(y) >> 1) & 0x3FFFL;
        long cz = (Mth.floor(z) >> 1) & 0x1FFFFFL;
        long key = (isXpOrb ? (1L << 63) : 0L) | (cx << 35) | (cy << 21) | cz;

        int slot = mix64(key) & CLUSTER_TABLE_MASK;
        int curGen = clusterFrameGen;
        for (int probe = 0; probe < 8; probe++) {
            int idx = (slot + probe) & CLUSTER_TABLE_MASK;
            if (clusterGen[idx] != curGen) {
                clusterGen[idx] = curGen;
                clusterKeys[idx] = key;
                clusterCounts[idx] = 1;
                return false;
            }
            if (clusterKeys[idx] == key) {
                int next = clusterCounts[idx] + 1;
                clusterCounts[idx] = next;
                return next > maxPerCell;
            }
        }
        return false;
    }

    /**
     * Returns {@code true} if the entity is completely hidden behind solid opaque blocks.
     */
    public static boolean isEntityOccluded(ClientLevel level, Entity entity, double camX, double camY, double camZ) {
        if (level == null || entity == null || cameraInsideSolidBlock) {
            return false;
        }
        int id = entity.getId();
        int slot = mix32(id) & ENTITY_CACHE_MASK;
        int curGen = cacheGeneration;
        long now = frameNowMs;

        // Fast cache probe
        int emptyIdx = -1;
        for (int probe = 0; probe < 4; probe++) {
            int idx = (slot + probe) & ENTITY_CACHE_MASK;
            if (entGen[idx] == curGen && entIds[idx] == id) {
                if (now - entTime[idx] <= CACHE_TTL_MS) {
                    return entOccluded[idx];
                }
                emptyIdx = idx;
                break;
            }
            if (emptyIdx < 0 && entGen[idx] != curGen) {
                emptyIdx = idx;
            }
        }

        // Respect per-frame raycast budget; default uncached entities to visible until checked
        if (freshRaycastsThisFrame >= MAX_FRESH_RAYCASTS_PER_FRAME) {
            return false;
        }
        freshRaycastsThisFrame++;

        AABB box = entity.getBoundingBox();
        double pad = 0.18;
        boolean occluded = isBoxOccluded(
                level, camX, camY, camZ,
                box.minX - pad, box.minY - pad, box.minZ - pad,
                box.maxX + pad, box.maxY + pad, box.maxZ + pad
        );

        int storeIdx = emptyIdx >= 0 ? emptyIdx : slot;
        entGen[storeIdx] = curGen;
        entIds[storeIdx] = id;
        entTime[storeIdx] = now;
        entOccluded[storeIdx] = occluded;
        return occluded;
    }

    /**
     * Returns {@code true} if the block entity is completely hidden behind solid opaque blocks.
     */
    public static boolean isBlockEntityOccluded(ClientLevel level, BlockEntity blockEntity, double camX, double camY, double camZ) {
        if (level == null || blockEntity == null || cameraInsideSolidBlock) {
            return false;
        }
        BlockPos pos = blockEntity.getBlockPos();
        long key = pos.asLong();
        int slot = mix64(key) & BE_CACHE_MASK;
        int curGen = cacheGeneration;
        long now = frameNowMs;

        int emptyIdx = -1;
        for (int probe = 0; probe < 4; probe++) {
            int idx = (slot + probe) & BE_CACHE_MASK;
            if (beGen[idx] == curGen && beKeys[idx] == key) {
                if (now - beTime[idx] <= CACHE_TTL_MS) {
                    return beOccluded[idx];
                }
                emptyIdx = idx;
                break;
            }
            if (emptyIdx < 0 && beGen[idx] != curGen) {
                emptyIdx = idx;
            }
        }

        if (freshRaycastsThisFrame >= MAX_FRESH_RAYCASTS_PER_FRAME) {
            return false;
        }
        freshRaycastsThisFrame++;

        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        boolean occluded = isBoxOccluded(
                level, camX, camY, camZ,
                x - 0.05, y - 0.05, z - 0.05,
                x + 1.05, y + 1.05, z + 1.05
        );

        int storeIdx = emptyIdx >= 0 ? emptyIdx : slot;
        beGen[storeIdx] = curGen;
        beKeys[storeIdx] = key;
        beTime[storeIdx] = now;
        beOccluded[storeIdx] = occluded;
        return occluded;
    }

    /**
     * Checks center + 8 bounding-box corners using 3D DDA traversal.
     * Immediately returns {@code false} (visible) as soon as ANY ray has clear line of sight.
     */
    private static boolean isBoxOccluded(ClientLevel level, double camX, double camY, double camZ,
                                         double minX, double minY, double minZ,
                                         double maxX, double maxY, double maxZ) {
        double midX = (minX + maxX) * 0.5;
        double midY = (minY + maxY) * 0.5;
        double midZ = (minZ + maxZ) * 0.5;

        // Check center & top-center first (highest probability of early exit for visible targets)
        if (!isRayBlocked(level, camX, camY, camZ, midX, midY, midZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, midX, maxY, midZ)) return false;

        // Check all 8 AABB corners
        if (!isRayBlocked(level, camX, camY, camZ, minX, maxY, minZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, maxX, maxY, minZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, minX, maxY, maxZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, maxX, maxY, maxZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, minX, minY, minZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, maxX, minY, minZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, minX, minY, maxZ)) return false;
        if (!isRayBlocked(level, camX, camY, camZ, maxX, minY, maxZ)) return false;

        return true;
    }

    /**
     * Fast Amanatides-Woo 3D DDA voxel ray march from camera to target point.
     * Only treats full-cube opaque blocks ({@code canOcclude() && isSolidRender()}) as blockers.
     */
    private static boolean isRayBlocked(ClientLevel level, double x0, double y0, double z0,
                                        double x1, double y1, double z1) {
        int bx = Mth.floor(x0);
        int by = Mth.floor(y0);
        int bz = Mth.floor(z0);

        int endX = Mth.floor(x1);
        int endY = Mth.floor(y1);
        int endZ = Mth.floor(z1);

        if (bx == endX && by == endY && bz == endZ) {
            return false;
        }

        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;

        int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
        int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
        int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;

        double tMaxX = stepX > 0 ? (bx + 1.0 - x0) * tDeltaX : (stepX < 0 ? (x0 - bx) * tDeltaX : Double.POSITIVE_INFINITY);
        double tMaxY = stepY > 0 ? (by + 1.0 - y0) * tDeltaY : (stepY < 0 ? (y0 - by) * tDeltaY : Double.POSITIVE_INFINITY);
        double tMaxZ = stepZ > 0 ? (bz + 1.0 - z0) * tDeltaZ : (stepZ < 0 ? (z0 - bz) * tDeltaZ : Double.POSITIVE_INFINITY);

        BlockPos.MutableBlockPos pos = CURSOR;
        for (int step = 0; step < MAX_DDA_STEPS; step++) {
            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    bx += stepX;
                    tMaxX += tDeltaX;
                } else {
                    bz += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    by += stepY;
                    tMaxY += tDeltaY;
                } else {
                    bz += stepZ;
                    tMaxZ += tDeltaZ;
                }
            }

            if (bx == endX && by == endY && bz == endZ) {
                return false;
            }

            // World height guard — rays through sky/void are never blocked
            if (by < level.getMinY() || by >= level.getMaxY()) {
                continue;
            }

            pos.set(bx, by, bz);
            BlockState state = level.getBlockState(pos);
            if (isOpaqueOccluder(state)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isOpaqueOccluder(BlockState state) {
        return state != null && !state.isAir() && state.canOcclude() && state.isSolidRender();
    }

    private static int mix32(int x) {
        x = ((x >>> 16) ^ x) * 0x45d9f3b;
        x = ((x >>> 16) ^ x) * 0x45d9f3b;
        return (x >>> 16) ^ x;
    }

    private static int mix64(long z) {
        z = (z ^ (z >>> 33)) * 0xff51afd7ed558ccdL;
        z = (z ^ (z >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return (int) (z ^ (z >>> 33));
    }
}

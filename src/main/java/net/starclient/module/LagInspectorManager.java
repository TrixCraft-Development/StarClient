package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.starclient.gui.LagInspectorScreen;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Scans loaded chunks, Entities, and Block Entities to pinpoint FPS/lag hotspots
 * ("Lag Inspector" WORLD module) and controls 3D hotspot visualization.
 */
public final class LagInspectorManager {

    public enum HighlightMode {
        NONE,
        TOP_CHUNKS,
        SINGLE_CHUNK,
        ENTITY_TYPE,
        BLOCK_ENTITY_TYPE
    }

    public record TypeStat(String typeName, int count, int hottestCx, int hottestCz, int hottestCount) {
    }

    public record ChunkHotspot(
            int cx,
            int cz,
            int entityCount,
            int blockEntityCount,
            int score,
            String topCause,
            double focusY
    ) {
        public int centerX() {
            return (cx << 4) + 8;
        }

        public int centerZ() {
            return (cz << 4) + 8;
        }
    }

    public record ScanSnapshot(
            int totalEntities,
            int totalBlockEntities,
            int scannedChunks,
            List<ChunkHotspot> hotChunks,
            List<TypeStat> entityStats,
            List<TypeStat> blockEntityStats,
            long scannedAtMs
    ) {
        public static final ScanSnapshot EMPTY = new ScanSnapshot(0, 0, 0, List.of(), List.of(), List.of(), 0L);
    }

    private static Module module;
    private static ScanSnapshot latest = ScanSnapshot.EMPTY;

    // 3D Highlight State
    private static HighlightMode highlightMode = HighlightMode.NONE;
    private static int focusCx, focusCz;
    private static String focusTypeName = "";

    private LagInspectorManager() {
    }

    public static void setModule(Module mod) {
        module = mod;
    }

    public static Module getModule() {
        return module;
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    public static ScanSnapshot getLatest() {
        return latest;
    }

    public static HighlightMode getHighlightMode() {
        return highlightMode;
    }

    public static int getFocusCx() {
        return focusCx;
    }

    public static int getFocusCz() {
        return focusCz;
    }

    public static String getFocusTypeName() {
        return focusTypeName;
    }

    public static void setHighlightTopChunks() {
        highlightMode = HighlightMode.TOP_CHUNKS;
        focusTypeName = "";
    }

    public static void setHighlightSingleChunk(int cx, int cz) {
        highlightMode = HighlightMode.SINGLE_CHUNK;
        focusCx = cx;
        focusCz = cz;
        focusTypeName = "";
    }

    public static void setHighlightEntityType(String typeName) {
        highlightMode = HighlightMode.ENTITY_TYPE;
        focusTypeName = typeName != null ? typeName : "";
    }

    public static void setHighlightBlockEntityType(String typeName) {
        highlightMode = HighlightMode.BLOCK_ENTITY_TYPE;
        focusTypeName = typeName != null ? typeName : "";
    }

    public static void clearHighlight() {
        highlightMode = HighlightMode.NONE;
        focusTypeName = "";
    }

    public static void onClientTick(Minecraft client) {
        if (module == null) return;
        if (module.getSetting("Open Lag Inspector") instanceof BooleanSetting openBtn && openBtn.getValue()) {
            openBtn.setValue(false);
            if (client != null && client.level != null && client.player != null) {
                scanNow(client);
                client.gui.setScreen(new LagInspectorScreen(null));
            }
        }
        if (module.getSetting("Clear 3D Highlight") instanceof BooleanSetting clearBtn && clearBtn.getValue()) {
            clearBtn.setValue(false);
            clearHighlight();
        }
    }

    private static final class ChunkAccum {
        final int cx, cz;
        int entities;
        int blockEntities;
        int score;
        double sumY;
        int countY;
        final Map<String, Integer> causes = new HashMap<>();

        ChunkAccum(int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
        }

        void addCause(String name, int weight, double y) {
            causes.merge(name, 1, Integer::sum);
            score += weight;
            sumY += y;
            countY++;
        }

        String topCauseText() {
            String bestName = "";
            int bestCount = 0;
            for (Map.Entry<String, Integer> e : causes.entrySet()) {
                if (e.getValue() > bestCount) {
                    bestCount = e.getValue();
                    bestName = e.getKey();
                }
            }
            return bestCount > 0 ? (bestCount + "× " + bestName) : "Mixed";
        }
    }

    public static ScanSnapshot scanNow(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            latest = ScanSnapshot.EMPTY;
            return latest;
        }

        Level level = client.level;
        int range = (int) Math.round(getNum("Scan Range", 96.0));
        int chunkRadius = Math.clamp((range >> 4) + 1, 2, 16);
        int pcx = client.player.chunkPosition().x();
        int pcz = client.player.chunkPosition().z();
        double rangeSq = (double) range * range;

        Map<Long, ChunkAccum> chunkMap = new HashMap<>();
        Map<String, Integer> entTotalByType = new HashMap<>();
        Map<String, Map<Long, Integer>> entPerChunkByType = new HashMap<>();
        Map<String, Integer> beTotalByType = new HashMap<>();
        Map<String, Map<Long, Integer>> bePerChunkByType = new HashMap<>();

        int totalEnts = 0;
        int totalBes = 0;
        int scannedChunks = 0;

        // 1. Scan loaded Entities
        for (Entity e : client.level.entitiesForRendering()) {
            if (e == null || e == client.player) continue;
            if (client.player.distanceToSqr(e) > rangeSq) continue;

            totalEnts++;
            String typeName = e instanceof ItemEntity ? "Dropped Item" : e.getType().getDescription().getString();
            int cx = e.chunkPosition().x();
            int cz = e.chunkPosition().z();
            long cKey = packChunk(cx, cz);

            entTotalByType.merge(typeName, 1, Integer::sum);
            entPerChunkByType.computeIfAbsent(typeName, k -> new HashMap<>()).merge(cKey, 1, Integer::sum);

            ChunkAccum acc = chunkMap.computeIfAbsent(cKey, k -> new ChunkAccum(cx, cz));
            acc.entities++;
            int weight = e instanceof ItemEntity ? 2 : 3;
            acc.addCause(typeName, weight, e.getY());
        }

        // 2. Scan Block Entities across loaded chunks
        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                int cx = pcx + dx;
                int cz = pcz + dz;
                if (!level.hasChunk(cx, cz)) continue;
                scannedChunks++;

                LevelChunk chunk = level.getChunk(cx, cz);
                Map<BlockPos, BlockEntity> bes = chunk.getBlockEntities();
                if (bes.isEmpty()) continue;

                long cKey = packChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : bes.entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (client.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq) {
                        continue;
                    }
                    totalBes++;
                    BlockEntity be = entry.getValue();
                    String typeName = level.getBlockState(pos).getBlock().getName().getString();
                    beTotalByType.merge(typeName, 1, Integer::sum);
                    bePerChunkByType.computeIfAbsent(typeName, k -> new HashMap<>()).merge(cKey, 1, Integer::sum);

                    ChunkAccum acc = chunkMap.computeIfAbsent(cKey, k -> new ChunkAccum(cx, cz));
                    acc.blockEntities++;
                    int weight = (be instanceof HopperBlockEntity) ? 2 : 1;
                    acc.addCause(typeName, weight, pos.getY() + 0.5);
                }
            }
        }

        List<ChunkHotspot> hotChunks = new ArrayList<>(chunkMap.size());
        for (ChunkAccum acc : chunkMap.values()) {
            double fy = acc.countY > 0 ? (acc.sumY / acc.countY) : client.player.getY();
            hotChunks.add(new ChunkHotspot(
                    acc.cx, acc.cz, acc.entities, acc.blockEntities, acc.score, acc.topCauseText(), fy));
        }
        hotChunks.sort(Comparator.comparingInt(ChunkHotspot::score).reversed());

        List<TypeStat> entityStats = buildTypeStats(entTotalByType, entPerChunkByType);
        List<TypeStat> beStats = buildTypeStats(beTotalByType, bePerChunkByType);

        latest = new ScanSnapshot(
                totalEnts,
                totalBes,
                scannedChunks,
                hotChunks,
                entityStats,
                beStats,
                System.currentTimeMillis()
        );
        return latest;
    }

    private static List<TypeStat> buildTypeStats(Map<String, Integer> totals, Map<String, Map<Long, Integer>> perChunk) {
        List<TypeStat> list = new ArrayList<>(totals.size());
        for (Map.Entry<String, Integer> e : totals.entrySet()) {
            String type = e.getKey();
            int total = e.getValue();
            int bestCx = 0, bestCz = 0, bestCount = 0;
            Map<Long, Integer> chunks = perChunk.get(type);
            if (chunks != null) {
                for (Map.Entry<Long, Integer> ce : chunks.entrySet()) {
                    if (ce.getValue() > bestCount) {
                        bestCount = ce.getValue();
                        bestCx = (int) (ce.getKey() >> 32);
                        bestCz = (int) (long) ce.getKey();
                    }
                }
            }
            list.add(new TypeStat(type, total, bestCx, bestCz, bestCount));
        }
        list.sort(Comparator.comparingInt(TypeStat::count).reversed());
        return list;
    }

    private static long packChunk(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    public static boolean getBool(String name, boolean def) {
        if (module == null) return def;
        Setting<?> s = module.getSetting(name);
        return s instanceof BooleanSetting bs ? bs.getValue() : def;
    }

    public static double getNum(String name, double def) {
        if (module == null) return def;
        Setting<?> s = module.getSetting(name);
        return s instanceof NumberSetting ns ? ns.getValue() : def;
    }
}

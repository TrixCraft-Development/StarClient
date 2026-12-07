package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.starclient.StarClient;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * Persists Singleplayer world metadata (collapsible folders, pins, custom notes, and seed bookmarks)
 * in config/starclient/world_meta.json and asynchronously inspects disk size &amp; seed per world.
 */
public final class WorldMetadataManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path META_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("starclient")
            .resolve("world_meta.json");

    public static final class FolderEntry {
        public String id = "";
        public String name = "Worlds";
        public boolean collapsed = false;
        public int colorRgb = 0xFF38BDF8;
    }

    public static final class WorldMeta {
        public String levelId = "";
        public String note = "";
        public String folderId = "";
        public boolean pinned = false;
    }

    public static final class SeedBookmark {
        public String id = "";
        public String name = "";
        public String seed = "";
        public String note = "";
    }

    public static final class WorldInspectResult {
        public final long diskBytes;
        public final String formattedSize;
        public final boolean hasSeed;
        public final long seed;
        public final String seedText;

        public WorldInspectResult(long diskBytes, String formattedSize, boolean hasSeed, long seed) {
            this.diskBytes = diskBytes;
            this.formattedSize = formattedSize;
            this.hasSeed = hasSeed;
            this.seed = seed;
            this.seedText = hasSeed ? Long.toString(seed) : "";
        }
    }

    private static final class StoreData {
        List<FolderEntry> folders = new ArrayList<>();
        Map<String, WorldMeta> worlds = new LinkedHashMap<>();
        List<SeedBookmark> seedBookmarks = new ArrayList<>();
    }

    private static StoreData data = new StoreData();
    private static boolean loaded = false;
    private static boolean dirty = false;

    private static final ConcurrentHashMap<String, WorldInspectResult> INSPECT_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final ExecutorService INSPECT_EXECUTOR = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Star-WorldInspector");
        t.setDaemon(true);
        return t;
    });

    private WorldMetadataManager() {}

    public static String normalizeId(String levelId) {
        return levelId == null ? "" : levelId.trim().toLowerCase(Locale.ROOT);
    }

    public static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!Files.exists(META_FILE)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(META_FILE, StandardCharsets.UTF_8)) {
            StoreData parsed = GSON.fromJson(reader, StoreData.class);
            if (parsed != null) {
                if (parsed.folders == null) parsed.folders = new ArrayList<>();
                if (parsed.worlds == null) parsed.worlds = new LinkedHashMap<>();
                if (parsed.seedBookmarks == null) parsed.seedBookmarks = new ArrayList<>();
                for (WorldMeta wm : parsed.worlds.values()) {
                    if (wm.levelId == null) wm.levelId = "";
                    if (wm.note == null) wm.note = "";
                    if (wm.folderId == null) wm.folderId = "";
                }
                for (SeedBookmark sb : parsed.seedBookmarks) {
                    if (sb.id == null) sb.id = UUID.randomUUID().toString().substring(0, 8);
                    if (sb.name == null) sb.name = "Bookmark";
                    if (sb.seed == null) sb.seed = "";
                    if (sb.note == null) sb.note = "";
                }
                data = parsed;
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed to load world_meta.json", e);
        }
    }

    public static synchronized void save() {
        ensureLoaded();
        if (!dirty) {
            return;
        }
        writeStore();
    }

    public static synchronized void saveSync() {
        if (!loaded) {
            return;
        }
        if (dirty || Files.exists(META_FILE)) {
            writeStore();
        }
    }

    private static void writeStore() {
        try {
            Files.createDirectories(META_FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(META_FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            dirty = false;
        } catch (IOException e) {
            StarClient.LOGGER.warn("Failed to save world_meta.json", e);
        }
    }

    public static synchronized WorldMeta getMeta(String levelId) {
        ensureLoaded();
        String key = normalizeId(levelId);
        return key.isEmpty() ? null : data.worlds.get(key);
    }

    public static synchronized WorldMeta getOrCreateMeta(String levelId) {
        ensureLoaded();
        String key = normalizeId(levelId);
        WorldMeta meta = data.worlds.get(key);
        if (meta == null) {
            meta = new WorldMeta();
            meta.levelId = levelId != null ? levelId.trim() : "";
            if (!key.isEmpty()) {
                data.worlds.put(key, meta);
            }
        } else if ((meta.levelId == null || meta.levelId.isEmpty()) && levelId != null) {
            meta.levelId = levelId.trim();
        }
        return meta;
    }

    public static synchronized List<FolderEntry> getFolders() {
        ensureLoaded();
        return new ArrayList<>(data.folders);
    }

    public static synchronized FolderEntry getFolder(String folderId) {
        ensureLoaded();
        if (folderId == null || folderId.isEmpty()) return null;
        for (FolderEntry f : data.folders) {
            if (folderId.equals(f.id)) return f;
        }
        return null;
    }

    public static synchronized FolderEntry createFolder(String name, int colorRgb) {
        ensureLoaded();
        String cleanName = (name == null || name.trim().isEmpty()) ? "New Folder" : name.trim();
        for (FolderEntry existing : data.folders) {
            if (existing.name.equalsIgnoreCase(cleanName)) {
                return existing;
            }
        }
        FolderEntry entry = new FolderEntry();
        entry.id = UUID.randomUUID().toString().substring(0, 8);
        entry.name = cleanName;
        entry.collapsed = false;
        entry.colorRgb = colorRgb;
        data.folders.add(entry);
        dirty = true;
        save();
        return entry;
    }

    public static synchronized void renameFolder(String folderId, String newName) {
        ensureLoaded();
        FolderEntry entry = getFolder(folderId);
        if (entry != null && newName != null && !newName.trim().isEmpty()) {
            entry.name = newName.trim();
            dirty = true;
            save();
        }
    }

    public static synchronized void deleteFolder(String folderId) {
        ensureLoaded();
        if (folderId == null || folderId.isEmpty()) return;
        data.folders.removeIf(f -> folderId.equals(f.id));
        for (WorldMeta wm : data.worlds.values()) {
            if (folderId.equals(wm.folderId)) {
                wm.folderId = "";
            }
        }
        dirty = true;
        save();
    }

    public static synchronized void toggleFolderCollapsed(String folderId) {
        ensureLoaded();
        FolderEntry entry = getFolder(folderId);
        if (entry != null) {
            entry.collapsed = !entry.collapsed;
            dirty = true;
            save();
        }
    }

    public static synchronized void setWorldNote(String levelId, String note) {
        if (levelId == null || levelId.trim().isEmpty()) return;
        ensureLoaded();
        WorldMeta meta = getOrCreateMeta(levelId);
        meta.note = note == null ? "" : note.trim();
        dirty = true;
        save();
    }

    public static synchronized void setWorldFolder(String levelId, String folderId) {
        if (levelId == null || levelId.trim().isEmpty()) return;
        ensureLoaded();
        WorldMeta meta = getOrCreateMeta(levelId);
        meta.folderId = folderId == null ? "" : folderId;
        dirty = true;
        save();
    }

    public static synchronized boolean isPinned(String levelId) {
        WorldMeta meta = getMeta(levelId);
        return meta != null && meta.pinned;
    }

    public static synchronized void togglePinned(String levelId) {
        if (levelId == null || levelId.trim().isEmpty()) return;
        ensureLoaded();
        WorldMeta meta = getOrCreateMeta(levelId);
        meta.pinned = !meta.pinned;
        dirty = true;
        save();
    }

    public static synchronized void setPinned(String levelId, boolean pinned) {
        if (levelId == null || levelId.trim().isEmpty()) return;
        ensureLoaded();
        WorldMeta meta = getOrCreateMeta(levelId);
        meta.pinned = pinned;
        dirty = true;
        save();
    }

    public static synchronized void removeWorldMeta(String levelId) {
        ensureLoaded();
        String key = normalizeId(levelId);
        if (!key.isEmpty() && data.worlds.remove(key) != null) {
            dirty = true;
            save();
        }
        invalidateInspect(levelId);
    }

    public static synchronized List<SeedBookmark> getSeedBookmarks() {
        ensureLoaded();
        return new ArrayList<>(data.seedBookmarks);
    }

    public static synchronized SeedBookmark addSeedBookmark(String name, String seed, String note) {
        ensureLoaded();
        String cleanSeed = seed == null ? "" : seed.trim();
        if (cleanSeed.isEmpty()) return null;
        String cleanName = (name == null || name.trim().isEmpty()) ? ("Seed " + cleanSeed) : name.trim();
        SeedBookmark sb = new SeedBookmark();
        sb.id = UUID.randomUUID().toString().substring(0, 8);
        sb.name = cleanName;
        sb.seed = cleanSeed;
        sb.note = note == null ? "" : note.trim();
        data.seedBookmarks.add(sb);
        dirty = true;
        save();
        return sb;
    }

    public static synchronized void removeSeedBookmark(String bookmarkId) {
        ensureLoaded();
        if (bookmarkId == null || bookmarkId.isEmpty()) return;
        if (data.seedBookmarks.removeIf(b -> bookmarkId.equals(b.id))) {
            dirty = true;
            save();
        }
    }

    public static WorldInspectResult getCachedInspect(String levelId, long lastPlayed) {
        if (levelId == null) return null;
        return INSPECT_CACHE.get(cacheKey(levelId, lastPlayed));
    }

    public static void invalidateInspect(String levelId) {
        if (levelId == null) return;
        String prefix = normalizeId(levelId) + ":";
        INSPECT_CACHE.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static void requestInspect(Path worldDir, String levelId, long lastPlayed) {
        if (worldDir == null || levelId == null) return;
        String key = cacheKey(levelId, lastPlayed);
        if (INSPECT_CACHE.containsKey(key) || !IN_FLIGHT.add(key)) {
            return;
        }
        INSPECT_EXECUTOR.execute(() -> {
            try {
                long bytes = computeDirBytes(worldDir);
                Optional<Long> seedOpt = readWorldSeed(worldDir.resolve("level.dat"));
                boolean hasSeed = seedOpt.isPresent();
                long seed = seedOpt.orElse(0L);
                INSPECT_CACHE.put(key, new WorldInspectResult(bytes, formatSize(bytes), hasSeed, seed));
            } catch (Throwable ignored) {
                INSPECT_CACHE.put(key, new WorldInspectResult(0L, "—", false, 0L));
            } finally {
                IN_FLIGHT.remove(key);
            }
        });
    }

    private static String cacheKey(String levelId, long lastPlayed) {
        return normalizeId(levelId) + ":" + lastPlayed;
    }

    private static long computeDirBytes(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return 0L;
        }
        long total = 0L;
        try (Stream<Path> walk = Files.walk(dir)) {
            var it = walk.iterator();
            while (it.hasNext()) {
                Path p = it.next();
                try {
                    if (Files.isRegularFile(p)) {
                        total += Files.size(p);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return total;
    }

    public static Optional<Long> readWorldSeed(Path levelDat) {
        if (levelDat == null || !Files.isRegularFile(levelDat)) {
            return Optional.empty();
        }
        try {
            CompoundTag root = NbtIo.readCompressed(levelDat, NbtAccounter.unlimitedHeap());
            CompoundTag dataTag = root.getCompound("Data").orElse(root);
            Optional<CompoundTag> worldGenOpt = dataTag.getCompound("WorldGenSettings");
            if (worldGenOpt.isPresent()) {
                Optional<Long> s = worldGenOpt.get().getLong("seed");
                if (s.isPresent()) {
                    return s;
                }
            }
            return dataTag.getLong("RandomSeed");
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    public static String formatSize(long bytes) {
        if (bytes <= 0L) return "0 KB";
        if (bytes < 1024L * 1024L) {
            return Math.max(1L, bytes / 1024L) + " KB";
        }
        double mb = bytes / (1024.0 * 1024.0);
        if (mb < 1024.0) {
            return mb >= 100.0
                    ? String.format(Locale.US, "%.0f MB", mb)
                    : String.format(Locale.US, "%.1f MB", mb);
        }
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }
}

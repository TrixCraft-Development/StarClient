package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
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
import java.util.UUID;

/**
 * Persists extended multiplayer metadata (folders, pins, notes, last played server,
 * per-server rejoin commands, and recent ping samples) in config/starclient/server_meta.json,
 * while keeping Minecraft's native servers.dat cleanly separated and untouched.
 */
public final class ServerMetadataManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path META_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("starclient")
            .resolve("server_meta.json");
    private static final int MAX_PING_SAMPLES = 12;

    public static final class FolderEntry {
        public String id = "";
        public String name = "Servers";
        public boolean collapsed = false;
        public int colorRgb = 0xFF38BDF8;
    }

    public static final class ServerMeta {
        public String ip = "";
        public String note = "";
        public String folderId = "";
        public boolean pinned = false;
        public String rejoinCommand = "";
        public long lastPlayedEpochMs = 0L;
        public List<Integer> recentPings = new ArrayList<>();
    }

    private static final class StoreData {
        String lastPlayedIp = "";
        long lastPlayedEpochMs = 0L;
        List<FolderEntry> folders = new ArrayList<>();
        Map<String, ServerMeta> servers = new LinkedHashMap<>();
    }

    private static StoreData data = new StoreData();
    private static boolean loaded = false;
    private static boolean dirty = false;

    private ServerMetadataManager() {}

    public static String normalizeIp(String ip) {
        if (ip == null) {
            return "";
        }
        return ip.trim().toLowerCase(Locale.ROOT);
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
                if (parsed.folders == null) {
                    parsed.folders = new ArrayList<>();
                }
                if (parsed.servers == null) {
                    parsed.servers = new LinkedHashMap<>();
                }
                if (parsed.lastPlayedIp == null) {
                    parsed.lastPlayedIp = "";
                }
                for (ServerMeta meta : parsed.servers.values()) {
                    if (meta.recentPings == null) {
                        meta.recentPings = new ArrayList<>();
                    }
                    if (meta.note == null) {
                        meta.note = "";
                    }
                    if (meta.folderId == null) {
                        meta.folderId = "";
                    }
                    if (meta.rejoinCommand == null) {
                        meta.rejoinCommand = "";
                    }
                }
                data = parsed;
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed to load server_meta.json", e);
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
            StarClient.LOGGER.warn("Failed to save server_meta.json", e);
        }
    }

    public static synchronized String getLastPlayedIp() {
        ensureLoaded();
        return data.lastPlayedIp != null ? data.lastPlayedIp : "";
    }

    public static synchronized long getLastPlayedEpochMs() {
        ensureLoaded();
        return data.lastPlayedEpochMs;
    }

    public static synchronized ServerMeta getMeta(String ip) {
        ensureLoaded();
        String key = normalizeIp(ip);
        if (key.isEmpty()) {
            return null;
        }
        return data.servers.get(key);
    }

    public static synchronized ServerMeta getOrCreateMeta(String ip) {
        ensureLoaded();
        String key = normalizeIp(ip);
        ServerMeta meta = data.servers.get(key);
        if (meta == null) {
            meta = new ServerMeta();
            meta.ip = ip != null ? ip.trim() : "";
            if (!key.isEmpty()) {
                data.servers.put(key, meta);
            }
        } else if ((meta.ip == null || meta.ip.isEmpty()) && ip != null) {
            meta.ip = ip.trim();
        }
        return meta;
    }

    public static synchronized void recordServerJoined(String ip) {
        if (ip == null || ip.trim().isEmpty()) {
            return;
        }
        ensureLoaded();
        long now = System.currentTimeMillis();
        data.lastPlayedIp = ip.trim();
        data.lastPlayedEpochMs = now;
        ServerMeta meta = getOrCreateMeta(ip);
        meta.lastPlayedEpochMs = now;
        dirty = true;
        save();
    }

    public static synchronized void recordPingSample(String ip, int pingMs) {
        if (ip == null || ip.trim().isEmpty() || pingMs <= 0) {
            return;
        }
        ensureLoaded();
        ServerMeta meta = getOrCreateMeta(ip);
        meta.recentPings.add(pingMs);
        while (meta.recentPings.size() > MAX_PING_SAMPLES) {
            meta.recentPings.remove(0);
        }
        dirty = true;
    }

    public static synchronized List<FolderEntry> getFolders() {
        ensureLoaded();
        return new ArrayList<>(data.folders);
    }

    public static synchronized FolderEntry getFolder(String folderId) {
        ensureLoaded();
        if (folderId == null || folderId.isEmpty()) {
            return null;
        }
        for (FolderEntry entry : data.folders) {
            if (folderId.equals(entry.id)) {
                return entry;
            }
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
        if (folderId == null || folderId.isEmpty()) {
            return;
        }
        data.folders.removeIf(f -> folderId.equals(f.id));
        for (ServerMeta meta : data.servers.values()) {
            if (folderId.equals(meta.folderId)) {
                meta.folderId = "";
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

    public static synchronized boolean isFolderCollapsed(String folderId) {
        FolderEntry entry = getFolder(folderId);
        return entry != null && entry.collapsed;
    }

    public static synchronized void setServerNote(String ip, String note) {
        ensureLoaded();
        ServerMeta meta = getOrCreateMeta(ip);
        meta.note = note == null ? "" : note.trim();
        dirty = true;
        save();
    }

    public static synchronized void setServerFolder(String ip, String folderId) {
        ensureLoaded();
        ServerMeta meta = getOrCreateMeta(ip);
        meta.folderId = folderId == null ? "" : folderId;
        dirty = true;
        save();
    }

    public static synchronized boolean isPinned(String ip) {
        ServerMeta meta = getMeta(ip);
        return meta != null && meta.pinned;
    }

    public static synchronized void togglePinned(String ip) {
        ensureLoaded();
        ServerMeta meta = getOrCreateMeta(ip);
        meta.pinned = !meta.pinned;
        dirty = true;
        save();
    }

    public static synchronized String getRejoinCommand(String ip) {
        ServerMeta meta = getMeta(ip);
        return meta != null && meta.rejoinCommand != null ? meta.rejoinCommand : "";
    }

    public static synchronized void setRejoinCommand(String ip, String command) {
        ensureLoaded();
        ServerMeta meta = getOrCreateMeta(ip);
        meta.rejoinCommand = command == null ? "" : command.trim();
        dirty = true;
        save();
    }
}

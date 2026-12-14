package net.starclient.rank;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.starclient.StarClient;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RankManager {
    private static final String RANKS_RESOURCE_PATH = "assets/" + StarClient.MOD_ID + "/ranks.json";

    private final Map<String, Rank> ranksByUuid = new ConcurrentHashMap<>();
    private final Map<String, Rank> ranksByName = new ConcurrentHashMap<>();

    // Cached local rank so Module.canUse() does zero UUID/String allocations in hot tick/render loops
    private volatile Rank cachedSelfRank = null;
    private volatile UUID cachedUserUuid = null;
    private volatile String cachedUserName = null;
    private volatile UUID cachedPlayerUuid = null;
    private volatile String cachedPlayerName = null;
    private volatile boolean loaded = false;

    public RankManager() {
        this(false);
    }

    public RankManager(boolean deferLoad) {
        if (!deferLoad) {
            loadRanks();
        }
    }

    public void ensureLoaded() {
        if (!loaded) {
            loadRanks();
        }
    }

    public final synchronized void loadRanks() {
        ranksByUuid.clear();
        ranksByName.clear();

        try (InputStream stream = openResourceStream()) {
            if (stream == null) {
                StarClient.LOGGER.warn("Could not find shipped ranks config at {}", RANKS_RESOURCE_PATH);
                return;
            }
            JsonElement parsed = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            mergeRankJson(root);

            StarClient.LOGGER.info("Loaded {} UUID rank(s) and {} username rank(s) from {}",
                    ranksByUuid.size(), ranksByName.size(), RANKS_RESOURCE_PATH);
        } catch (Exception e) {
            StarClient.LOGGER.error("Failed to load shipped ranks config from {}", RANKS_RESOURCE_PATH, e);
        } finally {
            loaded = true;
            invalidateSelfRankCache();
        }
    }

    public void invalidateSelfRankCache() {
        cachedSelfRank = null;
    }

    /**
     * Thread-safely merges remote ranks returned by {@code GET /api/ranks} from the Star Client Website.
     * Existing higher ranks from shipped {@code ranks.json} are always preserved.
     */
    public void mergeRemoteRanks(JsonObject root) {
        if (root == null) {
            return;
        }
        mergeRankJson(root);
        invalidateSelfRankCache();
    }

    /**
     * Applies a remote rank synced for a specific player UUID/username.
     *
     * @return {@code true} if the player's effective rank increased.
     */
    public boolean applyRemotePlayerRank(String uuid, String username, String rankName) {
        Rank rank = Rank.fromString(rankName);
        if (rank == null || rank == Rank.USER) {
            return false;
        }
        UUID parsedUuid = parseUuidSafe(uuid);
        Rank previous = getAccountRank(parsedUuid, username);
        if (uuid != null && !uuid.isBlank()) {
            registerIdentifier(uuid, rank);
        }
        if (username != null && !username.isBlank()) {
            registerIdentifier(username, rank);
        }
        invalidateSelfRankCache();
        return rank.ordinal() > previous.ordinal();
    }

    private void mergeRankJson(JsonObject root) {
        // Format 1: "ranks": { "OWNER": ["uuidOrName", ...], "ADMIN": [...], ... }
        if (root.has("ranks") && root.get("ranks").isJsonObject()) {
            JsonObject ranksObj = root.getAsJsonObject("ranks");
            for (Map.Entry<String, JsonElement> entry : ranksObj.entrySet()) {
                Rank rank = Rank.fromString(entry.getKey());
                if (rank == null || !entry.getValue().isJsonArray()) {
                    continue;
                }
                JsonArray array = entry.getValue().getAsJsonArray();
                for (JsonElement element : array) {
                    registerConfigEntry(element, rank);
                }
            }
        }

        // Format 2: "players": { "uuidOrName": "OWNER", ... }
        if (root.has("players") && root.get("players").isJsonObject()) {
            JsonObject playersObj = root.getAsJsonObject("players");
            for (Map.Entry<String, JsonElement> entry : playersObj.entrySet()) {
                if (!entry.getValue().isJsonPrimitive()) {
                    continue;
                }
                Rank rank = Rank.fromString(entry.getValue().getAsString());
                if (rank != null) {
                    registerIdentifier(entry.getKey(), rank);
                }
            }
        }
    }

    private static UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            String hex = raw.replace("-", "").trim();
            if (hex.length() == 32) {
                String dashed = hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-"
                        + hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20);
                return UUID.fromString(dashed);
            }
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void registerConfigEntry(JsonElement element, Rank rank) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            registerIdentifier(element.getAsString(), rank);
        } else if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("uuid") && obj.get("uuid").isJsonPrimitive()) {
                registerIdentifier(obj.get("uuid").getAsString(), rank);
            }
            if (obj.has("name") && obj.get("name").isJsonPrimitive()) {
                registerIdentifier(obj.get("name").getAsString(), rank);
            }
        }
    }

    private void registerIdentifier(String rawIdentifier, Rank rank) {
        if (rawIdentifier == null) {
            return;
        }
        String trimmed = rawIdentifier.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        if (looksLikeUuid(trimmed)) {
            String normalizedUuid = normalizeUuid(trimmed);
            ranksByUuid.merge(normalizedUuid, rank, (oldRank, newRank) ->
                    newRank.ordinal() >= oldRank.ordinal() ? newRank : oldRank);
        } else {
            String normalizedName = trimmed.toLowerCase(Locale.ROOT);
            ranksByName.merge(normalizedName, rank, (oldRank, newRank) ->
                    newRank.ordinal() >= oldRank.ordinal() ? newRank : oldRank);
        }
    }

    /**
     * Returns the explicitly configured rank for the given UUID or username from {@code ranks.json},
     * or {@code null} if the player is not listed.
     */
    public Rank getConfiguredRank(UUID uuid, String username) {
        ensureLoaded();
        Rank byUuid = null;
        if (uuid != null) {
            byUuid = ranksByUuid.get(normalizeUuid(uuid.toString()));
        }
        Rank byName = null;
        if (username != null && !username.isBlank()) {
            byName = ranksByName.get(username.trim().toLowerCase(Locale.ROOT));
        }
        if (byUuid != null && byName != null) {
            return byUuid.ordinal() >= byName.ordinal() ? byUuid : byName;
        }
        return byUuid != null ? byUuid : byName;
    }

    /**
     * Resolves the rank of the local client user. Defaults to {@link Rank#USER} if not listed in {@code ranks.json}.
     */
    public Rank getSelfRank() {
        Minecraft client = Minecraft.getInstance();
        User user = client.getUser();
        UUID uId = user != null ? user.getProfileId() : null;
        String uName = user != null ? user.getName() : null;
        UUID pId = client.player != null ? client.player.getUUID() : null;
        String pName = client.player != null ? client.player.getGameProfile().name() : null;

        Rank cached = cachedSelfRank;
        if (cached != null
                && Objects.equals(uId, cachedUserUuid)
                && Objects.equals(uName, cachedUserName)
                && Objects.equals(pId, cachedPlayerUuid)
                && Objects.equals(pName, cachedPlayerName)) {
            return cached;
        }

        Rank best = uId != null || uName != null ? maxRank(null, getConfiguredRank(uId, uName)) : null;
        if (pId != null || pName != null) {
            best = maxRank(best, getConfiguredRank(pId, pName));
        }
        Rank resolved = best != null ? best : Rank.USER;
        cachedUserUuid = uId;
        cachedUserName = uName;
        cachedPlayerUuid = pId;
        cachedPlayerName = pName;
        cachedSelfRank = resolved;
        return resolved;
    }

    /**
     * Returns the rank to display in Tab list / Nametag for a player:
     * <ul>
     *   <li>For the local player ({@code isSelf == true}), always returns their rank (at least {@link Rank#USER}).</li>
     *   <li>For other players, returns their configured rank if they are listed in {@code ranks.json}, or {@code null} otherwise.</li>
     * </ul>
     */
    public Rank getDisplayRank(UUID uuid, String username, boolean isSelf) {
        Rank configured = getConfiguredRank(uuid, username);
        if (configured != null) {
            return isSelf ? maxRank(configured, getSelfRank()) : configured;
        }
        return isSelf ? getSelfRank() : null;
    }

    /**
     * Resolves the rank of a specific account by its UUID/username, defaulting to {@link Rank#USER}
     * without falling back to the currently active client user's rank.
     */
    public Rank getAccountRank(UUID uuid, String username) {
        Rank configured = getConfiguredRank(uuid, username);
        return configured != null ? configured : Rank.USER;
    }

    /** Checks whether the local player has sufficient rank to use a feature requiring {@code requiredRank}. */
    public boolean hasAccess(Rank requiredRank) {
        return getSelfRank().hasAtLeast(requiredRank);
    }

    private static Rank maxRank(Rank a, Rank b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    private static boolean looksLikeUuid(String s) {
        String hex = s.replace("-", "");
        if (hex.length() != 32) {
            return false;
        }
        for (int i = 0; i < hex.length(); i++) {
            char c = hex.charAt(i);
            boolean isHex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!isHex) {
                return false;
            }
        }
        return true;
    }

    private static String normalizeUuid(String uuid) {
        return uuid.replace("-", "").toLowerCase(Locale.ROOT);
    }

    private static InputStream openResourceStream() throws Exception {
        InputStream stream = StarClient.class.getResourceAsStream("/" + RankManager.RANKS_RESOURCE_PATH);
        if (stream != null) {
            return stream;
        }
        Optional<Path> modPath = FabricLoader.getInstance()
                .getModContainer(net.starclient.BuildEdition.FABRIC_MOD_ID)
                .or(() -> FabricLoader.getInstance().getModContainer(StarClient.MOD_ID))
                .flatMap(container -> container.findPath(RankManager.RANKS_RESOURCE_PATH));
        if (modPath.isPresent()) {
            return Files.newInputStream(modPath.get());
        }
        return null;
    }
}

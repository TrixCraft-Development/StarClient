package net.starclient.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.starclient.StarClient;
import net.starclient.cosmetics.CosmeticEconomyManager;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.rank.RankManager;
import net.starclient.util.PlatformCompat;

import java.io.File;
import java.io.FileReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Asynchronous, offline-safe bridge between the Minecraft Star Client mod and the
 * Star Client Website & Store API ({@code http://localhost:3001} by default).
 * <p>
 * Handles:
 * <ul>
 *   <li>Live global ranks pull ({@code GET /api/ranks})</li>
 *   <li>Per-account Star Coins & cosmetic unlock sync ({@code POST /api/client/sync})</li>
 *   <li>One-click verified 6-character link code generation ({@code POST /api/client/link-code})</li>
 * </ul>
 */
public final class StarBackendClient {
    private static final String DEFAULT_API_BASE_URL = "http://localhost:3001";
    private static final Gson GSON = new GsonBuilder().create();

    private static volatile HttpClient httpClient;
    private static final Object HTTP_LOCK = new Object();

    private static HttpClient getHttpClient() {
        HttpClient client = httpClient;
        if (client != null) {
            return client;
        }
        synchronized (HTTP_LOCK) {
            if (httpClient == null) {
                httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(3))
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build();
            }
            return httpClient;
        }
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "starclient-web-sync");
        t.setDaemon(true);
        return t;
    });

    private static volatile String cachedBaseUrl;
    private static volatile String lastStoreUrl;
    private static volatile boolean lastSyncConnected;
    private static volatile boolean lastLinkedToWeb;
    private static volatile long lastSyncEpochMs;
    private static volatile boolean initialRanksFetched;
    private static volatile String lastTrackedAccountKey;
    private static int startupTickDelay = 0;

    public record SyncFeedback(boolean ok, boolean linkedToWeb, long coinDelta, int newlyUnlocked,
                               boolean rankUpgraded, String rank, String message) {
    }

    public record LinkCodeResult(boolean ok, String code, int expiresInSeconds,
                                 String accountUrl, String storeUrl, String error) {
    }

    private StarBackendClient() {}

    public static String getApiBaseUrl() {
        String sysProp = System.getProperty("starclient.api");
        if (sysProp != null && !sysProp.isBlank()) {
            return trimTrailingSlash(sysProp.trim());
        }
        if (cachedBaseUrl != null) {
            return cachedBaseUrl;
        }
        String resolved = DEFAULT_API_BASE_URL;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gameDirectory != null) {
                File cfgFile = new File(new File(mc.gameDirectory, StarClient.CONFIG_FOLDER), "backend.json");
                if (cfgFile.exists()) {
                    try (FileReader reader = new FileReader(cfgFile, StandardCharsets.UTF_8)) {
                        JsonElement parsed = JsonParser.parseReader(reader);
                        if (parsed.isJsonObject()) {
                            JsonObject obj = parsed.getAsJsonObject();
                            if (obj.has("apiBaseUrl") && obj.get("apiBaseUrl").isJsonPrimitive()) {
                                String configured = obj.get("apiBaseUrl").getAsString().trim();
                                if (!configured.isEmpty()) {
                                    resolved = configured;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        cachedBaseUrl = trimTrailingSlash(resolved);
        return cachedBaseUrl;
    }

    public static String getStoreUrl() {
        if (lastStoreUrl != null && !lastStoreUrl.isBlank()) {
            return lastStoreUrl;
        }
        return getApiBaseUrl() + "/store";
    }

    public static String getAccountUrl() {
        return getApiBaseUrl() + "/account";
    }

    public static boolean isConnected() {
        return lastSyncConnected;
    }

    public static boolean isLinkedToWeb() {
        return lastLinkedToWeb;
    }

    public static long getLastSyncEpochMs() {
        return lastSyncEpochMs;
    }

    public static void openStoreInBrowser() {
        openUrl(getStoreUrl());
    }

    public static void openAccountInBrowser() {
        openUrl(getAccountUrl());
    }

    public static void openUrl(String url) {
        if (url == null || url.isBlank()) return;
        try {
            PlatformCompat.openUri(url);
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed to open browser URL: {}", url, e);
        }
    }

    /**
     * Called once per client tick from {@link StarClient}. Automatically pulls live ranks
     * after startup and syncs the active Minecraft account wallet whenever the session starts
     * or switches accounts.
     */
    public static void onClientTick(Minecraft client) {
        if (client == null) return;
        if (startupTickDelay < 40) {
            startupTickDelay++;
            return;
        }
        if (!initialRanksFetched) {
            initialRanksFetched = true;
            fetchGlobalRanksAsync();
        }
        String accountKey = CosmeticManager.getActiveAccountKey();
        if (accountKey != null && !accountKey.equals(lastTrackedAccountKey)) {
            lastTrackedAccountKey = accountKey;
            syncActiveAccountAsync(false, null);
        }
    }

    public static void fetchGlobalRanksAsync() {
        EXECUTOR.submit(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(getApiBaseUrl() + "/api/ranks"))
                        .timeout(Duration.ofSeconds(3))
                        .GET()
                        .build();
                HttpResponse<String> resp = getHttpClient().send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() != 200) {
                    return;
                }
                JsonElement parsed = JsonParser.parseString(resp.body());
                if (!parsed.isJsonObject()) {
                    return;
                }
                StarClient star = StarClient.getInstance();
                if (star != null && star.getRankManager() != null) {
                    star.getRankManager().mergeRemoteRanks(parsed.getAsJsonObject());
                    StarClient.LOGGER.debug("Synced live ranks from Star Client Website ({})", getApiBaseUrl());
                }
            } catch (Exception ignored) {
                // Offline-safe: silently ignore when local/remote website is not running
            }
        });
    }

    public static void syncActiveAccountAsync(boolean showStatusToasts, Consumer<SyncFeedback> callback) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) {
            return;
        }
        final String accountKey = CosmeticManager.getActiveAccountKey();
        final String username = mc.getUser().getName();
        CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
        final long localBalance = economy.getBalance(accountKey);
        final Set<String> localUnlocked = economy.getUnlockedIds(accountKey);

        EXECUTOR.submit(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("uuid", accountKey);
                payload.addProperty("username", username);
                payload.addProperty("localBalance", localBalance);
                JsonArray unlockedArr = new JsonArray();
                for (String id : localUnlocked) {
                    unlockedArr.add(id);
                }
                payload.add("unlockedCosmetics", unlockedArr);
                CosmeticManager cm = CosmeticManager.getInstance();
                String equippedBadge = cm != null ? cm.getEquippedBadge() : null;
                payload.addProperty("equippedBadge", equippedBadge == null ? "" : equippedBadge);

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(getApiBaseUrl() + "/api/client/sync"))
                        .timeout(Duration.ofSeconds(4))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> resp = getHttpClient().send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() != 200) {
                    lastSyncConnected = false;
                    dispatchFeedback(callback, new SyncFeedback(false, lastLinkedToWeb, 0L, 0, false, "USER",
                            "Website returned HTTP " + resp.statusCode()));
                    return;
                }

                JsonObject body = JsonParser.parseString(resp.body()).getAsJsonObject();
                long pendingDelta = body.has("pendingCoinDelta") && !body.get("pendingCoinDelta").isJsonNull()
                        ? body.get("pendingCoinDelta").getAsLong() : 0L;
                String rank = body.has("rank") && !body.get("rank").isJsonNull()
                        ? body.get("rank").getAsString() : "USER";
                boolean linked = body.has("linkedToWeb") && !body.get("linkedToWeb").isJsonNull()
                        && body.get("linkedToWeb").getAsBoolean();
                if (body.has("storeUrl") && body.get("storeUrl").isJsonPrimitive()) {
                    String sUrl = body.get("storeUrl").getAsString();
                    if (!sUrl.isBlank()) {
                        lastStoreUrl = sUrl;
                    }
                }

                List<String> serverUnlocks = new ArrayList<>();
                if (body.has("unlockedCosmetics") && body.get("unlockedCosmetics").isJsonArray()) {
                    for (JsonElement el : body.getAsJsonArray("unlockedCosmetics")) {
                        if (el.isJsonPrimitive()) {
                            serverUnlocks.add(el.getAsString());
                        }
                    }
                }

                CosmeticEconomyManager.BackendSyncResult econResult =
                        economy.applyBackendSync(accountKey, pendingDelta, serverUnlocks);

                boolean rankUpgraded = false;
                StarClient star = StarClient.getInstance();
                if (star != null && star.getRankManager() != null) {
                    RankManager rm = star.getRankManager();
                    rankUpgraded = rm.applyRemotePlayerRank(accountKey, username, rank);
                }
                if (star != null && star.getCosmeticManager() != null && body.has("equippedBadges") && body.get("equippedBadges").isJsonObject()) {
                    star.getCosmeticManager().mergeRemoteBadges(body.getAsJsonObject("equippedBadges"));
                }

                lastSyncConnected = true;
                lastLinkedToWeb = linked;
                lastSyncEpochMs = System.currentTimeMillis();

                // Push sleek HUD notifications when new store deliveries arrive
                if (econResult.coinDelta() > 0L) {
                    String sub = String.format(Locale.ROOT, "+%,d 🪙 added from Star Client Web Store", econResult.coinDelta());
                    ToastNotificationManager.pushToast("web:coins", "Star Coins Received!", sub, "STORE", 0xFFFBBF24, 4800L);
                }
                if (econResult.newlyUnlockedCount() > 0) {
                    String sub = String.format(Locale.ROOT, "%d new cosmetic%s synced from Website",
                            econResult.newlyUnlockedCount(), econResult.newlyUnlockedCount() == 1 ? "" : "s");
                    ToastNotificationManager.pushToast("web:unlocks", "Wardrobe Synced!", sub, "COSMETIC", 0xFF34D399, 4600L);
                }
                if (rankUpgraded) {
                    ToastNotificationManager.pushToast("web:rank", "Rank Upgraded!",
                            "Your account now has " + rank + " Rank!", "RANK", 0xFF38BDF8, 5200L);
                }

                String summary;
                if (econResult.coinDelta() > 0L && econResult.newlyUnlockedCount() > 0) {
                    summary = String.format(Locale.ROOT, "Synced +%,d 🪙 & %d cosmetic(s)!",
                            econResult.coinDelta(), econResult.newlyUnlockedCount());
                } else if (econResult.coinDelta() > 0L) {
                    summary = String.format(Locale.ROOT, "Synced +%,d 🪙 from Web Store!", econResult.coinDelta());
                } else if (econResult.newlyUnlockedCount() > 0) {
                    summary = String.format(Locale.ROOT, "Synced %d new cosmetic(s)!", econResult.newlyUnlockedCount());
                } else if (rankUpgraded) {
                    summary = "Synced new " + rank + " Rank!";
                } else {
                    summary = linked ? "Synced with Star Client Website!" : "Connected (link account on website)";
                }

                if (showStatusToasts && econResult.coinDelta() == 0L && econResult.newlyUnlockedCount() == 0 && !rankUpgraded) {
                    ToastNotificationManager.pushToast("web:sync", "Website Synced", summary, "SYNC", 0xFF38BDF8, 2800L);
                }

                dispatchFeedback(callback, new SyncFeedback(true, linked, econResult.coinDelta(),
                        econResult.newlyUnlockedCount(), rankUpgraded, rank, summary));
            } catch (Exception e) {
                lastSyncConnected = false;
                dispatchFeedback(callback, new SyncFeedback(false, lastLinkedToWeb, 0L, 0, false, "USER",
                        "Website offline (" + getApiBaseUrl() + ")"));
            }
        });
    }

    public static void requestLinkCodeAsync(Consumer<LinkCodeResult> callback) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) {
            return;
        }
        final String accountKey = CosmeticManager.getActiveAccountKey();
        final String username = mc.getUser().getName();

        EXECUTOR.submit(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("uuid", accountKey);
                payload.addProperty("username", username);

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(getApiBaseUrl() + "/api/client/link-code"))
                        .timeout(Duration.ofSeconds(4))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> resp = getHttpClient().send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() != 200) {
                    dispatchLinkResult(callback, new LinkCodeResult(false, null, 0, getAccountUrl(), getStoreUrl(),
                            "Server returned HTTP " + resp.statusCode()));
                    return;
                }

                JsonObject body = JsonParser.parseString(resp.body()).getAsJsonObject();
                String code = body.has("code") ? body.get("code").getAsString() : null;
                int expires = body.has("expiresInSeconds") ? body.get("expiresInSeconds").getAsInt() : 600;
                String accountUrl = body.has("accountUrl") ? body.get("accountUrl").getAsString() : getAccountUrl();
                String storeUrl = body.has("storeUrl") ? body.get("storeUrl").getAsString() : getStoreUrl();

                if (code == null || code.isBlank()) {
                    dispatchLinkResult(callback, new LinkCodeResult(false, null, 0, accountUrl, storeUrl,
                            "Invalid link code response."));
                    return;
                }

                lastSyncConnected = true;
                lastStoreUrl = storeUrl;
                Minecraft client = Minecraft.getInstance();
                client.execute(() -> {
                    client.keyboardHandler.setClipboard(code);
                    if (callback != null) {
                        callback.accept(new LinkCodeResult(true, code, expires, accountUrl, storeUrl, null));
                    }
                });
            } catch (Exception e) {
                lastSyncConnected = false;
                dispatchLinkResult(callback, new LinkCodeResult(false, null, 0, getAccountUrl(), getStoreUrl(),
                        "Website offline (" + getApiBaseUrl() + ")"));
            }
        });
    }

    public static void shutdown() {
        EXECUTOR.shutdownNow();
    }

    private static void dispatchFeedback(Consumer<SyncFeedback> callback, SyncFeedback result) {
        if (callback == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(() -> callback.accept(result));
        }
    }

    private static void dispatchLinkResult(Consumer<LinkCodeResult> callback, LinkCodeResult result) {
        if (callback == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(() -> callback.accept(result));
        }
    }

    private static String trimTrailingSlash(String url) {
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }
}

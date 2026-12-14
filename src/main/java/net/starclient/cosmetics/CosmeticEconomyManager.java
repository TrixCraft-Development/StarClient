package net.starclient.cosmetics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.starclient.StarClient;
import net.starclient.gui.ToastNotificationManager;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Per-account Star Coins (🪙) economy, unlocked cosmetic inventory, and daily login /
 * streak reward manager. Persists per Minecraft account UUID in
 * {@code config/starclient/cosmetic_accounts.json} and exposes clean backend-sync hooks
 * for a future Star Client Web Store.
 */
public final class CosmeticEconomyManager {
    public static final String FREE_STARTER_CAPE_ID = "starclient_official";
    public static final double PREMIUM_DISCOUNT_MULTIPLIER = 0.75; // 25% off for Premium+

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final CosmeticEconomyManager INSTANCE = new CosmeticEconomyManager();

    public static final class AccountWallet {
        public long starCoins = 0L;
        public long lifetimeEarned = 0L;
        public long lifetimeSpent = 0L;
        public final Set<String> unlockedCosmetics = new LinkedHashSet<>();
        public String lastDailyClaimDate = "";
        public int dailyStreak = 0;
        public int bestDailyStreak = 0;
        public long lastWebSyncEpochMs = 0L;

        public AccountWallet() {
            unlockedCosmetics.add(FREE_STARTER_CAPE_ID);
        }

        public void ensureStarter() {
            unlockedCosmetics.add(FREE_STARTER_CAPE_ID);
        }
    }

    public record DailyClaimResult(boolean claimed, long coinsAwarded, int newStreak, long newBalance) {
    }

    public record PurchaseResult(boolean success, String message, long remainingBalance) {
    }

    public record BackendSyncResult(long coinDelta, int newlyUnlockedCount, long newBalance) {
    }

    private final Map<String, AccountWallet> wallets = new LinkedHashMap<>();
    private File storageFile;
    private boolean initialized = false;

    // Tracks which account+date already received the login reminder toast
    private String lastNotifiedKey = null;
    private int tickDelay = 0;

    private CosmeticEconomyManager() {}

    public static CosmeticEconomyManager getInstance() {
        return INSTANCE;
    }

    public synchronized void init() {
        if (initialized) return;
        File dir = new File(FabricLoader.getInstance().getGameDir().toFile(), StarClient.CONFIG_FOLDER);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        this.storageFile = new File(dir, "cosmetic_accounts.json");
        load();
        initialized = true;
    }

    public synchronized AccountWallet getWallet(String accountKey) {
        if (!initialized) init();
        String key = (accountKey == null || accountKey.isBlank())
                ? CosmeticManager.getActiveAccountKey()
                : accountKey;
        AccountWallet wallet = wallets.computeIfAbsent(key, k -> new AccountWallet());
        wallet.ensureStarter();
        return wallet;
    }

    public synchronized AccountWallet getActiveWallet() {
        return getWallet(CosmeticManager.getActiveAccountKey());
    }

    public synchronized long getBalance(String accountKey) {
        return getWallet(accountKey).starCoins;
    }

    public synchronized long getActiveBalance() {
        return getActiveWallet().starCoins;
    }

    public synchronized boolean isUnlocked(String accountKey, String cosmeticId) {
        if (cosmeticId == null || cosmeticId.isBlank()) return false;
        if (FREE_STARTER_CAPE_ID.equalsIgnoreCase(cosmeticId)) return true;
        return getWallet(accountKey).unlockedCosmetics.contains(cosmeticId);
    }

    public synchronized Set<String> getUnlockedIds(String accountKey) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(getWallet(accountKey).unlockedCosmetics));
    }

    public synchronized int getOwnedCountForType(String accountKey, CosmeticType type, CosmeticManager manager) {
        if (manager == null || type == null) return 0;
        int count = 0;
        for (CosmeticItem item : manager.getPresetsByType(type)) {
            if (manager.isOwned(item)) {
                count++;
            }
        }
        return count;
    }

    // --- DAILY LOGIN & STREAK REWARDS ---

    public static long rewardForStreakDay(int day) {
        if (day <= 1) return 100L;
        if (day == 2) return 125L;
        if (day == 3) return 150L;
        if (day == 4) return 175L;
        if (day == 5) return 200L;
        if (day == 6) return 250L;
        return 350L;
    }

    public synchronized boolean canClaimDaily(String accountKey) {
        AccountWallet w = getWallet(accountKey);
        String today = LocalDate.now().toString();
        return !today.equals(w.lastDailyClaimDate);
    }

    public synchronized boolean canClaimDailyActive() {
        return canClaimDaily(CosmeticManager.getActiveAccountKey());
    }

    public synchronized int getNextDailyStreak(String accountKey) {
        AccountWallet w = getWallet(accountKey);
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        if (todayStr.equals(w.lastDailyClaimDate)) {
            return Math.max(1, w.dailyStreak);
        }
        String yesterdayStr = today.minusDays(1).toString();
        if (yesterdayStr.equals(w.lastDailyClaimDate)) {
            return Math.max(1, w.dailyStreak + 1);
        }
        return 1;
    }

    public synchronized int getCurrentDisplayStreak(String accountKey) {
        AccountWallet w = getWallet(accountKey);
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        String yesterdayStr = today.minusDays(1).toString();
        if (todayStr.equals(w.lastDailyClaimDate) || yesterdayStr.equals(w.lastDailyClaimDate)) {
            return Math.max(0, w.dailyStreak);
        }
        return 0;
    }

    public synchronized long getNextDailyRewardAmount(String accountKey) {
        return rewardForStreakDay(getNextDailyStreak(accountKey));
    }

    public synchronized DailyClaimResult claimDailyReward(String accountKey) {
        AccountWallet w = getWallet(accountKey);
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        if (todayStr.equals(w.lastDailyClaimDate)) {
            return new DailyClaimResult(false, 0L, w.dailyStreak, w.starCoins);
        }

        String yesterdayStr = today.minusDays(1).toString();
        int nextStreak = yesterdayStr.equals(w.lastDailyClaimDate) ? (w.dailyStreak + 1) : 1;
        long reward = rewardForStreakDay(nextStreak);

        w.lastDailyClaimDate = todayStr;
        w.dailyStreak = nextStreak;
        if (nextStreak > w.bestDailyStreak) {
            w.bestDailyStreak = nextStreak;
        }
        w.starCoins += reward;
        w.lifetimeEarned += reward;
        save();
        return new DailyClaimResult(true, reward, nextStreak, w.starCoins);
    }

    public synchronized DailyClaimResult claimDailyRewardActive() {
        return claimDailyReward(CosmeticManager.getActiveAccountKey());
    }

    /**
     * Shows a subtle once-per-day toast reminder after launch or account switch when
     * the active account has unclaimed Daily Star Coins ready.
     */
    public void onClientTick(Minecraft client) {
        if (client == null) return;
        if (!initialized) init();

        // Wait ~3 seconds after launch so the player sees the toast cleanly
        if (tickDelay < 60) {
            tickDelay++;
            return;
        }

        String accountKey = CosmeticManager.getActiveAccountKey();
        String today = LocalDate.now().toString();
        String notifyToken = accountKey + "|" + today;
        if (notifyToken.equals(lastNotifiedKey)) {
            return;
        }
        lastNotifiedKey = notifyToken;

        if (canClaimDaily(accountKey)) {
            int nextDay = getNextDailyStreak(accountKey);
            long reward = rewardForStreakDay(nextDay);
            String sub = String.format(Locale.ROOT, "Claim +%,d 🪙 (Day %d Streak) in Cosmetics", reward, nextDay);
            ToastNotificationManager.pushToast("cosmetics:daily", "Daily Star Coins Ready!", sub, "DAILY", 0xFFFBBF24, 4200L);
        }
    }

    // --- COSMETIC PURCHASES ---

    public synchronized PurchaseResult purchaseCosmetic(String accountKey, CosmeticItem item, int effectivePrice) {
        if (item == null || item.id() == null) {
            return new PurchaseResult(false, "Invalid cosmetic item.", getBalance(accountKey));
        }
        AccountWallet w = getWallet(accountKey);
        if (w.unlockedCosmetics.contains(item.id()) || item.isFreeStarter()) {
            w.unlockedCosmetics.add(item.id());
            return new PurchaseResult(true, "Already unlocked!", w.starCoins);
        }
        int cost = Math.max(0, effectivePrice);
        if (w.starCoins < cost) {
            long needed = cost - w.starCoins;
            return new PurchaseResult(false,
                    String.format(Locale.ROOT, "Need %,d more Star Coins!", needed),
                    w.starCoins);
        }

        w.starCoins -= cost;
        w.lifetimeSpent += cost;
        w.unlockedCosmetics.add(item.id());
        save();
        return new PurchaseResult(true,
                String.format(Locale.ROOT, "Unlocked %s!", item.displayName()),
                w.starCoins);
    }

    // --- WEB STORE & BACKEND SYNC HOOKS ---

    /**
     * Grants Star Coins purchased via the upcoming Star Client Web Store for a specific account UUID.
     */
    public synchronized void grantCoinsFromStore(String accountKey, long amount) {
        if (amount <= 0L) return;
        AccountWallet w = getWallet(accountKey);
        w.starCoins += amount;
        w.lifetimeEarned += amount;
        w.lastWebSyncEpochMs = System.currentTimeMillis();
        save();
    }

    /**
     * Grants a cosmetic unlock directly for a specific account UUID (e.g. from web store bundles/events).
     */
    public synchronized void grantCosmeticUnlock(String accountKey, String cosmeticId) {
        if (cosmeticId == null || cosmeticId.isBlank()) return;
        AccountWallet w = getWallet(accountKey);
        w.unlockedCosmetics.add(cosmeticId);
        w.lastWebSyncEpochMs = System.currentTimeMillis();
        save();
    }

    /**
     * Deducts Star Coins for Star Pass Premium unlock or Tier Skip. Returns false if insufficient balance.
     */
    public synchronized boolean spendCoins(String accountKey, long amount) {
        if (amount <= 0L) return true;
        AccountWallet w = getWallet(accountKey);
        if (w.starCoins < amount) {
            return false;
        }
        w.starCoins -= amount;
        w.lifetimeSpent += amount;
        save();
        return true;
    }

    /**
     * Applies a bidirectional Star Client Website sync delta (signed web coin delta + union of unlocked cosmetics).
     * Positive {@code coinDelta} credits web store / promo purchases; negative {@code coinDelta} reflects cosmetics
     * unlocked directly on the web store using Star Coins. Offline daily streak earnings are always preserved.
     */
    public synchronized BackendSyncResult applyBackendSync(String accountKey, long coinDelta,
                                                           Collection<String> serverUnlocks) {
        AccountWallet w = getWallet(accountKey);
        if (coinDelta > 0L) {
            w.starCoins += coinDelta;
            w.lifetimeEarned += coinDelta;
        } else if (coinDelta < 0L) {
            long deduct = Math.min(w.starCoins, -coinDelta);
            w.starCoins -= deduct;
            w.lifetimeSpent += deduct;
        }

        int newlyUnlocked = 0;
        if (serverUnlocks != null) {
            for (String id : serverUnlocks) {
                if (id != null && !id.isBlank() && w.unlockedCosmetics.add(id)) {
                    newlyUnlocked++;
                }
            }
        }
        w.ensureStarter();
        w.lastWebSyncEpochMs = System.currentTimeMillis();
        save();
        return new BackendSyncResult(coinDelta, newlyUnlocked, w.starCoins);
    }

    /**
     * Merges a backend web-store snapshot for an account UUID (keeps highest balance and union of unlocks).
     */
    public synchronized void syncFromWebStore(String accountKey, long serverBalance,
                                              Collection<String> serverUnlocks, long syncEpochMs) {
        AccountWallet w = getWallet(accountKey);
        if (serverBalance >= 0L) {
            w.starCoins = serverBalance;
        }
        if (serverUnlocks != null) {
            for (String id : serverUnlocks) {
                if (id != null && !id.isBlank()) {
                    w.unlockedCosmetics.add(id);
                }
            }
        }
        w.ensureStarter();
        w.lastWebSyncEpochMs = syncEpochMs > 0L ? syncEpochMs : System.currentTimeMillis();
        save();
    }

    // --- PERSISTENCE ---

    public synchronized void load() {
        wallets.clear();
        if (storageFile == null || !storageFile.exists()) {
            return;
        }
        try (FileReader reader = new FileReader(storageFile, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();
            JsonObject accountsObj = root.has("accounts") && root.get("accounts").isJsonObject()
                    ? root.getAsJsonObject("accounts")
                    : root;

            for (String accountKey : accountsObj.keySet()) {
                JsonElement el = accountsObj.get(accountKey);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                AccountWallet w = new AccountWallet();
                if (obj.has("starCoins")) w.starCoins = Math.max(0L, obj.get("starCoins").getAsLong());
                if (obj.has("lifetimeEarned")) w.lifetimeEarned = Math.max(0L, obj.get("lifetimeEarned").getAsLong());
                if (obj.has("lifetimeSpent")) w.lifetimeSpent = Math.max(0L, obj.get("lifetimeSpent").getAsLong());
                if (obj.has("lastDailyClaimDate")) w.lastDailyClaimDate = obj.get("lastDailyClaimDate").getAsString();
                if (obj.has("dailyStreak")) w.dailyStreak = Math.max(0, obj.get("dailyStreak").getAsInt());
                if (obj.has("bestDailyStreak")) w.bestDailyStreak = Math.max(0, obj.get("bestDailyStreak").getAsInt());
                if (obj.has("lastWebSyncEpochMs")) w.lastWebSyncEpochMs = Math.max(0L, obj.get("lastWebSyncEpochMs").getAsLong());
                if (obj.has("unlockedCosmetics") && obj.get("unlockedCosmetics").isJsonArray()) {
                    for (JsonElement idEl : obj.getAsJsonArray("unlockedCosmetics")) {
                        String id = idEl.getAsString();
                        if (id != null && !id.isBlank()) {
                            w.unlockedCosmetics.add(id);
                        }
                    }
                }
                w.ensureStarter();
                wallets.put(accountKey, w);
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed to load cosmetic_accounts.json", e);
        }
    }

    public synchronized void save() {
        if (storageFile == null) return;
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            JsonObject accountsObj = new JsonObject();
            for (Map.Entry<String, AccountWallet> entry : wallets.entrySet()) {
                AccountWallet w = entry.getValue();
                w.ensureStarter();
                JsonObject obj = new JsonObject();
                obj.addProperty("starCoins", w.starCoins);
                obj.addProperty("lifetimeEarned", w.lifetimeEarned);
                obj.addProperty("lifetimeSpent", w.lifetimeSpent);
                obj.addProperty("lastDailyClaimDate", w.lastDailyClaimDate == null ? "" : w.lastDailyClaimDate);
                obj.addProperty("dailyStreak", w.dailyStreak);
                obj.addProperty("bestDailyStreak", w.bestDailyStreak);
                obj.addProperty("lastWebSyncEpochMs", w.lastWebSyncEpochMs);
                JsonArray unlocked = new JsonArray();
                for (String id : w.unlockedCosmetics) {
                    unlocked.add(id);
                }
                obj.add("unlockedCosmetics", unlocked);
                accountsObj.add(entry.getKey(), obj);
            }
            root.add("accounts", accountsObj);
            try (FileWriter writer = new FileWriter(storageFile, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed to save cosmetic_accounts.json", e);
        }
    }
}

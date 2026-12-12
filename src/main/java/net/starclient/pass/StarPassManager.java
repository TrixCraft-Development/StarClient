package net.starclient.pass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.starclient.StarClient;
import net.starclient.cosmetics.BadgeRegistry;
import net.starclient.cosmetics.CosmeticEconomyManager;
import net.starclient.cosmetics.CosmeticItem;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.rank.Rank;
import net.starclient.stats.ClientStatsManager;
import net.starclient.stats.GameplayStats;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.starclient.pass.StarPassModels.*;

/**
 * Manages Star Client's Monthly Seasonal Star Pass (50 tiers, Free & Premium tracks)
 * and stat-driven Daily / Weekly / Monthly Quests synced with stats.json.
 */
public final class StarPassManager {

    public static final int MAX_TIER = 50;
    public static final int XP_PER_TIER = 500;
    public static final int PREMIUM_COST_COINS = 1000;
    public static final int TIER_SKIP_COST_COINS = 150;

    private static final StarPassManager INSTANCE = new StarPassManager();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Map<String, PassAccountState> accountStates = new ConcurrentHashMap<>();
    private File storageFile;
    private boolean initialized = false;
    private int tickCounter = 0;

    private StarPassManager() {}

    public static StarPassManager getInstance() {
        return INSTANCE;
    }

    public synchronized void init() {
        if (initialized) return;
        File cfgDir = new File(FabricLoader.getInstance().getGameDir().toFile(), "config/starclient");
        if (!cfgDir.exists()) {
            cfgDir.mkdirs();
        }
        storageFile = new File(cfgDir, "star_pass.json");
        load();
        initialized = true;
        refreshActiveProgress(false);
    }

    public synchronized void onClientTick() {
        if (!initialized) return;
        tickCounter++;
        if (tickCounter >= 40) {
            tickCounter = 0;
            refreshActiveProgress(true);
        }
    }

    public synchronized PassAccountState getActiveState() {
        if (!initialized) init();
        String key = CosmeticManager.getActiveAccountKey();
        PassAccountState state = accountStates.computeIfAbsent(key, k -> new PassAccountState());
        refreshStateInternal(key, state, false);
        return state;
    }

    public synchronized void refreshActiveProgress(boolean notifyPlayer) {
        if (!initialized) return;
        String key = CosmeticManager.getActiveAccountKey();
        PassAccountState state = accountStates.computeIfAbsent(key, k -> new PassAccountState());
        refreshStateInternal(key, state, notifyPlayer);
    }

    public boolean hasRankPremiumUnlocked() {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getRankManager() == null) return false;
        Rank self = sc.getRankManager().getSelfRank();
        return self != null && self.hasAtLeast(Rank.PREMIUM);
    }

    public boolean isPremiumActive(PassAccountState state) {
        return hasRankPremiumUnlocked() || (state != null && state.premiumPurchased);
    }

    public static int getTierFromXp(long xp) {
        long safeXp = Math.max(0L, xp);
        return Math.clamp((int) (safeXp / XP_PER_TIER) + 1, 1, MAX_TIER);
    }

    public static int getXpIntoCurrentTier(long xp) {
        if (getTierFromXp(xp) >= MAX_TIER && xp >= (long) (MAX_TIER - 1) * XP_PER_TIER) {
            return (int) Math.min(XP_PER_TIER, xp - (long) (MAX_TIER - 1) * XP_PER_TIER);
        }
        return (int) (Math.max(0L, xp) % XP_PER_TIER);
    }

    public List<PassTier> getTiersForCurrentSeason() {
        return buildTiersForSeason(YearMonth.now());
    }

    public synchronized String buyPremiumPass() {
        String key = CosmeticManager.getActiveAccountKey();
        PassAccountState state = getActiveState();
        if (isPremiumActive(state)) {
            return "Premium Pass is already active this month!";
        }
        if (!CosmeticEconomyManager.getInstance().spendCoins(key, PREMIUM_COST_COINS)) {
            return String.format(Locale.ROOT, "Need %,d Star Coins to unlock Premium Pass!", PREMIUM_COST_COINS);
        }
        state.premiumPurchased = true;
        save();
        ToastNotificationManager.pushToast("pass:premium", "Star Pass Premium!",
                "Unlocked all 50 Premium rewards for " + StarPassTheme.forYearMonth(YearMonth.now()).name(),
                "PASS", 0xFFFBBF24, 4800L);
        return "Unlocked Star Pass Premium for " + StarPassTheme.forYearMonth(YearMonth.now()).name() + "!";
    }

    public synchronized String buyTierSkip() {
        String key = CosmeticManager.getActiveAccountKey();
        PassAccountState state = getActiveState();
        int currentTier = getTierFromXp(state.xp);
        if (currentTier >= MAX_TIER) {
            return "Already at Tier 50!";
        }
        if (!CosmeticEconomyManager.getInstance().spendCoins(key, TIER_SKIP_COST_COINS)) {
            return String.format(Locale.ROOT, "Need %,d Star Coins for +1 Tier Skip!", TIER_SKIP_COST_COINS);
        }
        state.xp += XP_PER_TIER;
        int nextTier = getTierFromXp(state.xp);
        save();
        return "Skipped to Tier " + nextTier + "!";
    }

    public synchronized String claimReward(int tierNumber, boolean premiumTrack) {
        if (tierNumber < 1 || tierNumber > MAX_TIER) return "Invalid tier.";
        String key = CosmeticManager.getActiveAccountKey();
        PassAccountState state = getActiveState();
        int currentTier = getTierFromXp(state.xp);
        if (tierNumber > currentTier) {
            return "Reach Tier " + tierNumber + " first!";
        }
        if (premiumTrack && !isPremiumActive(state)) {
            return "Unlock Premium Pass to claim Premium rewards!";
        }
        if (premiumTrack && state.claimedPremiumTiers.contains(tierNumber)) {
            return "Already claimed!";
        }
        if (!premiumTrack && state.claimedFreeTiers.contains(tierNumber)) {
            return "Already claimed!";
        }

        List<PassTier> tiers = getTiersForCurrentSeason();
        PassTier tier = tiers.get(tierNumber - 1);
        PassReward reward = premiumTrack ? tier.premiumReward() : tier.freeReward();
        if (reward == null) return "No reward on this slot.";

        grantPassReward(key, reward);
        if (premiumTrack) {
            state.claimedPremiumTiers.add(tierNumber);
        } else {
            state.claimedFreeTiers.add(tierNumber);
        }
        save();
        return "Claimed " + reward.label() + "!";
    }

    public synchronized int claimAllAvailable() {
        String key = CosmeticManager.getActiveAccountKey();
        PassAccountState state = getActiveState();
        int currentTier = getTierFromXp(state.xp);
        boolean prem = isPremiumActive(state);
        List<PassTier> tiers = getTiersForCurrentSeason();
        int claimed = 0;

        for (int t = 1; t <= currentTier && t <= tiers.size(); t++) {
            PassTier pt = tiers.get(t - 1);
            if (pt.freeReward() != null && !state.claimedFreeTiers.contains(t)) {
                grantPassReward(key, pt.freeReward());
                state.claimedFreeTiers.add(t);
                claimed++;
            }
            if (prem && pt.premiumReward() != null && !state.claimedPremiumTiers.contains(t)) {
                grantPassReward(key, pt.premiumReward());
                state.claimedPremiumTiers.add(t);
                claimed++;
            }
        }
        if (claimed > 0) {
            save();
        }
        return claimed;
    }

    public int countClaimableRewards(PassAccountState state) {
        if (state == null) return 0;
        int currentTier = getTierFromXp(state.xp);
        boolean prem = isPremiumActive(state);
        List<PassTier> tiers = getTiersForCurrentSeason();
        int count = 0;
        for (int t = 1; t <= currentTier && t <= tiers.size(); t++) {
            PassTier pt = tiers.get(t - 1);
            if (pt.freeReward() != null && !state.claimedFreeTiers.contains(t)) count++;
            if (prem && pt.premiumReward() != null && !state.claimedPremiumTiers.contains(t)) count++;
        }
        return count;
    }

    private void grantPassReward(String accountKey, PassReward reward) {
        if (reward == null) return;
        CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
        switch (reward.type()) {
            case COINS -> economy.grantCoinsFromStore(accountKey, reward.coins());
            case COSMETIC, BADGE -> economy.grantCosmeticUnlock(accountKey, reward.cosmeticId());
        }
    }

    private void refreshStateInternal(String accountKey, PassAccountState state, boolean notifyPlayer) {
        boolean dirty = false;
        YearMonth nowYm = YearMonth.now();
        String curSeason = nowYm.toString();
        LocalDate today = LocalDate.now();
        String curDaily = today.toString();
        String curWeekly = today.get(IsoFields.WEEK_BASED_YEAR) + "-W" + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);

        GameplayStats global = ClientStatsManager.getInstance().getGlobalStats();
        GameplayStats multi = ClientStatsManager.getInstance().getMultiplayerStats();

        // 1. Month rollover check (strictly 1st - end of month calendar seasons)
        if (state.seasonId == null || state.seasonId.isBlank()) {
            state.seasonId = curSeason;
            dirty = true;
        } else if (!state.seasonId.equals(curSeason)) {
            int autoGranted = performSeasonRollover(accountKey, state);
            state.seasonId = curSeason;
            state.xp = 0L;
            state.premiumPurchased = false;
            state.claimedFreeTiers.clear();
            state.claimedPremiumTiers.clear();
            state.quests.clear();
            state.dailyDate = "";
            state.weeklyKey = "";
            dirty = true;
            if (notifyPlayer) {
                StarPassTheme newTheme = StarPassTheme.forYearMonth(nowYm);
                String msg = autoGranted > 0
                        ? newTheme.name() + " begun! Auto-claimed " + autoGranted + " past reward(s)."
                        : "Welcome to " + newTheme.name() + " (" + StarPassTheme.formatDateRange(nowYm) + ")!";
                ToastNotificationManager.pushToast("pass:season", "New Star Pass Season!",
                        msg, "PASS", newTheme.primaryColor(), 5500L);
            }
        }

        // 2. Daily, Weekly, Monthly quest resets
        if (!curDaily.equals(state.dailyDate)) {
            state.quests.removeIf(q -> q.cadence == QuestCadence.DAILY);
            addDailyQuests(state.quests, today, global, multi);
            state.dailyDate = curDaily;
            dirty = true;
        }
        if (!curWeekly.equals(state.weeklyKey)) {
            state.quests.removeIf(q -> q.cadence == QuestCadence.WEEKLY);
            addWeeklyQuests(state.quests, today, global, multi);
            state.weeklyKey = curWeekly;
            dirty = true;
        }
        if (state.quests.stream().noneMatch(q -> q.cadence == QuestCadence.MONTHLY)) {
            addMonthlyQuests(state.quests, nowYm, global, multi);
            dirty = true;
        }

        // 3. Evaluate stats deltas for all active quests
        int tierBefore = getTierFromXp(state.xp);
        for (PassQuest q : state.quests) {
            long currentVal = readStatValue(global, multi, q.statKey);
            if (currentVal < q.baselineValue) {
                // Handle fresh/reset stats profile without losing progress
                q.baselineValue = currentVal;
                dirty = true;
            }
            if (q.lastObservedValue != currentVal) {
                q.lastObservedValue = currentVal;
                dirty = true;
            }
            if (!q.completed && (currentVal - q.baselineValue) >= q.targetDelta) {
                q.completed = true;
                state.xp += q.xpReward;
                dirty = true;
                if (notifyPlayer) {
                    ToastNotificationManager.pushToast("pass:quest:" + q.id,
                            "Quest Complete! +" + q.xpReward + " XP",
                            q.title, "QUEST", 0xFF34D399, 4200L);
                }
            }
        }

        int tierAfter = getTierFromXp(state.xp);
        if (tierAfter > tierBefore && notifyPlayer) {
            ToastNotificationManager.pushToast("pass:tier:" + tierAfter,
                    "Star Pass Tier " + tierAfter + "!",
                    "New Star Pass rewards ready to claim!", "PASS",
                    StarPassTheme.forYearMonth(nowYm).primaryColor(), 4600L);
        }

        if (dirty) {
            save();
        }
    }

    private int performSeasonRollover(String accountKey, PassAccountState state) {
        YearMonth prevYm;
        try {
            prevYm = YearMonth.parse(state.seasonId);
        } catch (Exception e) {
            prevYm = YearMonth.now().minusMonths(1);
        }
        int earnedTier = getTierFromXp(state.xp);
        boolean prem = isPremiumActive(state);
        List<PassTier> prevTiers = buildTiersForSeason(prevYm);
        int granted = 0;
        for (int t = 1; t <= earnedTier && t <= prevTiers.size(); t++) {
            PassTier pt = prevTiers.get(t - 1);
            if (pt.freeReward() != null && !state.claimedFreeTiers.contains(t)) {
                grantPassReward(accountKey, pt.freeReward());
                granted++;
            }
            if (prem && pt.premiumReward() != null && !state.claimedPremiumTiers.contains(t)) {
                grantPassReward(accountKey, pt.premiumReward());
                granted++;
            }
        }
        if (granted > 0) {
            state.lastRolloverSummary = "Auto-granted " + granted + " unclaimed reward(s) from "
                    + StarPassTheme.forYearMonth(prevYm).name() + " (" + prevYm + ").";
        } else {
            state.lastRolloverSummary = "";
        }
        return granted;
    }

    private long readStatValue(GameplayStats global, GameplayStats multi, String statKey) {
        if (statKey == null || global == null) return 0L;
        return switch (statKey) {
            case "blocksMined" -> global.blocksMined;
            case "blocksPlaced" -> global.blocksPlaced;
            case "itemsCrafted" -> global.itemsCrafted;
            case "mobKills" -> global.mobKills;
            case "playerKills" -> global.playerKills;
            case "criticalHits" -> global.criticalHits;
            case "blocksTraveled" -> Math.round(global.blocksTraveled);
            case "multiplayerTimeSec" -> multi != null ? multi.playtimeSeconds : 0L;
            case "playtimeSec" -> global.playtimeSeconds;
            default -> 0L;
        };
    }

    private void addDailyQuests(List<PassQuest> list, LocalDate today, GameplayStats global, GameplayStats multi) {
        int seed = Math.abs(today.getDayOfYear() + today.getYear());
        record QDef(String id, String title, String stat, long target, int xp) {}
        List<QDef> pool = List.of(
                new QDef("d_mine", "Mine 120 blocks", "blocksMined", 120, 200),
                new QDef("d_place", "Place 90 blocks", "blocksPlaced", 90, 175),
                new QDef("d_crit", "Land 15 critical hits", "criticalHits", 15, 225),
                new QDef("d_mobs", "Defeat 25 mobs", "mobKills", 25, 200),
                new QDef("d_craft", "Craft 30 items", "itemsCrafted", 30, 175),
                new QDef("d_travel", "Travel 600 blocks", "blocksTraveled", 600, 175),
                new QDef("d_mp", "Play 20 min in Multiplayer", "multiplayerTimeSec", 1200, 250)
        );
        for (int i = 0; i < 3; i++) {
            QDef d = pool.get((seed + i * 2) % pool.size());
            long base = readStatValue(global, multi, d.stat());
            list.add(new PassQuest(d.id() + "_" + today, QuestCadence.DAILY, d.title(), d.stat(), d.target(), base, d.xp()));
        }
    }

    private void addWeeklyQuests(List<PassQuest> list, LocalDate today, GameplayStats global, GameplayStats multi) {
        int week = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        list.add(new PassQuest("w_mine_" + week, QuestCadence.WEEKLY, "Mine 1,000 blocks",
                "blocksMined", 1000, readStatValue(global, multi, "blocksMined"), 750));
        list.add(new PassQuest("w_mp_" + week, QuestCadence.WEEKLY, "Play 60 min in Multiplayer",
                "multiplayerTimeSec", 3600, readStatValue(global, multi, "multiplayerTimeSec"), 900));
        list.add(new PassQuest("w_crit_" + week, QuestCadence.WEEKLY, "Land 75 critical hits",
                "criticalHits", 75, readStatValue(global, multi, "criticalHits"), 800));
        list.add(new PassQuest("w_craft_" + week, QuestCadence.WEEKLY, "Craft 120 items",
                "itemsCrafted", 120, readStatValue(global, multi, "itemsCrafted"), 700));
    }

    private void addMonthlyQuests(List<PassQuest> list, YearMonth ym, GameplayStats global, GameplayStats multi) {
        String m = ym.toString();
        list.add(new PassQuest("m_mine_" + m, QuestCadence.MONTHLY, "Mine 3,500 blocks this month",
                "blocksMined", 3500, readStatValue(global, multi, "blocksMined"), 2000));
        list.add(new PassQuest("m_mp_" + m, QuestCadence.MONTHLY, "Play 5 hours in Multiplayer",
                "multiplayerTimeSec", 18000, readStatValue(global, multi, "multiplayerTimeSec"), 2500));
        list.add(new PassQuest("m_crit_" + m, QuestCadence.MONTHLY, "Land 250 critical hits",
                "criticalHits", 250, readStatValue(global, multi, "criticalHits"), 2000));
        list.add(new PassQuest("m_travel_" + m, QuestCadence.MONTHLY, "Travel 15,000 blocks",
                "blocksTraveled", 15000, readStatValue(global, multi, "blocksTraveled"), 1800));
    }

    public static List<PassTier> buildTiersForSeason(YearMonth ym) {
        StarPassTheme theme = StarPassTheme.forYearMonth(ym);
        String seasonBadgeName = lookupName(theme.featuredBadgeId(), "Season Crest");
        String mythicCapeName = lookupName(theme.mythicCapeId(), theme.name() + " Mythic");

        List<PassTier> tiers = new ArrayList<>(MAX_TIER);
        for (int t = 1; t <= MAX_TIER; t++) {
            PassReward free = switch (t) {
                case 5 -> PassReward.cosmetic("sakura_blossom", "Sakura Blossom", "🌸");
                case 10 -> PassReward.badge("badge_heart", "Crimson Heart Badge", "❤");
                case 15 -> PassReward.cosmetic("snow", "Winter Snowflake Trail", "❄");
                case 20 -> PassReward.coins(250);
                case 25 -> PassReward.badge(theme.featuredBadgeId(), seasonBadgeName + " Badge", "🏅");
                case 30 -> PassReward.cosmetic("emerald_matrix", "Emerald Matrix", "❇");
                case 35 -> PassReward.coins(350);
                case 40 -> PassReward.badge("badge_lightning", "Storm Bolt Badge", "⚡");
                case 45 -> PassReward.coins(500);
                case 50 -> PassReward.cosmetic("galaxy_nebula", "Galaxy Nebula Cape", "🌌");
                default -> (t % 2 == 1) ? PassReward.coins(t >= 30 ? 125 : 75) : null;
            };

            PassReward prem = switch (t) {
                case 1 -> PassReward.badge("badge_verified", "Verified Seal Badge", "✔");
                case 5 -> PassReward.cosmetic("cyber_neon", "Cyber Neon Cape", "⚡");
                case 10 -> PassReward.cosmetic("ninja_bandana", "Shinobi Bandana", "🥷");
                case 15 -> PassReward.cosmetic("crimson_flame", "Crimson Flame Cape", "🔥");
                case 20 -> PassReward.badge("badge_diamond", "Prism Diamond Badge", "◆");
                case 25 -> PassReward.cosmetic("angel_halo", "Golden Halo", "👑");
                case 30 -> PassReward.cosmetic("dragon_void", "Dragon Void Wings", "🐉");
                case 35 -> PassReward.badge("badge_crown", "Royal Crown Badge", "♛");
                case 40 -> PassReward.cosmetic("angel_light", "Archangel Light Wings", "🪽");
                case 45 -> PassReward.cosmetic("animated_cosmic", "Animated Cosmic Cape", "✨");
                case 48 -> PassReward.badge("badge_cosmic", "Astral Nova Badge", "✦");
                case 50 -> PassReward.cosmetic(theme.mythicCapeId(), mythicCapeName + " (Mythic)", "👑");
                default -> PassReward.coins(t >= 35 ? 250 : (t >= 15 ? 175 : 100));
            };

            tiers.add(new PassTier(t, free, prem));
        }
        return tiers;
    }

    private static String lookupName(String id, String fallback) {
        CosmeticManager cm = CosmeticManager.getInstance();
        if (cm != null && id != null) {
            CosmeticItem item = cm.getCosmeticById(id);
            if (item != null && item.displayName() != null) return item.displayName();
        }
        BadgeRegistry.BadgeSpec bs = BadgeRegistry.get(id);
        return bs != null ? bs.displayName() : fallback;
    }

    // --- Persistence ---

    public synchronized void load() {
        accountStates.clear();
        if (storageFile == null || !storageFile.exists()) return;
        try (FileReader reader = new FileReader(storageFile, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();
            JsonObject accounts = root.has("accounts") && root.get("accounts").isJsonObject()
                    ? root.getAsJsonObject("accounts") : root;
            for (String key : accounts.keySet()) {
                JsonElement el = accounts.get(key);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                PassAccountState s = new PassAccountState();
                if (obj.has("seasonId")) s.seasonId = obj.get("seasonId").getAsString();
                if (obj.has("xp")) s.xp = Math.max(0L, obj.get("xp").getAsLong());
                if (obj.has("premiumPurchased")) s.premiumPurchased = obj.get("premiumPurchased").getAsBoolean();
                if (obj.has("dailyDate")) s.dailyDate = obj.get("dailyDate").getAsString();
                if (obj.has("weeklyKey")) s.weeklyKey = obj.get("weeklyKey").getAsString();
                if (obj.has("lastRolloverSummary")) s.lastRolloverSummary = obj.get("lastRolloverSummary").getAsString();
                if (obj.has("claimedFreeTiers") && obj.get("claimedFreeTiers").isJsonArray()) {
                    for (JsonElement t : obj.getAsJsonArray("claimedFreeTiers")) s.claimedFreeTiers.add(t.getAsInt());
                }
                if (obj.has("claimedPremiumTiers") && obj.get("claimedPremiumTiers").isJsonArray()) {
                    for (JsonElement t : obj.getAsJsonArray("claimedPremiumTiers")) s.claimedPremiumTiers.add(t.getAsInt());
                }
                if (obj.has("quests") && obj.get("quests").isJsonArray()) {
                    for (JsonElement qe : obj.getAsJsonArray("quests")) {
                        if (!qe.isJsonObject()) continue;
                        JsonObject qo = qe.getAsJsonObject();
                        PassQuest q = new PassQuest();
                        q.id = qo.has("id") ? qo.get("id").getAsString() : "";
                        q.cadence = qo.has("cadence") ? QuestCadence.valueOf(qo.get("cadence").getAsString()) : QuestCadence.DAILY;
                        q.title = qo.has("title") ? qo.get("title").getAsString() : "";
                        q.statKey = qo.has("statKey") ? qo.get("statKey").getAsString() : "";
                        q.targetDelta = qo.has("targetDelta") ? Math.max(1L, qo.get("targetDelta").getAsLong()) : 1L;
                        q.baselineValue = qo.has("baselineValue") ? Math.max(0L, qo.get("baselineValue").getAsLong()) : 0L;
                        q.lastObservedValue = qo.has("lastObservedValue") ? Math.max(0L, qo.get("lastObservedValue").getAsLong()) : q.baselineValue;
                        q.xpReward = qo.has("xpReward") ? qo.get("xpReward").getAsInt() : 0;
                        q.completed = qo.has("completed") && qo.get("completed").getAsBoolean();
                        s.quests.add(q);
                    }
                }
                accountStates.put(key, s);
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed loading star_pass.json", e);
        }
    }

    public synchronized void save() {
        if (storageFile == null) return;
        try {
            if (storageFile.getParentFile() != null && !storageFile.getParentFile().exists()) {
                storageFile.getParentFile().mkdirs();
            }
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            JsonObject accounts = new JsonObject();
            for (Map.Entry<String, PassAccountState> entry : accountStates.entrySet()) {
                PassAccountState s = entry.getValue();
                JsonObject obj = new JsonObject();
                obj.addProperty("seasonId", s.seasonId == null ? "" : s.seasonId);
                obj.addProperty("xp", s.xp);
                obj.addProperty("premiumPurchased", s.premiumPurchased);
                obj.addProperty("dailyDate", s.dailyDate == null ? "" : s.dailyDate);
                obj.addProperty("weeklyKey", s.weeklyKey == null ? "" : s.weeklyKey);
                obj.addProperty("lastRolloverSummary", s.lastRolloverSummary == null ? "" : s.lastRolloverSummary);
                JsonArray cf = new JsonArray();
                for (Integer t : s.claimedFreeTiers) cf.add(t);
                obj.add("claimedFreeTiers", cf);
                JsonArray cp = new JsonArray();
                for (Integer t : s.claimedPremiumTiers) cp.add(t);
                obj.add("claimedPremiumTiers", cp);
                JsonArray qa = new JsonArray();
                for (PassQuest q : s.quests) {
                    JsonObject qo = new JsonObject();
                    qo.addProperty("id", q.id);
                    qo.addProperty("cadence", q.cadence.name());
                    qo.addProperty("title", q.title);
                    qo.addProperty("statKey", q.statKey);
                    qo.addProperty("targetDelta", q.targetDelta);
                    qo.addProperty("baselineValue", q.baselineValue);
                    qo.addProperty("lastObservedValue", q.lastObservedValue);
                    qo.addProperty("xpReward", q.xpReward);
                    qo.addProperty("completed", q.completed);
                    qa.add(qo);
                }
                obj.add("quests", qa);
                accounts.add(entry.getKey(), obj);
            }
            root.add("accounts", accounts);
            try (FileWriter writer = new FileWriter(storageFile, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed saving star_pass.json", e);
        }
    }
}

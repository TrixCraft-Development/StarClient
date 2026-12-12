package net.starclient.pass;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class StarPassModels {

    private StarPassModels() {}

    public enum RewardType {
        COINS,
        COSMETIC,
        BADGE
    }

    public record PassReward(
            RewardType type,
            int coins,
            String cosmeticId,
            String label,
            String icon
    ) {
        public static PassReward coins(int amount) {
            return new PassReward(RewardType.COINS, amount, null, amount + " Star Coins", "🪙");
        }

        public static PassReward cosmetic(String id, String label, String icon) {
            return new PassReward(RewardType.COSMETIC, 0, id, label, icon);
        }

        public static PassReward badge(String badgeId, String label, String icon) {
            return new PassReward(RewardType.BADGE, 0, badgeId, label, icon);
        }
    }

    public record PassTier(
            int tier,
            PassReward freeReward,
            PassReward premiumReward
    ) {}

    public enum QuestCadence {
        DAILY("Daily"),
        WEEKLY("Weekly"),
        MONTHLY("Monthly");

        public final String label;

        QuestCadence(String label) {
            this.label = label;
        }
    }

    public static class PassQuest {
        public String id;
        public QuestCadence cadence;
        public String title;
        public String statKey;
        public long targetDelta;
        public long baselineValue;
        public long lastObservedValue;
        public int xpReward;
        public boolean completed;

        public PassQuest() {}

        public PassQuest(String id, QuestCadence cadence, String title, String statKey,
                         long targetDelta, long baselineValue, int xpReward) {
            this.id = id;
            this.cadence = cadence;
            this.title = title;
            this.statKey = statKey;
            this.targetDelta = Math.max(1L, targetDelta);
            this.baselineValue = Math.max(0L, baselineValue);
            this.lastObservedValue = this.baselineValue;
            this.xpReward = Math.max(0, xpReward);
            this.completed = false;
        }

        public long getProgress() {
            if (completed) return targetDelta;
            return Math.min(targetDelta, Math.max(0L, lastObservedValue - baselineValue));
        }

        public float getProgressRatio() {
            if (completed) return 1.0f;
            return Math.clamp((float) getProgress() / (float) Math.max(1L, targetDelta), 0.0f, 1.0f);
        }
    }

    public static class PassAccountState {
        public String seasonId = "";
        public long xp = 0L;
        public boolean premiumPurchased = false;
        public Set<Integer> claimedFreeTiers = new LinkedHashSet<>();
        public Set<Integer> claimedPremiumTiers = new LinkedHashSet<>();
        public String dailyDate = "";
        public String weeklyKey = "";
        public List<PassQuest> quests = new ArrayList<>();
        public String lastRolloverSummary = "";
    }
}

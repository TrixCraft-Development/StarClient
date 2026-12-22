package net.starclient.cosmetics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.starclient.StarClient;
import net.starclient.rank.Rank;
import net.starclient.social.StarSocialClient;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in 3D player emote registry, Star Coins unlock bridge, live entity animation state,
 * and {@link PlayerModel} pose blending synced across Star Client users via {@link StarSocialClient}.
 */
public final class EmoteManager {

    public record EmoteDef(
            String id,
            String name,
            String icon,
            long durationMs,
            int coinPrice,
            String description
    ) {
        public boolean isStarter() {
            return coinPrice <= 0;
        }
    }

    private record ActiveEmote(String emoteId, long startedAtMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startedAtMs >= durationMs;
        }

        float progress(long now) {
            return Math.clamp((now - startedAtMs) / (float) Math.max(1L, durationMs), 0.0F, 1.0F);
        }
    }

    public static final List<EmoteDef> EMOTES = List.of(
            new EmoteDef("wave", "Wave", "👋", 2800L, 0, "Friendly overhead hand wave"),
            new EmoteDef("salute", "Salute", "🫡", 3000L, 0, "Crisp right-hand salute"),
            new EmoteDef("gg_cheer", "GG Cheer", "🎉", 3000L, 0, "Both arms raised celebratory cheer"),
            new EmoteDef("sit", "Sit Down", "🪑", 6000L, 0, "Relaxed seated pose"),
            new EmoteDef("dab", "Dab", "⚡", 2600L, 300, "Classic diagonal arm dab"),
            new EmoteDef("bow", "Royal Bow", "🙇", 3000L, 400, "Formal respectful bow"),
            new EmoteDef("star_dance", "Star Dance", "💃", 4500L, 500, "Rhythmic upbeat groove"),
            new EmoteDef("spin_jump", "Victory Spin", "🌟", 3200L, 650, "High-energy victory pump")
    );

    private static final Map<String, ActiveEmote> ACTIVE_BY_PLAYER_KEY = new ConcurrentHashMap<>();
    private static final Map<Integer, ActiveEmote> ACTIVE_BY_ENTITY_ID = new ConcurrentHashMap<>();

    private EmoteManager() {
    }

    public static EmoteDef getById(String id) {
        if (id == null || id.isBlank()) return null;
        for (EmoteDef def : EMOTES) {
            if (def.id().equalsIgnoreCase(id)) return def;
        }
        return null;
    }

    public static boolean isUnlocked(EmoteDef def) {
        if (def == null) return false;
        if (def.isStarter()) return true;
        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getRankManager() != null && sc.getRankManager().getSelfRank().hasAtLeast(Rank.DEVELOPER)) {
            return true;
        }
        CosmeticEconomyManager econ = CosmeticEconomyManager.getInstance();
        return econ != null && econ.isUnlocked(CosmeticManager.getActiveAccountKey(), "emote_" + def.id());
    }

    public static boolean purchaseAndUnlock(EmoteDef def) {
        if (def == null || isUnlocked(def)) return true;
        CosmeticEconomyManager econ = CosmeticEconomyManager.getInstance();
        if (econ == null) return false;
        String key = CosmeticManager.getActiveAccountKey();
        if (!econ.spendCoins(key, def.coinPrice())) {
            return false;
        }
        econ.grantCosmeticUnlock(key, "emote_" + def.id());
        return true;
    }

    public static void triggerLocalEmote(String emoteId) {
        EmoteDef def = getById(emoteId);
        if (def == null || !isUnlocked(def)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        long now = System.currentTimeMillis();
        ActiveEmote active = new ActiveEmote(def.id(), now, def.durationMs());
        ACTIVE_BY_ENTITY_ID.put(mc.player.getId(), active);
        ACTIVE_BY_PLAYER_KEY.put(mc.player.getUUID().toString().toLowerCase(Locale.ROOT), active);
        ACTIVE_BY_PLAYER_KEY.put(mc.player.getName().getString().toLowerCase(Locale.ROOT), active);
        StarSocialClient.getInstance().broadcastEmote(def.id(), def.durationMs());
    }

    public static void triggerRemoteEmote(String uuid, String username, String emoteId, long durationMs) {
        EmoteDef def = getById(emoteId);
        if (def == null) return;
        long now = System.currentTimeMillis();
        long clamped = Math.max(500L, Math.min(15000L, durationMs));
        ActiveEmote active = new ActiveEmote(def.id(), now, clamped);
        if (uuid != null && !uuid.isBlank()) {
            ACTIVE_BY_PLAYER_KEY.put(uuid.trim().toLowerCase(Locale.ROOT), active);
        }
        if (username != null && !username.isBlank()) {
            ACTIVE_BY_PLAYER_KEY.put(username.trim().toLowerCase(Locale.ROOT), active);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null) {
            for (Player p : mc.level.players()) {
                if ((uuid != null && !uuid.isBlank() && p.getUUID().toString().equalsIgnoreCase(uuid))
                        || (username != null && !username.isBlank() && p.getName().getString().equalsIgnoreCase(username))) {
                    ACTIVE_BY_ENTITY_ID.put(p.getId(), active);
                    break;
                }
            }
        }
    }

    public static void tickCleanup() {
        long now = System.currentTimeMillis();
        ACTIVE_BY_ENTITY_ID.entrySet().removeIf(e -> e.getValue().isExpired(now));
        ACTIVE_BY_PLAYER_KEY.entrySet().removeIf(e -> e.getValue().isExpired(now));

        // Sync any queued remote emote keys onto live entity IDs
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null && !ACTIVE_BY_PLAYER_KEY.isEmpty()) {
            for (Player p : mc.level.players()) {
                if (ACTIVE_BY_ENTITY_ID.containsKey(p.getId())) continue;
                ActiveEmote byUuid = ACTIVE_BY_PLAYER_KEY.get(p.getUUID().toString().toLowerCase(Locale.ROOT));
                ActiveEmote byName = ACTIVE_BY_PLAYER_KEY.get(p.getName().getString().toLowerCase(Locale.ROOT));
                ActiveEmote match = byUuid != null ? byUuid : byName;
                if (match != null && !match.isExpired(now)) {
                    ACTIVE_BY_ENTITY_ID.put(p.getId(), match);
                }
            }
        }
    }

    public static void applyEmotePose(PlayerModel model, AvatarRenderState state) {
        if (model == null || state == null || state.id == 0) {
            return;
        }
        ActiveEmote active = ACTIVE_BY_ENTITY_ID.get(state.id);
        if (active == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (active.isExpired(now)) {
            ACTIVE_BY_ENTITY_ID.remove(state.id);
            return;
        }
        float p = active.progress(now);
        // Smooth fade in/out envelope
        float env = Math.min(1.0F, Math.min(p / 0.12F, (1.0F - p) / 0.15F));
        float t = (now - active.startedAtMs()) * 0.001F;

        switch (active.emoteId()) {
            case "wave" -> {
                model.rightArm.xRot = lerp(model.rightArm.xRot, -2.55F, env);
                model.rightArm.zRot = lerp(model.rightArm.zRot, 0.35F + (float) Math.sin(t * 11.0F) * 0.45F, env);
                model.head.zRot = lerp(model.head.zRot, (float) Math.sin(t * 5.0F) * 0.12F, env);
            }
            case "salute" -> {
                model.rightArm.xRot = lerp(model.rightArm.xRot, -1.95F, env);
                model.rightArm.yRot = lerp(model.rightArm.yRot, -0.55F, env);
                model.rightArm.zRot = lerp(model.rightArm.zRot, -0.25F, env);
                model.head.xRot = lerp(model.head.xRot, -0.08F, env);
            }
            case "gg_cheer" -> {
                float pump = (float) Math.sin(t * 12.0F) * 0.25F;
                model.rightArm.xRot = lerp(model.rightArm.xRot, -2.85F + pump, env);
                model.leftArm.xRot = lerp(model.leftArm.xRot, -2.85F - pump, env);
                model.rightArm.zRot = lerp(model.rightArm.zRot, 0.32F, env);
                model.leftArm.zRot = lerp(model.leftArm.zRot, -0.32F, env);
                model.head.xRot = lerp(model.head.xRot, -0.22F, env);
            }
            case "sit" -> {
                model.rightLeg.xRot = lerp(model.rightLeg.xRot, -1.42F, env);
                model.leftLeg.xRot = lerp(model.leftLeg.xRot, -1.42F, env);
                model.rightLeg.yRot = lerp(model.rightLeg.yRot, 0.18F, env);
                model.leftLeg.yRot = lerp(model.leftLeg.yRot, -0.18F, env);
                model.rightArm.xRot = lerp(model.rightArm.xRot, -0.35F, env);
                model.leftArm.xRot = lerp(model.leftArm.xRot, -0.35F, env);
            }
            case "dab" -> {
                model.rightArm.xRot = lerp(model.rightArm.xRot, -1.65F, env);
                model.rightArm.yRot = lerp(model.rightArm.yRot, -0.95F, env);
                model.leftArm.xRot = lerp(model.leftArm.xRot, -2.15F, env);
                model.leftArm.zRot = lerp(model.leftArm.zRot, -1.05F, env);
                model.head.xRot = lerp(model.head.xRot, 0.45F, env);
                model.head.yRot = lerp(model.head.yRot, -0.45F, env);
            }
            case "bow" -> {
                model.body.xRot = lerp(model.body.xRot, 0.55F, env);
                model.head.xRot = lerp(model.head.xRot, 0.48F, env);
                model.rightArm.xRot = lerp(model.rightArm.xRot, -0.55F, env);
                model.rightArm.yRot = lerp(model.rightArm.yRot, -0.65F, env);
                model.leftArm.xRot = lerp(model.leftArm.xRot, 0.25F, env);
                model.leftArm.zRot = lerp(model.leftArm.zRot, -0.35F, env);
            }
            case "star_dance" -> {
                float s = (float) Math.sin(t * 9.0F);
                float c = (float) Math.cos(t * 9.0F);
                model.body.zRot = lerp(model.body.zRot, s * 0.14F, env);
                model.head.zRot = lerp(model.head.zRot, -s * 0.22F, env);
                model.rightArm.xRot = lerp(model.rightArm.xRot, -1.4F + s * 0.85F, env);
                model.leftArm.xRot = lerp(model.leftArm.xRot, -1.4F - s * 0.85F, env);
                model.rightArm.zRot = lerp(model.rightArm.zRot, 0.45F + c * 0.25F, env);
                model.leftArm.zRot = lerp(model.leftArm.zRot, -0.45F - c * 0.25F, env);
                model.rightLeg.xRot = lerp(model.rightLeg.xRot, s * 0.35F, env);
                model.leftLeg.xRot = lerp(model.leftLeg.xRot, -s * 0.35F, env);
            }
            case "spin_jump" -> {
                float spin = t * 6.5F;
                model.rightArm.xRot = lerp(model.rightArm.xRot, -2.5F + (float) Math.sin(spin) * 0.45F, env);
                model.leftArm.xRot = lerp(model.leftArm.xRot, -2.5F + (float) Math.cos(spin) * 0.45F, env);
                model.body.yRot = lerp(model.body.yRot, (float) Math.sin(spin * 0.5F) * 0.45F, env);
                model.head.yRot = lerp(model.head.yRot, (float) Math.cos(spin * 0.5F) * 0.35F, env);
            }
            default -> {
            }
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    @SuppressWarnings("unused")
    private static void unusedImportsGuard(Entity e, UUID u) {
    }
}

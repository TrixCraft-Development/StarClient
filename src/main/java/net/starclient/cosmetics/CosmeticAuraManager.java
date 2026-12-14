package net.starclient.cosmetics;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

import java.awt.Color;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Spawns subtle world-space colored dust and themed accent particles for the active
 * Aura cosmetic, handles 1st-person peripheral feet rings vs. 3rd-person orbits,
 * and triggers crit/kill shockwave pulses.
 */
public final class CosmeticAuraManager {

    private static final long PULSE_DURATION_MS = 1100L;
    private static volatile long celebrateUntilMs = 0L;

    private CosmeticAuraManager() {
    }

    public static void reset() {
        celebrateUntilMs = 0L;
    }

    public static void onPlayerCritOrKill() {
        celebrateUntilMs = System.currentTimeMillis() + PULSE_DURATION_MS;
    }

    /**
     * Returns a smooth 1.0 -> 0.0 decay factor during the crit/kill shockwave window.
     */
    public static float getPulseFactor() {
        long now = System.currentTimeMillis();
        if (celebrateUntilMs <= now) {
            return 0.0f;
        }
        return Math.clamp((celebrateUntilMs - now) / (float) PULSE_DURATION_MS, 0.0f, 1.0f);
    }

    public static boolean shouldRenderWorldAura(Player player, CosmeticManager cosmetics) {
        if (player == null || cosmetics == null) return false;
        String mode = cosmetics.getAuraMode();
        if ("Only Sprinting".equals(mode)) {
            return player.isSprinting() || player.isFallFlying();
        }
        if ("Only Moving".equals(mode)) {
            double vx = player.getDeltaMovement().x;
            double vy = player.getDeltaMovement().y;
            double vz = player.getDeltaMovement().z;
            double speedSq = vx * vx + vy * vy + vz * vz;
            return speedSq > 0.002 || !player.onGround() || player.isFallFlying();
        }
        return true;
    }

    public static float getIntensityMultiplier(String intensity) {
        if ("Low".equals(intensity)) return 0.55f;
        if ("High".equals(intensity)) return 1.45f;
        return 1.0f;
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            reset();
            return;
        }
        Player player = client.player;
        if (player.isSpectator() || player.isInvisible()) return;

        CosmeticManager cosmetics = CosmeticManager.getInstance();
        if (cosmetics == null) return;

        String auraId = cosmetics.getEquippedAura();
        if (auraId == null || auraId.isEmpty() || "none".equals(auraId)) return;
        if (!shouldRenderWorldAura(player, cosmetics)) return;

        boolean isFirstPerson = client.options.getCameraType().isFirstPerson();
        if (isFirstPerson && cosmetics.isHideAuraInFirstPerson()) return;

        float intensityScale = getIntensityMultiplier(cosmetics.getAuraIntensity());
        float pulse = getPulseFactor();
        boolean movingFast = player.isSprinting() || player.isFallFlying();

        int spawnChance = Math.clamp(Math.round((movingFast ? 85 : 55) * intensityScale), 20, 100);
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        double vx = player.getDeltaMovement().x;
        double vz = player.getDeltaMovement().z;
        float timeSec = (System.currentTimeMillis() % 1_000_000L) * 0.001f;

        if (isFirstPerson) {
            // Keep eye level & crosshair completely clean: emit only low peripheral ground-ring sparks
            if (rng.nextInt(100) < spawnChance) {
                double angle = rng.nextDouble() * Math.PI * 2.0;
                double radius = 0.78 + rng.nextDouble() * 0.27;
                double px = player.getX() + Math.cos(angle) * radius;
                double pz = player.getZ() + Math.sin(angle) * radius;
                double py = player.getY() + 0.08 + rng.nextDouble() * 0.36;
                ParticleOptions dust = createThemedDust(auraId, timeSec, 0.75f);
                client.level.addParticle(dust, px, py, pz, -vx * 0.15, 0.015, -vz * 0.15);
            }
        } else {
            // 3rd-person world dust & sparks drifting smoothly around & behind the player
            int count = (movingFast && "High".equals(cosmetics.getAuraIntensity())) ? 2 : 1;
            for (int i = 0; i < count; i++) {
                if (rng.nextInt(100) >= spawnChance) continue;
                double angle = timeSec * 3.0 + rng.nextDouble() * Math.PI * 2.0;
                double radius = (movingFast ? 0.85 : 0.65) + rng.nextDouble() * 0.35;
                double px = player.getX() + Math.cos(angle) * radius;
                double pz = player.getZ() + Math.sin(angle) * radius;
                double py = player.getY() + 0.15 + rng.nextDouble() * 1.45;
                ParticleOptions p = (rng.nextInt(3) == 0)
                        ? resolveAccentParticle(auraId)
                        : createThemedDust(auraId, timeSec + i * 0.3f, 0.9f);
                client.level.addParticle(p, px, py, pz, -vx * 0.22, 0.018 + rng.nextDouble() * 0.02, -vz * 0.22);
            }
        }

        // Crit/Kill radial shockwave pulse
        if (pulse > 0.15f && player.tickCount % 3 == 0) {
            int burstCount = isFirstPerson ? 8 : Math.clamp(Math.round(10 * intensityScale), 6, 14);
            double ringY = isFirstPerson ? (player.getY() + 0.20) : (player.getY() + 0.85);
            double ringR = 0.85 + (1.0f - pulse) * 0.65;
            for (int i = 0; i < burstCount; i++) {
                double theta = (Math.PI * 2.0 * i) / burstCount;
                double px = player.getX() + Math.cos(theta) * ringR;
                double pz = player.getZ() + Math.sin(theta) * ringR;
                double pvx = Math.cos(theta) * 0.06;
                double pvz = Math.sin(theta) * 0.06;
                ParticleOptions p = (i % 3 == 0)
                        ? resolveAccentParticle(auraId)
                        : createThemedDust(auraId, timeSec + i * 0.15f, 1.05f);
                client.level.addParticle(p, px, ringY, pz, pvx, 0.02, pvz);
            }
        }
    }

    private static DustParticleOptions createThemedDust(String auraId, float timeSec, float scale) {
        int rgb = switch (auraId) {
            case "stardust" -> (timeSec % 1.0f > 0.5f) ? 0xFDE047 : 0xFFFFFF;
            case "hearts" -> 0xFB7185;
            case "flame" -> (timeSec % 0.8f > 0.4f) ? 0xF97316 : 0xEF4444;
            case "snow" -> 0xBAE6FD;
            case "portal" -> 0xA855F7;
            case "chroma" -> Color.HSBtoRGB((timeSec * 0.45f) % 1.0f, 0.85f, 1.0f) & 0x00FFFFFF;
            case "sakura_swirl" -> 0xF9A8D4;
            case "emerald_wisps" -> 0x34D399;
            case "cyber_matrix" -> (timeSec % 0.9f > 0.45f) ? 0x22D3EE : 0x10B981;
            case "lightning_storm" -> 0x38BDF8;
            case "solar_eclipse" -> 0xFBBF24;
            case "celestial_nova" -> (timeSec % 1.0f > 0.5f) ? 0x818CF8 : 0x38BDF8;
            default -> 0x38BDF8;
        };
        return new DustParticleOptions(rgb, scale);
    }

    private static ParticleOptions resolveAccentParticle(String auraId) {
        return switch (auraId) {
            case "stardust" -> ParticleTypes.END_ROD;
            case "hearts" -> ParticleTypes.HEART;
            case "flame" -> ParticleTypes.FLAME;
            case "snow" -> ParticleTypes.SNOWFLAKE;
            case "portal" -> ParticleTypes.PORTAL;
            case "chroma" -> ParticleTypes.ENCHANT;
            case "sakura_swirl" -> ParticleTypes.CHERRY_LEAVES;
            case "emerald_wisps" -> ParticleTypes.HAPPY_VILLAGER;
            case "cyber_matrix" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "lightning_storm" -> ParticleTypes.ELECTRIC_SPARK;
            case "solar_eclipse" -> ParticleTypes.FLAME;
            case "celestial_nova" -> ParticleTypes.END_ROD;
            default -> ParticleTypes.END_ROD;
        };
    }
}

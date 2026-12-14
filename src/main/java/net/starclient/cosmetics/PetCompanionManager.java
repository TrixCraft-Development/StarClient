package net.starclient.cosmetics;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Simulates smooth world-space companion pet follow physics (aerial shoulder-hover
 * and ground-snapping walk/hop companions), reactive crit/kill celebrations,
 * and 15-second AFK rest/nap poses.
 */
public final class PetCompanionManager {

    public record PetRenderSnapshot(
            double x,
            double y,
            double z,
            float yaw,
            float walkPhase,
            float speed,
            boolean aerial,
            boolean afk,
            float celebrateFactor
    ) {}

    private static final int AFK_THRESHOLD_TICKS = 300; // 15 seconds at 20 TPS

    private static boolean initialized = false;
    private static String activePetId = null;

    private static double curX, curY, curZ;
    private static double prevX, prevY, prevZ;
    private static double velX, velY, velZ;
    private static float curYaw, prevYaw;
    private static float walkPhase, prevWalkPhase;
    private static float curSpeed, prevSpeed;
    private static double lastPlayerX, lastPlayerY, lastPlayerZ;
    private static int afkTicks = 0;
    private static long celebrateUntilMs = 0L;
    private static long lastTickNanos = 0L;

    private PetCompanionManager() {
    }

    public static boolean isAerial(String petId) {
        if (petId == null) return false;
        return switch (petId) {
            case "pet_star_wisp", "pet_mini_dragon", "pet_cyber_drone", "pet_phoenix_chick" -> true;
            default -> false;
        };
    }

    public static void reset() {
        initialized = false;
        activePetId = null;
        velX = velY = velZ = 0.0;
        walkPhase = prevWalkPhase = 0.0f;
        curSpeed = prevSpeed = 0.0f;
        afkTicks = 0;
        celebrateUntilMs = 0L;
        lastTickNanos = 0L;
    }

    public static void onPlayerCritOrKill() {
        celebrateUntilMs = System.currentTimeMillis() + 1400L;
        afkTicks = 0;
    }

    public static void onClientTick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            reset();
            return;
        }
        CosmeticManager cosmetics = CosmeticManager.getInstance();
        String petId = cosmetics != null ? cosmetics.getEquippedPet() : null;
        if (petId == null || petId.isEmpty() || "none".equals(petId)) {
            reset();
            return;
        }
        if (!petId.equals(activePetId)) {
            reset();
            activePetId = petId;
        }

        Player player = client.player;
        Level level = client.level;
        boolean aerial = isAerial(petId);

        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();

        // Update AFK state from movement/actions
        double movedSq = Math.pow(px - lastPlayerX, 2) + Math.pow(py - lastPlayerY, 2) + Math.pow(pz - lastPlayerZ, 2);
        if (movedSq > 0.0004 || player.isSprinting() || player.isUsingItem() || player.isShiftKeyDown()) {
            afkTicks = 0;
        } else {
            afkTicks = Math.min(AFK_THRESHOLD_TICKS + 40, afkTicks + 1);
        }
        lastPlayerX = px;
        lastPlayerY = py;
        lastPlayerZ = pz;

        float bodyYawRad = (float) Math.toRadians(player.yBodyRot);
        // Right vector and back vector in Minecraft coordinates (yaw 0 = +Z, 90 = -X)
        double backX = Math.sin(bodyYawRad);
        double backZ = -Math.cos(bodyYawRad);
        double rightX = -Math.cos(bodyYawRad);
        double rightZ = -Math.sin(bodyYawRad);

        double targetX = px + rightX * (aerial ? 0.72 : 0.82) + backX * (aerial ? 0.35 : 0.95);
        double targetZ = pz + rightZ * (aerial ? 0.72 : 0.82) + backZ * (aerial ? 0.35 : 0.95);
        double targetY;
        boolean afk = afkTicks >= AFK_THRESHOLD_TICKS;

        if (aerial) {
            float t = (System.currentTimeMillis() % 1_000_000L) * 0.004f;
            targetY = py + (afk ? 1.12 : 1.52) + Math.sin(t) * 0.09;
        } else {
            double groundY = findGroundY(level, targetX, py, targetZ);
            if (!Double.isNaN(groundY)) {
                targetY = groundY;
            } else {
                // Player is flying / crossing a deep gap -> hover gently to catch up
                targetY = py + 0.35;
            }
        }

        if (!initialized) {
            curX = prevX = targetX;
            curY = prevY = targetY;
            curZ = prevZ = targetZ;
            curYaw = prevYaw = player.yBodyRot;
            initialized = true;
            lastTickNanos = System.nanoTime();
            return;
        }

        prevX = curX;
        prevY = curY;
        prevZ = curZ;
        prevYaw = curYaw;
        prevWalkPhase = walkPhase;
        prevSpeed = curSpeed;

        double dx = targetX - curX;
        double dy = targetY - curY;
        double dz = targetZ - curZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq > 256.0) {
            // Teleport snap if player warped/teleported far away
            curX = prevX = targetX;
            curY = prevY = targetY;
            curZ = prevZ = targetZ;
            velX = velY = velZ = 0.0;
        } else {
            double stiffnessXZ = aerial ? 0.22 : 0.24;
            double dampingXZ = aerial ? 0.56 : 0.52;
            double stiffnessY = aerial ? 0.20 : 0.32;
            double dampingY = aerial ? 0.58 : 0.50;

            velX = (velX + dx * stiffnessXZ) * dampingXZ;
            velY = (velY + dy * stiffnessY) * dampingY;
            velZ = (velZ + dz * stiffnessXZ) * dampingXZ;

            curX += velX;
            curY += velY;
            curZ += velZ;
        }

        double stepX = curX - prevX;
        double stepZ = curZ - prevZ;
        double horizSpeed = Math.sqrt(stepX * stepX + stepZ * stepZ);
        curSpeed = Math.clamp((float) (horizSpeed * 3.5), 0.0f, 1.4f);

        if (horizSpeed > 0.012) {
            walkPhase += (float) (horizSpeed * 4.5);
            float moveYaw = (float) Math.toDegrees(Math.atan2(-stepX, stepZ));
            curYaw = approachAngle(curYaw, moveYaw, 18.0f);
        } else {
            curYaw = approachAngle(curYaw, player.yBodyRot, 10.0f);
        }

        long nowMs = System.currentTimeMillis();
        if (celebrateUntilMs > nowMs && (player.tickCount % 4 == 0)) {
            ParticleOptions particle = switch (petId) {
                case "pet_phoenix_chick" -> ParticleTypes.FLAME;
                case "pet_star_wisp" -> ParticleTypes.END_ROD;
                case "pet_mini_dragon" -> ParticleTypes.PORTAL;
                case "pet_cyber_drone" -> ParticleTypes.ELECTRIC_SPARK;
                default -> ParticleTypes.HEART;
            };
            level.addParticle(particle, curX, curY + (aerial ? 0.25 : 0.55), curZ, 0.0, 0.05, 0.0);
        }

        lastTickNanos = System.nanoTime();
    }

    public static PetRenderSnapshot getSnapshot(String petId) {
        if (!initialized || petId == null || !petId.equals(activePetId)) {
            return null;
        }
        float alpha = lastTickNanos == 0L
                ? 1.0f
                : Math.clamp((System.nanoTime() - lastTickNanos) / 50_000_000.0f, 0.0f, 1.0f);
        double ix = Mth.lerp(alpha, prevX, curX);
        double iy = Mth.lerp(alpha, prevY, curY);
        double iz = Mth.lerp(alpha, prevZ, curZ);
        float iYaw = Mth.rotLerp(alpha, prevYaw, curYaw);
        float iWalk = Mth.lerp(alpha, prevWalkPhase, walkPhase);
        float iSpeed = Mth.lerp(alpha, prevSpeed, curSpeed);

        long nowMs = System.currentTimeMillis();
        float celebrate = celebrateUntilMs > nowMs
                ? Math.clamp((celebrateUntilMs - nowMs) / 1400.0f, 0.0f, 1.0f)
                : 0.0f;
        return new PetRenderSnapshot(
                ix, iy, iz,
                iYaw,
                iWalk,
                iSpeed,
                isAerial(petId),
                afkTicks >= AFK_THRESHOLD_TICKS,
                celebrate
        );
    }

    private static double findGroundY(Level level, double x, double refY, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int topCheck = Mth.floor(refY) + 2;
        int bottomCheck = Mth.floor(refY) - 3;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int by = topCheck; by >= bottomCheck; by--) {
            pos.set(bx, by, bz);
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                double maxY = shape.max(Direction.Axis.Y);
                if (maxY > 0.0) {
                    return by + maxY;
                }
            }
        }
        return Double.NaN;
    }

    private static float approachAngle(float current, float target, float maxStepDeg) {
        float diff = Mth.wrapDegrees(target - current);
        if (diff > maxStepDeg) diff = maxStepDeg;
        if (diff < -maxStepDeg) diff = -maxStepDeg;
        return current + diff;
    }
}

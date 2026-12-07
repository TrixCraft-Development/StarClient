package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.starclient.gui.ToastNotificationManager;

import java.util.Locale;

/**
 * Adaptive 1% Low Micro-Stutter Shield (Combat / Fast-Motion Guard).
 * <p>
 * Automatically detects PvP combat or sustained rapid motion/camera flicks (plus an optional
 * manual hotkey toggle) and temporarily freezes non-urgent background chunk rebuilds, Distant Horizons
 * generation, and dynamic render-distance / resolution steps, then ramps work back in smoothly.
 */
public final class MicroStutterShield {
    public enum ShieldReason {
        INACTIVE,
        PVP_COMBAT,
        FAST_MOTION,
        MANUAL
    }

    private static final double MOTION_ELYTRA_SPEED_THRESHOLD = 0.65; // blocks/tick horizontal
    private static final double RAPID_TURN_DEG_PER_SEC = 240.0;
    private static final long RAPID_TURN_SUSTAIN_MS = 120L;
    private static final long RELEASE_RAMP_MS = 1500L;

    private static volatile boolean manualOverride = false;
    private static volatile long combatUntilMs = 0L;
    private static volatile long motionUntilMs = 0L;
    private static volatile long lastActiveEndMs = 0L;
    private static volatile boolean wasActive = false;
    private static volatile ShieldReason activeReason = ShieldReason.INACTIVE;

    // Camera angular velocity tracker (render/tick thread)
    private static float prevYaw = 0.0F;
    private static float prevPitch = 0.0F;
    private static long prevSampleNs = 0L;
    private static double emaAngularVelDegPerSec = 0.0;
    private static long rapidTurnStartMs = 0L;
    private static boolean hasPrevCamera = false;

    private MicroStutterShield() {
    }

    public static void onPvpCombatEvent() {
        if (!PerformanceState.isEnabled() || !PerformanceState.isMicroStutterShieldEnabled()) {
            return;
        }
        String mode = PerformanceState.getShieldAutoTriggerMode();
        if ("Manual Only".equals(mode)) {
            return;
        }
        long holdMs = Math.round(Math.clamp(PerformanceState.getShieldCombatHoldSec(), 3.0, 15.0) * 1000.0);
        combatUntilMs = Math.max(combatUntilMs, System.currentTimeMillis() + holdMs);
    }

    public static void onPlayerDamaged(Player player) {
        if (player == null) {
            return;
        }
        onPvpCombatEvent();
    }

    public static void toggleManual() {
        if (!PerformanceState.isEnabled() || !PerformanceState.isMicroStutterShieldEnabled()) {
            manualOverride = false;
            ToastNotificationManager.pushToast("perf:shield", "Micro-Stutter Shield",
                    "Enable Performance + Micro-Stutter Shield first", "SHIELD", 0xFFFBBF24, 2400L);
            return;
        }
        manualOverride = !manualOverride;
        updateActiveState(System.currentTimeMillis());
        ToastNotificationManager.pushToast("perf:shield", "Micro-Stutter Shield",
                manualOverride ? "Manual Lock: ON (Background churn frozen)" : "Manual Lock: OFF (Auto mode)",
                "SHIELD", manualOverride ? 0xFFA78BFA : 0xFF38BDF8, 2500L);
    }

    /**
     * Samples camera rotation at full frame cadence to catch sustained flicks quickly and zero-GC.
     */
    public static void sampleCameraFrame(float yaw, float pitch) {
        if (!PerformanceState.isEnabled() || !PerformanceState.isMicroStutterShieldEnabled()) {
            hasPrevCamera = false;
            emaAngularVelDegPerSec = 0.0;
            rapidTurnStartMs = 0L;
            return;
        }
        if (!"Combat + Fast Motion".equals(PerformanceState.getShieldAutoTriggerMode())) {
            hasPrevCamera = false;
            emaAngularVelDegPerSec = 0.0;
            rapidTurnStartMs = 0L;
            return;
        }

        long nowNs = System.nanoTime();
        if (!hasPrevCamera) {
            prevYaw = yaw;
            prevPitch = pitch;
            prevSampleNs = nowNs;
            hasPrevCamera = true;
            return;
        }

        long dtNs = nowNs - prevSampleNs;
        if (dtNs < 2_000_000L) {
            return; // Avoid divide spikes if called twice within 2ms
        }
        prevSampleNs = nowNs;

        float dYaw = wrapDegrees(yaw - prevYaw);
        float dPitch = pitch - prevPitch;
        prevYaw = yaw;
        prevPitch = pitch;

        if (dtNs > 250_000_000L) {
            emaAngularVelDegPerSec = 0.0;
            rapidTurnStartMs = 0L;
            return;
        }

        double dtSec = dtNs / 1_000_000_000.0;
        double angVel = Math.hypot(dYaw, dPitch) / dtSec;
        emaAngularVelDegPerSec = emaAngularVelDegPerSec == 0.0
                ? angVel
                : (emaAngularVelDegPerSec * 0.72 + angVel * 0.28);

        long nowMs = System.currentTimeMillis();
        if (emaAngularVelDegPerSec >= RAPID_TURN_DEG_PER_SEC) {
            if (rapidTurnStartMs == 0L) {
                rapidTurnStartMs = nowMs;
            } else if ((nowMs - rapidTurnStartMs) >= RAPID_TURN_SUSTAIN_MS) {
                motionUntilMs = Math.max(motionUntilMs, nowMs + 1800L);
            }
        } else {
            rapidTurnStartMs = 0L;
        }
    }

    public static void onClientTick(Minecraft client) {
        if (!PerformanceState.isEnabled() || !PerformanceState.isMicroStutterShieldEnabled()
                || client == null || client.level == null || client.player == null
                || !client.isWindowActive() || client.gui.screen() != null) {
            resetTransient();
            return;
        }

        long nowMs = System.currentTimeMillis();
        String mode = PerformanceState.getShieldAutoTriggerMode();
        if ("Manual Only".equals(mode)) {
            combatUntilMs = 0L;
            motionUntilMs = 0L;
        } else if ("Combat Only".equals(mode)) {
            motionUntilMs = 0L;
        } else {
            // Elytra high-speed traversal guard
            Player player = client.player;
            if (player.isFallFlying()) {
                Vec3 delta = player.getDeltaMovement();
                if (Math.hypot(delta.x, delta.z) > MOTION_ELYTRA_SPEED_THRESHOLD) {
                    motionUntilMs = Math.max(motionUntilMs, nowMs + 2000L);
                }
            }
            sampleCameraFrame(player.getYRot(), player.getXRot());
        }

        updateActiveState(nowMs);
    }

    private static void updateActiveState(long nowMs) {
        ShieldReason next;
        if (manualOverride) {
            next = ShieldReason.MANUAL;
        } else if (nowMs < combatUntilMs) {
            next = ShieldReason.PVP_COMBAT;
        } else if (nowMs < motionUntilMs) {
            next = ShieldReason.FAST_MOTION;
        } else {
            next = ShieldReason.INACTIVE;
        }

        boolean nowActive = (next != ShieldReason.INACTIVE);
        if (wasActive && !nowActive) {
            lastActiveEndMs = nowMs;
        }
        wasActive = nowActive;
        activeReason = next;
    }

    private static void resetTransient() {
        combatUntilMs = 0L;
        motionUntilMs = 0L;
        rapidTurnStartMs = 0L;
        emaAngularVelDegPerSec = 0.0;
        hasPrevCamera = false;
        if (manualOverride && (!PerformanceState.isEnabled() || !PerformanceState.isMicroStutterShieldEnabled())) {
            manualOverride = false;
        }
        updateActiveState(System.currentTimeMillis());
    }

    public static boolean isActive() {
        return activeReason != ShieldReason.INACTIVE;
    }

    public static ShieldReason getReason() {
        return activeReason;
    }

    public static double getRemainingSeconds() {
        long now = System.currentTimeMillis();
        return switch (activeReason) {
            case MANUAL -> -1.0;
            case PVP_COMBAT -> Math.max(0.0, (combatUntilMs - now) / 1000.0);
            case FAST_MOTION -> Math.max(0.0, (motionUntilMs - now) / 1000.0);
            case INACTIVE -> 0.0;
        };
    }

    /**
     * Returns 0.0 while active, smoothly ramps 0.25 -&gt; 1.0 over 1.5s after release, and 1.0 when idle.
     */
    public static double getReleaseRampFactor() {
        if (isActive()) {
            return 0.0;
        }
        long ended = lastActiveEndMs;
        if (ended <= 0L) {
            return 1.0;
        }
        long elapsed = System.currentTimeMillis() - ended;
        if (elapsed <= 0L) {
            return 0.25;
        }
        if (elapsed >= RELEASE_RAMP_MS) {
            return 1.0;
        }
        double t = (double) elapsed / RELEASE_RAMP_MS;
        return 0.25 + 0.75 * t;
    }

    public static String getShortReason() {
        return switch (activeReason) {
            case MANUAL -> "Manual";
            case PVP_COMBAT -> "PvP";
            case FAST_MOTION -> "Motion";
            case INACTIVE -> "Idle";
        };
    }

    public static String getStatusTag() {
        ShieldReason reason = activeReason;
        return switch (reason) {
            case MANUAL -> "Manual";
            case PVP_COMBAT -> String.format(Locale.US, "PvP (%.1fs)", getRemainingSeconds());
            case FAST_MOTION -> String.format(Locale.US, "Motion (%.1fs)", getRemainingSeconds());
            case INACTIVE -> getReleaseRampFactor() < 0.999 ? "Ramping" : "Idle";
        };
    }

    private static float wrapDegrees(float deg) {
        float d = deg % 360.0F;
        if (d >= 180.0F) d -= 360.0F;
        if (d < -180.0F) d += 360.0F;
        return d;
    }
}

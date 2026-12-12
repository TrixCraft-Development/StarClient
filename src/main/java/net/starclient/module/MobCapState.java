package net.starclient.module;

import net.starclient.util.SoundCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ColorModeSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.NumberSetting;

import java.util.Locale;

/**
 * State, cached local mob-cap scanner, and pinned AFK sphere center for the
 * {@code Mob Cap & Spheres} WORLD module.
 */
public final class MobCapState {
    public static final double NO_SPAWN_RADIUS = 24.0;
    public static final double RANDOM_DESPAWN_RADIUS = 32.0;
    public static final double INSTANT_DESPAWN_RADIUS = 128.0;

    public static final int CAP_HOSTILE = MobCategory.MONSTER.getMaxInstancesPerChunk();   // 70
    public static final int CAP_PASSIVE = MobCategory.CREATURE.getMaxInstancesPerChunk();  // 10
    public static final int CAP_WATER = MobCategory.WATER_CREATURE.getMaxInstancesPerChunk()
            + MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk();                         // 25 (5 + 20)
    public static final int CAP_AMBIENT = MobCategory.AMBIENT.getMaxInstancesPerChunk();   // 15

    public record MobCapSnapshot(
            int hostile,
            int passive,
            int water,
            int ambient,
            int hostileInside24m,
            int hostileIn24To128m,
            int ignoredPersistent
    ) {
        public static final MobCapSnapshot EMPTY = new MobCapSnapshot(0, 0, 0, 0, 0, 0, 0);
    }

    private static Module module;

    // Directly bound settings (zero HashMap lookups on render path)
    private static BooleanSetting sShowHud;
    private static ModeSetting sHudPosition;
    private static BooleanSetting sShowAllCategories;
    private static BooleanSetting sExcludePersistent;

    private static BooleanSetting sShowSpheres;
    private static ModeSetting sSphereStyle;
    private static BooleanSetting sShow24m;
    private static BooleanSetting sShow32m;
    private static BooleanSetting sShow128m;
    private static BooleanSetting sShowSphereLabels;
    private static NumberSetting sLineThickness;
    private static BooleanSetting sUseClientColor;
    private static ColorModeSetting sColor;
    private static BooleanSetting sDistinctSphereColors;

    private static BooleanSetting sActionPinNow;
    private static BooleanSetting sActionClearPin;

    // Pinned AFK spot state (per-dimension, auto-cleared on disconnect/dimension swap)
    private static Vec3 pinnedCenter = null;
    private static String pinnedDimension = null;

    // Cached mob-cap scan (refreshed at most every 200ms)
    private static long lastScanMs = 0L;
    private static MobCapSnapshot cachedSnapshot = MobCapSnapshot.EMPTY;

    private MobCapState() {}

    public static void setModule(Module mod) {
        module = mod;
    }

    public static void bindSettings() {
        if (module == null) return;
        sShowHud = boolSetting("Show Mob Cap HUD");
        sHudPosition = modeSetting("HUD Position");
        sShowAllCategories = boolSetting("Show All Categories");
        sExcludePersistent = boolSetting("Exclude Named & Riding");

        sShowSpheres = boolSetting("Show 3D Spheres");
        sSphereStyle = modeSetting("Sphere Style");
        sShow24m = boolSetting("Show 24m No-Spawn");
        sShow32m = boolSetting("Show 32m Despawn Ring");
        sShow128m = boolSetting("Show 128m Instant Despawn");
        sShowSphereLabels = boolSetting("Show 3D Labels");
        sLineThickness = numSetting("Line Thickness");
        sUseClientColor = boolSetting("Use Client Color");
        sColor = colorSetting("Color");
        sDistinctSphereColors = boolSetting("Distinct Sphere Colors");

        sActionPinNow = boolSetting("Pin Current Position");
        sActionClearPin = boolSetting("Clear Pinned Spot");
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    public static boolean isShowHud() {
        return readBool(sShowHud, true);
    }

    public static String getHudPosition() {
        return sHudPosition != null ? sHudPosition.getValue() : "Top Right";
    }

    public static boolean isShowAllCategories() {
        return readBool(sShowAllCategories, true);
    }

    public static boolean isExcludePersistent() {
        return readBool(sExcludePersistent, true);
    }

    public static boolean isShowSpheres() {
        return readBool(sShowSpheres, true);
    }

    public static String getSphereStyle() {
        return sSphereStyle != null ? sSphereStyle.getValue() : "Rings";
    }

    public static boolean isShow24m() {
        return readBool(sShow24m, true);
    }

    public static boolean isShow32m() {
        return readBool(sShow32m, true);
    }

    public static boolean isShow128m() {
        return readBool(sShow128m, true);
    }

    public static boolean isShowSphereLabels() {
        return readBool(sShowSphereLabels, true);
    }

    public static float getLineThickness() {
        return (float) readNum(sLineThickness, 1.5);
    }

    public static boolean isUseClientColor() {
        return readBool(sUseClientColor, true);
    }

    public static boolean isDistinctSphereColors() {
        return readBool(sDistinctSphereColors, true);
    }

    public static int getOverlayColor() {
        if (isUseClientColor()) {
            StarClient sc = StarClient.getInstance();
            if (sc != null && sc.getClientSettings() != null) {
                return sc.getClientSettings().getMenuAccentColor() | 0xFF000000;
            }
        }
        if (sColor != null) {
            return sColor.getColor() | 0xFF000000;
        }
        return 0xFF38BDF8;
    }

    public static int getCardBackgroundColor() {
        if (isUseClientColor()) {
            StarClient sc = StarClient.getInstance();
            ClientSettings cs = sc != null ? sc.getClientSettings() : null;
            if (cs != null) {
                return (cs.getMenuBackgroundColor() & 0x00FFFFFF) | 0xEB000000;
            }
        }
        return 0xEB0F172A;
    }

    public static boolean isPinned() {
        return pinnedCenter != null;
    }

    public static Vec3 getPinnedCenter() {
        return pinnedCenter;
    }

    /**
     * Returns the active sphere center: the pinned AFK spot if set, otherwise the player's position.
     */
    public static Vec3 getActiveCenter(Minecraft client) {
        if (pinnedCenter != null) {
            return pinnedCenter;
        }
        if (client != null && client.player != null) {
            return new Vec3(client.player.getX(), client.player.getY(), client.player.getZ());
        }
        return null;
    }

    public static void pinAtPlayer(Minecraft client) {
        if (client == null || client.player == null || client.level == null) return;
        pinnedCenter = new Vec3(
                Math.floor(client.player.getX()) + 0.5,
                Math.floor(client.player.getY()) + 0.5,
                Math.floor(client.player.getZ()) + 0.5
        );
        pinnedDimension = client.level.dimension().identifier().toString();
        lastScanMs = 0L;
        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15F));
        ToastNotificationManager.pushToast(
                "mobcap:pin",
                "Mob Cap AFK Spot",
                String.format(Locale.ROOT, "Locked at %d, %d, %d",
                        (int) Math.floor(pinnedCenter.x),
                        (int) Math.floor(pinnedCenter.y),
                        (int) Math.floor(pinnedCenter.z)),
                "PINNED",
                getOverlayColor()
        );
    }

    public static void clearPin(Minecraft client, boolean notify) {
        boolean hadPin = pinnedCenter != null;
        pinnedCenter = null;
        pinnedDimension = null;
        lastScanMs = 0L;
        if (notify && hadPin && client != null) {
            client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 0.85F));
            ToastNotificationManager.pushToast(
                    "mobcap:pin",
                    "Mob Cap AFK Spot",
                    "Spheres now follow your position",
                    "LIVE",
                    0xFF94A3B8
            );
        }
    }

    public static void togglePinAtPlayer(Minecraft client) {
        if (client == null || client.player == null || client.level == null) return;
        if (pinnedCenter != null) {
            clearPin(client, true);
        } else {
            pinAtPlayer(client);
        }
    }

    /**
     * Processes ClickGUI button actions and dimension/disconnect resets once per tick.
     */
    public static void onClientTick(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            if (pinnedCenter != null) {
                clearPin(null, false);
            }
            cachedSnapshot = MobCapSnapshot.EMPTY;
            return;
        }

        if (pinnedDimension != null) {
            String curDim = client.level.dimension().identifier().toString();
            if (!curDim.equals(pinnedDimension)) {
                clearPin(null, false);
            }
        }

        if (sActionPinNow != null && sActionPinNow.getValue()) {
            sActionPinNow.setValue(false);
            pinAtPlayer(client);
        }
        if (sActionClearPin != null && sActionClearPin.getValue()) {
            sActionClearPin.setValue(false);
            clearPin(client, true);
        }
    }

    /**
     * Counts loaded entities within 128 blocks of the active center (cached up to 200ms).
     */
    public static MobCapSnapshot getSnapshot(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            return MobCapSnapshot.EMPTY;
        }
        long now = System.currentTimeMillis();
        if (now - lastScanMs < 200L || !ScannerBudget.hasBudget(35_000L)) {
            return cachedSnapshot;
        }
        lastScanMs = now;
        long scanStartNs = System.nanoTime();

        Vec3 center = getActiveCenter(client);
        if (center == null) {
            cachedSnapshot = MobCapSnapshot.EMPTY;
            return cachedSnapshot;
        }

        ClientLevel level = client.level;
        boolean excludePersistent = isExcludePersistent();
        double r24Sq = NO_SPAWN_RADIUS * NO_SPAWN_RADIUS;
        double r128Sq = INSTANT_DESPAWN_RADIUS * INSTANT_DESPAWN_RADIUS;

        int hostile = 0;
        int passive = 0;
        int water = 0;
        int ambient = 0;
        int hostileIn24 = 0;
        int hostileIn24To128 = 0;
        int ignored = 0;

        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !mob.isAlive()) {
                continue;
            }
            MobCategory cat = mob.getType().getCategory();
            if (cat == MobCategory.MISC) {
                continue;
            }

            double dx = mob.getX() - center.x;
            double dy = mob.getY() - center.y;
            double dz = mob.getZ() - center.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > r128Sq) {
                continue;
            }

            if (excludePersistent && (mob.hasCustomName() || mob.isPassenger() || mob.isPersistenceRequired())) {
                ignored++;
                continue;
            }

            switch (cat) {
                case MONSTER -> {
                    hostile++;
                    if (distSq <= r24Sq) {
                        hostileIn24++;
                    } else {
                        hostileIn24To128++;
                    }
                }
                case CREATURE -> passive++;
                case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE -> water++;
                case AMBIENT -> ambient++;
                default -> {
                }
            }
        }

        cachedSnapshot = new MobCapSnapshot(hostile, passive, water, ambient, hostileIn24, hostileIn24To128, ignored);
        ScannerBudget.consumeNs(System.nanoTime() - scanStartNs);
        return cachedSnapshot;
    }

    private static BooleanSetting boolSetting(String name) {
        return module != null && module.getSetting(name) instanceof BooleanSetting bs ? bs : null;
    }

    private static NumberSetting numSetting(String name) {
        return module != null && module.getSetting(name) instanceof NumberSetting ns ? ns : null;
    }

    private static ModeSetting modeSetting(String name) {
        return module != null && module.getSetting(name) instanceof ModeSetting ms ? ms : null;
    }

    private static ColorModeSetting colorSetting(String name) {
        return module != null && module.getSetting(name) instanceof ColorModeSetting cms ? cms : null;
    }

    private static boolean readBool(BooleanSetting s, boolean fallback) {
        return s != null ? s.getValue() : fallback;
    }

    private static double readNum(NumberSetting s, double fallback) {
        return s != null ? s.getValue() : fallback;
    }
}

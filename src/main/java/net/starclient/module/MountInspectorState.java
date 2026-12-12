package net.starclient.module;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.animal.equine.ZombieHorse;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ColorModeSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.NumberSetting;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * State, vanilla-accurate physics math, and target/herd lookup for the
 * {@code Mount Inspector} module (Horses, Donkeys, Mules, Camels, Llamas,
 * Happy Ghasts, Striders, Pigs, Wolves, Cats, and Parrots).
 */
public final class MountInspectorState {
    // Exact Minecraft Java Edition horse speed conversion (blocks/sec = movementSpeed * 42.157787584)
    private static final double SPEED_ATTR_TO_BPS = 42.157787584;

    // Vanilla genetic min-max bounds
    public static final double HORSE_SPEED_MIN_ATTR = 0.1125;
    public static final double HORSE_SPEED_MAX_ATTR = 0.3375;
    public static final double HORSE_JUMP_MIN_ATTR = 0.40;
    public static final double HORSE_JUMP_MAX_ATTR = 1.00;
    public static final double HORSE_HEALTH_MIN = 15.0;
    public static final double HORSE_HEALTH_MAX = 30.0;

    public enum SubjectKind {
        HORSE("Horse"),
        DONKEY("Donkey"),
        MULE("Mule"),
        SKELETON_HORSE("Skeleton Horse"),
        ZOMBIE_HORSE("Zombie Horse"),
        LLAMA("Llama"),
        TRADER_LLAMA("Trader Llama"),
        CAMEL("Camel"),
        HAPPY_GHAST("Happy Ghast"),
        STRIDER("Strider"),
        PIG("Saddled Pig"),
        WOLF("Wolf"),
        CAT("Cat"),
        PARROT("Parrot");

        public final String label;

        SubjectKind(String label) {
            this.label = label;
        }

        public boolean isPet() {
            return this == WOLF || this == CAT || this == PARROT;
        }

        public boolean isHerdRatedMount() {
            return this == HORSE || this == DONKEY || this == MULE
                    || this == SKELETON_HORSE || this == ZOMBIE_HORSE
                    || this == LLAMA || this == TRADER_LLAMA || this == CAMEL;
        }
    }

    public record MountStats(
            LivingEntity entity,
            SubjectKind kind,
            String displayName,
            String variantDetail,
            ItemStack icon,
            int ratingPercent, // -1 if not applicable (pets/fixed mounts)
            String tierLabel,
            int tierColor,
            boolean hasSpeed,
            double speedBps,
            double speedNorm,
            boolean hasJump,
            double jumpBlocks,
            double jumpNorm,
            double health,
            double maxHealth,
            double healthNorm,
            int chestSlots, // -1 if not chestable, 0 if chestable without chest
            int maxChestSlots,
            int llamaStrength, // 1..5 or -1
            double attackDamage, // >0 for wolves
            int armorValue,
            ItemStack bodyGear,
            boolean isBaby,
            boolean isTamed,
            boolean isSaddled,
            boolean isSitting,
            int passengerSeats,
            String ownerName,
            String collarColorName
    ) {
    }

    public record HerdScan(MountStats bestMount, List<MountStats> allMounts) {
    }

    private static Module module;
    private static BooleanSetting sShowHudOverlay;
    private static BooleanSetting sShowInventoryPanel;
    private static BooleanSetting sShowWhileRiding;
    private static BooleanSetting sInspectPets;
    private static BooleanSetting sHighlightBestInHerd;
    private static BooleanSetting sShowAllHerdTiers;
    private static NumberSetting sInspectRange;
    private static NumberSetting sHerdRange;
    private static ModeSetting sHudPosition;
    private static BooleanSetting sUseClientColor;
    private static ColorModeSetting sColor;

    // Lightweight herd cache (updated at most every 200ms)
    private static long lastHerdScanMs = 0L;
    private static HerdScan cachedHerdScan = new HerdScan(null, List.of());

    private MountInspectorState() {}

    public static void setModule(Module mod) {
        module = mod;
    }

    public static void bindSettings() {
        if (module == null) return;
        sShowHudOverlay = boolSetting("Show HUD Overlay");
        sShowInventoryPanel = boolSetting("Show Inventory Panel");
        sShowWhileRiding = boolSetting("Show While Riding");
        sInspectPets = boolSetting("Inspect Pets");
        sHighlightBestInHerd = boolSetting("Highlight Best in Herd");
        sShowAllHerdTiers = boolSetting("Show All Herd Tiers");
        sInspectRange = numSetting("Inspect Range");
        sHerdRange = numSetting("Herd Highlight Range");
        sHudPosition = modeSetting("HUD Position");
        sUseClientColor = boolSetting("Use Client Color");
        sColor = colorSetting("Color");
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    public static boolean isShowHudOverlay() {
        return isEnabled() && readBool(sShowHudOverlay, true);
    }

    public static boolean isShowInventoryPanel() {
        return isEnabled() && readBool(sShowInventoryPanel, true);
    }

    public static boolean isShowWhileRiding() {
        return readBool(sShowWhileRiding, true);
    }

    public static boolean isInspectPets() {
        return readBool(sInspectPets, true);
    }

    public static boolean isHighlightBestInHerd() {
        return isEnabled() && readBool(sHighlightBestInHerd, true);
    }

    public static boolean isShowAllHerdTiers() {
        return readBool(sShowAllHerdTiers, false);
    }

    public static double getInspectRange() {
        return readNum(sInspectRange, 12.0);
    }

    public static double getHerdRange() {
        return readNum(sHerdRange, 24.0);
    }

    public static String getHudPosition() {
        return sHudPosition != null ? sHudPosition.getValue() : "Top Center";
    }

    public static boolean isUseClientColor() {
        return readBool(sUseClientColor, true);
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

    /**
     * Checks whether the given entity is supported by Mount Inspector.
     */
    public static boolean isInspectable(Entity entity, boolean includePets) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
            return false;
        }
        if (living instanceof AbstractHorse
                || living instanceof HappyGhast
                || living instanceof Strider) {
            return true;
        }
        if (living instanceof Pig pig) {
            return !pig.getItemBySlot(EquipmentSlot.SADDLE).isEmpty();
        }
        if (includePets) {
            return living instanceof Wolf || living instanceof Cat || living instanceof Parrot;
        }
        return false;
    }

    /**
     * Finds the primary mount or pet to display on the HUD:
     * 1. Direct crosshair entity hit
     * 2. Extended camera ray-box target within Inspect Range
     * 3. Currently ridden mount (when Show While Riding is enabled)
     */
    public static LivingEntity findTargetEntity(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            return null;
        }
        boolean includePets = isInspectPets();

        // 1. Direct vanilla crosshair hit
        if (client.hitResult instanceof EntityHitResult ehr) {
            Entity hit = ehr.getEntity();
            if (isInspectable(hit, includePets)) {
                return (LivingEntity) hit;
            }
        }

        // 2. Extended ray-AABB look check up to Inspect Range (lets you inspect horses across a pen)
        double range = getInspectRange();
        Camera camera = client.gameRenderer != null ? client.gameRenderer.mainCamera() : null;
        if (camera != null && range > 3.0) {
            Vec3 eye = camera.position();
            Vector3fc fwd = camera.forwardVector();
            Vec3 end = new Vec3(eye.x + fwd.x() * range, eye.y + fwd.y() * range, eye.z + fwd.z() * range);
            AABB searchBox = new AABB(eye, end).inflate(1.5);
            Entity vehicle = client.player.getVehicle();

            LivingEntity best = null;
            double bestDistSq = range * range;
            for (Entity candidate : client.level.getEntities(client.player, searchBox)) {
                if (candidate == vehicle || !isInspectable(candidate, includePets)) {
                    continue;
                }
                AABB box = candidate.getBoundingBox().inflate(0.22);
                Optional<Vec3> hitOpt = box.clip(eye, end);
                if (hitOpt.isPresent()) {
                    double dSq = eye.distanceToSqr(hitOpt.get());
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        best = (LivingEntity) candidate;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }

        // 3. Currently ridden mount
        if (isShowWhileRiding()) {
            Entity vehicle = client.player.getVehicle();
            if (isInspectable(vehicle, false)) {
                return (LivingEntity) vehicle;
            }
        }

        return null;
    }

    /**
     * Scans nearby mounts within Herd Highlight Range (cached up to 200ms) and identifies the best mount.
     */
    public static HerdScan scanNearbyHerd(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            return new HerdScan(null, List.of());
        }
        long now = System.currentTimeMillis();
        if (now - lastHerdScanMs < 200L && cachedHerdScan != null) {
            return cachedHerdScan;
        }
        lastHerdScanMs = now;

        double range = getHerdRange();
        AABB area = client.player.getBoundingBox().inflate(range);
        List<MountStats> mounts = new ArrayList<>();
        MountStats best = null;

        for (Entity entity : client.level.getEntities(client.player, area)) {
            if (!(entity instanceof AbstractHorse horse) || !horse.isAlive()) {
                continue;
            }
            if (entity.distanceToSqr(client.player) > range * range) {
                continue;
            }
            MountStats stats = inspect(client, horse);
            if (stats == null || !stats.kind().isHerdRatedMount() || stats.ratingPercent() < 0) {
                continue;
            }
            mounts.add(stats);
            if (best == null
                    || stats.ratingPercent() > best.ratingPercent()
                    || (stats.ratingPercent() == best.ratingPercent() && stats.speedBps() > best.speedBps())) {
                best = stats;
            }
        }

        // Only highlight a "Best" winner when there are at least 2 comparable mounts nearby
        if (mounts.size() < 2) {
            best = null;
        }
        cachedHerdScan = new HerdScan(best, mounts);
        return cachedHerdScan;
    }

    /**
     * Computes full vanilla-accurate stats, ratings, and metadata for any supported mount or pet.
     */
    public static MountStats inspect(Minecraft client, LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        SubjectKind kind = classify(entity);
        if (kind == null) {
            return null;
        }

        String displayName = entity.hasCustomName()
                ? entity.getDisplayName().getString()
                : kind.label;

        double health = Math.max(0.0, entity.getHealth());
        double maxHealth = Math.max(1.0, entity.getMaxHealth());
        double healthNorm = normalize(maxHealth, HORSE_HEALTH_MIN, HORSE_HEALTH_MAX);

        double speedAttr = readAttribute(entity, Attributes.MOVEMENT_SPEED, 0.0);
        double jumpAttr = readAttribute(entity, Attributes.JUMP_STRENGTH, 0.0);
        double gravity = readAttribute(entity, Attributes.GRAVITY, 0.08);
        double flyingAttr = readAttribute(entity, Attributes.FLYING_SPEED, 0.0);
        double attackDmg = readAttribute(entity, Attributes.ATTACK_DAMAGE, 0.0);

        boolean hasSpeed = false;
        double speedBps = 0.0;
        double speedNorm = 0.0;

        boolean hasJump = false;
        double jumpBlocks = 0.0;
        double jumpNorm = 0.0;

        int chestSlots = -1;
        int maxChestSlots = 15;
        int llamaStrength = -1;
        int passengerSeats = 1;
        int ratingPercent = -1;

        boolean isBaby = entity.isBaby();
        boolean isTamed = false;
        boolean isSaddled = !entity.getItemBySlot(EquipmentSlot.SADDLE).isEmpty();
        boolean isSitting = false;
        String ownerName = null;
        String collarColorName = null;
        String variantDetail = "";

        ItemStack bodyGear = entity.getItemBySlot(EquipmentSlot.BODY);
        int armorValue = entity.getArmorValue();

        if (entity instanceof AbstractHorse horse) {
            isTamed = horse.isTamed();
            ownerName = resolveOwnerName(client, horse.getOwnerReference());
        } else if (entity instanceof TamableAnimal tamable) {
            isTamed = tamable.isTame();
            isSitting = tamable.isInSittingPose();
            ownerName = resolveOwnerName(client, tamable.getOwnerReference());
        }

        switch (kind) {
            case HORSE, MULE, SKELETON_HORSE, ZOMBIE_HORSE -> {
                hasSpeed = true;
                speedBps = speedAttr * SPEED_ATTR_TO_BPS;
                speedNorm = normalize(speedAttr, HORSE_SPEED_MIN_ATTR, HORSE_SPEED_MAX_ATTR);

                hasJump = true;
                jumpBlocks = computeJumpHeightBlocks(jumpAttr, gravity);
                jumpNorm = normalize(jumpAttr, HORSE_JUMP_MIN_ATTR, HORSE_JUMP_MAX_ATTR);

                double score = speedNorm * 0.45 + jumpNorm * 0.35 + healthNorm * 0.20;
                ratingPercent = Math.clamp((int) Math.round(score * 100.0), 0, 100);

                if (entity instanceof Horse h) {
                    variantDetail = formatEnumName(h.getVariant().name());
                    String markings = formatEnumName(h.getMarkings().name());
                    if (!"None".equalsIgnoreCase(markings)) {
                        variantDetail += " • " + markings;
                    }
                }
                if (entity instanceof AbstractChestedHorse chested) {
                    chestSlots = chested.hasChest() ? chested.getInventoryColumns() * 3 : 0;
                    maxChestSlots = 15;
                }
            }
            case DONKEY -> {
                hasSpeed = true;
                speedBps = speedAttr * SPEED_ATTR_TO_BPS;
                speedNorm = normalize(speedAttr, HORSE_SPEED_MIN_ATTR, HORSE_SPEED_MAX_ATTR);

                hasJump = true;
                jumpBlocks = computeJumpHeightBlocks(jumpAttr, gravity);
                jumpNorm = normalize(jumpAttr, HORSE_JUMP_MIN_ATTR, HORSE_JUMP_MAX_ATTR);

                if (entity instanceof AbstractChestedHorse chested) {
                    chestSlots = chested.hasChest() ? chested.getInventoryColumns() * 3 : 0;
                    maxChestSlots = 15;
                }
                // Donkeys have fixed speed/jump in vanilla, so health is their main variable stat
                double score = healthNorm * 0.55 + speedNorm * 0.25 + jumpNorm * 0.20;
                ratingPercent = Math.clamp((int) Math.round(score * 100.0), 0, 100);
            }
            case LLAMA, TRADER_LLAMA -> {
                Llama llama = (Llama) entity;
                llamaStrength = Math.clamp(llama.getStrength(), 1, 5);
                chestSlots = llama.hasChest() ? llama.getInventoryColumns() * 3 : 0;
                maxChestSlots = llamaStrength * 3;
                variantDetail = formatEnumName(llama.getVariant().name());

                double strengthNorm = normalize(llamaStrength, 1.0, 5.0);
                double score = strengthNorm * 0.70 + healthNorm * 0.30;
                ratingPercent = Math.clamp((int) Math.round(score * 100.0), 0, 100);
            }
            case CAMEL -> {
                hasSpeed = true;
                speedBps = speedAttr * SPEED_ATTR_TO_BPS;
                speedNorm = normalize(speedAttr, 0.05, 0.14);
                hasJump = true;
                jumpBlocks = computeJumpHeightBlocks(jumpAttr, gravity);
                jumpNorm = normalize(jumpAttr, 0.30, 0.60);
                passengerSeats = 2;
                variantDetail = "Dash Mount • 2 Riders";
                healthNorm = normalize(maxHealth, 20.0, 32.0);
                ratingPercent = Math.clamp((int) Math.round(healthNorm * 100.0), 0, 100);
            }
            case HAPPY_GHAST -> {
                hasSpeed = true;
                speedBps = (flyingAttr > 0.0 ? flyingAttr : 0.05) * 20.0 * 1.44;
                speedNorm = normalize(speedBps, 4.0, 12.0);
                passengerSeats = 4;
                isSaddled = !bodyGear.isEmpty();
                variantDetail = "Flying Mount • 4 Riders";
                healthNorm = normalize(maxHealth, 10.0, 20.0);
            }
            case STRIDER -> {
                hasSpeed = true;
                speedBps = speedAttr * SPEED_ATTR_TO_BPS;
                speedNorm = normalize(speedAttr, 0.10, 0.25);
                variantDetail = "Lava Walker";
                healthNorm = normalize(maxHealth, 10.0, 20.0);
            }
            case PIG -> {
                hasSpeed = true;
                speedBps = speedAttr * SPEED_ATTR_TO_BPS;
                speedNorm = normalize(speedAttr, 0.10, 0.30);
                variantDetail = "Carrot on a Stick";
                healthNorm = normalize(maxHealth, 5.0, 10.0);
            }
            case WOLF -> {
                Wolf wolf = (Wolf) entity;
                if (isTamed) {
                    collarColorName = formatEnumName(wolf.getCollarColor().getName());
                }
                healthNorm = Math.clamp(health / maxHealth, 0.0, 1.0);
                variantDetail = isTamed ? (isSitting ? "Sitting" : "Following") : "Wild Wolf";
            }
            case CAT -> {
                Cat cat = (Cat) entity;
                if (isTamed) {
                    collarColorName = formatEnumName(cat.getCollarColor().getName());
                }
                healthNorm = Math.clamp(health / maxHealth, 0.0, 1.0);
                variantDetail = isTamed ? (isSitting ? "Sitting" : "Following") : "Stray Cat";
            }
            case PARROT -> {
                Parrot parrot = (Parrot) entity;
                variantDetail = formatEnumName(parrot.getVariant().name());
                healthNorm = Math.clamp(health / maxHealth, 0.0, 1.0);
            }
        }

        String tierLabel = ratingPercent >= 0 ? tierForPercent(ratingPercent) : "";
        int tierColor = ratingPercent >= 0 ? colorForPercent(ratingPercent) : 0xFF38BDF8;
        ItemStack icon = resolveIcon(kind, bodyGear, isSaddled);

        return new MountStats(
                entity, kind, displayName, variantDetail, icon,
                ratingPercent, tierLabel, tierColor,
                hasSpeed, speedBps, speedNorm,
                hasJump, jumpBlocks, jumpNorm,
                health, maxHealth, healthNorm,
                chestSlots, maxChestSlots, llamaStrength,
                attackDmg, armorValue, bodyGear,
                isBaby, isTamed, isSaddled, isSitting,
                passengerSeats, ownerName, collarColorName
        );
    }

    /**
     * Exact discrete tick-by-tick simulation of Minecraft vertical jump height.
     */
    public static double computeJumpHeightBlocks(double jumpStrength, double gravity) {
        if (jumpStrength <= 0.0) {
            return 0.0;
        }
        double g = gravity > 0.0 ? gravity : 0.08;
        double vy = jumpStrength;
        double height = 0.0;
        for (int tick = 0; tick < 200 && vy > 0.0; tick++) {
            height += vy;
            vy = (vy - g) * 0.98;
        }
        return height;
    }

    public static String tierForPercent(int pct) {
        if (pct >= 92) return "S+";
        if (pct >= 80) return "S";
        if (pct >= 65) return "A";
        if (pct >= 48) return "B";
        if (pct >= 30) return "C";
        return "D";
    }

    public static int colorForPercent(int pct) {
        if (pct >= 92) return 0xFFFBBF24; // Gold (S+)
        if (pct >= 80) return 0xFF38BDF8; // Sky Cyan (S)
        if (pct >= 65) return 0xFF34D399; // Emerald (A)
        if (pct >= 48) return 0xFF60A5FA; // Blue (B)
        if (pct >= 30) return 0xFFCBD5E1; // Silver (C)
        return 0xFFF87171;                // Coral (D)
    }

    private static SubjectKind classify(LivingEntity entity) {
        if (entity instanceof Horse) return SubjectKind.HORSE;
        if (entity instanceof Mule) return SubjectKind.MULE;
        if (entity instanceof Donkey) return SubjectKind.DONKEY;
        if (entity instanceof SkeletonHorse) return SubjectKind.SKELETON_HORSE;
        if (entity instanceof ZombieHorse) return SubjectKind.ZOMBIE_HORSE;
        if (entity instanceof TraderLlama) return SubjectKind.TRADER_LLAMA;
        if (entity instanceof Llama) return SubjectKind.LLAMA;
        if (entity instanceof Camel) return SubjectKind.CAMEL;
        if (entity instanceof HappyGhast) return SubjectKind.HAPPY_GHAST;
        if (entity instanceof Strider) return SubjectKind.STRIDER;
        if (entity instanceof Pig) return SubjectKind.PIG;
        if (entity instanceof Wolf) return SubjectKind.WOLF;
        if (entity instanceof Cat) return SubjectKind.CAT;
        if (entity instanceof Parrot) return SubjectKind.PARROT;
        return null;
    }

    private static ItemStack resolveIcon(SubjectKind kind, ItemStack bodyGear, boolean isSaddled) {
        if (bodyGear != null && !bodyGear.isEmpty()) {
            return bodyGear;
        }
        return switch (kind) {
            case HORSE, MULE, SKELETON_HORSE, ZOMBIE_HORSE, CAMEL ->
                    new ItemStack(isSaddled ? Items.SADDLE : Items.GOLDEN_CARROT);
            case DONKEY -> new ItemStack(Items.CHEST);
            case LLAMA, TRADER_LLAMA -> new ItemStack(Items.LEAD);
            case HAPPY_GHAST -> new ItemStack(Items.SNOWBALL);
            case STRIDER -> new ItemStack(Items.WARPED_FUNGUS_ON_A_STICK);
            case PIG -> new ItemStack(Items.CARROT_ON_A_STICK);
            case WOLF -> new ItemStack(Items.BONE);
            case CAT -> new ItemStack(Items.COD);
            case PARROT -> new ItemStack(Items.FEATHER);
        };
    }

    private static String resolveOwnerName(Minecraft client, EntityReference<LivingEntity> ownerRef) {
        if (ownerRef == null) {
            return null;
        }
        UUID ownerId = ownerRef.getUUID();
        if (ownerId == null) {
            return null;
        }
        if (client != null && client.player != null) {
            if (ownerId.equals(client.player.getUUID())) {
                return "You";
            }
            if (client.player.connection != null) {
                PlayerInfo info = client.player.connection.getPlayerInfo(ownerId);
                if (info != null && info.getProfile() != null && info.getProfile().name() != null) {
                    return info.getProfile().name();
                }
            }
        }
        return ownerId.toString().substring(0, 8);
    }

    private static double readAttribute(LivingEntity entity, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double fallback) {
        AttributeInstance inst = entity.getAttribute(attr);
        return inst != null ? inst.getValue() : fallback;
    }

    private static double normalize(double value, double min, double max) {
        if (max <= min) return 0.5;
        return Math.clamp((value - min) / (max - min), 0.0, 1.0);
    }

    private static String formatEnumName(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String[] parts = raw.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(parts[i].charAt(0)));
            if (parts[i].length() > 1) sb.append(parts[i].substring(1));
        }
        return sb.toString();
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

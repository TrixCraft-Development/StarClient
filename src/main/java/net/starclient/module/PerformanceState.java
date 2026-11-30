package net.starclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FireworkParticles;
import net.minecraft.client.particle.HugeExplosionParticle;
import net.minecraft.client.particle.HugeExplosionSeedParticle;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.renderer.blockentity.state.BannerRenderState;
import net.minecraft.client.renderer.blockentity.state.BellRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.blockentity.state.EnchantTableRenderState;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.NumberSetting;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Zero-GC central state and hot-path evaluation engine for the {@code Performance} module.
 * <p>
 * Direct setting references are bound once at initialization and snapshotted into primitive
 * fields once per frame in {@link #beginFrame}, eliminating per-entity/per-particle HashMap
 * lookups and String allocations during rendering.
 */
public final class PerformanceState {
    private static Module module;

    // Directly bound setting references (zero HashMap lookups on hot paths)
    private static BooleanSetting sCullDistantEntities;
    private static NumberSetting sMaxEntityDistance;
    private static BooleanSetting sCullDistantPlayers;

    private static BooleanSetting sOcclusionCulling;
    private static BooleanSetting sOcclusionCullPlayers;
    private static NumberSetting sOcclusionMinDistance;

    private static BooleanSetting sCullArmorStands;
    private static NumberSetting sArmorStandDistance;
    private static BooleanSetting sKeepNamedHolograms;
    private static BooleanSetting sCullItemFrames;
    private static NumberSetting sItemFrameDistance;
    private static BooleanSetting sCullHiddenBackFaces;

    private static BooleanSetting sCullDroppedItems;
    private static NumberSetting sDroppedItemDistance;
    private static BooleanSetting sClusterDroppedItems;
    private static NumberSetting sMaxItemsPerCell;
    private static BooleanSetting sClusterXpOrbs;
    private static NumberSetting sMaxXpOrbsPerCell;

    private static BooleanSetting sCullBlockEntities;
    private static NumberSetting sMaxBlockEntityDistance;
    private static BooleanSetting sHideDistantSignText;
    private static NumberSetting sSignTextDistance;
    private static BooleanSetting sFreezeDistantBlockAnims;
    private static NumberSetting sBlockAnimDistance;

    private static BooleanSetting sCullEntityShadows;
    private static NumberSetting sShadowMaxDistance;
    private static BooleanSetting sCullDistantMobEquipment;
    private static NumberSetting sMobEquipmentDistance;

    private static BooleanSetting sSmartLeafCulling;
    private static BooleanSetting sFogAwareAutoCull;
    private static BooleanSetting sDisableBeaconBeams;
    private static BooleanSetting sDisableWeatherRender;
    private static BooleanSetting sDisableClouds;

    private static NumberSetting sParticleReduction;
    private static BooleanSetting sHardParticleCap;
    private static NumberSetting sMaxActiveParticles;
    private static BooleanSetting sDisableExplosionParticles;
    private static BooleanSetting sDisableFireworkParticles;
    private static BooleanSetting sDisableBlockBreakParticles;
    private static BooleanSetting sDisablePotionParticles;
    private static BooleanSetting sDisableWeatherParticles;

    private static BooleanSetting sAdaptiveFps;
    private static NumberSetting sTargetFps;
    private static BooleanSetting sLimitUnfocusedFps;
    private static NumberSetting sUnfocusedMaxFps;
    private static BooleanSetting sLimitMenuFps;
    private static NumberSetting sMenuMaxFps;
    private static BooleanSetting sLimitAfkFps;
    private static NumberSetting sAfkDelaySeconds;
    private static NumberSetting sAfkMaxFps;

    // Volatile flags read from chunk-meshing worker threads & frame loop
    private static volatile boolean smartLeafCullingActive = false;
    private static boolean lastAppliedLeafCulling = false;

    // Per-frame cached primitives (refreshed once per frame in beginFrame)
    private static boolean frameEnabled = false;
    private static boolean frameCullEntities = true;
    private static boolean frameCullPlayers = false;
    private static double frameMaxEntityDistSq = 64.0 * 64.0;

    private static boolean frameOcclusion = true;
    private static boolean frameOcclusionPlayers = false;
    private static double frameOcclusionMinDistSq = 6.0 * 6.0;

    private static boolean frameCullArmorStands = true;
    private static boolean frameKeepHolograms = true;
    private static double frameArmorStandDistSq = 32.0 * 32.0;

    private static boolean frameCullItemFrames = true;
    private static double frameItemFrameDistSq = 24.0 * 24.0;
    private static boolean frameCullBackFaces = true;

    private static boolean frameCullDroppedItems = true;
    private static double frameDroppedItemDistSq = 32.0 * 32.0;
    private static boolean frameClusterItems = true;
    private static int frameMaxItemsPerCell = 8;
    private static boolean frameClusterXp = true;
    private static int frameMaxXpPerCell = 6;

    private static boolean frameCullBlockEntities = true;
    private static double frameMaxBlockEntityDistSq = 48.0 * 48.0;
    private static boolean frameHideSignText = true;
    private static double frameSignTextDistSq = 16.0 * 16.0;
    private static boolean frameFreezeBlockAnims = true;
    private static double frameBlockAnimDistSq = 24.0 * 24.0;

    private static boolean frameCullShadows = true;
    private static double frameShadowMaxDistSq = 24.0 * 24.0;
    private static boolean frameCullMobEquipment = true;
    private static double frameMobEquipmentDistSq = 28.0 * 28.0;

    private static boolean frameFogAutoCull = true;
    private static double activeFogEnd = Double.POSITIVE_INFINITY;
    private static double frameEffectiveFogDistSq = Double.POSITIVE_INFINITY;

    private static double frameCamX;
    private static double frameCamY;
    private static double frameCamZ;
    private static ClientLevel frameLevel;
    private static Entity framePlayer;
    private static Entity frameCameraEntity;

    // Adaptive FPS protection state (1.0 = full quality, down to 0.45 under heavy lag)
    private static double adaptiveScale = 1.0;
    private static double adaptiveParticleBoost = 0.0;
    private static double smoothedFps = 120.0;
    private static int tickCounter = 0;

    // Reusable cursor for back-face solid wall checks (render thread only)
    private static final BlockPos.MutableBlockPos BACKFACE_CURSOR = new BlockPos.MutableBlockPos();

    private PerformanceState() {}

    public static void setModule(Module mod) {
        module = mod;
    }

    /**
     * Binds direct setting references once after all settings are registered on the Performance module.
     */
    public static void bindSettings() {
        if (module == null) return;
        sCullDistantEntities = boolSetting("Cull Distant Entities");
        sMaxEntityDistance = numSetting("Max Entity Distance");
        sCullDistantPlayers = boolSetting("Cull Distant Players");

        sOcclusionCulling = boolSetting("Occlusion Culling");
        sOcclusionCullPlayers = boolSetting("Occlusion Cull Players");
        sOcclusionMinDistance = numSetting("Occlusion Min Distance");

        sCullArmorStands = boolSetting("Cull Armor Stands");
        sArmorStandDistance = numSetting("Armor Stand Distance");
        sKeepNamedHolograms = boolSetting("Keep Named Holograms");
        sCullItemFrames = boolSetting("Cull Item Frames");
        sItemFrameDistance = numSetting("Item Frame Distance");
        sCullHiddenBackFaces = boolSetting("Cull Hidden Back-Faces");

        sCullDroppedItems = boolSetting("Cull Dropped Items");
        sDroppedItemDistance = numSetting("Dropped Item Distance");
        sClusterDroppedItems = boolSetting("Cluster Dropped Items");
        sMaxItemsPerCell = numSetting("Max Items Per Cell");
        sClusterXpOrbs = boolSetting("Cluster XP Orbs");
        sMaxXpOrbsPerCell = numSetting("Max XP Orbs Per Cell");

        sCullBlockEntities = boolSetting("Cull Block Entities");
        sMaxBlockEntityDistance = numSetting("Max Block Entity Distance");
        sHideDistantSignText = boolSetting("Hide Distant Sign Text");
        sSignTextDistance = numSetting("Sign Text Distance");
        sFreezeDistantBlockAnims = boolSetting("Freeze Distant Block Animations");
        sBlockAnimDistance = numSetting("Block Animation Distance");

        sCullEntityShadows = boolSetting("Cull Entity Shadows");
        sShadowMaxDistance = numSetting("Shadow Max Distance");
        sCullDistantMobEquipment = boolSetting("Cull Distant Mob Equipment");
        sMobEquipmentDistance = numSetting("Mob Equipment Distance");

        sSmartLeafCulling = boolSetting("Smart Leaf Culling");
        sFogAwareAutoCull = boolSetting("Fog-Aware Auto-Cull");
        sDisableBeaconBeams = boolSetting("Disable Beacon Beams");
        sDisableWeatherRender = boolSetting("Disable Weather Rendering");
        sDisableClouds = boolSetting("Disable Clouds");

        sParticleReduction = numSetting("Particle Reduction");
        sHardParticleCap = boolSetting("Hard Particle Cap");
        sMaxActiveParticles = numSetting("Max Active Particles");
        sDisableExplosionParticles = boolSetting("Disable Explosion Particles");
        sDisableFireworkParticles = boolSetting("Disable Firework Particles");
        sDisableBlockBreakParticles = boolSetting("Disable Block Break Particles");
        sDisablePotionParticles = boolSetting("Disable Potion Particles");
        sDisableWeatherParticles = boolSetting("Disable Weather Particles");

        sAdaptiveFps = boolSetting("Adaptive FPS Protection");
        sTargetFps = numSetting("Target FPS");
        sLimitUnfocusedFps = boolSetting("Limit Unfocused FPS");
        sUnfocusedMaxFps = numSetting("Unfocused Max FPS");
        sLimitMenuFps = boolSetting("Limit Menu FPS");
        sMenuMaxFps = numSetting("Menu Max FPS");
        sLimitAfkFps = boolSetting("Limit AFK FPS");
        sAfkDelaySeconds = numSetting("AFK Delay (s)");
        sAfkMaxFps = numSetting("AFK Max FPS");

        refreshLeafCullingFlag();
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    /**
     * Called once per client tick to update adaptive FPS scaling and trigger chunk rebuilds
     * if Smart Leaf Culling was toggled.
     */
    public static void onClientTick(Minecraft client) {
        boolean leafNow = refreshLeafCullingFlag();
        if (leafNow != lastAppliedLeafCulling) {
            lastAppliedLeafCulling = leafNow;
            if (client != null && client.level != null && client.levelRenderer != null && client.gameRenderer != null) {
                client.levelRenderer.invalidateCompiledGeometry(
                        client.level, client.options, client.gameRenderer.mainCamera(), client.getBlockColors());
            }
        }

        if (client == null || client.level == null) {
            frameLevel = null;
            framePlayer = null;
            frameCameraEntity = null;
            activeFogEnd = Double.POSITIVE_INFINITY;
            OcclusionCuller.clearWorld();
            adaptiveScale = 1.0;
            adaptiveParticleBoost = 0.0;
            return;
        }

        boolean enabled = isEnabled();
        if (!enabled || !readBool(sAdaptiveFps, true)
                || !client.isWindowActive() || client.gui.screen() != null) {
            // Smoothly reset adaptive scaling when inactive, paused, or unfocused so AFK/menu caps never distort it
            adaptiveScale = 1.0;
            adaptiveParticleBoost = 0.0;
            return;
        }

        tickCounter++;
        if ((tickCounter & 3) != 0) {
            return; // Update every 4 ticks (5 Hz)
        }

        int currentFps = client.getFps();
        if (currentFps <= 0) {
            return;
        }
        smoothedFps = smoothedFps * 0.65 + currentFps * 0.35;
        double target = readNum(sTargetFps, 60.0);

        if (smoothedFps < target * 0.92) {
            double deficit = (target - smoothedFps) / Math.max(1.0, target);
            double stepDown = Math.min(0.08, 0.02 + deficit * 0.12);
            adaptiveScale = Math.max(0.45, adaptiveScale - stepDown);
            adaptiveParticleBoost = Math.min(60.0, (1.0 - adaptiveScale) * 100.0);
        } else if (smoothedFps > target * 1.06) {
            adaptiveScale = Math.min(1.0, adaptiveScale + 0.03);
            adaptiveParticleBoost = Math.max(0.0, (1.0 - adaptiveScale) * 100.0);
        }
    }

    /**
     * Captures the active fog end distance from {@code FogRenderer.setupFog}.
     */
    public static void captureFogData(FogData fogData) {
        if (fogData == null) {
            activeFogEnd = Double.POSITIVE_INFINITY;
            return;
        }
        float envEnd = fogData.environmentalEnd;
        float rdEnd = fogData.renderDistanceEnd;
        float minEnd = Float.POSITIVE_INFINITY;
        if (Float.isFinite(envEnd) && envEnd > 0.0F && envEnd < 10_000.0F) {
            minEnd = Math.min(minEnd, envEnd);
        }
        if (Float.isFinite(rdEnd) && rdEnd > 0.0F && rdEnd < 10_000.0F) {
            minEnd = Math.min(minEnd, rdEnd);
        }
        activeFogEnd = Float.isFinite(minEnd) ? (double) minEnd : Double.POSITIVE_INFINITY;
    }

    /**
     * Snapshots all settings & adaptive multipliers once per frame from {@code EntityRenderDispatcher.prepare}.
     */
    public static void beginFrame(Minecraft mc, double camX, double camY, double camZ) {
        frameCamX = camX;
        frameCamY = camY;
        frameCamZ = camZ;
        frameLevel = mc != null ? mc.level : null;
        framePlayer = mc != null ? mc.player : null;
        frameCameraEntity = mc != null ? mc.getCameraEntity() : null;

        boolean enabled = isEnabled();
        frameEnabled = enabled;

        if (!enabled) {
            return;
        }

        OcclusionCuller.beginFrame(frameLevel, camX, camY, camZ);

        double scale = readBool(sAdaptiveFps, true) ? adaptiveScale : 1.0;

        frameFogAutoCull = readBool(sFogAwareAutoCull, true);
        if (frameFogAutoCull && Double.isFinite(activeFogEnd)) {
            double fogCullDist = Math.max(12.0, activeFogEnd + 4.0);
            frameEffectiveFogDistSq = fogCullDist * fogCullDist;
        } else {
            frameEffectiveFogDistSq = Double.POSITIVE_INFINITY;
        }

        frameCullEntities = readBool(sCullDistantEntities, true);
        frameCullPlayers = readBool(sCullDistantPlayers, false);
        double maxEntDist = Math.max(12.0, readNum(sMaxEntityDistance, 64.0) * scale);
        frameMaxEntityDistSq = maxEntDist * maxEntDist;

        frameOcclusion = readBool(sOcclusionCulling, true);
        frameOcclusionPlayers = readBool(sOcclusionCullPlayers, false);
        double occMin = Math.max(2.0, readNum(sOcclusionMinDistance, 6.0));
        frameOcclusionMinDistSq = occMin * occMin;

        frameCullArmorStands = readBool(sCullArmorStands, true);
        frameKeepHolograms = readBool(sKeepNamedHolograms, true);
        double armorDist = Math.max(6.0, readNum(sArmorStandDistance, 32.0) * scale);
        frameArmorStandDistSq = armorDist * armorDist;

        frameCullItemFrames = readBool(sCullItemFrames, true);
        double frameDist = Math.max(6.0, readNum(sItemFrameDistance, 24.0) * scale);
        frameItemFrameDistSq = frameDist * frameDist;
        frameCullBackFaces = readBool(sCullHiddenBackFaces, true);

        frameCullDroppedItems = readBool(sCullDroppedItems, true);
        double dropDist = Math.max(6.0, readNum(sDroppedItemDistance, 32.0) * scale);
        frameDroppedItemDistSq = dropDist * dropDist;
        frameClusterItems = readBool(sClusterDroppedItems, true);
        frameMaxItemsPerCell = Math.max(1, (int) Math.round(readNum(sMaxItemsPerCell, 8.0) * scale));
        frameClusterXp = readBool(sClusterXpOrbs, true);
        frameMaxXpPerCell = Math.max(1, (int) Math.round(readNum(sMaxXpOrbsPerCell, 6.0) * scale));

        frameCullBlockEntities = readBool(sCullBlockEntities, true);
        double beDist = Math.max(12.0, readNum(sMaxBlockEntityDistance, 48.0) * scale);
        frameMaxBlockEntityDistSq = beDist * beDist;

        frameHideSignText = readBool(sHideDistantSignText, true);
        double signDist = Math.max(6.0, readNum(sSignTextDistance, 16.0) * scale);
        frameSignTextDistSq = signDist * signDist;

        frameFreezeBlockAnims = readBool(sFreezeDistantBlockAnims, true);
        double animDist = Math.max(6.0, readNum(sBlockAnimDistance, 24.0) * scale);
        frameBlockAnimDistSq = animDist * animDist;

        frameCullShadows = readBool(sCullEntityShadows, true);
        double shadowDist = Math.max(0.0, readNum(sShadowMaxDistance, 24.0) * scale);
        frameShadowMaxDistSq = shadowDist * shadowDist;

        frameCullMobEquipment = readBool(sCullDistantMobEquipment, true);
        double equipDist = Math.max(8.0, readNum(sMobEquipmentDistance, 28.0) * scale);
        frameMobEquipmentDistSq = equipDist * equipDist;
    }

    /**
     * Evaluates whether an entity should be skipped before model extraction / rendering.
     */
    public static boolean shouldSkipEntity(Entity entity, double camX, double camY, double camZ) {
        if (!frameEnabled || entity == null) {
            return false;
        }
        if (entity == framePlayer || entity == frameCameraEntity) {
            return false;
        }
        // Never cull bosses
        if (entity instanceof EnderDragon || entity instanceof WitherBoss) {
            return false;
        }

        double ex = entity.getX();
        double ey = entity.getY();
        double ez = entity.getZ();
        double dx = ex - camX;
        double dy = ey - camY;
        double dz = ez - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        boolean isPlayer = entity instanceof Player;

        // 0. Fog-Aware Auto-Cull (never render entities completely invisible inside dense fog)
        if (frameFogAutoCull && distSq > frameEffectiveFogDistSq && (!isPlayer || frameCullPlayers)) {
            return true;
        }

        // 1. Dropped Items & XP Orbs (distance + visual cluster limiter)
        if (entity instanceof ItemEntity) {
            if (frameCullDroppedItems && distSq > frameDroppedItemDistSq) {
                return true;
            }
            if (frameClusterItems && OcclusionCuller.exceedClusterLimit(ex, ey, ez, false, frameMaxItemsPerCell)) {
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq && !entity.isCurrentlyGlowing()) {
                return OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ);
            }
            return false;
        }
        if (entity instanceof ExperienceOrb) {
            if (frameCullDroppedItems && distSq > frameDroppedItemDistSq) {
                return true;
            }
            if (frameClusterXp && OcclusionCuller.exceedClusterLimit(ex, ey, ez, true, frameMaxXpPerCell)) {
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq) {
                return OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ);
            }
            return false;
        }

        // 2. Armor Stands (with optional preservation of custom-named server holograms)
        if (entity instanceof ArmorStand) {
            if (frameCullArmorStands) {
                if (!(frameKeepHolograms && entity.hasCustomName()) && distSq > frameArmorStandDistSq) {
                    return true;
                }
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq && !entity.isCurrentlyGlowing()) {
                if (!(frameKeepHolograms && entity.hasCustomName())
                        && OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                    return true;
                }
            }
            return false;
        }

        // 3. Item Frames & Paintings (distance + hidden back-face + occlusion)
        if (entity instanceof ItemFrame itemFrame) {
            if (frameCullItemFrames && distSq > frameItemFrameDistSq) {
                return true;
            }
            if (frameCullBackFaces && isHangingBackFaceHidden(frameLevel, itemFrame.getPos(), itemFrame.getDirection(),
                    ex, ey, ez, camX, camY, camZ, null)) {
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq) {
                return OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ);
            }
            return false;
        }
        if (entity instanceof Painting painting) {
            if (frameCullEntities && distSq > frameMaxEntityDistSq) {
                return true;
            }
            if (frameCullBackFaces && isHangingBackFaceHidden(frameLevel, painting.getPos(), painting.getDirection(),
                    ex, ey, ez, camX, camY, camZ, painting.getBoundingBox())) {
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq) {
                return OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ);
            }
            return false;
        }

        // 4. General Entity Distance Culling
        if (frameCullEntities && (!isPlayer || frameCullPlayers) && distSq > frameMaxEntityDistSq) {
            return true;
        }

        // 5. Behind-Walls Occlusion Culling
        if (frameOcclusion && distSq > frameOcclusionMinDistSq) {
            if (isPlayer && !frameOcclusionPlayers) {
                return false;
            }
            if (entity.isCurrentlyGlowing()) {
                return false;
            }
            if (entity instanceof Leashable leashable && leashable.isLeashed()) {
                return false;
            }
            return OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ);
        }

        return false;
    }

    /**
     * Evaluates whether a BlockEntity (chest, sign, skull, banner, shulker box, etc.)
     * should be skipped before render-state extraction.
     */
    public static boolean shouldSkipBlockEntity(BlockEntity blockEntity, Vec3 cameraPos) {
        if (!frameEnabled || blockEntity == null || cameraPos == null) {
            return false;
        }

        // Never cull beacons, end portals, or end gateways
        if (blockEntity instanceof BeaconBlockEntity
                || blockEntity instanceof TheEndPortalBlockEntity
                || blockEntity instanceof TheEndGatewayBlockEntity) {
            return false;
        }

        BlockPos pos = blockEntity.getBlockPos();
        double bx = pos.getX() + 0.5;
        double by = pos.getY() + 0.5;
        double bz = pos.getZ() + 0.5;
        double dx = bx - cameraPos.x;
        double dy = by - cameraPos.y;
        double dz = bz - cameraPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        // 0. Fog-Aware Auto-Cull
        if (frameFogAutoCull && distSq > frameEffectiveFogDistSq) {
            return true;
        }

        // 1. Block Entity Distance Culling
        if (frameCullBlockEntities && distSq > frameMaxBlockEntityDistSq) {
            return true;
        }

        // 2. Distant Enchanting Table Floating Book LOD (obsidian table block stays rendered by chunk mesh)
        if (frameFreezeBlockAnims && blockEntity instanceof EnchantingTableBlockEntity && distSq > frameBlockAnimDistSq) {
            return true;
        }

        // 3. Hidden Back-Face Culling for Wall Signs & Wall Banners mounted against solid walls
        if (frameCullBackFaces && frameLevel != null) {
            if (blockEntity instanceof SignBlockEntity) {
                BlockState bs = blockEntity.getBlockState();
                if (bs.getBlock() instanceof WallSignBlock && bs.hasProperty(WallSignBlock.FACING)) {
                    Direction facing = bs.getValue(WallSignBlock.FACING);
                    if (isWallMountedBackFaceHidden(frameLevel, pos, facing, bx, by, bz,
                            cameraPos.x, cameraPos.y, cameraPos.z, false)) {
                        return true;
                    }
                }
            } else if (blockEntity instanceof BannerBlockEntity) {
                BlockState bs = blockEntity.getBlockState();
                if (bs.getBlock() instanceof WallBannerBlock && bs.hasProperty(WallBannerBlock.FACING)) {
                    Direction facing = bs.getValue(WallBannerBlock.FACING);
                    if (isWallMountedBackFaceHidden(frameLevel, pos, facing, bx, by, bz,
                            cameraPos.x, cameraPos.y, cameraPos.z, true)) {
                        return true;
                    }
                }
            }
        }

        // 4. Behind-Walls Occlusion Culling
        if (frameOcclusion && distSq > frameOcclusionMinDistSq && frameLevel != null) {
            return OcclusionCuller.isBlockEntityOccluded(frameLevel, blockEntity, cameraPos.x, cameraPos.y, cameraPos.z);
        }

        return false;
    }

    /**
     * Freezes distant block entity animations (banner wave, chest lid, bell swing, enchanting book)
     * beyond {@code Block Animation Distance}.
     */
    public static void applyBlockEntityAnimationLod(BlockEntityRenderState state, Vec3 cameraPos) {
        if (!frameEnabled || !frameFreezeBlockAnims || state == null || cameraPos == null || state.blockPos == null) {
            return;
        }
        double dx = (state.blockPos.getX() + 0.5) - cameraPos.x;
        double dy = (state.blockPos.getY() + 0.5) - cameraPos.y;
        double dz = (state.blockPos.getZ() + 0.5) - cameraPos.z;
        if ((dx * dx + dy * dy + dz * dz) <= frameBlockAnimDistSq) {
            return;
        }
        if (state instanceof BannerRenderState banner) {
            banner.phase = 0.0F;
        } else if (state instanceof ChestRenderState chest) {
            chest.open = 0.0F;
        } else if (state instanceof BellRenderState bell) {
            bell.ticks = 0.0F;
            bell.shakeDirection = null;
        } else if (state instanceof EnchantTableRenderState table) {
            table.time = 0.0F;
            table.open = 0.0F;
            table.flip = 0.0F;
        }
    }

    /**
     * Returns {@code true} if entity ground shadow extraction should be skipped.
     */
    public static boolean shouldSkipEntityShadow(EntityRenderState state) {
        if (!frameEnabled || !frameCullShadows || state == null) {
            return false;
        }
        return state.distanceToCameraSq > frameShadowMaxDistSq;
    }

    /**
     * Returns {@code true} if distant non-player mob armor / held-item layer submission should be skipped.
     */
    public static boolean shouldSkipMobEquipmentLayer(EntityRenderState state) {
        if (!frameEnabled || !frameCullMobEquipment || state == null) {
            return false;
        }
        // Always keep player armor & weapons visible in PvP
        if (state instanceof AvatarRenderState) {
            return false;
        }
        return state.distanceToCameraSq > frameMobEquipmentDistSq;
    }

    /**
     * Evaluates whether text layout/rendering on a sign should be skipped based on distance,
     * while still rendering the wooden sign board itself.
     */
    public static boolean shouldSkipSignText(SignRenderState renderState) {
        if (!frameEnabled || !frameHideSignText || renderState == null || renderState.blockPos == null) {
            return false;
        }
        double camX = FreeCamState.isActive() ? FreeCamState.getX() : frameCamX;
        double camY = FreeCamState.isActive() ? FreeCamState.getY() : frameCamY;
        double camZ = FreeCamState.isActive() ? FreeCamState.getZ() : frameCamZ;
        BlockPos pos = renderState.blockPos;
        double dx = (pos.getX() + 0.5) - camX;
        double dy = (pos.getY() + 0.5) - camY;
        double dz = (pos.getZ() + 0.5) - camZ;
        return (dx * dx + dy * dy + dz * dz) > frameSignTextDistSq;
    }

    /**
     * Evaluates whether a newly spawned particle should be skipped.
     */
    public static boolean shouldSkipParticle(ParticleOptions options, int currentActiveParticles) {
        if (!isEnabled() || options == null) {
            return false;
        }
        ParticleType<?> type = options.getType();

        // Global Hard Particle Cap
        if (readBool(sHardParticleCap, true)) {
            int maxCap = (int) Math.round(readNum(sMaxActiveParticles, 1000.0));
            if (currentActiveParticles >= maxCap) {
                return true;
            }
        }

        if (readBool(sDisableExplosionParticles, false)) {
            if (type == ParticleTypes.EXPLOSION
                    || type == ParticleTypes.EXPLOSION_EMITTER
                    || type == ParticleTypes.GUST) {
                return true;
            }
        }

        if (readBool(sDisableFireworkParticles, false)) {
            if (type == ParticleTypes.FIREWORK || type == ParticleTypes.FLASH) {
                return true;
            }
        }

        if (readBool(sDisableBlockBreakParticles, false)) {
            if (type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_CRUMBLE) {
                return true;
            }
        }

        if (readBool(sDisablePotionParticles, false)) {
            if (type == ParticleTypes.ENTITY_EFFECT) {
                return true;
            }
        }

        if (readBool(sDisableWeatherParticles, true)) {
            if (type == ParticleTypes.RAIN
                    || type == ParticleTypes.DRIPPING_WATER
                    || type == ParticleTypes.FALLING_WATER) {
                return true;
            }
        }

        double reduction = Math.min(100.0, readNum(sParticleReduction, 25.0) + adaptiveParticleBoost);
        if (reduction >= 100.0) {
            return true;
        }
        if (reduction > 0.0) {
            return ThreadLocalRandom.current().nextDouble(100.0) < reduction;
        }
        return false;
    }

    /**
     * Evaluates whether a particle passed directly to {@code ParticleEngine.add(Particle)}
     * (bypassing {@code createParticle(ParticleOptions, ...)}) should be skipped.
     */
    public static boolean shouldSkipDirectParticle(Particle particle, int currentActiveParticles) {
        if (!isEnabled() || particle == null) {
            return false;
        }
        if (particle instanceof TerrainParticle) {
            if (readBool(sDisableBlockBreakParticles, false)) {
                return true;
            }
        } else if (particle instanceof HugeExplosionParticle || particle instanceof HugeExplosionSeedParticle) {
            if (readBool(sDisableExplosionParticles, false)) {
                return true;
            }
        } else if (particle instanceof FireworkParticles.Starter) {
            // Keep Starter alive unless firework particles are completely disabled, so blast sounds still play
            return readBool(sDisableFireworkParticles, false);
        } else if (particle.getClass().getEnclosingClass() == FireworkParticles.class) {
            if (readBool(sDisableFireworkParticles, false)) {
                return true;
            }
        }

        if (particle instanceof NoRenderParticle) {
            return false;
        }

        if (readBool(sHardParticleCap, true)) {
            int maxCap = (int) Math.round(readNum(sMaxActiveParticles, 1000.0));
            if (currentActiveParticles >= maxCap) {
                return true;
            }
        }

        double reduction = Math.min(100.0, readNum(sParticleReduction, 25.0) + adaptiveParticleBoost);
        if (reduction >= 100.0) {
            return true;
        }
        if (reduction > 0.0) {
            return ThreadLocalRandom.current().nextDouble(100.0) < reduction;
        }
        return false;
    }

    /**
     * Fast volatile check called from chunk-meshing worker threads in {@code LeavesBlock.skipRendering}.
     */
    public static boolean isSmartLeafCulling() {
        return smartLeafCullingActive;
    }

    private static boolean refreshLeafCullingFlag() {
        boolean active = isEnabled() && readBool(sSmartLeafCulling, true);
        smartLeafCullingActive = active;
        return active;
    }

    public static boolean isDisableBeaconBeams() {
        return isEnabled() && readBool(sDisableBeaconBeams, false);
    }

    public static boolean isDisableWeatherRender() {
        return isEnabled() && readBool(sDisableWeatherRender, false);
    }

    public static boolean isDisableClouds() {
        return isEnabled() && readBool(sDisableClouds, false);
    }

    public static boolean isLimitUnfocusedFps() {
        return isEnabled() && readBool(sLimitUnfocusedFps, true);
    }

    public static int getUnfocusedFpsLimit() {
        return (int) Math.round(readNum(sUnfocusedMaxFps, 15.0));
    }

    public static boolean isLimitMenuFps() {
        return isEnabled() && readBool(sLimitMenuFps, true);
    }

    public static int getMenuFpsLimit() {
        return (int) Math.round(readNum(sMenuMaxFps, 60.0));
    }

    public static boolean isLimitAfkFps() {
        return isEnabled() && readBool(sLimitAfkFps, true);
    }

    public static long getAfkDelayMs() {
        return Math.round(readNum(sAfkDelaySeconds, 60.0) * 1000.0);
    }

    public static int getAfkFpsLimit() {
        return (int) Math.round(readNum(sAfkMaxFps, 20.0));
    }

    /**
     * Back-face check for Item Frames and Paintings attached to solid opaque walls.
     */
    private static boolean isHangingBackFaceHidden(ClientLevel level, BlockPos attachPos, Direction facing,
                                                   double ex, double ey, double ez,
                                                   double camX, double camY, double camZ,
                                                   AABB paintingBox) {
        if (level == null || attachPos == null || facing == null) {
            return false;
        }
        int nx = facing.getStepX();
        int ny = facing.getStepY();
        int nz = facing.getStepZ();
        double dot = (camX - ex) * nx + (camY - ey) * ny + (camZ - ez) * nz;
        if (dot >= -0.18) {
            return false;
        }

        if (paintingBox == null) {
            // 1x1 Item Frame: check the single supporting block behind it
            BACKFACE_CURSOR.set(attachPos.getX() - nx, attachPos.getY() - ny, attachPos.getZ() - nz);
            return OcclusionCuller.isOpaqueOccluder(level.getBlockState(BACKFACE_CURSOR));
        }

        // Painting (may span multiple blocks): every block behind the painting must be a solid opaque wall
        int minX = Mth.floor(paintingBox.minX + 0.02) - nx;
        int maxX = Mth.floor(paintingBox.maxX - 0.02) - nx;
        int minY = Mth.floor(paintingBox.minY + 0.02) - ny;
        int maxY = Mth.floor(paintingBox.maxY - 0.02) - ny;
        int minZ = Mth.floor(paintingBox.minZ + 0.02) - nz;
        int maxZ = Mth.floor(paintingBox.maxZ - 0.02) - nz;
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BACKFACE_CURSOR.set(x, y, z);
                    if (!OcclusionCuller.isOpaqueOccluder(level.getBlockState(BACKFACE_CURSOR))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Back-face check for Wall Signs and Wall Banners mounted against solid walls.
     */
    private static boolean isWallMountedBackFaceHidden(ClientLevel level, BlockPos pos, Direction facing,
                                                       double bx, double by, double bz,
                                                       double camX, double camY, double camZ,
                                                       boolean checkBlockBelow) {
        int nx = facing.getStepX();
        int ny = facing.getStepY();
        int nz = facing.getStepZ();
        // Relative to block center (bx, by, bz), the wall's front face is at dot = -0.5;
        // require dot < -0.56 so grazing front angles are NEVER falsely culled.
        double dot = (camX - bx) * nx + (camY - by) * ny + (camZ - bz) * nz;
        if (dot >= -0.56) {
            return false;
        }
        BACKFACE_CURSOR.set(pos.getX() - nx, pos.getY() - ny, pos.getZ() - nz);
        if (!OcclusionCuller.isOpaqueOccluder(level.getBlockState(BACKFACE_CURSOR))) {
            return false;
        }
        if (checkBlockBelow) {
            BACKFACE_CURSOR.set(pos.getX() - nx, pos.getY() - ny - 1, pos.getZ() - nz);
            return OcclusionCuller.isOpaqueOccluder(level.getBlockState(BACKFACE_CURSOR));
        }
        return true;
    }

    private static BooleanSetting boolSetting(String name) {
        return module != null && module.getSetting(name) instanceof BooleanSetting bs ? bs : null;
    }

    private static NumberSetting numSetting(String name) {
        return module != null && module.getSetting(name) instanceof NumberSetting ns ? ns : null;
    }

    private static boolean readBool(BooleanSetting s, boolean fallback) {
        return s != null ? s.getValue() : fallback;
    }

    private static double readNum(NumberSetting s, double fallback) {
        return s != null ? s.getValue() : fallback;
    }
}

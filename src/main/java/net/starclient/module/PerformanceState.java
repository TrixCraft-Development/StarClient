package net.starclient.module;

import net.starclient.BuildEdition;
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
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.starclient.cosmetics.PresetCosmetics;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ModeSetting;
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

    // Performance Engine 3.0 Settings
    private static BooleanSetting sSmartAnimatedTextures;
    private static NumberSetting sAnimTickDivider;
    private static BooleanSetting sExpandedFaceCulling;
    private static BooleanSetting sCullOccludedParticles;
    private static BooleanSetting sThrottleEntityTicks;
    private static BooleanSetting sThrottleBlockTicks;
    private static BooleanSetting sSoundDistanceBudgetCull;
    private static NumberSetting sMaxConcurrentSounds;

    private static BooleanSetting sDynamicRenderDist;
    private static NumberSetting sMinDynamicRenderDist;
    private static NumberSetting sMaxDynamicRenderDist;
    private static BooleanSetting sSeamlessRenderDist;
    private static NumberSetting sChunkCacheGraceSec;
    private static BooleanSetting sFastClouds;
    private static BooleanSetting sSimplifyDistantMobs;
    private static NumberSetting sSimplifiedMobDist;
    private static BooleanSetting sReduceBiomeBlend;
    private static BooleanSetting sHideShelteredWeather;
    private static BooleanSetting sDisableDistantGlint;
    private static NumberSetting sGlintMaxDist;

    // Performance Engine 3.5 Settings
    private static BooleanSetting sSmartHudCaching;
    private static BooleanSetting sPlayerCosmeticLod;
    private static NumberSetting sPlayerLodDist;
    private static BooleanSetting sHideDistantPlayerArmor;
    private static BooleanSetting sAdaptiveDh;
    private static NumberSetting sMinDhDist;
    private static NumberSetting sMaxDhDist;
    private static BooleanSetting sPauseDhGenUnderLoad;
    private static BooleanSetting sGcDiagnostics;

    // Performance Engine 4.0 Settings
    private static BooleanSetting sFrameTimeGovernor;
    private static BooleanSetting sChunkUploadPacer;
    private static BooleanSetting sMicroStutterShield;
    private static ModeSetting sShieldAutoTrigger;
    private static NumberSetting sShieldCombatHold;
    private static BooleanSetting sSmartFramePacer;
    private static BooleanSetting sVrrAutoCap;

    // Performance Engine 4.5 Settings — Smart World & Chunk-Gen Engine
    private static BooleanSetting sSmartWorldEngine;
    private static BooleanSetting sFastWorldEntry;
    private static BooleanSetting sJoinRdRampIn;
    private static NumberSetting sInitialJoinRd;
    private static BooleanSetting sPreWarmCreateWorld;
    private static BooleanSetting sAdaptiveChunkGenThreads;
    private static BooleanSetting sAsyncWorldSave;
    private static BooleanSetting sWorldLoadToast;

    // Performance Engine 5.0 Settings — MC 26.3/26.4 RenderPearl & FeatureRenderDispatcher
    private static BooleanSetting sDistantRenderStateThrottle;
    private static NumberSetting sRenderStateThrottleDist;
    private static BooleanSetting sThrottleDistantHubPlayers;
    private static BooleanSetting sAutoTrimMemory;

    private static ModeSetting sPerformancePreset;

    // Volatile flags read from chunk-meshing worker threads & frame loop
    private static volatile boolean smartLeafCullingActive = false;
    private static volatile boolean expandedFaceCullingActive = false;
    private static boolean lastAppliedLeafCulling = false;
    private static boolean lastAppliedExpandedFaceCulling = false;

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

    // Per-frame Performance Engine 3.0 flags
    private static boolean frameCullOccludedParticles = true;
    private static boolean frameFastClouds = false;
    private static boolean frameSimplifyDistantMobs = false;
    private static double frameSimplifiedMobDistSq = 28.0 * 28.0;
    private static boolean frameDisableDistantGlint = false;
    private static double frameGlintMaxDistSq = 20.0 * 20.0;
    private static boolean framePlayerCosmeticLod = true;
    private static double framePlayerLodDistSq = 32.0 * 32.0;
    private static boolean frameHideDistantPlayerArmor = false;
    private static boolean frameDistantRenderStateThrottle = true;
    private static double frameRenderStateThrottleDistSq = 24.0 * 24.0;
    private static boolean frameThrottleDistantHubPlayers = false;
    private static final ThreadLocal<Boolean> SUPPRESS_GLINT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static int atlasBlockCycleCount = 0;
    private static int atlasOtherCycleCount = 0;

    // Dynamic Render Distance & Biome Blend restoration state
    private static int baselineRenderDistance = -1;
    private static long lastDynamicRdStepMs = 0L;
    private static long lastAdaptiveStepMs = 0L;
    private static int baselineBiomeBlend = -1;

    // Preset sync & auto-Custom detection
    private static String lastSeenPreset = "Balanced";
    private static long lastSettingsSignature = Long.MIN_VALUE;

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

        sSmartAnimatedTextures = boolSetting("Smart Animated Textures");
        sAnimTickDivider = numSetting("Animation Tick Divider");
        sExpandedFaceCulling = boolSetting("Expanded Face Culling");
        sCullOccludedParticles = boolSetting("Cull Occluded Particles");
        sThrottleEntityTicks = boolSetting("Throttle Distant Entity Ticks");
        sThrottleBlockTicks = boolSetting("Throttle Distant Block Ticks");
        sSoundDistanceBudgetCull = boolSetting("Sound Distance & Budget Culling");
        sMaxConcurrentSounds = numSetting("Max Concurrent Sounds");

        sDynamicRenderDist = boolSetting("Dynamic Render Distance");
        sMinDynamicRenderDist = numSetting("Min Dynamic Render Distance");
        sMaxDynamicRenderDist = numSetting("Max Dynamic Render Distance");
        sSeamlessRenderDist = boolSetting("Seamless Render Distance");
        sChunkCacheGraceSec = numSetting("Chunk Cache Grace (s)");
        sFastClouds = boolSetting("Fast Clouds");
        sSimplifyDistantMobs = boolSetting("Simplified Distant Mobs");
        sSimplifiedMobDist = numSetting("Simplified Mob Distance");
        sReduceBiomeBlend = boolSetting("Reduce Biome Blend");
        sHideShelteredWeather = boolSetting("Hide Sheltered Weather");
        sDisableDistantGlint = boolSetting("Disable Distant Glint");
        sGlintMaxDist = numSetting("Glint Max Distance");

        sSmartHudCaching = boolSetting("Smart HUD Caching");
        sPlayerCosmeticLod = boolSetting("Player Cosmetic Layer LOD");
        sPlayerLodDist = numSetting("Player LOD Distance");
        sHideDistantPlayerArmor = boolSetting("Hide Distant Player Armor");
        sAdaptiveDh = boolSetting("Adaptive Distant Horizons");
        sMinDhDist = numSetting("Min DH LOD Distance");
        sMaxDhDist = numSetting("Max DH LOD Distance");
        sPauseDhGenUnderLoad = boolSetting("Pause DH Gen Under Load");
        sGcDiagnostics = boolSetting("GC & Stutter Diagnostics");

        sFrameTimeGovernor = boolSetting("Frame-Time Governor");
        sChunkUploadPacer = boolSetting("Chunk Upload Pacer");
        sMicroStutterShield = boolSetting("Micro-Stutter Shield");
        sShieldAutoTrigger = modeSetting("Shield Auto-Trigger");
        sShieldCombatHold = numSetting("Shield Combat Hold (s)");
        sSmartFramePacer = boolSetting("Smart Frame Pacer");
        sVrrAutoCap = boolSetting("VRR Auto-Cap (Hz - 3)");

        sSmartWorldEngine = boolSetting("Smart World Engine");
        sFastWorldEntry = boolSetting("Fast World-Entry");
        sJoinRdRampIn = boolSetting("Join RD Ramp-In");
        sInitialJoinRd = numSetting("Initial Join RD");
        sPreWarmCreateWorld = boolSetting("Pre-Warm Create World");
        sAdaptiveChunkGenThreads = boolSetting("Adaptive Chunk-Gen Threads");
        sAsyncWorldSave = boolSetting("Async Background World Save");
        sWorldLoadToast = boolSetting("World-Load Timing Toast");

        sDistantRenderStateThrottle = boolSetting("Distant Render-State Throttle");
        sRenderStateThrottleDist = numSetting("Render-State Throttle Dist");
        sThrottleDistantHubPlayers = boolSetting("Throttle Distant Hub Players");
        sAutoTrimMemory = boolSetting("Auto-Trim Memory on World Exit");

        sPerformancePreset = modeSetting("Performance Preset");

        if (sPerformancePreset != null) {
            lastSeenPreset = sPerformancePreset.getValue();
        }
        lastSettingsSignature = computeSettingsSignature();
        refreshLeafCullingFlag();
        lastAppliedLeafCulling = smartLeafCullingActive;
        lastAppliedExpandedFaceCulling = expandedFaceCullingActive;
    }

    /**
     * Resynchronizes preset tracking after {@code ConfigManager} loads or switches profiles so
     * startup/profile loads never falsely trigger a preset toast or flip to {@code Custom}.
     */
    public static void onConfigLoaded() {
        if (sPerformancePreset != null) {
            lastSeenPreset = sPerformancePreset.getValue();
        }
        lastSettingsSignature = computeSettingsSignature();
        refreshLeafCullingFlag();
        lastAppliedLeafCulling = smartLeafCullingActive;
        lastAppliedExpandedFaceCulling = expandedFaceCullingActive;
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    /**
     * Called once per client tick to update adaptive FPS scaling and trigger chunk rebuilds
     * if Smart Leaf Culling was toggled.
     */
    public static void onClientTick(Minecraft client) {
        syncPresetIfChanged(true);

        boolean leafNow = refreshLeafCullingFlag();
        boolean expFacesNow = expandedFaceCullingActive;
        if (client == null || client.level == null) {
            lastAppliedLeafCulling = leafNow;
            lastAppliedExpandedFaceCulling = expFacesNow;
            frameLevel = null;
            framePlayer = null;
            frameCameraEntity = null;
            activeFogEnd = Double.POSITIVE_INFINITY;
            OcclusionCuller.clearWorld();
            adaptiveScale = 1.0;
            adaptiveParticleBoost = 0.0;
            SeamlessRenderDistanceState.onClientTick(client);
            FrameTimeGovernor.onClientTick(client);
            restoreDynamicRenderDistance(client);
            DistantHorizonsBridge.restore();
            return;
        }

        SeamlessRenderDistanceState.onClientTick(client);

        boolean geometryDirty = (leafNow != lastAppliedLeafCulling) || (expFacesNow != lastAppliedExpandedFaceCulling);
        if (leafNow != lastAppliedLeafCulling) {
            lastAppliedLeafCulling = leafNow;
        }
        if (expFacesNow != lastAppliedExpandedFaceCulling) {
            lastAppliedExpandedFaceCulling = expFacesNow;
        }
        if (syncBiomeBlendOption(client)) {
            geometryDirty = true;
        }
        if (geometryDirty) {
            if (client.levelRenderer != null && client.gameRenderer != null) {
                client.levelRenderer.invalidateCompiledGeometry(
                        client.level, client.options, client.gameRenderer.mainCamera(), client.getBlockColors());
            }
        }

        boolean enabled = isEnabled();
        boolean governorOn = enabled && isFrameTimeGovernorEnabled();
        boolean adaptiveOn = readBool(sAdaptiveFps, true);
        boolean dynRdOn = readBool(sDynamicRenderDist, false);
        boolean dhOn = readBool(sAdaptiveDh, false);
        if (!enabled || (!adaptiveOn && !dynRdOn && !dhOn && !governorOn)
                || !client.isWindowActive() || client.gui.screen() != null) {
            // Smoothly reset adaptive scaling when inactive, paused, or unfocused so AFK/menu caps never distort it
            adaptiveScale = 1.0;
            adaptiveParticleBoost = 0.0;
            FrameTimeGovernor.onClientTick(client);
            if (!enabled || !dynRdOn) {
                restoreDynamicRenderDistance(client);
            }
            if (!enabled || !dhOn) {
                DistantHorizonsBridge.restore();
            }
            return;
        }

        if (!adaptiveOn) {
            adaptiveScale = 1.0;
            adaptiveParticleBoost = 0.0;
        }
        if (!dynRdOn) {
            restoreDynamicRenderDistance(client);
        }
        if (!dhOn) {
            DistantHorizonsBridge.restore();
        }

        if (governorOn) {
            FrameTimeGovernor.onClientTick(client);
            return;
        }

        MicroStutterShield.onClientTick(client);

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

        if (adaptiveOn) {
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

        if (dynRdOn) {
            updateDynamicRenderDistance(client, target);
        }
        if (dhOn) {
            int minDh = (int) Math.round(readNum(sMinDhDist, 64.0));
            int maxDh = (int) Math.round(readNum(sMaxDhDist, 256.0));
            boolean pauseGen = readBool(sPauseDhGenUnderLoad, true);
            DistantHorizonsBridge.update(client, true, smoothedFps, target, minDh, maxDh, pauseGen);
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

        if (mc != null && mc.player != null) {
            MicroStutterShield.sampleCameraFrame(mc.player.getYRot(), mc.player.getXRot());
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

        frameOcclusion = !PerformanceModCompat.HAS_ENTITYCULLING && readBool(sOcclusionCulling, true);
        frameOcclusionPlayers = readBool(sOcclusionCullPlayers, false);
        double occMin = Math.max(2.0, readNum(sOcclusionMinDistance, 6.0));
        frameOcclusionMinDistSq = occMin * occMin;

        frameCullOccludedParticles = readBool(sCullOccludedParticles, true);
        frameFastClouds = readBool(sFastClouds, false);
        frameSimplifyDistantMobs = readBool(sSimplifyDistantMobs, false);
        double simpDist = Math.max(8.0, readNum(sSimplifiedMobDist, 28.0) * scale);
        frameSimplifiedMobDistSq = simpDist * simpDist;
        frameDisableDistantGlint = readBool(sDisableDistantGlint, false);
        double glintDist = Math.max(6.0, readNum(sGlintMaxDist, 20.0) * scale);
        frameGlintMaxDistSq = glintDist * glintDist;

        framePlayerCosmeticLod = readBool(sPlayerCosmeticLod, true);
        double playerLodDist = Math.max(12.0, readNum(sPlayerLodDist, 32.0) * scale);
        framePlayerLodDistSq = playerLodDist * playerLodDist;
        frameHideDistantPlayerArmor = readBool(sHideDistantPlayerArmor, false);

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

        frameDistantRenderStateThrottle = readBool(sDistantRenderStateThrottle, true);
        double rsDist = Math.max(12.0, readNum(sRenderStateThrottleDist, 24.0) * scale);
        frameRenderStateThrottleDistSq = rsDist * rsDist;
        frameThrottleDistantHubPlayers = readBool(sThrottleDistantHubPlayers, false);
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
            ClientProfiler.incEntityCulledDistance();
            return true;
        }

        // 1. Dropped Items & XP Orbs (distance + visual cluster limiter)
        if (entity instanceof ItemEntity) {
            if (frameCullDroppedItems && distSq > frameDroppedItemDistSq) {
                ClientProfiler.incEntityCulledDistance();
                return true;
            }
            if (frameClusterItems && OcclusionCuller.exceedClusterLimit(ex, ey, ez, false, frameMaxItemsPerCell)) {
                ClientProfiler.incEntityCulledCluster();
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq && !entity.isCurrentlyGlowing()
                    && OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
            return false;
        }
        if (entity instanceof ExperienceOrb) {
            if (frameCullDroppedItems && distSq > frameDroppedItemDistSq) {
                ClientProfiler.incEntityCulledDistance();
                return true;
            }
            if (frameClusterXp && OcclusionCuller.exceedClusterLimit(ex, ey, ez, true, frameMaxXpPerCell)) {
                ClientProfiler.incEntityCulledCluster();
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq
                    && OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
            return false;
        }

        // 2. Armor Stands (with optional preservation of custom-named server holograms)
        if (entity instanceof ArmorStand) {
            if (frameCullArmorStands) {
                if (!(frameKeepHolograms && entity.hasCustomName()) && distSq > frameArmorStandDistSq) {
                    ClientProfiler.incEntityCulledDistance();
                    return true;
                }
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq && !entity.isCurrentlyGlowing()) {
                if (!(frameKeepHolograms && entity.hasCustomName())
                        && OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                    ClientProfiler.incEntityCulledOcclusion();
                    return true;
                }
            }
            return false;
        }

        // 3. Item Frames & Paintings (distance + hidden back-face + occlusion)
        if (entity instanceof ItemFrame itemFrame) {
            if (frameCullItemFrames && distSq > frameItemFrameDistSq) {
                ClientProfiler.incEntityCulledDistance();
                return true;
            }
            if (frameCullBackFaces && isHangingBackFaceHidden(frameLevel, itemFrame.getPos(), itemFrame.getDirection(),
                    ex, ey, ez, camX, camY, camZ, null)) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq
                    && OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
            return false;
        }
        if (entity instanceof Painting painting) {
            if (frameCullEntities && distSq > frameMaxEntityDistSq) {
                ClientProfiler.incEntityCulledDistance();
                return true;
            }
            if (frameCullBackFaces && isHangingBackFaceHidden(frameLevel, painting.getPos(), painting.getDirection(),
                    ex, ey, ez, camX, camY, camZ, painting.getBoundingBox())) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
            if (frameOcclusion && distSq > frameOcclusionMinDistSq
                    && OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
            return false;
        }

        // 4. General Entity Distance Culling
        if (frameCullEntities && (!isPlayer || frameCullPlayers) && distSq > frameMaxEntityDistSq) {
            ClientProfiler.incEntityCulledDistance();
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
            if (OcclusionCuller.isEntityOccluded(frameLevel, entity, camX, camY, camZ)) {
                ClientProfiler.incEntityCulledOcclusion();
                return true;
            }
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
            ClientProfiler.incBlockEntityCulled();
            return true;
        }

        // 1. Block Entity Distance Culling
        if (frameCullBlockEntities && distSq > frameMaxBlockEntityDistSq) {
            ClientProfiler.incBlockEntityCulled();
            return true;
        }

        // 2. Distant Enchanting Table Floating Book LOD (obsidian table block stays rendered by chunk mesh)
        if (frameFreezeBlockAnims && blockEntity instanceof EnchantingTableBlockEntity && distSq > frameBlockAnimDistSq) {
            ClientProfiler.incBlockEntityCulled();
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
                        ClientProfiler.incBlockEntityCulled();
                        return true;
                    }
                }
            } else if (blockEntity instanceof BannerBlockEntity) {
                BlockState bs = blockEntity.getBlockState();
                if (bs.getBlock() instanceof WallBannerBlock && bs.hasProperty(WallBannerBlock.FACING)) {
                    Direction facing = bs.getValue(WallBannerBlock.FACING);
                    if (isWallMountedBackFaceHidden(frameLevel, pos, facing, bx, by, bz,
                            cameraPos.x, cameraPos.y, cameraPos.z, true)) {
                        ClientProfiler.incBlockEntityCulled();
                        return true;
                    }
                }
            }
        }

        // 4. Behind-Walls Occlusion Culling
        if (frameOcclusion && distSq > frameOcclusionMinDistSq && frameLevel != null
                && OcclusionCuller.isBlockEntityOccluded(frameLevel, blockEntity, cameraPos.x, cameraPos.y, cameraPos.z)) {
            ClientProfiler.incBlockEntityCulled();
            return true;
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
     * Returns {@code true} if distant non-player mob armor / held-item layer submission should be skipped,
     * or if {@code Hide Distant Player Armor} is enabled for distant non-local players.
     */
    public static boolean shouldSkipMobEquipmentLayer(EntityRenderState state) {
        if (!frameEnabled || state == null) {
            return false;
        }
        if (state instanceof AvatarRenderState avatar) {
            if (!frameHideDistantPlayerArmor || avatar.id == 0) {
                return false;
            }
            if (framePlayer != null && avatar.id == framePlayer.getId()) {
                return false;
            }
            return avatar.distanceToCameraSq > framePlayerLodDistSq;
        }
        return frameCullMobEquipment && state.distanceToCameraSq > frameMobEquipmentDistSq;
    }

    public static boolean shouldApplyPlayerCosmeticLod(AvatarRenderState state) {
        if (!frameEnabled || !framePlayerCosmeticLod || state == null || state.id == 0) {
            return false;
        }
        if (framePlayer != null && state.id == framePlayer.getId()) {
            return false;
        }
        return state.distanceToCameraSq > framePlayerLodDistSq;
    }

    public static boolean isSmartHudCaching() {
        return isEnabled() && readBool(sSmartHudCaching, true);
    }

    public static boolean isGcDiagnosticsEnabled() {
        return isEnabled() && readBool(sGcDiagnostics, true);
    }

    /**
     * Evaluates whether text layout/rendering on a sign should be skipped based on distance,
     * while still rendering the wooden sign board itself.
     */
    public static boolean shouldSkipSignText(SignRenderState renderState) {
        if (!frameEnabled || !frameHideSignText || renderState == null || renderState.blockPos == null) {
            return false;
        }
        double camX = BuildEdition.overrideCamX(frameCamX);
        double camY = BuildEdition.overrideCamY(frameCamY);
        double camZ = BuildEdition.overrideCamZ(frameCamZ);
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

    /**
     * Fast volatile check called from chunk-meshing worker threads in translucent/fluid face culling.
     */
    public static boolean isExpandedFaceCulling() {
        return expandedFaceCullingActive;
    }

    private static boolean refreshLeafCullingFlag() {
        boolean on = isEnabled();
        boolean active = on && readBool(sSmartLeafCulling, true);
        smartLeafCullingActive = active;
        expandedFaceCullingActive = !PerformanceModCompat.HAS_SODIUM && on && readBool(sExpandedFaceCulling, true);
        return active;
    }

    // --- PERFORMANCE ENGINE 3.0 HOOKS ---

    public static boolean shouldSkipAtlasAnimationTick(Identifier atlasLocation) {
        if (PerformanceModCompat.HAS_SODIUM || !isEnabled() || !readBool(sSmartAnimatedTextures, true)) {
            return false;
        }
        int div = Math.clamp((int) Math.round(readNum(sAnimTickDivider, 2.0)), 1, 8);
        if (div <= 1) {
            return false;
        }
        if (atlasLocation != null && "textures/atlas/blocks.png".equals(atlasLocation.getPath())) {
            atlasBlockCycleCount++;
            return (atlasBlockCycleCount % div) != 0;
        }
        atlasOtherCycleCount++;
        return (atlasOtherCycleCount % div) != 0;
    }

    public static boolean shouldCullRenderedParticle(double px, double py, double pz) {
        if (!frameEnabled) {
            return false;
        }
        double dx = px - frameCamX;
        double dy = py - frameCamY;
        double dz = pz - frameCamZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (frameFogAutoCull && distSq > frameEffectiveFogDistSq) {
            return true;
        }
        if (frameCullOccludedParticles && frameOcclusion && distSq > 16.0 && frameLevel != null) {
            return OcclusionCuller.isPointOccluded(frameLevel, frameCamX, frameCamY, frameCamZ, px, py, pz);
        }
        return false;
    }

    public static boolean shouldThrottleEntityTick(Entity entity) {
        if (!frameEnabled || entity == null || !readBool(sThrottleEntityTicks, true)) {
            return false;
        }
        if (entity == framePlayer || entity == frameCameraEntity
                || entity instanceof Player
                || entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity instanceof Projectile
                || entity.isVehicle()
                || entity.isPassenger()) {
            return false;
        }
        double dx = entity.getX() - frameCamX;
        double dy = entity.getY() - frameCamY;
        double dz = entity.getZ() - frameCamZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq <= 24.0 * 24.0) {
            if (frameOcclusion && distSq > 10.0 * 10.0 && frameLevel != null && entity.level() == frameLevel
                    && OcclusionCuller.isEntityOccluded(frameLevel, entity, frameCamX, frameCamY, frameCamZ)) {
                return ((entity.getId() + tickCounter) & 1) != 0;
            }
            return false;
        }
        int mask = distSq > 48.0 * 48.0 ? 3 : 1;
        return ((entity.getId() + tickCounter) & mask) != 0;
    }

    public static boolean shouldThrottleBlockEntityTick(TickingBlockEntity ticker) {
        if (!frameEnabled || ticker == null || !readBool(sThrottleBlockTicks, true)) {
            return false;
        }
        BlockPos pos = ticker.getPos();
        if (pos == null) {
            return false;
        }
        double dx = (pos.getX() + 0.5) - frameCamX;
        double dy = (pos.getY() + 0.5) - frameCamY;
        double dz = (pos.getZ() + 0.5) - frameCamZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq <= 20.0 * 20.0) {
            return false;
        }
        int hash = (pos.getX() * 31) ^ (pos.getY() * 17) ^ pos.getZ();
        int mask = distSq > 44.0 * 44.0 ? 3 : 1;
        return ((hash + tickCounter) & mask) != 0;
    }

    public static boolean shouldCullSound(SoundInstance sound, int activeChannelCount) {
        if (!isEnabled() || sound == null || !readBool(sSoundDistanceBudgetCull, true)) {
            return false;
        }
        SoundSource src = sound.getSource();
        if (src == SoundSource.MASTER || src == SoundSource.UI
                || src == SoundSource.MUSIC || src == SoundSource.RECORDS || src == SoundSource.VOICE) {
            return false;
        }
        if (sound.isRelative() || sound.getAttenuation() == SoundInstance.Attenuation.NONE) {
            return false;
        }

        int maxSounds = Math.clamp((int) Math.round(readNum(sMaxConcurrentSounds, 48.0)), 8, 256);
        if (activeChannelCount >= maxSounds) {
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            Sound resolved = sound.getSound();
            int atten = resolved != null ? Math.max(16, resolved.getAttenuationDistance()) : 16;
            float vol = 1.0F;
            if (resolved != null) {
                try {
                    vol = sound.getVolume();
                } catch (Throwable ignored) {
                    vol = 1.0F;
                }
            }
            double maxDist = Math.max(18.0, atten * Math.max(1.0, vol) + 8.0);
            double dx = sound.getX() - mc.player.getX();
            double dy = sound.getY() - mc.player.getY();
            double dz = sound.getZ() - mc.player.getZ();
            if ((dx * dx + dy * dy + dz * dz) > (maxDist * maxDist)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isFastClouds() {
        return frameEnabled && frameFastClouds;
    }

    public static boolean shouldSimplifyDistantMob(LivingEntityRenderState state) {
        if (!frameEnabled || !frameSimplifyDistantMobs || state == null || state instanceof AvatarRenderState) {
            return false;
        }
        return state.distanceToCameraSq > frameSimplifiedMobDistSq;
    }

    public static boolean isHideShelteredWeather() {
        if (!isEnabled() || !readBool(sHideShelteredWeather, false)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null && mc.player != null) {
            BlockPos pos = mc.player.blockPosition();
            if (!mc.level.canSeeSky(pos)) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldDisableGlintByDistSq(double distSq) {
        return frameEnabled && frameDisableDistantGlint && distSq > frameGlintMaxDistSq;
    }

    public static void setSuppressGlint(boolean suppress) {
        SUPPRESS_GLINT.set(suppress ? Boolean.TRUE : Boolean.FALSE);
    }

    public static boolean isSuppressGlint() {
        return Boolean.TRUE.equals(SUPPRESS_GLINT.get());
    }

    public static String getActivePresetName() {
        return sPerformancePreset != null ? sPerformancePreset.getValue() : "Balanced";
    }

    public static double getAdaptiveScale() {
        return adaptiveScale;
    }

    public static boolean isFrameTimeGovernorEnabled() {
        return isEnabled() && readBool(sFrameTimeGovernor, true);
    }

    public static boolean isChunkUploadPacerEnabled() {
        return isEnabled() && readBool(sChunkUploadPacer, true);
    }

    public static boolean isMicroStutterShieldEnabled() {
        return isEnabled() && readBool(sMicroStutterShield, true);
    }

    public static String getShieldAutoTriggerMode() {
        return sShieldAutoTrigger != null ? sShieldAutoTrigger.getValue() : "Combat + Fast Motion";
    }

    public static double getShieldCombatHoldSec() {
        return Math.clamp(readNum(sShieldCombatHold, 8.0), 3.0, 15.0);
    }

    public static boolean isSmartFramePacerEnabled() {
        return isEnabled() && readBool(sSmartFramePacer, true);
    }

    public static boolean isVrrAutoCapEnabled() {
        return isEnabled() && readBool(sVrrAutoCap, false);
    }

    public static boolean isSmartWorldEngineEnabled() {
        return isEnabled() && readBool(sSmartWorldEngine, true);
    }

    public static boolean isFastWorldEntryEnabled() {
        return isSmartWorldEngineEnabled() && readBool(sFastWorldEntry, true);
    }

    public static boolean isJoinRdRampInEnabled() {
        return isSmartWorldEngineEnabled() && readBool(sJoinRdRampIn, true);
    }

    public static int getInitialJoinRd() {
        return Math.clamp((int) Math.round(readNum(sInitialJoinRd, 8.0)), 4, 12);
    }

    public static boolean isPreWarmCreateWorldEnabled() {
        return isSmartWorldEngineEnabled() && readBool(sPreWarmCreateWorld, true);
    }

    public static boolean isAdaptiveChunkGenThreadsEnabled() {
        return isSmartWorldEngineEnabled() && readBool(sAdaptiveChunkGenThreads, true);
    }

    public static boolean isAsyncWorldSaveEnabled() {
        return isSmartWorldEngineEnabled()
                && !PerformanceModCompat.HAS_FASTQUIT
                && readBool(sAsyncWorldSave, true);
    }

    public static boolean isAsyncWorldSaveConfigured() {
        return isSmartWorldEngineEnabled() && readBool(sAsyncWorldSave, true);
    }

    public static boolean isWorldLoadToastEnabled() {
        return isSmartWorldEngineEnabled() && readBool(sWorldLoadToast, true);
    }

    public static double getTargetFps() {
        return readNum(sTargetFps, 60.0);
    }

    public static boolean isAdaptiveFpsEnabled() {
        return isEnabled() && readBool(sAdaptiveFps, true);
    }

    public static boolean isDynamicRenderDistEnabled() {
        return isEnabled() && readBool(sDynamicRenderDist, false);
    }

    public static boolean isAdaptiveDhEnabled() {
        return isEnabled() && readBool(sAdaptiveDh, false);
    }

    public static boolean isPauseDhGenUnderLoad() {
        return readBool(sPauseDhGenUnderLoad, true);
    }

    public static int getMinDhDist() {
        return (int) Math.round(readNum(sMinDhDist, 64.0));
    }

    public static int getMaxDhDist() {
        return (int) Math.round(readNum(sMaxDhDist, 256.0));
    }

    public static int getDynamicRdBaseline() {
        return baselineRenderDistance;
    }

    public static boolean stepAdaptiveScaleByGovernor(double delta, long cooldownMs) {
        if (!isAdaptiveFpsEnabled() || delta == 0.0) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastAdaptiveStepMs < cooldownMs) {
            return false;
        }
        double next = Math.clamp(adaptiveScale + delta, 0.45, 1.0);
        if (Math.abs(next - adaptiveScale) < 0.005) {
            return false;
        }
        adaptiveScale = next;
        adaptiveParticleBoost = Math.clamp((1.0 - adaptiveScale) * 100.0, 0.0, 60.0);
        lastAdaptiveStepMs = now;
        return true;
    }

    public static boolean stepDynamicRdByGovernor(Minecraft client, int delta) {
        if (client == null || client.options == null || !isDynamicRenderDistEnabled() || delta == 0) {
            return false;
        }
        int curRd = client.options.renderDistance().get();
        if (baselineRenderDistance < 0) {
            baselineRenderDistance = curRd;
        }
        long now = System.currentTimeMillis();
        if (now - lastDynamicRdStepMs < 3000L) {
            return false;
        }
        int minRd = Math.clamp((int) Math.round(readNum(sMinDynamicRenderDist, 6.0)), 2, 32);
        int maxRd = Math.clamp((int) Math.round(readNum(sMaxDynamicRenderDist, 16.0)), minRd, 32);
        int next = Math.clamp(curRd + delta, minRd, maxRd);
        if (next == curRd) {
            return false;
        }
        client.options.renderDistance().set(next);
        lastDynamicRdStepMs = now;
        return true;
    }

    private static void updateDynamicRenderDistance(Minecraft client, double targetFps) {
        if (client == null || client.options == null) return;
        boolean dynOn = readBool(sDynamicRenderDist, false);
        if (!dynOn) {
            restoreDynamicRenderDistance(client);
            return;
        }
        int curRd = client.options.renderDistance().get();
        if (baselineRenderDistance < 0) {
            baselineRenderDistance = curRd;
        }
        long now = System.currentTimeMillis();
        if (now - lastDynamicRdStepMs < 3000L) {
            return;
        }
        int minRd = Math.clamp((int) Math.round(readNum(sMinDynamicRenderDist, 6.0)), 2, 32);
        int maxRd = Math.clamp((int) Math.round(readNum(sMaxDynamicRenderDist, 16.0)), minRd, 32);

        if (curRd > maxRd) {
            client.options.renderDistance().set(curRd - 1);
            lastDynamicRdStepMs = now;
        } else if (curRd < minRd) {
            client.options.renderDistance().set(curRd + 1);
            lastDynamicRdStepMs = now;
        } else if (smoothedFps < targetFps * 0.85 && curRd > minRd) {
            client.options.renderDistance().set(curRd - 1);
            lastDynamicRdStepMs = now;
        } else if (smoothedFps > targetFps * 1.12 && curRd < maxRd) {
            client.options.renderDistance().set(curRd + 1);
            lastDynamicRdStepMs = now;
        }
    }

    private static void restoreDynamicRenderDistance(Minecraft client) {
        if (baselineRenderDistance >= 0 && client != null && client.options != null) {
            int cur = client.options.renderDistance().get();
            if (cur != baselineRenderDistance) {
                client.options.renderDistance().set(baselineRenderDistance);
            }
            baselineRenderDistance = -1;
        }
    }

    private static boolean syncBiomeBlendOption(Minecraft client) {
        if (client == null || client.options == null) return false;
        boolean reduce = isEnabled() && readBool(sReduceBiomeBlend, false);
        if (reduce) {
            int cur = client.options.biomeBlendRadius().get();
            if (baselineBiomeBlend < 0) {
                baselineBiomeBlend = cur;
            }
            if (cur != 0) {
                client.options.biomeBlendRadius().set(0);
                return true;
            }
        } else if (baselineBiomeBlend >= 0) {
            int restore = baselineBiomeBlend;
            baselineBiomeBlend = -1;
            if (client.options.biomeBlendRadius().get() != restore) {
                client.options.biomeBlendRadius().set(restore);
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether the user selected a new preset in ClickGUI (and applies it immediately),
     * or manually edited a toggle/slider (switching the selector cleanly to {@code Custom}).
     */
    public static void syncPresetIfChanged(boolean notify) {
        if (sPerformancePreset == null) return;
        String current = sPerformancePreset.getValue();
        if (!current.equals(lastSeenPreset)) {
            lastSeenPreset = current;
            if (!"Custom".equals(current)) {
                applyPreset(current);
                lastSettingsSignature = computeSettingsSignature();
                refreshLeafCullingFlag();
                if (notify) {
                    ToastNotificationManager.pushToast("perf:preset", "Performance Preset",
                            "Applied " + current + " profile", "FPS", 0xFF38BDF8, 2800L);
                }
            }
            return;
        }
        long sig = computeSettingsSignature();
        if (sig != lastSettingsSignature) {
            lastSettingsSignature = sig;
            if (!"Custom".equals(current)) {
                lastSeenPreset = "Custom";
                sPerformancePreset.setValue("Custom");
            }
        }
    }

    public static void applyPreset(String name) {
        switch (name) {
            case "Vanilla+" -> {
                setBool(sCullDistantEntities, false);
                setNum(sMaxEntityDistance, 96.0);
                setBool(sCullDistantPlayers, false);
                setBool(sOcclusionCulling, true);
                setBool(sOcclusionCullPlayers, false);
                setNum(sOcclusionMinDistance, 8.0);
                setBool(sCullArmorStands, false);
                setBool(sCullItemFrames, false);
                setBool(sCullHiddenBackFaces, true);
                setBool(sCullDroppedItems, false);
                setBool(sClusterDroppedItems, true);
                setNum(sMaxItemsPerCell, 12.0);
                setBool(sClusterXpOrbs, true);
                setNum(sMaxXpOrbsPerCell, 10.0);
                setBool(sCullBlockEntities, false);
                setBool(sHideDistantSignText, true);
                setNum(sSignTextDistance, 24.0);
                setBool(sFreezeDistantBlockAnims, true);
                setNum(sBlockAnimDistance, 32.0);
                setBool(sCullEntityShadows, false);
                setBool(sCullDistantMobEquipment, false);
                setBool(sSmartLeafCulling, true);
                setBool(sFogAwareAutoCull, true);
                setBool(sDisableBeaconBeams, false);
                setBool(sDisableWeatherRender, false);
                setBool(sDisableClouds, false);
                setNum(sParticleReduction, 0.0);
                setBool(sHardParticleCap, true);
                setNum(sMaxActiveParticles, 1500.0);
                setBool(sDisableExplosionParticles, false);
                setBool(sDisableFireworkParticles, false);
                setBool(sDisableBlockBreakParticles, false);
                setBool(sDisablePotionParticles, false);
                setBool(sDisableWeatherParticles, false);
                setBool(sSmartAnimatedTextures, true);
                setNum(sAnimTickDivider, 2.0);
                setBool(sExpandedFaceCulling, true);
                setBool(sCullOccludedParticles, true);
                setBool(sThrottleEntityTicks, true);
                setBool(sThrottleBlockTicks, true);
                setBool(sSoundDistanceBudgetCull, true);
                setNum(sMaxConcurrentSounds, 64.0);
                setBool(sDynamicRenderDist, false);
                setBool(sFastClouds, false);
                setBool(sSimplifyDistantMobs, false);
                setBool(sReduceBiomeBlend, false);
                setBool(sHideShelteredWeather, false);
                setBool(sDisableDistantGlint, false);
                setBool(sSmartHudCaching, true);
                setBool(sPlayerCosmeticLod, false);
                setNum(sPlayerLodDist, 32.0);
                setBool(sHideDistantPlayerArmor, false);
                setBool(sAdaptiveDh, false);
                setNum(sMinDhDist, 64.0);
                setNum(sMaxDhDist, 256.0);
                setBool(sPauseDhGenUnderLoad, true);
                setBool(sGcDiagnostics, true);
                setBool(sAdaptiveFps, false);
                setBool(sFrameTimeGovernor, true);
                setBool(sChunkUploadPacer, true);
                setBool(sMicroStutterShield, true);
                setMode(sShieldAutoTrigger, "Combat + Fast Motion");
                setNum(sShieldCombatHold, 8.0);
                setBool(sSmartFramePacer, true);
                setBool(sVrrAutoCap, false);
                setBool(sSmartWorldEngine, false);
                setBool(sFastWorldEntry, true);
                setBool(sJoinRdRampIn, true);
                setNum(sInitialJoinRd, 8.0);
                setBool(sPreWarmCreateWorld, true);
                setBool(sAdaptiveChunkGenThreads, true);
                setBool(sAsyncWorldSave, true);
                setBool(sWorldLoadToast, true);
                setBool(sDistantRenderStateThrottle, false);
                setNum(sRenderStateThrottleDist, 32.0);
                setBool(sThrottleDistantHubPlayers, false);
                setBool(sAutoTrimMemory, true);
            }
            case "Esports" -> {
                setBool(sCullDistantEntities, true);
                setNum(sMaxEntityDistance, 48.0);
                setBool(sCullDistantPlayers, false);
                setBool(sOcclusionCulling, true);
                setBool(sOcclusionCullPlayers, false);
                setNum(sOcclusionMinDistance, 4.0);
                setBool(sCullArmorStands, true);
                setNum(sArmorStandDistance, 20.0);
                setBool(sKeepNamedHolograms, true);
                setBool(sCullItemFrames, true);
                setNum(sItemFrameDistance, 16.0);
                setBool(sCullHiddenBackFaces, true);
                setBool(sCullDroppedItems, true);
                setNum(sDroppedItemDistance, 20.0);
                setBool(sClusterDroppedItems, true);
                setNum(sMaxItemsPerCell, 4.0);
                setBool(sClusterXpOrbs, true);
                setNum(sMaxXpOrbsPerCell, 4.0);
                setBool(sCullBlockEntities, true);
                setNum(sMaxBlockEntityDistance, 32.0);
                setBool(sHideDistantSignText, true);
                setNum(sSignTextDistance, 12.0);
                setBool(sFreezeDistantBlockAnims, true);
                setNum(sBlockAnimDistance, 16.0);
                setBool(sCullEntityShadows, true);
                setNum(sShadowMaxDistance, 14.0);
                setBool(sCullDistantMobEquipment, true);
                setNum(sMobEquipmentDistance, 18.0);
                setBool(sSmartLeafCulling, true);
                setBool(sFogAwareAutoCull, true);
                setBool(sDisableBeaconBeams, false);
                setBool(sDisableWeatherRender, false);
                setBool(sDisableClouds, false);
                setNum(sParticleReduction, 65.0);
                setBool(sHardParticleCap, true);
                setNum(sMaxActiveParticles, 350.0);
                setBool(sDisableWeatherParticles, true);
                setBool(sSmartAnimatedTextures, true);
                setNum(sAnimTickDivider, 3.0);
                setBool(sExpandedFaceCulling, true);
                setBool(sCullOccludedParticles, true);
                setBool(sThrottleEntityTicks, true);
                setBool(sThrottleBlockTicks, true);
                setBool(sSoundDistanceBudgetCull, true);
                setNum(sMaxConcurrentSounds, 36.0);
                setBool(sDynamicRenderDist, true);
                setNum(sMinDynamicRenderDist, 8.0);
                setNum(sMaxDynamicRenderDist, 12.0);
                setBool(sFastClouds, true);
                setBool(sSimplifyDistantMobs, true);
                setNum(sSimplifiedMobDist, 24.0);
                setBool(sReduceBiomeBlend, false);
                setBool(sHideShelteredWeather, true);
                setBool(sDisableDistantGlint, true);
                setNum(sGlintMaxDist, 16.0);
                setBool(sSmartHudCaching, true);
                setBool(sPlayerCosmeticLod, true);
                setNum(sPlayerLodDist, 24.0);
                setBool(sHideDistantPlayerArmor, false);
                setBool(sAdaptiveDh, true);
                setNum(sMinDhDist, 64.0);
                setNum(sMaxDhDist, 192.0);
                setBool(sPauseDhGenUnderLoad, true);
                setBool(sGcDiagnostics, true);
                setBool(sAdaptiveFps, true);
                setNum(sTargetFps, 120.0);
                setBool(sFrameTimeGovernor, true);
                setBool(sChunkUploadPacer, true);
                setBool(sMicroStutterShield, true);
                setMode(sShieldAutoTrigger, "Combat + Fast Motion");
                setNum(sShieldCombatHold, 8.0);
                setBool(sSmartFramePacer, true);
                setBool(sVrrAutoCap, false);
                setBool(sSmartWorldEngine, true);
                setBool(sFastWorldEntry, true);
                setBool(sJoinRdRampIn, true);
                setNum(sInitialJoinRd, 6.0);
                setBool(sPreWarmCreateWorld, true);
                setBool(sAdaptiveChunkGenThreads, true);
                setBool(sAsyncWorldSave, true);
                setBool(sWorldLoadToast, true);
                setBool(sDistantRenderStateThrottle, true);
                setNum(sRenderStateThrottleDist, 20.0);
                setBool(sThrottleDistantHubPlayers, false);
                setBool(sAutoTrimMemory, true);
            }
            case "Potato" -> {
                setBool(sCullDistantEntities, true);
                setNum(sMaxEntityDistance, 28.0);
                setBool(sCullDistantPlayers, false);
                setBool(sOcclusionCulling, true);
                setBool(sOcclusionCullPlayers, false);
                setNum(sOcclusionMinDistance, 4.0);
                setBool(sCullArmorStands, true);
                setNum(sArmorStandDistance, 16.0);
                setBool(sKeepNamedHolograms, true);
                setBool(sCullItemFrames, true);
                setNum(sItemFrameDistance, 12.0);
                setBool(sCullHiddenBackFaces, true);
                setBool(sCullDroppedItems, true);
                setNum(sDroppedItemDistance, 16.0);
                setBool(sClusterDroppedItems, true);
                setNum(sMaxItemsPerCell, 3.0);
                setBool(sClusterXpOrbs, true);
                setNum(sMaxXpOrbsPerCell, 2.0);
                setBool(sCullBlockEntities, true);
                setNum(sMaxBlockEntityDistance, 20.0);
                setBool(sHideDistantSignText, true);
                setNum(sSignTextDistance, 8.0);
                setBool(sFreezeDistantBlockAnims, true);
                setNum(sBlockAnimDistance, 12.0);
                setBool(sCullEntityShadows, true);
                setNum(sShadowMaxDistance, 0.0);
                setBool(sCullDistantMobEquipment, true);
                setNum(sMobEquipmentDistance, 12.0);
                setBool(sSmartLeafCulling, true);
                setBool(sFogAwareAutoCull, true);
                setBool(sDisableBeaconBeams, true);
                setBool(sDisableWeatherRender, true);
                setBool(sDisableClouds, true);
                setNum(sParticleReduction, 85.0);
                setBool(sHardParticleCap, true);
                setNum(sMaxActiveParticles, 120.0);
                setBool(sDisableExplosionParticles, true);
                setBool(sDisableFireworkParticles, true);
                setBool(sDisableBlockBreakParticles, true);
                setBool(sDisablePotionParticles, true);
                setBool(sDisableWeatherParticles, true);
                setBool(sSmartAnimatedTextures, true);
                setNum(sAnimTickDivider, 5.0);
                setBool(sExpandedFaceCulling, true);
                setBool(sCullOccludedParticles, true);
                setBool(sThrottleEntityTicks, true);
                setBool(sThrottleBlockTicks, true);
                setBool(sSoundDistanceBudgetCull, true);
                setNum(sMaxConcurrentSounds, 24.0);
                setBool(sDynamicRenderDist, true);
                setNum(sMinDynamicRenderDist, 4.0);
                setNum(sMaxDynamicRenderDist, 10.0);
                setBool(sFastClouds, true);
                setBool(sSimplifyDistantMobs, true);
                setNum(sSimplifiedMobDist, 16.0);
                setBool(sReduceBiomeBlend, true);
                setBool(sHideShelteredWeather, true);
                setBool(sDisableDistantGlint, true);
                setNum(sGlintMaxDist, 10.0);
                setBool(sSmartHudCaching, true);
                setBool(sPlayerCosmeticLod, true);
                setNum(sPlayerLodDist, 16.0);
                setBool(sHideDistantPlayerArmor, true);
                setBool(sAdaptiveDh, true);
                setNum(sMinDhDist, 32.0);
                setNum(sMaxDhDist, 128.0);
                setBool(sPauseDhGenUnderLoad, true);
                setBool(sGcDiagnostics, true);
                setBool(sAdaptiveFps, true);
                setNum(sTargetFps, 60.0);
                setBool(sFrameTimeGovernor, true);
                setBool(sChunkUploadPacer, true);
                setBool(sMicroStutterShield, true);
                setMode(sShieldAutoTrigger, "Combat + Fast Motion");
                setNum(sShieldCombatHold, 8.0);
                setBool(sSmartFramePacer, true);
                setBool(sVrrAutoCap, false);
                setBool(sSmartWorldEngine, true);
                setBool(sFastWorldEntry, true);
                setBool(sJoinRdRampIn, true);
                setNum(sInitialJoinRd, 6.0);
                setBool(sPreWarmCreateWorld, true);
                setBool(sAdaptiveChunkGenThreads, true);
                setBool(sAsyncWorldSave, true);
                setBool(sWorldLoadToast, true);
                setBool(sDistantRenderStateThrottle, true);
                setNum(sRenderStateThrottleDist, 16.0);
                setBool(sThrottleDistantHubPlayers, true);
                setBool(sAutoTrimMemory, true);
            }
            default -> { // Balanced
                setBool(sCullDistantEntities, true);
                setNum(sMaxEntityDistance, 64.0);
                setBool(sCullDistantPlayers, false);
                setBool(sOcclusionCulling, true);
                setBool(sOcclusionCullPlayers, false);
                setNum(sOcclusionMinDistance, 6.0);
                setBool(sCullArmorStands, true);
                setNum(sArmorStandDistance, 32.0);
                setBool(sKeepNamedHolograms, true);
                setBool(sCullItemFrames, true);
                setNum(sItemFrameDistance, 24.0);
                setBool(sCullHiddenBackFaces, true);
                setBool(sCullDroppedItems, true);
                setNum(sDroppedItemDistance, 32.0);
                setBool(sClusterDroppedItems, true);
                setNum(sMaxItemsPerCell, 8.0);
                setBool(sClusterXpOrbs, true);
                setNum(sMaxXpOrbsPerCell, 6.0);
                setBool(sCullBlockEntities, true);
                setNum(sMaxBlockEntityDistance, 48.0);
                setBool(sHideDistantSignText, true);
                setNum(sSignTextDistance, 16.0);
                setBool(sFreezeDistantBlockAnims, true);
                setNum(sBlockAnimDistance, 24.0);
                setBool(sCullEntityShadows, true);
                setNum(sShadowMaxDistance, 24.0);
                setBool(sCullDistantMobEquipment, true);
                setNum(sMobEquipmentDistance, 28.0);
                setBool(sSmartLeafCulling, true);
                setBool(sFogAwareAutoCull, true);
                setBool(sDisableBeaconBeams, false);
                setBool(sDisableWeatherRender, false);
                setBool(sDisableClouds, false);
                setNum(sParticleReduction, 25.0);
                setBool(sHardParticleCap, true);
                setNum(sMaxActiveParticles, 1000.0);
                setBool(sDisableExplosionParticles, false);
                setBool(sDisableFireworkParticles, false);
                setBool(sDisableBlockBreakParticles, false);
                setBool(sDisablePotionParticles, false);
                setBool(sDisableWeatherParticles, true);
                setBool(sSmartAnimatedTextures, true);
                setNum(sAnimTickDivider, 2.0);
                setBool(sExpandedFaceCulling, true);
                setBool(sCullOccludedParticles, true);
                setBool(sThrottleEntityTicks, true);
                setBool(sThrottleBlockTicks, true);
                setBool(sSoundDistanceBudgetCull, true);
                setNum(sMaxConcurrentSounds, 48.0);
                setBool(sDynamicRenderDist, false);
                setNum(sMinDynamicRenderDist, 6.0);
                setNum(sMaxDynamicRenderDist, 16.0);
                setBool(sFastClouds, false);
                setBool(sSimplifyDistantMobs, false);
                setNum(sSimplifiedMobDist, 28.0);
                setBool(sReduceBiomeBlend, false);
                setBool(sHideShelteredWeather, false);
                setBool(sDisableDistantGlint, false);
                setNum(sGlintMaxDist, 20.0);
                setBool(sSmartHudCaching, true);
                setBool(sPlayerCosmeticLod, true);
                setNum(sPlayerLodDist, 32.0);
                setBool(sHideDistantPlayerArmor, false);
                setBool(sAdaptiveDh, false);
                setNum(sMinDhDist, 64.0);
                setNum(sMaxDhDist, 256.0);
                setBool(sPauseDhGenUnderLoad, true);
                setBool(sGcDiagnostics, true);
                setBool(sAdaptiveFps, true);
                setNum(sTargetFps, 60.0);
                setBool(sFrameTimeGovernor, true);
                setBool(sChunkUploadPacer, true);
                setBool(sMicroStutterShield, true);
                setMode(sShieldAutoTrigger, "Combat + Fast Motion");
                setNum(sShieldCombatHold, 8.0);
                setBool(sSmartFramePacer, true);
                setBool(sVrrAutoCap, false);
                setBool(sSmartWorldEngine, true);
                setBool(sFastWorldEntry, true);
                setBool(sJoinRdRampIn, true);
                setNum(sInitialJoinRd, 8.0);
                setBool(sPreWarmCreateWorld, true);
                setBool(sAdaptiveChunkGenThreads, true);
                setBool(sAsyncWorldSave, true);
                setBool(sWorldLoadToast, true);
                setBool(sDistantRenderStateThrottle, true);
                setNum(sRenderStateThrottleDist, 24.0);
                setBool(sThrottleDistantHubPlayers, false);
                setBool(sAutoTrimMemory, true);
            }
        }
    }

    private static long computeSettingsSignature() {
        long h = 1469598103934665603L;
        h = mixSig(h, sCullDistantEntities);
        h = mixSig(h, sMaxEntityDistance);
        h = mixSig(h, sCullDistantPlayers);
        h = mixSig(h, sOcclusionCulling);
        h = mixSig(h, sOcclusionCullPlayers);
        h = mixSig(h, sOcclusionMinDistance);
        h = mixSig(h, sCullArmorStands);
        h = mixSig(h, sArmorStandDistance);
        h = mixSig(h, sKeepNamedHolograms);
        h = mixSig(h, sCullItemFrames);
        h = mixSig(h, sItemFrameDistance);
        h = mixSig(h, sCullHiddenBackFaces);
        h = mixSig(h, sCullDroppedItems);
        h = mixSig(h, sDroppedItemDistance);
        h = mixSig(h, sClusterDroppedItems);
        h = mixSig(h, sMaxItemsPerCell);
        h = mixSig(h, sClusterXpOrbs);
        h = mixSig(h, sMaxXpOrbsPerCell);
        h = mixSig(h, sCullBlockEntities);
        h = mixSig(h, sMaxBlockEntityDistance);
        h = mixSig(h, sHideDistantSignText);
        h = mixSig(h, sSignTextDistance);
        h = mixSig(h, sFreezeDistantBlockAnims);
        h = mixSig(h, sBlockAnimDistance);
        h = mixSig(h, sCullEntityShadows);
        h = mixSig(h, sShadowMaxDistance);
        h = mixSig(h, sCullDistantMobEquipment);
        h = mixSig(h, sMobEquipmentDistance);
        h = mixSig(h, sSmartLeafCulling);
        h = mixSig(h, sFogAwareAutoCull);
        h = mixSig(h, sDisableBeaconBeams);
        h = mixSig(h, sDisableWeatherRender);
        h = mixSig(h, sDisableClouds);
        h = mixSig(h, sParticleReduction);
        h = mixSig(h, sHardParticleCap);
        h = mixSig(h, sMaxActiveParticles);
        h = mixSig(h, sDisableExplosionParticles);
        h = mixSig(h, sDisableFireworkParticles);
        h = mixSig(h, sDisableBlockBreakParticles);
        h = mixSig(h, sDisablePotionParticles);
        h = mixSig(h, sDisableWeatherParticles);
        h = mixSig(h, sAdaptiveFps);
        h = mixSig(h, sTargetFps);
        h = mixSig(h, sSmartAnimatedTextures);
        h = mixSig(h, sAnimTickDivider);
        h = mixSig(h, sExpandedFaceCulling);
        h = mixSig(h, sCullOccludedParticles);
        h = mixSig(h, sThrottleEntityTicks);
        h = mixSig(h, sThrottleBlockTicks);
        h = mixSig(h, sSoundDistanceBudgetCull);
        h = mixSig(h, sMaxConcurrentSounds);
        h = mixSig(h, sDynamicRenderDist);
        h = mixSig(h, sMinDynamicRenderDist);
        h = mixSig(h, sMaxDynamicRenderDist);
        h = mixSig(h, sFastClouds);
        h = mixSig(h, sSimplifyDistantMobs);
        h = mixSig(h, sSimplifiedMobDist);
        h = mixSig(h, sReduceBiomeBlend);
        h = mixSig(h, sHideShelteredWeather);
        h = mixSig(h, sDisableDistantGlint);
        h = mixSig(h, sGlintMaxDist);
        h = mixSig(h, sSmartHudCaching);
        h = mixSig(h, sPlayerCosmeticLod);
        h = mixSig(h, sPlayerLodDist);
        h = mixSig(h, sHideDistantPlayerArmor);
        h = mixSig(h, sAdaptiveDh);
        h = mixSig(h, sMinDhDist);
        h = mixSig(h, sMaxDhDist);
        h = mixSig(h, sPauseDhGenUnderLoad);
        h = mixSig(h, sGcDiagnostics);
        h = mixSig(h, sFrameTimeGovernor);
        h = mixSig(h, sChunkUploadPacer);
        h = mixSig(h, sMicroStutterShield);
        h = mixSig(h, sShieldAutoTrigger);
        h = mixSig(h, sShieldCombatHold);
        h = mixSig(h, sSmartFramePacer);
        h = mixSig(h, sVrrAutoCap);
        h = mixSig(h, sSmartWorldEngine);
        h = mixSig(h, sFastWorldEntry);
        h = mixSig(h, sJoinRdRampIn);
        h = mixSig(h, sInitialJoinRd);
        h = mixSig(h, sPreWarmCreateWorld);
        h = mixSig(h, sAdaptiveChunkGenThreads);
        h = mixSig(h, sAsyncWorldSave);
        h = mixSig(h, sWorldLoadToast);
        h = mixSig(h, sDistantRenderStateThrottle);
        h = mixSig(h, sRenderStateThrottleDist);
        h = mixSig(h, sThrottleDistantHubPlayers);
        h = mixSig(h, sAutoTrimMemory);
        return h;
    }

    private static long mixSig(long h, ModeSetting s) {
        String val = s != null ? s.getValue() : "";
        return (h ^ val.hashCode()) * 1099511628211L;
    }

    private static long mixSig(long h, BooleanSetting s) {
        return (h ^ (s != null && s.getValue() ? 1L : 0L)) * 1099511628211L;
    }

    private static long mixSig(long h, NumberSetting s) {
        long bits = s != null ? Double.doubleToLongBits(s.getValue()) : 0L;
        return (h ^ bits) * 1099511628211L;
    }

    private static void setBool(BooleanSetting s, boolean v) {
        if (s != null && s.getValue() != v) s.setValue(v);
    }

    private static void setNum(NumberSetting s, double v) {
        if (s != null && s.getValue() != v) s.setValue(v);
    }

    private static void setMode(ModeSetting s, String v) {
        if (s != null && !v.equals(s.getValue())) s.setValue(v);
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

    public static boolean isSeamlessRenderDistanceEnabled() {
        return isEnabled() && readBool(sSeamlessRenderDist, true);
    }

    public static int getChunkCacheGraceSeconds() {
        return Math.clamp((int) Math.round(readNum(sChunkCacheGraceSec, 15.0)), 0, 60);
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

    /**
     * Performance Engine 5.0: Simplifies expensive visual state (shadows, fire overlays, and secondary armor slots)
     * on distant entities right after extraction so {@code FeatureRenderDispatcher} submits fewer draw passes.
     */
    public static void simplifyDistantRenderState(Entity entity, EntityRenderState state) {
        if (!frameEnabled || !frameDistantRenderStateThrottle || entity == null || state == null) {
            return;
        }
        if (entity == framePlayer || entity == frameCameraEntity
                || entity instanceof Projectile
                || entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity.isCurrentlyGlowing()) {
            return;
        }
        boolean isPlayer = entity instanceof Player;
        if (isPlayer && !frameThrottleDistantHubPlayers) {
            return;
        }
        double dx = entity.getX() - frameCamX;
        double dy = entity.getY() - frameCamY;
        double dz = entity.getZ() - frameCamZ;
        if ((dx * dx + dy * dy + dz * dz) <= frameRenderStateThrottleDistSq) {
            return;
        }

        state.shadowRadius = 0.0f;
        state.displayFireAnimation = false;
        if (state instanceof HumanoidRenderState hrs && (!isPlayer || frameHideDistantPlayerArmor)) {
            hrs.headEquipment = ItemStack.EMPTY;
            hrs.chestEquipment = ItemStack.EMPTY;
            hrs.legsEquipment = ItemStack.EMPTY;
            hrs.feetEquipment = ItemStack.EMPTY;
        }
        ClientProfiler.incRenderStatesThrottled();
    }

    /**
     * Releases transient world highlights, occlusion caches, and inactive cosmetic GPU textures
     * when disconnecting from a world or switching dimensions.
     */
    public static void onWorldOrDimensionTrim(Minecraft mc, boolean leavingWorld) {
        if (leavingWorld) {
            LagInspectorManager.clearHighlight();
            OcclusionCuller.clearWorld();
        }
        if (readBool(sAutoTrimMemory, true)) {
            PresetCosmetics.releaseInactiveDynamicTextures(mc);
        }
    }

    public static Module getModule() {
        return module;
    }

    public static boolean isDistantRenderStateThrottleEnabled() {
        return readBool(sDistantRenderStateThrottle, true);
    }

    public static boolean isAutoTrimMemoryEnabled() {
        return readBool(sAutoTrimMemory, true);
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

    private static boolean readBool(BooleanSetting s, boolean fallback) {
        return s != null ? s.getValue() : fallback;
    }

    private static double readNum(NumberSetting s, double fallback) {
        return s != null ? s.getValue() : fallback;
    }
}

package net.starclient.module;

import net.starclient.util.InputCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.starclient.StarClient;
import net.starclient.api.HypixelApi;
import net.starclient.friend.FriendManager;
import net.starclient.gui.AnvilHelperRenderer;
import net.starclient.gui.BaseAlertRenderer;
import net.starclient.gui.BeaconHelperRenderer;
import net.starclient.gui.BedDefenseRenderer;
import net.starclient.gui.BedwarsTimersRenderer;
import net.starclient.gui.BedwarsUpgradesRenderer;
import net.starclient.gui.BrewingGuidePanel;
import net.starclient.gui.ColorFormattingBarWidget;
import net.starclient.gui.CraftingCalculatorScreen;
import net.starclient.gui.DeathHistoryScreen;
import net.starclient.gui.EnchantGrindstoneHelper;
import net.starclient.gui.FurnaceHelperRenderer;
import net.starclient.gui.GearComparisonRenderer;
import net.starclient.gui.LagInspectorScreen;
import net.starclient.gui.LootFeedRenderer;
import net.starclient.gui.RedstoneInspectorRenderer;
import net.starclient.gui.StorageFinderScreen;
import net.starclient.gui.TacticalPingRenderer;
import net.starclient.gui.WorldMapScreen;
import net.starclient.gui.EntityEsp;
import net.starclient.gui.FireballAlertRenderer;
import net.starclient.gui.LowBlocksWarningRenderer;
import net.starclient.gui.HypixelLevelHead;
import net.starclient.gui.HypixelPlayerStats;
import net.starclient.gui.ItemEsp;
import net.starclient.gui.LightOverlayRenderer;
import net.starclient.gui.SpawnerOverlayRenderer;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.gui.VillagerTradeHighlighter;
import net.starclient.mixin.FishingHookAccessor;
import net.starclient.mixin.MinecraftAccessor;
import net.starclient.mixin.MultiPlayerGameModeAccessor;
import net.starclient.setting.BannedWordListSetting;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ColorModeSetting;
import net.starclient.setting.KeywordAlertListSetting;
import net.starclient.setting.MacroListSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.MutedSoundListSetting;
import net.starclient.setting.NickEntryListSetting;
import net.starclient.setting.NoteListSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;
import net.starclient.setting.TextSetting;
import net.starclient.setting.WaypointListSetting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class ModuleManager {
    private final List<Module> modules = new ArrayList<>();
    private final Map<String, Module> modulesByExactName = new HashMap<>();
    private final Map<String, Module> modulesByName = new HashMap<>();
    private List<Module> cachedSortedActiveModules = List.of();
    private Module[] cachedEnabledModules = new Module[0];
    private Module[] cachedBoundKeyModules = new Module[0];
    private Module[] cachedHoldModules = new Module[0];
    private static volatile boolean activeModulesDirty = true;
    private static volatile boolean enabledTickListDirty = true;
    private static volatile boolean keyBindModulesDirty = true;

    public static void markActiveModulesDirty() {
        activeModulesDirty = true;
        enabledTickListDirty = true;
    }

    public static void markKeyBindModulesDirty() {
        keyBindModulesDirty = true;
    }

    /** How long a key-triggered Hypixel lookup waits before giving up. */
    private static final long LOOKUP_TIMEOUT_MILLIS = 10_000L;

    public ModuleManager() {
        // Register Default Client Modules
        register(new Module("Fullbright", "Grants maximum vision in the dark.", Category.RENDER, InputConstants.KEY_B) {
            private double previousGamma = 1.0;

            {
                addSetting(new ModeSetting("Mode", "Fullbright technique", "Gamma", List.of("Gamma", "Night Vision", "Both")));
            }

            @Override
            public void onEnable() {
                previousGamma = mc.options.gamma().get();
                apply(mc);
            }

            @Override
            public void onTick(Minecraft client) {
                apply(client);
            }

            @Override
            public void onDisable() {
                FullbrightState.setGammaActive(false);
                mc.options.gamma().set(previousGamma);
                if (mc.player != null) {
                    mc.player.removeEffect(MobEffects.NIGHT_VISION);
                    mc.player.removeEffect(MobEffects.DARKNESS);
                }
            }

            private void apply(Minecraft client) {
                String mode = getMode();
                boolean useGamma = "Gamma".equals(mode) || "Both".equals(mode);
                boolean useNightVision = "Night Vision".equals(mode) || "Both".equals(mode);
                FullbrightState.setGammaActive(useGamma);
                if (useGamma) {
                    mc.options.gamma().set(1.0);
                }
                if (useNightVision && client.player != null) {
                    client.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
                    client.player.removeEffect(MobEffects.DARKNESS);
                }
            }

            private String getMode() {
                Setting<?> setting = getSetting("Mode");
                return setting == null ? "Both" : (String) setting.getValue();
            }
        });

        register(new Module("Keystrokes", "Displays modern WASD & Mouse keystrokes overlay.", Category.UI) {
            {
                setEnabled(true);
                addSetting(new BooleanSetting("Show Mouse", "Display CPS & Mouse buttons", true));
            }
        });

        register(new Module("Armor HUD", "Displays held items & equipped armor durability with low-durability alerts and tool/Elytra break protection.", Category.PLAYER) {
            {
                DurabilityGuardState.setModule(this);
                setEnabled(false);
                addSetting(new ModeSetting("Orientation", "HUD layout alignment", "Vertical", List.of("Horizontal", "Vertical")));
                addSetting(new BooleanSetting("Mirror Items", "Reverse armor order (Helmet <-> Boots)", false));
                addSetting(new BooleanSetting("Show Held Item", "Also display the main-hand item alongside armor", false));
                addSetting(new BooleanSetting("Low Durability Alert", "Flash a red border and warning when gear drops below Warning Threshold %", true));
                addSetting(new NumberSetting("Warning Threshold %", "Durability percentage threshold for low-durability warnings", 15.0, 5.0, 30.0, 1.0));
                addSetting(new BooleanSetting("Durability Sound Ping", "Play an alert ping and actionbar warning when armor, Elytra, or tools drop below threshold", true));
                addSetting(new BooleanSetting("Prevent Tool Breaking", "Stop mining, attacking, or using valuable tools and Elytra at <= 2 durability so they never shatter", false));
                addSetting(new ModeSetting("Durability", "How armor durability text is displayed",
                        "Show current & max Durability",
                        List.of("Show current & max Durability", "Only current", "Hidden")));
            }

            @Override
            public void onTick(Minecraft client) {
                DurabilityGuardState.onTick(client);
            }

            @Override
            public void onDisable() {
                DurabilityGuardState.reset();
            }
        });

        register(new Module("Inventory HUD", "Displays a compact real-time preview of your inventory on your HUD.", Category.PLAYER) {
            {
                setEnabled(false);
                addSetting(new BooleanSetting("Show HUD Widget", "Render the floating inventory preview widget on your HUD", true));
                addSetting(new BooleanSetting("Include Hotbar", "Include hotbar slots below inventory", false));
                addSetting(new BooleanSetting("Show Offhand", "Display offhand slot on the side", true));
                addSetting(new BooleanSetting("Show Armor", "Display equipped armor column", false));
                addSetting(new BooleanSetting("Show Title", "Show 'Inventory' header title", false));
                addSetting(new BooleanSetting("Highlight Selected", "Highlight active hotbar slot with accent color", true));
                addSetting(new BooleanSetting("Show Slot Backgrounds", "Draw individual slot backdrops", true));
                addSetting(new BooleanSetting("Hide in Inventory", "Hide HUD widget while viewing your inventory or containers", true));
                addSetting(new BooleanSetting("Inventory Search", "Show an item search bar below your inventory to search items and lores", true));
            }
        });

        register(new Module("FPS Display", "Displays real-time FPS.", Category.UI) {
            {
                setEnabled(true);
            }
        });

        register(new Module("Ping Display", "Displays your network latency, jitter, and optional live sparkline.", Category.UI) {
            {
                setEnabled(true);
                addSetting(new BooleanSetting("Show Jitter (±ms)", "Display connection ping variance (±ms)", true));
                addSetting(new BooleanSetting("Show Ping Sparkline", "Render a compact live latency sparkline under Ping Display", false));
            }
        });

        register(new Module("Coordinates", "Displays your current XYZ position.", Category.UI) {
            {
                setEnabled(true);
            }
        });

        register(new Module("Active Modules", "Displays enabled modules list (Arraylist) on screen.", Category.UI) {
            {
                setEnabled(true);
            }
        });

        register(new Module("Zoom", "Hold to zoom in with smooth FOV interpolation and scroll wheel zoom control.", Category.UI, InputConstants.KEY_C) {
            private static final double DEFAULT_ZOOM_FOV = 30.0;

            {
                ZoomState.setZoomModule(this);
                addSetting(new NumberSetting("FOV", "Target zoomed-in field of view", DEFAULT_ZOOM_FOV, 1.0, 100.0, 0.5));
                addSetting(new BooleanSetting("Smooth Transition", "Smoothly glide in and out when zooming or scrolling", true));
                addSetting(new NumberSetting("Transition Speed", "Animation glide speed for smooth zoom", 14.0, 4.0, 30.0, 1.0));
                addSetting(new NumberSetting("Scroll Step", "How much each scroll notch changes the zoom FOV", 4.0, 1.0, 15.0, 0.5));
                addSetting(new NumberSetting("Mouse Sensitivity", "Camera turn speed multiplier while zoomed (%)", 100.0, 10.0, 250.0, 5.0));
                addSetting(new BooleanSetting("Cinematic Camera", "Enable slow cinematic mouse damping while zoomed", false));
                addSetting(new BooleanSetting("Reset on Release", "Reset zoom level back to 30 FOV on each new zoom", false));
            }

            @Override
            public boolean isHoldKey() {
                return true;
            }

            @Override
            public void onEnable() {
                if (getSetting("Reset on Release") instanceof BooleanSetting bs && bs.getValue()) {
                    if (getSetting("FOV") instanceof NumberSetting number) {
                        number.setValue(DEFAULT_ZOOM_FOV);
                    }
                }
            }

            @Override
            public void onScroll(double amount) {
                if (!(getSetting("FOV") instanceof NumberSetting setting)) return;
                double step = getSetting("Scroll Step") instanceof NumberSetting ns ? ns.getValue() : 4.0;
                double current = setting.getValue();
                // Scale step proportionally at tight FOVs so ultra-deep zoom (down to 1.0 FOV) stays smooth
                double curveFactor = Math.clamp(current / 30.0, 0.12, 1.4);
                setting.setValue(Math.clamp(current - amount * step * curveFactor, setting.getMin(), setting.getMax()));
            }
        });

        register(new Module("Toggle Sprint", "Automatically holds sprint mode.", Category.MOVEMENT, InputConstants.KEY_V) {
            @Override
            public void onTick(Minecraft client) {
                if (client.player != null && client.options.keyUp.isDown()) {
                    client.player.setSprinting(true);
                }
            }
        });

        register(new Module("Fly", "Allows free motion flight in creative or survival.", Category.CHEATS, InputConstants.KEY_F) {
            private static final float BASE_FLY_SPEED = 0.05f;

            {
                addSetting(new NumberSetting("Speed", "Flight speed multiplier (1x = normal creative)", 1.0, 1.0, 10.0, 0.5));
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player != null && isEnabled()) {
                    client.player.getAbilities().flying = true;
                    client.player.getAbilities().setFlyingSpeed(BASE_FLY_SPEED * (float) getSpeed());
                }
            }

            @Override
            public void onDisable() {
                if (mc.player != null) {
                    mc.player.getAbilities().flying = false;
                    mc.player.getAbilities().setFlyingSpeed(BASE_FLY_SPEED);
                }
            }

            private double getSpeed() {
                Setting<?> setting = getSetting("Speed");
                return setting == null ? 1.0 : (double) setting.getValue();
            }
        });

        register(new Module("Entity ESP", "Draws boxes, Chams, tracer lines & labels around entities.", Category.CHEATS, InputConstants.KEY_Y) {
            {
                addSetting(new BooleanSetting("Players Only", "Highlight only players", true));
                addSetting(new ModeSetting("Style", "ESP render style", "Glowing", List.of("Glowing", "Box 2D", "Box 3D", "Chams")));
                addSetting(new BooleanSetting("Boxes", "Draw bounding boxes around entities", true));
                addSetting(new BooleanSetting("Tracers", "Draw tracer lines from crosshair to entities", true));
                addSetting(new BooleanSetting("Labels", "Show entity names and distances", true));
                addSetting(new BooleanSetting("Use Client Colors", "Match box/tracer lines to Client Menu Color and fill to Client Menu Background", true));
                addSetting(new ColorModeSetting("Line Color", "Custom box outline and tracer line color when Use Client Colors is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new ColorModeSetting("Fill Color", "Custom box interior and label plate color when Use Client Colors is off", "Slate", EntityEsp.ESP_FILL_COLORS));
                addSetting(new NumberSetting("Range", "Max ESP range in blocks", 32.0, 1.0, 100.0, 1.0));
            }

            @Override
            public void onEnable() {
                if ("Glowing".equals(getStyle())) {
                    EntityEsp.applyGlow(mc, isPlayersOnly(), getMaxRange(), true);
                }
            }

            @Override
            public void onDisable() {
                EntityEsp.applyGlow(mc, false, 100, false);
            }

            @Override
            public void onTick(Minecraft client) {
                EntityEsp.applyGlow(client, isPlayersOnly(), getMaxRange(), "Glowing".equals(getStyle()));
            }

            private boolean isPlayersOnly() {
                Setting<?> setting = getSetting("Players Only");
                return setting == null || (boolean) setting.getValue();
            }

            private String getStyle() {
                Setting<?> setting = getSetting("Style");
                return setting == null ? "Glowing" : (String) setting.getValue();
            }

            private double getMaxRange() {
                Setting<?> setting = getSetting("Range");
                return setting == null ? 100.0 : (double) setting.getValue();
            }
        });

        register(new Module("Auto Tool", "Automatically selects best tool for block breaking.", Category.PLAYER) {
            {
                addSetting(new BooleanSetting("Switch Back", "Returns to previous slot after breaking", true));
            }

            @Override
            public void onEnable() {
                AutoToolState.setActive(true);
                AutoToolState.setSwitchBack(getSwitchBack());
                AutoToolState.reset();
            }

            @Override
            public void onTick(Minecraft client) {
                AutoToolState.setSwitchBack(getSwitchBack());
            }

            @Override
            public void onDisable() {
                if (AutoToolState.isSwitchBack() && AutoToolState.isMining() && mc.player != null) {
                    mc.player.getInventory().setSelectedSlot(AutoToolState.getPreviousSlot());
                }
                AutoToolState.setActive(false);
                AutoToolState.reset();
            }

            private boolean getSwitchBack() {
                Setting<?> setting = getSetting("Switch Back");
                return setting == null || (boolean) setting.getValue();
            }
        });

        register(new Module("Anti Knockback", "Reduces or removes knockback taken.", Category.CHEATS, InputConstants.KEY_K) {
            {
                addSetting(new NumberSetting("Reduction", "How much knockback is reduced (%)", 100.0, 0.0, 100.0, 5.0));
            }

            @Override
            public void onEnable() {
                AntiKnockbackState.setActive(true);
                AntiKnockbackState.setReduction(getReduction());
            }

            @Override
            public void onTick(Minecraft client) {
                AntiKnockbackState.setReduction(getReduction());
            }

            @Override
            public void onDisable() {
                AntiKnockbackState.setActive(false);
            }

            private double getReduction() {
                Setting<?> setting = getSetting("Reduction");
                return setting == null ? 100.0 : (double) setting.getValue();
            }
        });

        register(new Module("Walk on Water", "Walk across water as if it were solid ground.", Category.CHEATS, InputConstants.KEY_J) {
            @Override
            public void onTick(Minecraft client) {
                if (client.player == null || client.level == null) return;
                if (client.options.keyShift.isDown()) return;
                Player player = client.player;
                boolean feetInWater = isWaterAt(client, player.getX(), player.getY() - 0.1, player.getZ());
                if (!player.isInWater() && !feetInWater) return;
                Vec3 motion = player.getDeltaMovement();
                if (motion.y < 0) {
                    player.setDeltaMovement(motion.x, 0, motion.z);
                }
                player.setOnGround(true);
            }

            private boolean isWaterAt(Minecraft client, double x, double y, double z) {
                assert client.level != null;
                Fluid fluid = client.level.getFluidState(BlockPos.containing(x, y, z)).getType();
                return fluid.isSame(Fluids.WATER);
            }
        });

        register(new Module("Speed", "Increases your ground movement speed.", Category.CHEATS, InputConstants.KEY_N) {
            {
                addSetting(new NumberSetting("Speed", "Ground speed multiplier", 2.0, 1.0, 10.0, 0.5));
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null) return;
                Player player = client.player;
                if (!player.onGround() || player.isInWater()) return;
                Vec2 move = client.player.input.getMoveVector();
                if (move.x == 0.0F && move.y == 0.0F) return;
                Vec3 motion = player.getDeltaMovement();
                double horizontal = Math.hypot(motion.x, motion.z);
                if (horizontal < 0.01) return;
                double scale = (0.3 * getSpeed()) / horizontal;
                player.setDeltaMovement(motion.x * scale, motion.y, motion.z * scale);
            }

            private double getSpeed() {
                Setting<?> setting = getSetting("Speed");
                return setting == null ? 2.0 : (double) setting.getValue();
            }
        });

        register(new Module("Scaffold", "Automatically places blocks beneath you while you walk.", Category.CHEATS) {
            private int placeCooldown;
            private int previousSlot = -1;

            {
                addSetting(new BooleanSetting("Tower", "Hold the jump key while standing still to climb up", true));
            }

            @Override
            public void onEnable() {
                previousSlot = -1;
            }

            @Override
            public void onDisable() {
                Minecraft client = Minecraft.getInstance();
                if (previousSlot >= 0 && client.player != null) {
                    client.player.getInventory().setSelectedSlot(previousSlot);
                }
                previousSlot = -1;
                placeCooldown = 0;
            }

            @Override
            public void onTick(Minecraft client) {
                if (placeCooldown > 0) placeCooldown--;
                if (client.player == null || client.level == null || client.gameMode == null) return;
                Player player = client.player;
                if (player.containerMenu != player.inventoryMenu) return;
                if (player.isUsingItem()) return;

                BlockPos target = findTargetBlock(client, player);
                if (target == null) return;
                BlockHitResult hit = findSupport(client, target);
                if (hit == null) return;
                if (placeCooldown > 0) return;

                int blockSlot = findBlockSlot(player);
                if (blockSlot < 0) return;

                Inventory inventory = player.getInventory();
                if (blockSlot != inventory.getSelectedSlot()) {
                    if (previousSlot < 0) previousSlot = inventory.getSelectedSlot();
                    inventory.setSelectedSlot(blockSlot);
                }

                client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
                //? if >=26.3 {
                /*
                client.player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                */
                //?} else {
                client.player.swing(InteractionHand.MAIN_HAND);
                //?}
                placeCooldown = 2;
            }

            private BlockPos findTargetBlock(Minecraft client, Player player) {
                Vec3 motion = player.getDeltaMovement();
                boolean still = motion.x * motion.x + motion.z * motion.z < 0.01;
                boolean tower = isTower() && client.options.keyJump.isDown() && still;
                BlockPos target = tower ? player.blockPosition() : player.blockPosition().below();
                assert client.level != null;
                if (!client.level.getBlockState(target).isAir()) return null;
                return target;
            }

            private BlockHitResult findSupport(Minecraft client, BlockPos target) {
                assert client.level != null;
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = target.relative(direction);
                    Direction normal = direction.getOpposite();
                    if (!client.level.getBlockState(neighbor).isFaceSturdy(client.level, neighbor, normal)) continue;
                    Vec3 location = Vec3.atCenterOf(neighbor)
                            .add(normal.getStepX() * 0.5, normal.getStepY() * 0.5, normal.getStepZ() * 0.5);
                    return new BlockHitResult(location, normal, neighbor, false);
                }
                return null;
            }

            private int findBlockSlot(Player player) {
                Inventory inventory = player.getInventory();
                int selected = inventory.getSelectedSlot();
                if (inventory.getItem(selected).getItem() instanceof BlockItem) return selected;
                for (int i = 0; i < 9; i++) {
                    if (inventory.getItem(i).getItem() instanceof BlockItem) return i;
                }
                return -1;
            }

            private boolean isTower() {
                Setting<?> setting = getSetting("Tower");
                return setting == null || (boolean) setting.getValue();
            }
        });

        register(new Module("Free Cam", "Detaches the camera so you can fly freely around your body.", Category.CHEATS, InputConstants.KEY_U) {
            private Vec3 originalPos = Vec3.ZERO;

            {
                FreeCamState.setFreeCamModule(this);
                addSetting(new NumberSetting("Speed", "Free cam movement speed in blocks per tick", 1.0, 0.1, 10.0, 0.1));
            }

            @Override
            public void onEnable() {
                FreeCamState.setInitialized(false);
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null) return;
                Player player = client.player;

                if (!FreeCamState.isInitialized()) {
                    FreeCamState.setPosition(player.getX(), player.getY() + player.getEyeHeight(), player.getZ());
                    FreeCamState.setRotation(player.getYRot(), player.getXRot());
                    FreeCamState.setInitialized(true);
                    originalPos = new Vec3(player.getX(), player.getY(), player.getZ());
                }

                player.setPos(originalPos.x, originalPos.y, originalPos.z);
                player.setDeltaMovement(Vec3.ZERO);

                double forward = 0.0;
                double strafe = 0.0;
                if (client.options.keyUp.isDown()) forward += 1.0;
                if (client.options.keyDown.isDown()) forward -= 1.0;
                if (client.options.keyRight.isDown()) strafe += 1.0;
                if (client.options.keyLeft.isDown()) strafe -= 1.0;

                if (forward != 0.0 || strafe != 0.0) {
                    double yawRad = Math.toRadians(FreeCamState.getYaw());
                    double sin = Math.sin(yawRad);
                    double cos = Math.cos(yawRad);
                    double dx = -sin * forward - cos * strafe;
                    double dz = cos * forward - sin * strafe;
                    double len = Math.hypot(dx, dz);
                    if (len > 1.0E-5) {
                        FreeCamState.addPosition(dx / len * getSpeed(), 0.0, dz / len * getSpeed());
                    }
                }

                if (client.options.keyJump.isDown()) FreeCamState.addPosition(0.0, getSpeed(), 0.0);
                if (client.options.keyShift.isDown()) FreeCamState.addPosition(0.0, -getSpeed(), 0.0);
            }

            @Override
            public void onDisable() {
                FreeCamState.setInitialized(false);
            }

            private double getSpeed() {
                Setting<?> setting = getSetting("Speed");
                return setting == null ? 1.0 : (double) setting.getValue();
            }
        });

        register(new Module("Free Look", "Hold to orbit the camera around your body while it keeps moving.", Category.PLAYER, InputConstants.KEY_G) {
            {
                FreeLookState.setFreeLookModule(this);
            }

            @Override
            public boolean isHoldKey() {
                return true;
            }

            @Override
            public void onEnable() {
                if (Minecraft.getInstance().player != null) {
                    FreeLookState.setRotation(Minecraft.getInstance().player.getYRot() + 180.0F, 0.0F);
                }
                FreeLookState.setInitialized(false);
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null) return;
                if (!FreeLookState.isInitialized()) {
                    FreeLookState.setRotation(client.player.getYRot() + 180.0F, 0.0F);
                    FreeLookState.setInitialized(true);
                }
            }

            @Override
            public void onDisable() {
                FreeLookState.setInitialized(false);
            }
        });

        register(new Module("Aimbot", "Automatically aims at players & mobs.", Category.CHEATS, InputConstants.KEY_H) {            private int cooldownTicks;

            {
                addSetting(new ModeSetting("Targets", "Which entities to target", "Players & Mobs", List.of("Players & Mobs", "Players Only", "Mobs Only")));
                addSetting(new NumberSetting("Range", "Max aim range in blocks", 6.0, 1.0, 10.0, 1.0));
                addSetting(new NumberSetting("Attack Distance", "Max distance for aimbot attacks", 3.0, 0.5, 5.0, 0.1));
                addSetting(new NumberSetting("Smooth", "Rotation speed in degrees per tick", 10.0, 1.0, 30.0, 1.0));
                addSetting(new BooleanSetting("Auto Attack", "Automatically attack targets in range", true));
                addSetting(new ModeSetting("PVP Mode", "1.8 spam click or 1.9+ cooldown timing", "1.9+", List.of("1.9+", "1.8")));
            }

            @Override
            public void onTick(Minecraft client) {
                if (cooldownTicks > 0) cooldownTicks--;
                if (client.player == null || client.level == null) return;
                Entity target = findTarget(client);
                if (target == null) return;

                double eyeY = client.player.getY() + client.player.getEyeHeight();
                double dx = target.getX() - client.player.getX();
                double dy = target.getY() + target.getBbHeight() * 0.8 - eyeY;
                double dz = target.getZ() - client.player.getZ();
                double horizontal = Math.sqrt(dx * dx + dz * dz);

                float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float targetPitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 0.0001))));

                float maxDelta = (float) getSmooth();
                client.player.setYRot(rotateTowards(client.player.getYRot(), targetYaw, maxDelta));
                client.player.setXRot(rotateTowards(client.player.getXRot(), targetPitch, maxDelta));

                if (isAutoAttack() && target.distanceTo(client.player) <= getAttackDistance()) {
                    if ("1.8".equals(getPvpMode())) {
                        doAttack(client, target, false);
                    } else if (cooldownTicks <= 0) {
                        doAttack(client, target, true);
                        cooldownTicks = getWeaponCooldownTicks(client.player.getMainHandItem());
                    }
                }
            }

            @Override
            public void onDisable() {
                cooldownTicks = 0;
            }

            private static int getWeaponCooldownTicks(ItemStack stack) {
                double speed = Attributes.ATTACK_SPEED.value().getDefaultValue();
                ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
                if (modifiers != null) {
                    speed = modifiers.compute(Attributes.ATTACK_SPEED, speed, EquipmentSlot.MAINHAND);
                }
                return (int) Math.round((1.0 / Math.max(speed, 0.01)) * 20.0);
            }

            private void doAttack(Minecraft client, Entity target, boolean resetCooldown) {
                assert client.player != null;
                assert client.gameMode != null;
                client.gameMode.attack(client.player, target);
                if (resetCooldown) client.player.resetAttackStrengthTicker();
                //? if >=26.3 {
                /*
                client.player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                */
                //?} else {
                client.player.swing(InteractionHand.MAIN_HAND);
                //?}
            }

            private Entity findTarget(Minecraft client) {
                String targets = getTargets();
                double maxRange = getRange();
                Entity best = null;
                double bestDist = Double.MAX_VALUE;
                assert client.level != null;
                assert client.player != null;
                List<Entity> candidates = client.level.getEntities(client.player,
                        client.player.getBoundingBox().inflate(maxRange),
                        entity -> {
                            if (entity == client.player || !entity.isAlive()) return false;
                            if (FriendManager.shouldProtectInCombat(entity)) return false;
                            boolean isPlayer = entity instanceof Player;
                            boolean isMob = entity instanceof Mob;
                            return switch (targets) {
                                case "Players Only" -> isPlayer;
                                case "Mobs Only" -> isMob;
                                default -> isPlayer || isMob;
                            };
                        });
                for (Entity entity : candidates) {
                    double dist = entity.distanceTo(client.player);
                    if (dist <= maxRange && dist < bestDist) {
                        bestDist = dist;
                        best = entity;
                    }
                }
                return best;
            }

            private static float rotateTowards(float current, float target, float maxDelta) {
                float delta = target - current;
                while (delta > 180) delta -= 360;
                while (delta < -180) delta += 360;
                if (Math.abs(delta) <= maxDelta) return target;
                return current + Math.copySign(maxDelta, delta);
            }

            private String getTargets() {
                Setting<?> setting = getSetting("Targets");
                return setting == null ? "Players & Mobs" : (String) setting.getValue();
            }

            private double getRange() {
                Setting<?> setting = getSetting("Range");
                return setting == null ? 6.0 : (double) setting.getValue();
            }

            private double getAttackDistance() {
                Setting<?> setting = getSetting("Attack Distance");
                return setting == null ? 3.0 : (double) setting.getValue();
            }

            private double getSmooth() {
                Setting<?> setting = getSetting("Smooth");
                return setting == null ? 10.0 : (double) setting.getValue();
            }

            private boolean isAutoAttack() {
                Setting<?> setting = getSetting("Auto Attack");
                return setting == null || (boolean) setting.getValue();
            }

            private String getPvpMode() {
                Setting<?> setting = getSetting("PVP Mode");
                return setting == null ? "1.9+" : (String) setting.getValue();
            }
        });

        register(new Module("Kill Aura", "Automatically attacks nearby entities within range.", Category.CHEATS) {
            private int cooldownTicks;

            {
                addSetting(new NumberSetting("Range", "Attack entities within this range in blocks", 4.5, 1.0, 8.0, 0.5));
                addSetting(new BooleanSetting("Players Only", "Only attack other players", false));
                addSetting(new ModeSetting("Priority", "Target selection priority", "Closest", List.of("Closest", "Lowest HP", "Angle")));
                addSetting(new ModeSetting("Attack Mode", "Cooldown behaviour", "1.9+", List.of("1.9+", "1.8")));
            }

            @Override
            public void onTick(Minecraft client) {
                if (cooldownTicks > 0) cooldownTicks--;
                if (client.player == null || client.level == null || client.gameMode == null) return;
                Entity target = findTarget(client);
                if (target == null) return;

                if ("1.9+".equals(getAttackMode())) {
                    if (client.player.getAttackStrengthScale(0.0F) < 0.9F) return;
                    doAttack(client, target);
                } else {
                    if (cooldownTicks > 0) return;
                    doAttack(client, target);
                    cooldownTicks = 2;
                }
            }

            @Override
            public void onDisable() {
                cooldownTicks = 0;
            }

            private void doAttack(Minecraft client, Entity target) {
                assert client.player != null;
                assert client.gameMode != null;
                client.gameMode.attack(client.player, target);
                client.player.resetAttackStrengthTicker();
                //? if >=26.3 {
                /*
                client.player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                */
                //?} else {
                client.player.swing(InteractionHand.MAIN_HAND);
                //?}
            }

            private Entity findTarget(Minecraft client) {
                boolean playersOnly = isPlayersOnly();
                String priority = getPriority();
                double range = getRange();
                Entity best = null;
                double bestScore = Double.MAX_VALUE;
                assert client.level != null;
                assert client.player != null;
                List<Entity> candidates = client.level.getEntities(client.player,
                        client.player.getBoundingBox().inflate(range),
                        entity -> {
                            if (entity == client.player || !entity.isAlive()) return false;
                            if (FriendManager.shouldProtectInCombat(entity)) return false;
                            boolean isPlayer = entity instanceof Player;
                            if (playersOnly) return isPlayer;
                            return isPlayer || entity instanceof Mob;
                        });
                for (Entity entity : candidates) {
                    double dist = entity.distanceTo(client.player);
                    if (dist > range) continue;

                    double score;
                    if ("Lowest HP".equals(priority)) {
                        score = ((LivingEntity) entity).getHealth();
                    } else if ("Angle".equals(priority)) {
                        score = angleTo(client.player, entity);
                    } else {
                        score = dist;
                    }
                    if (score < bestScore) {
                        bestScore = score;
                        best = entity;
                    }
                }
                return best;
            }

            private static double angleTo(Player player, Entity target) {
                Vec3 look = player.getLookAngle();
                Vec3 delta = target.position()
                        .add(-player.getX(), -(player.getY() + player.getEyeHeight()), -player.getZ())
                        .normalize();
                double dot = look.x * delta.x + look.y * delta.y + look.z * delta.z;
                return Math.acos(Math.clamp(dot, -1.0, 1.0));
            }

            private boolean isPlayersOnly() {
                Setting<?> setting = getSetting("Players Only");
                return setting != null && (boolean) setting.getValue();
            }

            private String getPriority() {
                Setting<?> setting = getSetting("Priority");
                return setting == null ? "Closest" : (String) setting.getValue();
            }

            private String getAttackMode() {
                Setting<?> setting = getSetting("Attack Mode");
                return setting == null ? "1.9+" : (String) setting.getValue();
            }

            private double getRange() {
                Setting<?> setting = getSetting("Range");
                return setting == null ? 4.5 : (double) setting.getValue();
            }
        });

        register(new Module("Auto Clicker", "Automatically attacks entities under your crosshair at high speed.", Category.CHEATS) {
            private int cooldownTicks;

            {
                addSetting(new NumberSetting("CPS", "Attacks per second", 12.0, 1.0, 30.0, 1.0));
                addSetting(new BooleanSetting("When Holding", "Only click while you are holding left-click", true));
            }

            @Override
            public void onTick(Minecraft client) {
                if (cooldownTicks > 0) cooldownTicks--;
                if (client.player == null || client.level == null || client.gameMode == null) return;
                if (client.gui.screen() != null) return;
                Player player = client.player;
                if (isWhenHolding() && !client.mouseHandler.isLeftPressed()) return;

                HitResult hit = client.hitResult;
                if (!(hit instanceof EntityHitResult entityHit)) return;
                Entity target = entityHit.getEntity();
                if (target == player || !target.isAlive() || !(target instanceof LivingEntity)) return;
                if (FriendManager.shouldProtectInCombat(target)) return;

                double reach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
                if (player.distanceToSqr(target) > reach * reach) return;
                if (cooldownTicks > 0) return;

                client.gameMode.attack(player, target);
                player.resetAttackStrengthTicker();
                //? if >=26.3 {
                /*
                player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                */
                //?} else {
                player.swing(InteractionHand.MAIN_HAND);
                //?}
                cooldownTicks = Math.max(1, (int) Math.round(20.0 / getCps()));
            }

            private boolean isWhenHolding() {
                Setting<?> setting = getSetting("When Holding");
                return setting == null || (boolean) setting.getValue();
            }

            private double getCps() {
                Setting<?> setting = getSetting("CPS");
                return setting == null ? 12.0 : (double) setting.getValue();
            }
        });

        register(new Module("Fast Place", "Removes the right-click place delay for faster block placement.", Category.CHEATS) {
            @Override
            public void onTick(Minecraft client) {
                if (client != null) {
                    ((MinecraftAccessor) client).setRightClickDelay(0);
                }
            }

            @Override
            public void onDisable() {
                Minecraft client = Minecraft.getInstance();
                ((MinecraftAccessor) client).setRightClickDelay(4);
            }
        });

        register(new Module("Fast Break", "Breaks blocks faster and removes the break delay.", Category.CHEATS) {
            {
                addSetting(new NumberSetting("Speed", "Break speed multiplier", 3.0, 1.0, 10.0, 0.5));
            }

            @Override
            public void onEnable() {
                FastBreakState.setActive(true);
                FastBreakState.setSpeed(getSpeed());
            }

            @Override
            public void onTick(Minecraft client) {
                FastBreakState.setSpeed(getSpeed());
                if (client.gameMode != null) {
                    ((MultiPlayerGameModeAccessor) client.gameMode).setDestroyDelay(0);
                }
            }

            @Override
            public void onDisable() {
                FastBreakState.setActive(false);
                Minecraft client = Minecraft.getInstance();
                if (client.gameMode != null) {
                    ((MultiPlayerGameModeAccessor) client.gameMode).setDestroyDelay(5);
                }
            }

            private double getSpeed() {
                Setting<?> setting = getSetting("Speed");
                return setting == null ? 3.0 : (double) setting.getValue();
            }
        });

        register(new Module("Auto Armor", "Automatically equips the best armor found in your inventory.", Category.PLAYER) {
            private int cooldownTicks;

            {
                addSetting(new NumberSetting("Delay", "Ticks between armor checks", 10.0, 5.0, 40.0, 5.0));
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null || client.level == null) return;
                Player player = client.player;
                if (player.containerMenu != player.inventoryMenu) return;
                if (++cooldownTicks < getDelay()) return;
                cooldownTicks = 0;

                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                Inventory inventory = player.getInventory();
                for (EquipmentSlot slot : slots) {
                    ItemStack equipped = player.getItemBySlot(slot);
                    int bestIndex = -1;
                    double bestScore = score(equipped, slot);
                    for (int i = 0; i < 36; i++) {
                        ItemStack stack = inventory.getItem(i);
                        if (stack.isEmpty()) continue;
                        if (!fitsSlot(stack, slot)) continue;
                        double candidate = score(stack, slot);
                        if (candidate > bestScore) {
                            bestScore = candidate;
                            bestIndex = i;
                        }
                    }
                    if (bestIndex >= 0) {
                        if (!equipped.isEmpty()) {
                            int armorSlot = armorMenuSlot(slot);
                            if (armorSlot >= 0) {
                                assert client.gameMode != null;
                                client.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, armorSlot, 0, ContainerInput.QUICK_MOVE, player);
                            }
                        }
                        int menuSlot = containerToMenuSlot(bestIndex);
                        assert client.gameMode != null;
                        client.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, menuSlot, 0, ContainerInput.QUICK_MOVE, player);
                        return;
                    }
                }
            }

            private int getDelay() {
                Setting<?> setting = getSetting("Delay");
                return setting == null ? 10 : (int) (double) setting.getValue();
            }

            private static boolean fitsSlot(ItemStack stack, EquipmentSlot slot) {
                Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
                return equippable != null && equippable.slot() == slot;
            }

            private static double score(ItemStack stack, EquipmentSlot slot) {
                if (stack.isEmpty()) return -1.0;
                ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
                double value = 0.0;
                if (modifiers != null) {
                    value += modifiers.compute(Attributes.ARMOR, 0.0, slot) * 4.0;
                    value += modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0.0, slot);
                }
                if (stack.isDamageableItem()) {
                    double max = stack.getMaxDamage();
                    value += 2.0 * (1.0 - stack.getDamageValue() / max);
                }
                return value;
            }

            private static int armorMenuSlot(EquipmentSlot slot) {
                return switch (slot) {
                    case HEAD -> InventoryMenu.ARMOR_SLOT_START;
                    case CHEST -> InventoryMenu.ARMOR_SLOT_START + 1;
                    case LEGS -> InventoryMenu.ARMOR_SLOT_START + 2;
                    case FEET -> InventoryMenu.ARMOR_SLOT_START + 3;
                    default -> -1;
                };
            }

            private static int containerToMenuSlot(int containerIndex) {
                if (containerIndex < 9) return InventoryMenu.USE_ROW_SLOT_START + containerIndex;
                return InventoryMenu.INV_SLOT_START + (containerIndex - 9);
            }
        });

        register(new Module("Auto Totem", "Automatically puts a Totem of Undying into your off-hand whenever you lose one.", Category.PLAYER) {
            private boolean restocking;

            @Override
            public void onEnable() {
                restocking = false;
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null || client.level == null || client.gameMode == null) return;
                Player player = client.player;
                if (player.containerMenu != player.inventoryMenu) return;

                ItemStack offhand = player.getOffhandItem();
                if (offhand.is(Items.TOTEM_OF_UNDYING)) {
                    restocking = false;
                    return;
                }
                if (restocking) return;

                Inventory inventory = player.getInventory();
                int totemSlot = -1;
                for (int i = 0; i < 36; i++) {
                    if (inventory.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                        totemSlot = i;
                        break;
                    }
                }
                if (totemSlot < 0) return;

                int menuSlot = totemSlot < 9
                        ? InventoryMenu.USE_ROW_SLOT_START + totemSlot
                        : InventoryMenu.INV_SLOT_START + (totemSlot - 9);
                client.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, menuSlot,
                        40, ContainerInput.SWAP, player);
                restocking = true;
            }
        });

        register(new Module("Auto Eat", "Automatically eats food when your hunger gets low.", Category.PLAYER) {
            private boolean holdingUse;

            {
                addSetting(new NumberSetting("Hunger Threshold", "Eat when hunger drops below this value", 12.0, 1.0, 19.0, 1.0));
                addSetting(new BooleanSetting("Select Food", "Search the hotbar for food if your main hand is empty", true));
            }

            @Override
            public void onEnable() {
                holdingUse = false;
            }

            @Override
            public void onDisable() {
                releaseUse();
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null || client.level == null || client.gameMode == null) {
                    releaseUse();
                    return;
                }
                Player player = client.player;
                boolean hungry = player.containerMenu == player.inventoryMenu
                        && player.getFoodData().getFoodLevel() < getHungerThreshold();

                boolean foodReady = false;
                if (hungry) {
                    ItemStack mainHand = player.getMainHandItem();
                    if (isFood(mainHand)) {
                        foodReady = true;
                    } else if (isSelectFood()) {
                        selectFoodSlot(player);
                        foodReady = isFood(player.getMainHandItem());
                    }
                }
                if (!hungry || !foodReady) {
                    releaseUse();
                    return;
                }

                if (player.isUsingItem()) {
                    if (holdingUse || isFood(player.getUseItem())) {
                        holdingUse = true;
                        client.options.keyUse.setDown(true);
                    }
                    return;
                }

                if (client.options.keyUse.isDown()) return;

                holdingUse = true;
                client.options.keyUse.setDown(true);
            }

            private void releaseUse() {
                if (holdingUse) {
                    Minecraft.getInstance().options.keyUse.setDown(false);
                }
                holdingUse = false;
            }

            private static void selectFoodSlot(Player player) {
                Inventory inventory = player.getInventory();
                int selected = inventory.getSelectedSlot();
                for (int i = 0; i < 9; i++) {
                    int slot = (selected + i) % 9;
                    if (isFood(inventory.getItem(slot))) {
                        if (slot != selected) inventory.setSelectedSlot(slot);
                        return;
                    }
                }
            }

            private static boolean isFood(ItemStack stack) {
                return !stack.isEmpty() && stack.get(DataComponents.FOOD) != null;
            }

            private boolean isSelectFood() {
                Setting<?> setting = getSetting("Select Food");
                return setting != null && (boolean) setting.getValue();
            }

            private double getHungerThreshold() {
                Setting<?> setting = getSetting("Hunger Threshold");
                return setting == null ? 12.0 : (double) setting.getValue();
            }
        });

        register(new Module("Auto Fish", "Automatically casts, detects bites and reels in fish.", Category.PLAYER) {
            private int cooldownTicks;
            private boolean pendingRelease;

            {
                addSetting(new BooleanSetting("Auto Recast", "Cast the rod again after catching a fish", true));
            }

            @Override
            public void onEnable() {
                cooldownTicks = 0;
                pendingRelease = false;
            }

            @Override
            public void onDisable() {
                if (pendingRelease) {
                    Minecraft.getInstance().options.keyUse.setDown(false);
                    pendingRelease = false;
                }
            }

            @Override
            public void onTick(Minecraft client) {
                if (pendingRelease) {
                    client.options.keyUse.setDown(false);
                    pendingRelease = false;
                }
                if (cooldownTicks > 0) cooldownTicks--;
                if (client.player == null || client.level == null || client.gameMode == null) return;
                Player player = client.player;
                if (player.containerMenu != player.inventoryMenu) return;
                if (!player.getMainHandItem().is(Items.FISHING_ROD)) return;
                if (client.options.keyUse.isDown()) return;
                if (cooldownTicks > 0) return;

                FishingHook bobber = findBobber(client, player);
                if (bobber != null) {
                    if (((FishingHookAccessor) bobber).isBiting()) {
                        pressUse(client);
                    }
                    return;
                }
                if (!isAutoRecast()) return;
                pressUse(client);
            }

            private static FishingHook findBobber(Minecraft client, Player player) {
                assert client.level != null;
                for (Entity entity : client.level.getEntities(player, player.getBoundingBox().inflate(48.0),
                        e -> e instanceof FishingHook hook && hook.getPlayerOwner() == player)) {
                    return (FishingHook) entity;
                }
                return null;
            }

            private void pressUse(Minecraft client) {
                client.options.keyUse.setDown(true);
                pendingRelease = true;
                cooldownTicks = 10;
            }

            private boolean isAutoRecast() {
                Setting<?> setting = getSetting("Auto Recast");
                return setting == null || (boolean) setting.getValue();
            }
        });

        register(new Module("No Fall", "Prevents fall damage.", Category.CHEATS) {
            {
                addSetting(new ModeSetting("Mode", "Prevention technique", "Safe", List.of("Safe", "Strict")));
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null) return;
                if (client.player.isFallFlying()) return;
                if (client.player.isInWater() || client.player.isInLava()) return;
                String mode = getMode();
                if ("Strict".equals(mode)) {
                    if (client.player.fallDistance > 0.05) {
                        client.player.fallDistance = 0.0;
                    }
                } else if (client.player.fallDistance > 3.0) {
                    client.player.fallDistance = 3.0;
                }
            }

            private String getMode() {
                Setting<?> setting = getSetting("Mode");
                return setting == null ? "Safe" : (String) setting.getValue();
            }
        });

        register(new Module("Safe Walk", "Stops you from walking off block edges.", Category.MOVEMENT) {
            @Override
            public void onEnable() {
                SafeWalkState.setActive(true);
            }

            @Override
            public void onDisable() {
                SafeWalkState.setActive(false);
            }
        });

        register(new Module("Chest ESP", "Highlights chests, barrels, ender chests and shulker boxes through walls.", Category.CHEATS) {
            {
                addSetting(new NumberSetting("Range", "Scan and render range in blocks", 48.0, 8.0, 128.0, 8.0));
                addSetting(new BooleanSetting("Boxes", "Draw outlines around storage blocks.", true));
                addSetting(new BooleanSetting("Tracers", "Draw lines from your crosshair to storage blocks.", true));
                addSetting(new BooleanSetting("Labels", "Show names and distances.", true));
            }

            @Override
            public void onEnable() {
                ChestEspState.clear();
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null || client.level == null) return;
                if (client.level.getGameTime() % 10 == 0) {
                    ChestEspState.update(client, getRange());
                }
            }

            @Override
            public void onDisable() {
                ChestEspState.clear();
            }

            private double getRange() {
                Setting<?> setting = getSetting("Range");
                return setting == null ? 48.0 : (double) setting.getValue();
            }
        });

        register(new Module("Ore ESP", "Highlights ore blocks through walls.", Category.CHEATS) {
            private int scanTicks;
            private final boolean[] enabled = new boolean[OreEspState.Ore.values().length];

            {
                for (OreEspState.Ore ore : OreEspState.Ore.values()) {
                    addSetting(new BooleanSetting("Show " + ore.label,
                            "Highlight " + ore.label + " ore",
                            ore == OreEspState.Ore.DIAMOND || ore == OreEspState.Ore.ANCIENT_DEBRIS));
                }
                addSetting(new NumberSetting("Range", "Scan range in blocks", 32.0, 8.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Boxes", "Draw outlines around ore blocks.", true));
                addSetting(new BooleanSetting("Tracers", "Draw lines from your crosshair to ore blocks.", true));
                addSetting(new BooleanSetting("Labels", "Show names and distances.", true));
            }

            @Override
            public void onEnable() {
                OreEspState.clear();
                scanTicks = 0;
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null || client.level == null) return;
                if (++scanTicks < 20) return;
                scanTicks = 0;
                for (OreEspState.Ore ore : OreEspState.Ore.values()) {
                    Setting<?> setting = getSetting("Show " + ore.label);
                    enabled[ore.ordinal()] = setting == null || (boolean) setting.getValue();
                }
                OreEspState.update(client, getRange(), enabled);
            }

            @Override
            public void onDisable() {
                OreEspState.clear();
            }

            private double getRange() {
                Setting<?> setting = getSetting("Range");
                return setting == null ? 32.0 : (double) setting.getValue();
            }
        });

        register(new Module("Time Changer", "Forces the client-side time of day, changing the sky and lighting just for you.", Category.WORLD, InputConstants.KEY_T) {
            {
                addSetting(new ModeSetting("Preset", "Time of day preset", "Noon", List.of("Custom", "Sunrise", "Morning", "Noon", "Afternoon", "Sunset", "Night", "Midnight")));
                addSetting(new NumberSetting("Time", "Custom time of day in ticks (0-24000)", 6000.0, 0.0, 24000.0, 100.0));
            }

            @Override
            public void onEnable() {
                TimeChangerState.setActive(true);
                TimeChangerState.setDesiredTime(getDesiredTime());
            }

            @Override
            public void onTick(Minecraft client) {
                TimeChangerState.setActive(true);
                TimeChangerState.setDesiredTime(getDesiredTime());
            }

            @Override
            public void onDisable() {
                TimeChangerState.setActive(false);
            }

            private double getDesiredTime() {
                Setting<?> preset = getSetting("Preset");
                String mode = preset == null ? "Noon" : (String) preset.getValue();
                return switch (mode) {
                    case "Sunrise" -> 0.0;
                    case "Morning" -> 1000.0;
                    case "Noon" -> 6000.0;
                    case "Afternoon" -> 10000.0;
                    case "Sunset" -> 12000.0;
                    case "Night" -> 13800.0;
                    case "Midnight" -> 18000.0;
                    default -> getCustomTime();
                };
            }

            private double getCustomTime() {
                Setting<?> setting = getSetting("Time");
                return setting == null ? 6000.0 : (double) setting.getValue();
            }
        });

        register(new Module("Weather Changer", "Forces the client-side weather, overriding the server weather just for you.", Category.WORLD) {
            {
                addSetting(new ModeSetting("Weather", "Weather type", "Clear", List.of("Clear", "Rain", "Thunder")));
            }

            @Override
            public void onEnable() {
                WeatherChangerState.setActive(true);
                apply();
            }

            @Override
            public void onTick(Minecraft client) {
                WeatherChangerState.setActive(true);
                apply();
            }

            @Override
            public void onDisable() {
                WeatherChangerState.setActive(false);
            }

            private void apply() {
                String mode = getMode();
                switch (mode) {
                    case "Rain" -> {
                        WeatherChangerState.setRainLevel(1.0F);
                        WeatherChangerState.setThunderLevel(0.0F);
                    }
                    case "Thunder" -> {
                        WeatherChangerState.setRainLevel(1.0F);
                        WeatherChangerState.setThunderLevel(1.0F);
                    }
                    default -> {
                        WeatherChangerState.setRainLevel(0.0F);
                        WeatherChangerState.setThunderLevel(0.0F);
                    }
                }
            }

            private String getMode() {
                Setting<?> setting = getSetting("Weather");
                return setting == null ? "Clear" : (String) setting.getValue();
            }
        });

        register(new Module("Auto Chest Loot", "Automatically transfers all items from opened chests to your inventory.", Category.PLAYER) {
            private int cooldownTicks;
            private int cursor;

            {
                addSetting(new NumberSetting("Delay", "Ticks between transfers", 1.0, 0.0, 10.0, 1.0));
                addSetting(new BooleanSetting("Close After", "Close the chest once everything has been taken.", true));
            }

            @Override
            public void onTick(Minecraft client) {
                if (client.player == null) return;
                Player player = client.player;
                if (!(player.containerMenu instanceof ChestMenu chest)) return;

                if (++cooldownTicks < getDelay() + 1) return;
                cooldownTicks = 0;

                int size = chest.getContainer().getContainerSize();
                if (size <= 0) return;
                if (cursor >= size) cursor = 0;
                for (int i = 0; i < size; i++) {
                    int slot = (cursor + i) % size;
                    if (chest.getSlot(slot).getItem().isEmpty()) continue;
                    assert client.gameMode != null;
                    client.gameMode.handleContainerInput(chest.containerId, slot, 0, ContainerInput.QUICK_MOVE, player);
                    cursor = slot + 1;
                    return;
                }
                cursor = 0;
                if (isCloseAfter()) {
                    Minecraft.getInstance().setScreenAndShow(null);
                    client.player.closeContainer();
                }
            }

            private int getDelay() {
                Setting<?> setting = getSetting("Delay");
                return setting == null ? 1 : (int) (double) setting.getValue();
            }

            private boolean isCloseAfter() {
                Setting<?> setting = getSetting("Close After");
                return setting == null || (boolean) setting.getValue();
            }
        });

        register(new Module("Nick-Tool", "Client-side nick hider: change your own and other players' displayed names.", Category.PLAYER) {
            {
                NickToolState.setModule(this);
                addSetting(new TextSetting("Your Nick", "The display name shown for you", ""));
                addSetting(new NickEntryListSetting("Nick List", "Map real usernames to nicknames"));
            }
        });

        register(new Module("Hypixel Level Head", "Shows Hypixel Network / Bedwars / Skywars levels above players' heads.", Category.SERVER) {
            private int ticks;

            {
                addSetting(new ModeSetting("Level Type", "Which Hypixel level to show above each player's head",
                        "Network", List.of("Network", "Bedwars", "Skywars")));
                addSetting(new ColorModeSetting("Level Color", "Colour of the level label", "Gold", HypixelLevelHead.LEVEL_COLORS));
                addSetting(new BooleanSetting("Show Prefix", "Prefix the number with the level type, e.g. 'Bedwars: 412'", true));
                addSetting(new BooleanSetting("Background", "Draw a dark plate behind the level badge", true));
                addSetting(new BooleanSetting("Show Self", "Also draw your own level above your head", false));
                addSetting(new BooleanSetting("Hypixel Only", "Only work while connected to Hypixel", true));
                addSetting(new NumberSetting("Range", "How far away a player can be and still get a level", 64.0, 1.0, 256.0, 1.0));
                addSetting(new NumberSetting("Y Offset", "Vertical offset of the label relative to the top of the head", -20.0, -60.0, 20.0, 1.0));
                addSetting(new NumberSetting("Update Interval", "Seconds between level refreshes for the same player", 60.0, 10.0, 600.0, 10.0));
            }

            @Override
            public void onEnable() {
                ticks = 0;
                HypixelApi.invalidateIfKeyChanged();
            }

            @Override
            public void onDisable() {
                HypixelApi.clear();
            }

            @Override
            public void onTick(Minecraft client) {
                if (ticks++ % getUpdateInterval() != 0) {
                    return;
                }
                HypixelLevelHead.request(client, getRange(), isHypixelOnly(), getUpdateInterval() * 1000L);
            }

            private boolean isHypixelOnly() {
                Setting<?> setting = getSetting("Hypixel Only");
                return setting == null || (boolean) setting.getValue();
            }

            private double getRange() {
                Setting<?> setting = getSetting("Range");
                return setting == null ? 64.0 : (double) setting.getValue();
            }

            private int getUpdateInterval() {
                Setting<?> setting = getSetting("Update Interval");
                return setting == null ? 60 : Math.max(1, (int) (double) setting.getValue());
            }
        });

        register(new Module("Hypixel Player Stats", "Press your keybind to print a player's Bedwars, SkyWars and Duels stats in chat.", Category.SERVER) {
            private UUID pending;
            private String pendingName;
            private long pendingSince;

            {
                setExperimental(true);
                addSetting(new ModeSetting("Target", "Who to look up: the player on your crosshair, the one closest to it, or yourself",
                        "Crosshair", List.of("Crosshair", "Nearest", "Self")));
                addSetting(new BooleanSetting("Bedwars", "Include Bedwars stats", true));
                addSetting(new BooleanSetting("SkyWars", "Include SkyWars stats", true));
                addSetting(new BooleanSetting("Duels", "Include Duels stats", true));
                addSetting(new BooleanSetting("Show Level", "Show the game level next to each game name", true));
                addSetting(new BooleanSetting("Show Wins/Losses", "Show wins, losses and win rate", true));
                addSetting(new BooleanSetting("Show Kills/Deaths", "Show kills, deaths and the K/D ratio", true));
                addSetting(new BooleanSetting("Show Extras", "Also show finals, beds, goals, assists and winstreak", false));
                addSetting(new BooleanSetting("Hypixel Only", "Only work while connected to Hypixel", true));
                addSetting(new NumberSetting("Range", "How far away a player can be for 'Nearest' to pick them", 64.0, 1.0, 256.0, 1.0));
                addSetting(new NumberSetting("Cache Duration", "Seconds a result is reused before it is fetched again", 300.0, 30.0, 3600.0, 30.0));
                addSetting(new BooleanSetting("Debug", "Print what every lookup is doing in chat, step by step", true));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onEnable() {
                pending = null;
                HypixelApi.invalidateIfKeyChanged();
            }

            @Override
            public void onDisable() {
                HypixelApi.unpin(pending);
                pending = null;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (!isEnabled()) {
                    // The keybind is a one-shot action rather than a toggle, so a disabled module
                    // would otherwise swallow the keypress with no feedback at all.
                    chat(client, "[Hypixel] Hypixel Player Stats is disabled. Enable it in the module list first.");
                    return;
                }

                HypixelApi.invalidateIfKeyChanged();
                drainDebug(client);
                debug(client, "keybind pressed; player=" + (client.player == null ? "none" : client.player.getName().getString())
                        + " level=" + (client.level == null ? "none" : "loaded")
                        + " apiKey=" + (HypixelApi.isConfigured() ? "set" : "MISSING")
                        + " hypixel=" + HypixelLevelHead.isHypixel(client));

                if (!HypixelApi.isConfigured()) {
                    chat(client, "[Hypixel] Set your API key in the client menu first.");
                    return;
                }
                if (isHypixelOnly() && !HypixelLevelHead.isHypixel(client)) {
                    chat(client, "[Hypixel] Not on Hypixel.");
                    return;
                }
                if (client.gui.screen() != null) {
                    debug(client, "ignored: a screen is open");
                    return;
                }

                Player target = resolveTarget(client);
                if (target == null) {
                    debug(client, "no target resolved (mode=" + getString() + ")");
                    chat(client, "[Hypixel] No player to look up.");
                    return;
                }

                UUID uuid = target.getUUID();
                String name = target.getName().getString();
                long ttl = getCacheDuration() * 1000L;
                debug(client, "target " + name + " uuid=" + uuid + " ttl=" + (ttl / 1000L) + "s");

                HypixelApi.Stats cached = HypixelApi.getStats(uuid);
                if (cached != null && !cached.isStale(ttl)) {
                    debug(client, "cache hit, " + ((ttl - (System.currentTimeMillis() - cached.fetchedAt())) / 1000L) + "s of TTL left");
                    print(client, name, cached);
                    drainDebug(client);
                    return;
                }
                if (cached != null) {
                    debug(client, "cache entry is stale, refetching");
                }
                if (HypixelApi.isBlocked(uuid)) {
                    debug(client, "blocked, cannot request right now");
                    chat(client, "[Hypixel] API is cooling down, try again shortly.");
                    return;
                }

                // Pinned so the level head's cache pruning cannot delete the result before the
                // tick below reads it.
                HypixelApi.pin(uuid);
                String refusal = HypixelApi.request(uuid, ttl);
                if (refusal != null) {
                    HypixelApi.unpin(uuid);
                    debug(client, "request refused: " + refusal);
                    chat(client, "[Hypixel] " + refusal + ".");
                    return;
                }

                pending = uuid;
                pendingName = name;
                pendingSince = System.currentTimeMillis();
                chat(client, "[Hypixel] Looking up " + name + "...");
                drainDebug(client);
            }

            @Override
            public void onTick(Minecraft client) {
                drainDebug(client);
                if (pending == null) {
                    return;
                }
                HypixelApi.Stats stats = HypixelApi.getStats(pending);
                if (stats != null) {
                    debug(client, "result arrived for " + pendingName + " after "
                            + (System.currentTimeMillis() - pendingSince) + "ms");
                    String name = pendingName;
                    HypixelApi.unpin(pending);
                    pending = null;
                    print(client, name, stats);
                    drainDebug(client);
                    return;
                }
                // The worker fills FAILED_UNTIL when every endpoint fails, and rate limiting backs
                // the whole client off, so either ends the wait instead of polling forever.
                if (HypixelApi.isBlocked(pending) || System.currentTimeMillis() - pendingSince > LOOKUP_TIMEOUT_MILLIS) {
                    debug(client, "giving up: blocked=" + HypixelApi.isBlocked(pending)
                            + " waited=" + (System.currentTimeMillis() - pendingSince) + "ms");
                    chat(client, "[Hypixel] No Hypixel data for " + pendingName + ".");
                    HypixelApi.unpin(pending);
                    pending = null;
                }
            }

            private Player resolveTarget(Minecraft client) {
                if (client.player == null || client.level == null) {
                    return null;
                }

                String mode = getString();
                if ("Self".equalsIgnoreCase(mode)) {
                    return client.player;
                }

                if (client.hitResult instanceof EntityHitResult hit
                        && hit.getEntity() instanceof Player player
                        && player != client.player) {
                    return player;
                }
                if ("Crosshair".equalsIgnoreCase(mode)) {
                    debug(client, "crosshair mode: nothing under the crosshair");
                    return null;
                }

                Vec3 look = client.player.getLookAngle();
                Vec3 eye = client.player.getEyePosition();
                double range = getNumber("Range", 64.0);
                int seen = 0;
                double bestDot = -Double.MAX_VALUE;
                double bestDistance = Double.MAX_VALUE;
                Player nearest = null;
                for (Entity entity : client.level.entitiesForRendering()) {
                    if (!(entity instanceof Player player) || !player.isAlive() || player == client.player) {
                        continue;
                    }
                    double distance = player.distanceTo(client.player);
                    if (distance > range) {
                        continue;
                    }
                    Vec3 delta = player.getEyePosition().subtract(eye);
                    double length = delta.length();
                    if (length < 1.0E-4) {
                        continue;
                    }
                    // Pick the player closest to where the user is looking, falling back to raw
                    // distance so overlapping players still resolve to a single target.
                    double dot = delta.normalize().dot(look);
                    seen++;
                    if (dot > bestDot + 1.0E-6 || (Math.abs(dot - bestDot) <= 1.0E-6 && distance < bestDistance)) {
                        bestDot = dot;
                        bestDistance = distance;
                        nearest = player;
                    }
                }
                debug(client, "nearest mode: " + seen + " player(s) in range, picked "
                        + (nearest == null ? "none" : nearest.getName().getString()
                        + " dot=" + String.format(Locale.ROOT, "%.3f", bestDot)
                        + " dist=" + String.format(Locale.ROOT, "%.1f", bestDistance)));
                return nearest;
            }

            private void print(Minecraft client, String name, HypixelApi.Stats stats) {
                debug(client, "printing: network=" + stats.networkLevel()
                        + " bw=" + (stats.bedwars().isEmpty() ? "none" : stats.bedwars().kills() + "/" + stats.bedwars().deaths())
                        + " sw=" + (stats.skywars().isEmpty() ? "none" : stats.skywars().kills() + "/" + stats.skywars().deaths())
                        + " duels=" + (stats.duels().isEmpty() ? "none" : stats.duels().kills() + "/" + stats.duels().deaths()));
                HypixelPlayerStats.print(client, name, stats, new HypixelPlayerStats.Options(
                        isOn("Bedwars"),
                        isOn("SkyWars"),
                        isOn("Duels"),
                        isOn("Show Level"),
                        isOn("Show Wins/Losses"),
                        isOn("Show Kills/Deaths"),
                        isOn("Show Extras")));
            }

            private boolean isDebug() {
                return isOn("Debug");
            }

            private void debug(Minecraft client, String message) {
                if (isDebug()) {
                    chat(client, "[Hypixel][debug] " + message);
                }
            }

            /**
             * Moves the worker's diagnostics onto the client thread. Chat is not thread safe, so
             * the worker only ever writes to a buffer.
             */
            private void drainDebug(Minecraft client) {
                for (String line : HypixelApi.drainDebug()) {
                    if (isDebug()) {
                        chat(client, "[Hypixel][debug] " + line);
                    }
                }
            }

            private boolean isOn(String name) {
                Setting<?> setting = getSetting(name);
                return setting == null || (boolean) setting.getValue();
            }

            private boolean isHypixelOnly() {
                return isOn("Hypixel Only");
            }

            private String getString() {
                Setting<?> setting = getSetting("Target");
                return setting == null ? "Crosshair" : (String) setting.getValue();
            }

            private double getNumber(String name, double fallback) {
                Setting<?> setting = getSetting(name);
                return setting == null ? fallback : (double) setting.getValue();
            }

            private long getCacheDuration() {
                return (long) getNumber("Cache Duration", 300.0);
            }

            private static void chat(Minecraft client, String message) {
                client.gui.hud.getChat().addClientSystemMessage(Component.literal(message));
            }
        });

        register(new Module("Target HUD", "Displays a card with target player or entity health, distance and armor.", Category.UI) {
            {
                addSetting(new ModeSetting("Target Mode", "When to show Target HUD", "Crosshair & Attack",
                        List.of("Crosshair & Attack", "Attack Only", "Crosshair Only")));
                addSetting(new BooleanSetting("Players Only", "Only display Target HUD for players", false));
                addSetting(new BooleanSetting("Show Armor", "Display target's equipped armor and held items", true));
                addSetting(new NumberSetting("Hold Time", "Seconds to keep showing target after looking away", 3.0, 0.5, 10.0, 0.5));
            }
        });

        register(new Module("Potion Effects", "Displays active potion effects with icons and remaining timers on the HUD.", Category.UI) {
            {
                addSetting(new BooleanSetting("Hide Vanilla Icons", "Hide vanilla top-right effect icons when enabled", true));
            }
        });

        register(new Module("Potion Alerts", "Audio notify pings and actionbar alerts when positive potion buffs expire and when dangerous debuffs strike.", Category.UI) {
            {
                setEnabled(true);
                PotionAlertsState.setModule(this);
                addSetting(new BooleanSetting("Expiry Warning", "Notify when beneficial potion buffs are about to expire", true));
                addSetting(new NumberSetting("Expiry Threshold (s)", "Seconds remaining to trigger expiry warning", 10.0, 3.0, 30.0, 1.0));
                addSetting(new BooleanSetting("Expiry Sound Ping", "Play a crisp note block ping when a potion buff is expiring", true));
                addSetting(new BooleanSetting("Debuff Alert", "Alert when afflicted with harmful debuffs (Poison, Wither, Darkness, Bad Omen)", true));
                addSetting(new BooleanSetting("Debuff Sound Ping", "Play a bass alert tone when afflicted with a debuff", true));
                addSetting(new BooleanSetting("Show Cure Indicator", "Display an on-screen cure reminder badge while afflicted with a debuff", true));
                addSetting(new BooleanSetting("Actionbar Warning", "Display overlay warnings on the in-game actionbar", true));
                addSetting(new BooleanSetting("Toast Notifications", "Push slide-in corner toast notifications for potion alerts", true));
            }
        });

        register(new Module("CPS Display", "Displays your left and right clicks per second.", Category.UI) {
            {
                addSetting(new BooleanSetting("Show Right Click", "Display both LMB and RMB CPS", true));
            }
        });

        register(new Module("Reach Display", "Displays the distance of your last melee hit.", Category.COMBAT) {
            {
                addSetting(new NumberSetting("Reset Time", "Seconds before reach resets to 0.00", 5.0, 1.0, 15.0, 1.0));
            }
        });

        register(new Module("Speedometer", "Displays your movement speed in blocks/sec or km/h.", Category.UI) {
            {
                addSetting(new ModeSetting("Unit", "Speed measurement unit", "m/s", List.of("m/s", "km/h")));
            }
        });

        register(new Module("Custom Crosshair", "Replaces the vanilla crosshair with a customizable crosshair.", Category.UI) {
            {
                CustomCrosshairState.setModule(this);
                addSetting(new ModeSetting("Shape", "Crosshair style", "Cross", List.of("Cross", "Circle", "Dot", "Cross + Dot")));
                addSetting(new BooleanSetting("Use Client Color", "Match crosshair color to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Custom crosshair color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Center Dot", "Draw a center dot", true));
                addSetting(new BooleanSetting("Outline", "Draw a dark outline around the crosshair", true));
                addSetting(new BooleanSetting("Dynamic", "Expand gap when moving or attacking", true));
                addSetting(new BooleanSetting("Cooldown Indicator", "Show 1.9+ PVP weapon cooldown attack indicator", true));
                addSetting(new BooleanSetting("Always Show Cooldown", "Show cooldown bar even if Minecraft setting is not set to Crosshair", false));
                addSetting(new BooleanSetting("Friend Tint", "Tint crosshair emerald green when aiming at a friend", true));
                addSetting(new NumberSetting("Size", "Arm length or radius in pixels", 4.0, 1.0, 12.0, 1.0));
                addSetting(new NumberSetting("Gap", "Distance from center in pixels", 2.0, 0.0, 10.0, 1.0));
                addSetting(new NumberSetting("Thickness", "Line thickness in pixels", 1.0, 1.0, 4.0, 1.0));
            }
        });

        register(new Module("Tab", "Modern glassmorphic player tab overlay with sorting, friend highlights, stats bar, and heads.", Category.UI) {
            {
                setEnabled(true);
                addSetting(new BooleanSetting("Use Client Theme", "Match card accents and borders to Client Menu Theme", true));
                addSetting(new BooleanSetting("Show Ping Numbers", "Display numeric latency (ms) with latency color coding", true));
                addSetting(new BooleanSetting("Show Player Heads", "Render player face avatars with 3D skin layer", true));
                addSetting(new BooleanSetting("Show Header & Footer", "Display server header and footer announcements", true));
                addSetting(new BooleanSetting("Highlight Self", "Subtly highlight your own name row with client accent", true));
                addSetting(new ModeSetting("Sort Mode", "Order players are sorted in the Tab overlay", "Vanilla",
                        List.of("Vanilla", "Friends & Ranks First", "Ping (Low -> High)", "Alphabetical (A-Z)")));
                addSetting(new BooleanSetting("Highlight Friends", "Tint friends rows with your Friend Color in Tab", true));
                addSetting(new BooleanSetting("Show Top Stats Bar", "Show online count, friends, server TPS and ping above Tab", true));
                addSetting(new BooleanSetting("Compact Mode", "Use tighter spacing and up to 5 columns for 80+ player lobbies", false));
                addSetting(new NumberSetting("Background Opacity", "Glass background opacity percentage", 75.0, 10.0, 100.0, 5.0));
                addSetting(new BooleanSetting("Rounded Corners", "Smooth rounded card corners instead of sharp boxes", true));
                addSetting(new BooleanSetting("Text Shadow", "Render player names and text with drop shadow", true));
            }
        });

        register(new Module("Scoreboard", "Modern glassmorphic scoreboard with customizable red numbers.", Category.UI) {
            {
                setEnabled(true);
                addSetting(new BooleanSetting("Hide Red Numbers", "Hide red index numbers on the right side", true));
                addSetting(new BooleanSetting("Use Client Theme", "Match card header and accents to Client Menu Theme", true));
                addSetting(new BooleanSetting("Show Border", "Display subtle glass outline and accent header line", true));
                addSetting(new NumberSetting("Background Opacity", "Glass background opacity percentage", 70.0, 10.0, 100.0, 5.0));
                addSetting(new BooleanSetting("Rounded Corners", "Smooth rounded card corners instead of sharp boxes", true));
                addSetting(new BooleanSetting("Text Shadow", "Render scoreboard text with drop shadow", true));
                addSetting(new NumberSetting("Offset Y", "Vertical offset on the screen", 0.0, -150.0, 150.0, 5.0));
            }
        });

        register(new Module("Boss Bar", "Modern sleek boss health bar with percentage readout & custom styling.", Category.UI) {
            {
                setEnabled(true);
                addSetting(new BooleanSetting("Show Percentage", "Display health percentage readout", true));
                addSetting(new BooleanSetting("Show Boss Name", "Display the boss title above the bar", true));
                addSetting(new BooleanSetting("Use Client Theme", "Tint the boss bar using client accent color", true));
                addSetting(new ColorModeSetting("Color", "Custom color for the boss bar", "Neon Cyan", HitColorState.HIT_COLORS));
                addSetting(new BooleanSetting("Rounded Corners", "Use sleek modern rounded health bars", true));
                addSetting(new BooleanSetting("Show Border", "Display subtle glass outline", true));
                addSetting(new NumberSetting("Bar Width", "Width of the boss health bar", 150.0, 80.0, 300.0, 2.0));
                addSetting(new NumberSetting("Bar Height", "Height of the boss health bar", 5.0, 3.0, 14.0, 1.0));
                addSetting(new NumberSetting("Background Opacity", "Glass background opacity percentage", 70.0, 10.0, 100.0, 5.0));
                addSetting(new BooleanSetting("Text Shadow", "Render boss name and text with drop shadow", true));
            }
        });

        register(new Module("Damage Indicators", "Displays RPG-style bouncing damage numbers above hurt entities.", Category.RENDER) {
            {
                setEnabled(true);
                addSetting(new ModeSetting("Format", "Display format", "Damage & Heart", List.of("Damage & Heart", "Hearts Only", "Number Only")));
                addSetting(new BooleanSetting("Show Crits", "Highlight critical hits in gold", true));
                addSetting(new BooleanSetting("Show Self", "Show damage numbers when you take damage", true));
                addSetting(new BooleanSetting("Show Heart Icon", "Display heart symbol alongside damage", true));
                addSetting(new NumberSetting("Scale", "Text scale of floating numbers", 1.0, 0.5, 2.0, 0.1));
                addSetting(new NumberSetting("Duration", "How long indicators remain on screen (seconds)", 1.2, 0.5, 3.0, 0.1));
                addSetting(new ModeSetting("Movement", "Animation movement style", "Bounce Up", List.of("Bounce Up", "Float Up", "Static")));
            }
        });

        register(new Module("Hit Color", "Customizes the damage flash color and opacity on hit entities.", Category.COMBAT) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match hit tint to Client Menu Color", false));
                addSetting(new ColorModeSetting("Tint Color", "Damage overlay color", "Crimson Red", HitColorState.HIT_COLORS));
                addSetting(new NumberSetting("Opacity", "Damage overlay opacity", 0.6, 0.1, 1.0, 0.05));
            }

            @Override
            public void onEnable() {
                HitColorState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                HitColorState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                HitColorState.setActive(false);
            }

            private void sync() {
                Setting<?> useClient = getSetting("Use Client Color");
                boolean clientCol = useClient != null && (boolean) useClient.getValue();
                int rgb = 0xFFEF4444;
                if (clientCol && StarClient.getInstance() != null) {
                    rgb = StarClient.getInstance().getClientSettings().getMenuAccentColor();
                } else if (getSetting("Tint Color") instanceof ColorModeSetting cms) {
                    rgb = cms.getColor();
                }
                double alpha = getSetting("Opacity") instanceof NumberSetting ns ? ns.getValue() : 0.6;
                HitColorState.update(rgb, alpha);
            }
        });

        register(new Module("Block Outline", "Customizes the block selection outline color and thickness.", Category.RENDER) {
            {
                BlockOutlineState.setModule(this);
                addSetting(new BooleanSetting("Use Client Color", "Match block outline to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Outline color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new NumberSetting("Thickness", "Outline thickness multiplier", 2.0, 1.0, 5.0, 0.5));
                addSetting(new NumberSetting("Opacity", "Outline alpha opacity", 0.85, 0.1, 1.0, 0.05));
            }
        });

        register(new Module("No Hurt Cam", "Reduces or disables screen shake when taking damage.", Category.RENDER) {
            {
                addSetting(new NumberSetting("Hurt Shake %", "Percentage of vanilla hurt camera shake (0% = none)", 0.0, 0.0, 100.0, 5.0));
            }

            @Override
            public void onEnable() {
                NoHurtCamState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                NoHurtCamState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                NoHurtCamState.setActive(false);
            }

            private void sync() {
                double pct = getSetting("Hurt Shake %") instanceof NumberSetting ns ? ns.getValue() : 0.0;
                NoHurtCamState.setMultiplier(pct / 100.0);
            }
        });

        register(new Module("Low Fire", "Lowers the first-person fire overlay so it does not block your view.", Category.COMBAT) {
            {
                addSetting(new NumberSetting("Height Offset", "How far to lower the fire overlay", -0.25, -0.5, 0.0, 0.05));
            }

            @Override
            public void onEnable() {
                LowFireState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                LowFireState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                LowFireState.setActive(false);
            }

            private void sync() {
                double offset = getSetting("Height Offset") instanceof NumberSetting ns ? ns.getValue() : -0.25;
                LowFireState.setOffset(offset);
            }
        });

        register(new Module("Low Shield", "Lowers the first-person shield model so it does not block your view.", Category.COMBAT) {
            {
                addSetting(new NumberSetting("Height Offset", "How far to lower the shield (Y offset)", -0.25, -0.6, 0.0, 0.05));
                addSetting(new NumberSetting("Side Offset", "Horizontal shift (X offset)", 0.0, -0.3, 0.3, 0.05));
                addSetting(new NumberSetting("Scale", "Size scale of the first-person shield", 1.0, 0.5, 1.2, 0.05));
                addSetting(new BooleanSetting("Lower When Blocking", "Also lower the shield while actively blocking", true));
            }

            @Override
            public void onEnable() {
                LowShieldState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                LowShieldState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                LowShieldState.setActive(false);
            }

            private void sync() {
                double height = getSetting("Height Offset") instanceof NumberSetting ns ? ns.getValue() : -0.25;
                double side = getSetting("Side Offset") instanceof NumberSetting ns ? ns.getValue() : 0.0;
                double scale = getSetting("Scale") instanceof NumberSetting ns ? ns.getValue() : 1.0;
                boolean block = !(getSetting("Lower When Blocking") instanceof BooleanSetting bs) || bs.getValue();
                LowShieldState.setHeightOffset(height);
                LowShieldState.setSideOffset(side);
                LowShieldState.setScale(scale);
                LowShieldState.setLowerWhenBlocking(block);
            }
        });

        register(new Module("1.8 Module", "Authentic 1.8.9 PvP combat mechanics, block-hitting animations, instant swap, red armor flash, and classic sounds.", Category.COMBAT) {
            {
                addSetting(new BooleanSetting("Block-Hitting", "Classic 1.8 sword blocking and block-hit chop animations", true));
                addSetting(new BooleanSetting("Old Swing", "Snappy 1.8 arm swing trajectory without modern weapon tilt", true));
                addSetting(new BooleanSetting("Old Re-equip", "Instant item swap without 1.9+ item lowering dip delay", true));
                addSetting(new BooleanSetting("Old Rod & Bow", "Classic 1.8 fishing rod upright angle and centered bow draw", true));
                addSetting(new BooleanSetting("Old Eating & Drinking", "Bouncy mouth-bobbing eating animation without modern hand tilt", true));
                addSetting(new BooleanSetting("Red Armor Flash", "Flashes entire equipped armor bright red when taking damage", true));
                addSetting(new BooleanSetting("Hide Modern Cooldown", "Hides modern crosshair attack indicator and hotbar weapon cooldown bar", true));
                addSetting(new BooleanSetting("Disable Sweep Effects", "Disables modern sword sweep attack particle waves and sweep sound", true));
                addSetting(new BooleanSetting("Hide Offhand (1st Person)", "Hides offhand item in first person for classic single-item view", true));
                addSetting(new BooleanSetting("Instant 1.8 Sneaking", "Snappy sneak transition without camera glide, snapping eye height instantly", false));
                addSetting(new BooleanSetting("Old Hit Sounds", "Classic punch impact hit sounds instead of modern swooshes", true));
                addSetting(new BooleanSetting("Bow Ding", "Plays classic high-pitched chime ding when hitting players with arrows", true));
            }

            @Override
            public void onEnable() {
                OldAnimationsState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                OldAnimationsState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                OldAnimationsState.setActive(false);
            }

            private void sync() {
                OldAnimationsState.setBlockHitting(getBool("Block-Hitting", true));
                OldAnimationsState.setOldSwing(getBool("Old Swing", true));
                OldAnimationsState.setOldReequip(getBool("Old Re-equip", true));
                OldAnimationsState.setOldRodAndBow(getBool("Old Rod & Bow", true));
                OldAnimationsState.setOldEating(getBool("Old Eating & Drinking", true));
                OldAnimationsState.setRedArmorFlash(getBool("Red Armor Flash", true));
                OldAnimationsState.setHideCooldown(getBool("Hide Modern Cooldown", true));
                OldAnimationsState.setDisableSweep(getBool("Disable Sweep Effects", true));
                OldAnimationsState.setHideOffhand(getBool("Hide Offhand (1st Person)", true));
                OldAnimationsState.setOldSneak(getBool("Instant 1.8 Sneaking", false));
                OldAnimationsState.setOldHitSounds(getBool("Old Hit Sounds", true));
                OldAnimationsState.setBowDing(getBool("Bow Ding", true));
            }

            private boolean getBool(String name, boolean fallback) {
                return getSetting(name) instanceof BooleanSetting bs ? bs.getValue() : fallback;
            }
        });

        register(new Module("Combo Counter", "Displays your consecutive melee hit combo without taking damage.", Category.COMBAT) {
            {
                addSetting(new NumberSetting("Reset Time", "Seconds without hitting before the combo resets", 4.0, 1.0, 10.0, 0.5));
            }
        });

        register(new Module("Toggle Sneak", "Tap your sneak key to toggle sneaking on or off.", Category.MOVEMENT) {
            {
                addSetting(new BooleanSetting("Unsneak in Containers", "Automatically release sneak when opening chests or inventories", true));
            }

            @Override
            public void onEnable() {
                ToggleSneakState.reset();
                ToggleSneakState.setUnsneakInContainers(isUnsneakInContainers());
            }

            @Override
            public void onTick(Minecraft client) {
                ToggleSneakState.setUnsneakInContainers(isUnsneakInContainers());
                ToggleSneakState.updateOnTick(client);
            }

            @Override
            public void onDisable() {
                ToggleSneakState.releaseSneak(mc);
            }

            private boolean isUnsneakInContainers() {
                Setting<?> s = getSetting("Unsneak in Containers");
                return s == null || (boolean) s.getValue();
            }
        });

        register(new Module("Item Physics", "Dropped items tumble in the air and lie flat on the ground.", Category.RENDER) {
            {
                addSetting(new NumberSetting("Rotation Speed", "Tumble speed of dropped items in mid-air", 2.0, 0.5, 5.0, 0.5));
            }

            @Override
            public void onEnable() {
                ItemPhysicsState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                ItemPhysicsState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                ItemPhysicsState.setActive(false);
            }

            private void sync() {
                double speed = getSetting("Rotation Speed") instanceof NumberSetting ns ? ns.getValue() : 2.0;
                ItemPhysicsState.setRotationSpeed(speed);
            }
        });

        register(new Module("Hit Particles", "Spawns extra customizable particles when hitting entities.", Category.COMBAT) {
            {
                addSetting(new BooleanSetting("Always Crit", "Always spawn crit particles on every melee hit", true));
                addSetting(new ModeSetting("Particle Type", "Which particle effect to spawn on hits",
                        "Crit", List.of("Crit", "Enchanted", "Both", "Heart", "Flame")));
                addSetting(new NumberSetting("Multiplier", "Extra particle bursts per hit", 2.0, 1.0, 10.0, 1.0));
            }

            @Override
            public void onEnable() {
                HitParticlesState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                HitParticlesState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                HitParticlesState.setActive(false);
            }

            private void sync() {
                boolean alwaysCrit = !(getSetting("Always Crit") instanceof BooleanSetting bs) || bs.getValue();
                String type = getSetting("Particle Type") instanceof ModeSetting ms ? ms.getValue() : "Crit";
                int mult = getSetting("Multiplier") instanceof NumberSetting ns ? (int) Math.round(ns.getValue()) : 2;
                HitParticlesState.setAlwaysCrit(alwaysCrit);
                HitParticlesState.setParticleType(type);
                HitParticlesState.setMultiplier(mult);
            }
        });

        register(new Module("Motion Blur", "Applies a directional blur post-effect when rotating the camera.", Category.RENDER) {
            {
                addSetting(new NumberSetting("Strength", "Camera rotation blur intensity (1 = Very Subtle, 5 = Strong)", 2.0, 1.0, 5.0, 1.0));
            }

            @Override
            public void onEnable() {
                MotionBlurState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                MotionBlurState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                MotionBlurState.setActive(false);
            }

            private void sync() {
                double strength = getSetting("Strength") instanceof NumberSetting ns ? ns.getValue() : 2.0;
                MotionBlurState.setStrength(strength);
            }
        });

        register(new Module("TNT Timer", "Displays a live fuse countdown timer above primed TNT.", Category.SERVER) {
            @Override
            public void onEnable() {
                TntTimerState.setActive(true);
            }

            @Override
            public void onTick(Minecraft client) {
                TntTimerState.setActive(true);
            }

            @Override
            public void onDisable() {
                TntTimerState.setActive(false);
            }
        });

        register(new Module("Hand Customizer", "Customize first-person hand position, scale, rotation, and swing speed.", Category.RENDER) {
            {
                addSetting(new NumberSetting("Main Hand X", "Horizontal offset for main hand", 0.0, -1.0, 1.0, 0.05));
                addSetting(new NumberSetting("Main Hand Y", "Vertical offset for main hand", 0.0, -1.0, 1.0, 0.05));
                addSetting(new NumberSetting("Main Hand Z", "Depth offset for main hand", 0.0, -1.0, 1.0, 0.05));
                addSetting(new NumberSetting("Main Hand Scale", "Size multiplier for main hand", 1.0, 0.3, 2.0, 0.05));
                addSetting(new NumberSetting("Main Hand Pitch", "Pitch rotation in degrees", 0.0, -180.0, 180.0, 5.0));
                addSetting(new NumberSetting("Main Hand Yaw", "Yaw rotation in degrees", 0.0, -180.0, 180.0, 5.0));
                addSetting(new NumberSetting("Main Hand Roll", "Roll rotation in degrees", 0.0, -180.0, 180.0, 5.0));
                addSetting(new BooleanSetting("Mirror Offhand", "Automatically mirror main hand offsets and scale to offhand", true));
                addSetting(new NumberSetting("Offhand X", "Horizontal offset for offhand when Mirror Offhand is off", 0.0, -1.0, 1.0, 0.05));
                addSetting(new NumberSetting("Offhand Y", "Vertical offset for offhand when Mirror Offhand is off", 0.0, -1.0, 1.0, 0.05));
                addSetting(new NumberSetting("Offhand Z", "Depth offset for offhand when Mirror Offhand is off", 0.0, -1.0, 1.0, 0.05));
                addSetting(new NumberSetting("Offhand Scale", "Size multiplier for offhand when Mirror Offhand is off", 1.0, 0.3, 2.0, 0.05));
                addSetting(new NumberSetting("Swing Speed", "Hand attack swing animation speed multiplier (1.0 = normal)", 1.0, 0.2, 3.0, 0.1));
            }

            @Override
            public void onEnable() {
                HandCustomizerState.setActive(true);
                sync();
            }

            @Override
            public void onTick(Minecraft client) {
                HandCustomizerState.setActive(true);
                sync();
            }

            @Override
            public void onDisable() {
                HandCustomizerState.setActive(false);
            }

            private void sync() {
                double mx = num("Main Hand X", 0.0);
                double my = num("Main Hand Y", 0.0);
                double mz = num("Main Hand Z", 0.0);
                double mScale = num("Main Hand Scale", 1.0);
                double mPitch = num("Main Hand Pitch", 0.0);
                double mYaw = num("Main Hand Yaw", 0.0);
                double mRoll = num("Main Hand Roll", 0.0);
                boolean mirror = !(getSetting("Mirror Offhand") instanceof BooleanSetting bs) || bs.getValue();
                double ox = num("Offhand X", 0.0);
                double oy = num("Offhand Y", 0.0);
                double oz = num("Offhand Z", 0.0);
                double oScale = num("Offhand Scale", 1.0);
                double swing = num("Swing Speed", 1.0);
                HandCustomizerState.update(mx, my, mz, mScale, mPitch, mYaw, mRoll, mirror, ox, oy, oz, oScale, swing);
            }

            private double num(String name, double fallback) {
                return getSetting(name) instanceof NumberSetting ns ? ns.getValue() : fallback;
            }
        });

        register(new Module("Hitboxes", "Renders customizable 3D entity hitboxes, eye lines, and look vectors.", Category.RENDER) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match hitbox outlines to Client Menu Color", false));
                addSetting(new ColorModeSetting("Color", "Hitbox outline color when Use Client Color is off", "White", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Show Eye Line", "Draw red eye-height ring around living entities", true));
                addSetting(new BooleanSetting("Show Look Vector", "Draw blue view direction vector from entity eyes", true));
                addSetting(new BooleanSetting("Highlight Target", "Highlight the entity under your crosshair in gold", true));
                addSetting(new BooleanSetting("Players Only", "Only render hitboxes for players", false));
                addSetting(new BooleanSetting("Include Projectiles & Items", "Also show hitboxes on arrows, pearls, and dropped items", true));
                addSetting(new NumberSetting("Thickness", "Line thickness in pixels", 1.5, 1.0, 4.0, 0.5));
                addSetting(new NumberSetting("Opacity", "Line opacity", 0.9, 0.2, 1.0, 0.05));
                addSetting(new NumberSetting("Range", "Max render distance in blocks", 48.0, 8.0, 128.0, 4.0));
            }
        });

        register(new Module("Trajectories", "Predicts and renders 3D flight paths and landing points for bows, pearls, tridents, and potions.", Category.RENDER) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match trajectory arc to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Arc color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Preview Uncharged Bow", "Show full-charge trajectory while holding a bow or trident before drawing", true));
                addSetting(new BooleanSetting("Landing Box", "Draw a 3D box at the predicted impact point", true));
                addSetting(new BooleanSetting("Highlight Hit Entity", "Highlight entities in green when the trajectory will hit them", true));
                addSetting(new BooleanSetting("Show Distance", "Display distance and target name at the impact point", true));
                addSetting(new NumberSetting("Thickness", "Arc line thickness in pixels", 2.0, 1.0, 4.0, 0.5));
            }
        });

        register(new Module("Quick Commands", "Bind hotkeys to execute server commands (/l, /hub, /play) or chat messages.", Category.PLAYER) {
            {
                QuickCommandsState.setModule(this);
                addSetting(new MacroListSetting("Command Macros", "Manage your command & chat keybind macros"));
                addSetting(new BooleanSetting("Chat Feedback", "Show a subtle client confirmation in chat when a macro triggers", false));
            }
        });

        register(new Module("Clock Display", "Displays real-world system time on the HUD.", Category.UI) {
            {
                addSetting(new ModeSetting("Format", "12-hour AM/PM or 24-hour clock format", "24-Hour", List.of("24-Hour", "12-Hour")));
                addSetting(new BooleanSetting("Show Seconds", "Include seconds in the clock readout", true));
                addSetting(new BooleanSetting("Only Time", "Only display the time with no icon and no text", false));
                addSetting(new BooleanSetting("Show Icon", "Show clock icon next to the time", true));
                addSetting(new BooleanSetting("Show Text", "Show 'Time:' text prefix before the time", false));
            }
        });

        register(new Module("Compass Display", "Displays a directional compass ribbon or compact heading widget on the HUD.", Category.UI) {
            {
                addSetting(new ModeSetting("Style", "Top ribbon bar or compact stat card", "Ribbon", List.of("Ribbon", "Compact")));
                addSetting(new BooleanSetting("Show Degrees", "Show numeric heading badge (0° - 360°)", true));
                addSetting(new BooleanSetting("Show Intercardinals", "Show NE, SE, SW, NW markers on the ribbon", true));
                addSetting(new NumberSetting("Ribbon Width", "Width of the compass ribbon bar", 210.0, 140.0, 320.0, 10.0));
            }
        });

        register(new Module("Server Info", "Displays toggleable server IP/world, brand, version, TPS, connection health, and session time.", Category.UI) {
            {
                addSetting(new BooleanSetting("Show IP / World", "Display current server IP address or singleplayer world name", true));
                addSetting(new BooleanSetting("Show Server Brand", "Display server software/brand (e.g. Paper, Hypixel, Vanilla)", true));
                addSetting(new BooleanSetting("Show Version", "Display the Minecraft version the server is running on", true));
                addSetting(new BooleanSetting("Show TPS", "Display estimated server ticks per second (20.0 TPS)", true));
                addSetting(new BooleanSetting("Show Connection Health", "Display color-coded Connection Health status (Excellent to Frozen)", true));
                addSetting(new BooleanSetting("Show TPS Sparkline", "Render a compact live TPS sparkline below Server Info", false));
                addSetting(new BooleanSetting("Server Freeze Warning", "Show a top-center warning banner if no server packets arrive for >= 2.0s", true));
                addSetting(new BooleanSetting("Freeze Warning Sound", "Play an audible chime when a server freeze warning appears", false));
                addSetting(new BooleanSetting("Show Session Time", "Display elapsed time on the current server/session", true));
                addSetting(new BooleanSetting("Compact Mode", "Combine enabled items onto a single horizontal line", false));
            }
        });

        register(new Module("Memory Display", "Displays allocated RAM usage percentage, megabytes, usage bar, and live FPS graph.", Category.UI) {
            {
                addSetting(new BooleanSetting("Show Percentage", "Show RAM usage percentage", true));
                addSetting(new BooleanSetting("Show Megabytes", "Show used/allocated megabytes (MB)", false));
                addSetting(new BooleanSetting("Show Usage Bar", "Show a visual progress bar of memory usage", true));
                addSetting(new BooleanSetting("Show FPS Graph", "Show a live mini sparkline graph of recent FPS", false));
            }
        });

        register(new Module("Fog Customizer", "Customize or disable underwater, lava, blindness/darkness, and terrain distance fog.", Category.RENDER) {
            {
                FogCustomizerState.setModule(this);
                addSetting(new BooleanSetting("Disable Water Fog", "Remove underwater fog for crystal-clear water vision", true));
                addSetting(new BooleanSetting("Disable Lava Fog", "Remove thick orange fog when submerged in lava", true));
                addSetting(new BooleanSetting("Disable Blindness Fog", "Remove Blindness, Darkness, and Powder Snow fog", true));
                addSetting(new BooleanSetting("Disable Terrain Fog", "Completely disable distance/atmospheric terrain fog", false));
                addSetting(new NumberSetting("Fog Distance", "Multiplier for terrain fog start/end distance", 1.5, 0.2, 3.0, 0.1));
            }
        });

        register(new Module("Glint Customizer", "Customize enchantment glint speed, strength, or force/disable glint on items.", Category.RENDER) {
            {
                GlintCustomizerState.setModule(this);
                addSetting(new NumberSetting("Glint Speed", "Speed multiplier of the enchantment shimmer animation", 1.0, 0.0, 5.0, 0.1));
                addSetting(new NumberSetting("Glint Strength", "Brightness/opacity multiplier of the enchantment glint", 1.0, 0.0, 2.0, 0.05));
                addSetting(new BooleanSetting("Force Glint on All Items", "Render enchantment glint on all items even if unenchanted", false));
                addSetting(new BooleanSetting("Disable All Glint", "Completely hide enchantment glint on all items and armor", false));
            }
        });

        register(new Module("Death Recap", "Comprehensive post-death summary card: killer name & skin avatar, weapon, lost XP, and one-click death waypoint / coords.", Category.PLAYER) {
            {
                setEnabled(true);
                DeathRecapState.setModule(this);
                addSetting(new BooleanSetting("Show Killer Avatar", "Display the killer's Minecraft face avatar on the recap card", true));
                addSetting(new BooleanSetting("Auto Death Waypoint", "Automatically create a death waypoint when killed", true));
            }
        });

        register(new Module("Auto Respawn", "Automatically respawns you when dying, with a configurable delay timer.", Category.PLAYER) {
            {
                AutoRespawnReconnectState.setAutoRespawnModule(this);
                addSetting(new NumberSetting("Respawn Delay", "Delay in seconds before automatically respawning", 0.0, 0.0, 10.0, 0.1));
                addSetting(new BooleanSetting("Show Countdown", "Display a countdown banner on the Death screen", true));
            }
        });

        register(new Module("Auto Reconnect", "Automatically reconnects to the last multiplayer server with smart backoff and kick filtering.", Category.PLAYER) {
            {
                AutoRespawnReconnectState.setAutoReconnectModule(this);
                addSetting(new NumberSetting("Reconnect Delay", "Base delay in seconds before automatically reconnecting", 5.0, 1.0, 60.0, 0.5));
                addSetting(new BooleanSetting("Exponential Backoff", "Increase retry delay after failed reconnects (5s -> 10s -> 20s -> 30s)", true));
                addSetting(new BooleanSetting("Smart Kick Filter", "Do not auto-reconnect when banned, not whitelisted, outdated, or invalid session", true));
                addSetting(new BooleanSetting("Server Freeze Warning", "Allow freeze banner alerts alongside Server Info", true));
                addSetting(new BooleanSetting("Rejoin Command Enabled", "Run a command 1.5s after auto-reconnecting (e.g. /server survival)", false));
                addSetting(new TextSetting("Rejoin Command", "Default post-reconnect command if no per-server command is set", "", false));
            }
        });

        register(new Module("Radial Quick-Swap", "Glassmorphic 8-slice circular wheel to quickly equip tools, pearls, water, or food without scrolling.", Category.PLAYER) {
            {
                setKeyBind(InputConstants.KEY_R);
                RadialMenuState.setModule(this);
                addSetting(new ModeSetting("Mode", "Selection layout mapping", "Smart Survival", List.of("Smart Survival", "Hotbar Slots (1-8)")));
                addSetting(new NumberSetting("Radius", "Circular wheel distance in pixels", 85.0, 60.0, 130.0, 5.0));
                addSetting(new BooleanSetting("Show Item Count", "Display item stack count on wheel slots", true));
                addSetting(new BooleanSetting("Play Sound", "Play an equipment click sound when selecting an item", true));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                RadialMenuState.openScreen(client);
            }
        });

        register(new Module("Performance", "Boosts FPS with behind-walls occlusion culling, smart leaf culling, LOD shadows/equipment/animations, item/XP clustering, fog & back-face culling, particle caps, and adaptive/idle FPS protection.", Category.RENDER) {
            {
                PerformanceState.setModule(this);
                // 1. Entity Distance Culling
                addSetting(new BooleanSetting("Cull Distant Entities", "Skip rendering entities beyond Max Entity Distance", true));
                addSetting(new NumberSetting("Max Entity Distance", "Maximum distance in blocks to render general entities", 64.0, 16.0, 128.0, 4.0));
                addSetting(new BooleanSetting("Cull Distant Players", "Also apply Max Entity Distance culling to other players", false));

                // 2. Behind-Walls Occlusion Culling (3D DDA Raycast)
                addSetting(new BooleanSetting("Occlusion Culling", "Skip rendering entities and block entities completely hidden behind solid walls", true));
                addSetting(new BooleanSetting("Occlusion Cull Players", "Also occlusion-cull other players behind solid walls (disable for instant PvP peeking)", false));
                addSetting(new NumberSetting("Occlusion Min Distance", "Minimum distance in blocks before behind-walls occlusion culling engages", 6.0, 3.0, 16.0, 1.0));

                // 3. Armor Stand, Item Frame & Back-Face Culling
                addSetting(new BooleanSetting("Cull Armor Stands", "Cull distant armor stands in lobbies and bases", true));
                addSetting(new NumberSetting("Armor Stand Distance", "Maximum distance in blocks to render armor stands", 32.0, 8.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Keep Named Holograms", "Always render armor stands with custom names (server holograms)", true));
                addSetting(new BooleanSetting("Cull Item Frames", "Cull distant item frames and glow item frames", true));
                addSetting(new NumberSetting("Item Frame Distance", "Maximum distance in blocks to render item frames", 24.0, 8.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Cull Hidden Back-Faces", "Skip rendering wall-mounted item frames, paintings, signs, and banners viewed from behind their solid wall", true));

                // 4. Dropped Item & XP Orb Culling + Visual Clustering
                addSetting(new BooleanSetting("Cull Dropped Items", "Cull distant dropped items and XP orbs on the ground", true));
                addSetting(new NumberSetting("Dropped Item Distance", "Maximum distance in blocks to render dropped items and XP orbs", 32.0, 8.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Cluster Dropped Items", "Limit rendered dropped items per 2x2x2 block cell to prevent massive farm spill lag", true));
                addSetting(new NumberSetting("Max Items Per Cell", "Maximum dropped items rendered inside a single 2x2x2 cell", 8.0, 2.0, 32.0, 1.0));
                addSetting(new BooleanSetting("Cluster XP Orbs", "Limit rendered XP orbs per 2x2x2 block cell during mob grinder bursts", true));
                addSetting(new NumberSetting("Max XP Orbs Per Cell", "Maximum XP orbs rendered inside a single 2x2x2 cell", 6.0, 2.0, 32.0, 1.0));

                // 5. Block Entity, Sign Text & Animation LOD
                addSetting(new BooleanSetting("Cull Block Entities", "Skip rendering distant chests, skulls, signs, banners, and shulkers", true));
                addSetting(new NumberSetting("Max Block Entity Distance", "Maximum distance in blocks to render block entities", 48.0, 16.0, 96.0, 4.0));
                addSetting(new BooleanSetting("Hide Distant Sign Text", "Skip expensive text layout on signs beyond Sign Text Distance", true));
                addSetting(new NumberSetting("Sign Text Distance", "Maximum distance in blocks to render text on signs", 16.0, 8.0, 48.0, 2.0));
                addSetting(new BooleanSetting("Freeze Distant Block Animations", "Freeze banner sway, chest/bell animations, and hide distant enchanting books beyond Block Animation Distance", true));
                addSetting(new NumberSetting("Block Animation Distance", "Distance in blocks beyond which block entity animations freeze", 24.0, 8.0, 64.0, 4.0));

                // 6. Entity Shadow & Equipment Layer LOD
                addSetting(new BooleanSetting("Cull Entity Shadows", "Skip rendering entity ground shadows beyond Shadow Max Distance", true));
                addSetting(new NumberSetting("Shadow Max Distance", "Maximum distance in blocks for entity ground shadows (0 disables all)", 24.0, 0.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Cull Distant Mob Equipment", "Skip armor and held-item layers on distant non-player mobs (players stay unaffected)", true));
                addSetting(new NumberSetting("Mob Equipment Distance", "Maximum distance in blocks to render mob armor and held items", 28.0, 8.0, 64.0, 4.0));

                // 7. World Geometry & Fog Culling
                addSetting(new BooleanSetting("Smart Leaf Culling", "Cull hidden inner leaf faces between adjacent leaves while keeping transparent outer faces", true));
                addSetting(new BooleanSetting("Fog-Aware Auto-Cull", "Automatically clamp entity and block-entity render distance to active fog end distance", true));
                addSetting(new BooleanSetting("Disable Beacon Beams", "Hide vertical beacon light beams", false));
                addSetting(new BooleanSetting("Disable Weather Rendering", "Hide falling rain and snow weather sheets", false));
                addSetting(new BooleanSetting("Disable Clouds", "Skip 3D/2D cloud layer rendering", false));

                // 8. Particle Limiter & Hard Cap
                addSetting(new NumberSetting("Particle Reduction", "Percentage of newly spawned particles to skip (0% - 100%)", 25.0, 0.0, 100.0, 5.0));
                addSetting(new BooleanSetting("Hard Particle Cap", "Enforce a strict cap on total active particles to prevent TNT/firework freezes", true));
                addSetting(new NumberSetting("Max Active Particles", "Maximum simultaneous active particles allowed when Hard Particle Cap is enabled", 1000.0, 100.0, 4000.0, 100.0));
                addSetting(new BooleanSetting("Disable Explosion Particles", "Suppress TNT, crystal, and creeper explosion particles", false));
                addSetting(new BooleanSetting("Disable Firework Particles", "Suppress firework rocket spark and flash particles", false));
                addSetting(new BooleanSetting("Disable Block Break Particles", "Suppress block breaking and crumbling debris particles", false));
                addSetting(new BooleanSetting("Disable Potion Particles", "Suppress swirling potion status effect particles", false));
                addSetting(new BooleanSetting("Disable Weather Particles", "Suppress rain splash and dripping water particles", true));

                // 9. Adaptive FPS Protection & Smart Idle/Menu Throttling
                addSetting(new BooleanSetting("Adaptive FPS Protection", "Smoothly tighten culling distances and particles when FPS dips below Target FPS", true));
                addSetting(new NumberSetting("Target FPS", "Target framerate threshold for Adaptive FPS Protection", 60.0, 30.0, 240.0, 10.0));
                addSetting(new BooleanSetting("Limit Unfocused FPS", "Throttle FPS when the Minecraft window is unfocused / alt-tabbed", true));
                addSetting(new NumberSetting("Unfocused Max FPS", "Maximum FPS while the game window is unfocused", 15.0, 5.0, 60.0, 5.0));
                addSetting(new BooleanSetting("Limit Menu FPS", "Throttle FPS on the title screen and paused singleplayer menus", true));
                addSetting(new NumberSetting("Menu Max FPS", "Maximum FPS on title and paused menus", 60.0, 15.0, 120.0, 5.0));
                addSetting(new BooleanSetting("Limit AFK FPS", "Throttle FPS automatically after no keyboard or mouse input for AFK Delay", true));
                addSetting(new NumberSetting("AFK Delay (s)", "Seconds of inactivity before AFK FPS throttling activates", 60.0, 15.0, 300.0, 15.0));
                addSetting(new NumberSetting("AFK Max FPS", "Maximum FPS while AFK / idle", 20.0, 5.0, 60.0, 5.0));

                // 10. Performance Engine 3.0 — Smart Animations, Tick/Sound/Particle Culling & Faces
                addSetting(new BooleanSetting("Smart Animated Textures", "Throttle animated atlas frame uploads (auto-disabled if Sodium is present)", true));
                addSetting(new NumberSetting("Animation Tick Divider", "Update animated block/item/particle textures once every N ticks", 2.0, 1.0, 6.0, 1.0));
                addSetting(new BooleanSetting("Expanded Face Culling", "Cull hidden interior faces between adjacent ice, glass, and submerged fluid blocks", true));
                addSetting(new BooleanSetting("Cull Occluded Particles", "Skip extracting particle quads hidden behind solid opaque walls or fog", true));
                addSetting(new BooleanSetting("Throttle Distant Entity Ticks", "Reduce client animation tick rate for distant or occluded non-player entities", true));
                addSetting(new BooleanSetting("Throttle Distant Block Ticks", "Reduce client visual tick rate for distant ticking block entities", true));
                addSetting(new BooleanSetting("Sound Distance & Budget Culling", "Drop distant or over-budget positional world sounds before OpenAL allocation", true));
                addSetting(new NumberSetting("Max Concurrent Sounds", "Maximum simultaneous active sound channels before distant sounds are dropped", 48.0, 16.0, 128.0, 4.0));

                // 11. Opt-In Aggressive Optimizations (Off by Default)
                addSetting(new BooleanSetting("Dynamic Render Distance", "Automatically step render distance down/up within your Min–Max bounds to maintain Target FPS", false));
                addSetting(new NumberSetting("Min Dynamic Render Distance", "Lowest chunk radius allowed for Dynamic Render Distance", 6.0, 4.0, 16.0, 1.0));
                addSetting(new NumberSetting("Max Dynamic Render Distance", "Highest chunk radius allowed for Dynamic Render Distance", 16.0, 6.0, 32.0, 1.0));
                addSetting(new BooleanSetting("Seamless Render Distance", "Resize render distance incrementally without reloading inner chunks, with a grace cache and smooth fog transition", true));
                addSetting(new NumberSetting("Chunk Cache Grace (s)", "Seconds to keep hidden outer-ring chunks cached in VRAM before freeing after shrinking render distance (0 = free immediately)", 15.0, 0.0, 60.0, 1.0));
                addSetting(new BooleanSetting("Fast Clouds", "Force flat Fast clouds instead of 3D Fancy clouds", false));
                addSetting(new BooleanSetting("Simplified Distant Mobs", "Freeze walk limb animation on distant non-player mobs", false));
                addSetting(new NumberSetting("Simplified Mob Distance", "Distance in blocks beyond which distant mob limb animations simplify", 28.0, 12.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Reduce Biome Blend", "Temporarily set Biome Blend Radius to Fast (0) while Performance is active", false));
                addSetting(new BooleanSetting("Hide Sheltered Weather", "Skip weather column rendering when completely sheltered underground", false));
                addSetting(new BooleanSetting("Disable Distant Glint", "Disable enchantment glint shader passes on distant entities and dropped items", false));
                addSetting(new NumberSetting("Glint Max Distance", "Maximum distance in blocks to render item & armor enchantment glint", 20.0, 6.0, 64.0, 2.0));

                // 12. Performance Engine 3.5 — Smart HUD Caching, Lobby Player LOD, Adaptive DH & GC Diagnostics
                addSetting(new BooleanSetting("Smart HUD Caching", "Cache formatted HUD widget text and widths at ~10 Hz to eliminate high-FPS string GC churn", true));
                addSetting(new BooleanSetting("Player Cosmetic Layer LOD", "Hide distant players' capes, cosmetics, outer skin layers, and stuck arrows beyond Player LOD Distance", true));
                addSetting(new NumberSetting("Player LOD Distance", "Distance in blocks beyond which distant player cosmetic/armor LOD engages", 32.0, 16.0, 96.0, 4.0));
                addSetting(new BooleanSetting("Hide Distant Player Armor", "Also skip armor and held-item rendering on distant players in crowded lobbies/events", false));
                addSetting(new BooleanSetting("Adaptive Distant Horizons", "Automatically step Distant Horizons LOD radius up/down via DhApi to maintain Target FPS (restores on exit)", false));
                addSetting(new NumberSetting("Min DH LOD Distance", "Lowest Distant Horizons LOD chunk radius allowed under load", 64.0, 32.0, 256.0, 16.0));
                addSetting(new NumberSetting("Max DH LOD Distance", "Highest Distant Horizons LOD chunk radius allowed", 256.0, 64.0, 512.0, 16.0));
                addSetting(new BooleanSetting("Pause DH Gen Under Load", "Temporarily pause Distant Horizons background terrain generation during FPS dips", true));
                addSetting(new BooleanSetting("GC & Stutter Diagnostics", "Sample JVM GC pauses and >33ms/>50ms stutter frames for Lag Inspector's Profiler tab", true));

                // 13. Performance Engine 4.0 — Frame-Time Intelligence
                addSetting(new BooleanSetting("Frame-Time Governor", "Unified CPU-vs-GPU bottleneck governor coordinating Resolution Scale, Culling, Seamless RD, and Distant Horizons without fighting", true));
                addSetting(new BooleanSetting("Chunk Upload Pacer", "Adaptive 1.5-4.0ms per-frame chunk build/upload budget to eliminate traversal 1% low spikes (nearby & block edits stay instant)", true));
                addSetting(new BooleanSetting("Micro-Stutter Shield", "Temporarily freezes background chunk/DH churn and locks RD/Res Scale during PvP combat or rapid motion bursts", true));
                addSetting(new ModeSetting("Shield Auto-Trigger", "When Micro-Stutter Shield engages automatically (manual hotkey always works)", "Combat + Fast Motion", List.of("Combat + Fast Motion", "Combat Only", "Manual Only")));
                addSetting(new NumberSetting("Shield Combat Hold (s)", "Seconds Micro-Stutter Shield stays locked after PvP damage or attack", 8.0, 3.0, 15.0, 1.0));
                addSetting(new BooleanSetting("Smart Frame Pacer", "Microsecond hybrid sleep+spin frame pacer with low-latency queue pacing (auto-yields to DLSS Frame Gen and AFK/menu caps)", true));
                addSetting(new BooleanSetting("VRR Auto-Cap (Hz - 3)", "When VSync is off, auto-cap gameplay FPS to monitor refresh rate minus 3 (e.g. 141 FPS on 144 Hz) to stay inside G-Sync/FreeSync range", false));

                // 14. Performance Engine 4.5 — Smart World & Chunk-Gen Engine (disable for 100% vanilla)
                addSetting(new BooleanSetting("Smart World Engine", "Master toggle for fast world-entry, join RD ramp-in, pre-warmed Create World cache, adaptive chunk-gen threads, and async world saving (off = 100% vanilla)", true));
                addSetting(new BooleanSetting("Fast World-Entry", "Remove prepareLevels polling delays and join as soon as the exact spawn chunk and immediate safe ring are ready", true));
                addSetting(new BooleanSetting("Join RD Ramp-In", "Join at a snappy Initial Join RD and smoothly expand outward via Seamless RD (+2 ch/s) without altering your saved RD", true));
                addSetting(new NumberSetting("Initial Join RD", "Starting chunk radius for Join RD Ramp-In before expanding to your full Render Distance", 8.0, 4.0, 12.0, 1.0));
                addSetting(new BooleanSetting("Pre-Warm Create World", "Background-preload default datapacks & worldgen registries on the Singleplayer screen so Create New World opens almost instantly", true));
                addSetting(new BooleanSetting("Adaptive Chunk-Gen Threads", "Burst background chunk-gen worker priority during world load and yield to the Render thread during gameplay (auto-yields sizing to C2ME/ModernFix)", true));
                addSetting(new BooleanSetting("Async Background World Save", "Return to Title Screen immediately while saving singleplayer worlds in the background with safe re-entry/shutdown guards (auto-yields to FastQuit)", true));
                addSetting(new BooleanSetting("World-Load Timing Toast", "Show a compact world-load timing breakdown toast when entering a world", true));

                // 15. One-Click Performance Preset
                addSetting(new ModeSetting("Performance Preset", "One-click preset profile (switching any setting manually changes to Custom)",
                        "Balanced", List.of("Vanilla+", "Balanced", "Esports", "Potato", "Custom")));

                PerformanceState.bindSettings();
            }
        });

        register(new Module("Resolution Scale", "Renders the 3D world (including Sodium & Distant Horizons) at a scaled resolution with FSR 1.0, CAS, or backend-locked Vulkan DLSS while keeping HUD & UI at 100%.", Category.RENDER) {
            {
                ResolutionScaleState.setModule(this);
                addSetting(new ModeSetting("Upscaler", "Upscaling algorithm: FSR 1.0 & CAS run on OpenGL/Vulkan; DLSS requires Vulkan + NVIDIA RTX + DLSS DLL",
                        ResolutionScaleState.UPSCALER_FSR1,
                        List.of(ResolutionScaleState.UPSCALER_FSR1,
                                ResolutionScaleState.UPSCALER_CAS,
                                ResolutionScaleState.UPSCALER_LINEAR,
                                ResolutionScaleState.UPSCALER_NEAREST,
                                ResolutionScaleState.UPSCALER_DLSS))
                        .setOptionLockReasonProvider(opt -> ResolutionScaleState.UPSCALER_DLSS.equals(opt)
                                ? UpscalerCapabilities.getDlssSrLockReason()
                                : null));
                addSetting(new NumberSetting("Sharpness", "Sharpening intensity for FSR 1.0 (RCAS) and CAS Sharp upscalers",
                        0.35, 0.00, 1.00, 0.05));
                addSetting(new ModeSetting("Mode", "Auto Dynamic adjusts scale in 5% steps to hold Target FPS; Fixed Scale locks a constant %",
                        "Auto Dynamic", List.of("Auto Dynamic", "Fixed Scale")));
                addSetting(new NumberSetting("Fixed Scale (%)", "3D world render resolution percentage when Mode is Fixed Scale",
                        80.0, 50.0, 100.0, 5.0));
                addSetting(new NumberSetting("Target FPS", "Target framerate for Auto Dynamic resolution scaling",
                        60.0, 30.0, 240.0, 5.0));
                addSetting(new NumberSetting("Min Scale (%)", "Lowest internal 3D resolution percentage Auto Dynamic may step down to",
                        65.0, 50.0, 95.0, 5.0));
                addSetting(new NumberSetting("Max Scale (%)", "Highest internal 3D resolution percentage Auto Dynamic may scale up to",
                        100.0, 60.0, 100.0, 5.0));
                addSetting(new ModeSetting("DLSS Quality", "DLSS Super Resolution internal preset when Upscaler is DLSS Super Resolution",
                        "Quality (67%)", List.of("DLAA (100%)", "Ultra Quality (77%)", "Quality (67%)", "Balanced (58%)", "Performance (50%)", "Auto Dynamic"))
                        .setLockReasonSupplier(UpscalerCapabilities::getDlssSrLockReason));
                addSetting(new BooleanSetting("DLSS Frame Generation (Experimental)", "NVIDIA RTX 40/50 Streamline Frame Generation on Vulkan (requires sl.interposer.dll + FG JVM Arg)", false)
                        .setLockReasonSupplier(UpscalerCapabilities::getDlssFgLockReason));
                addSetting(new BooleanSetting("Pause with Iris Shaders", "Automatically pause scaling while an Iris shaderpack is active", true));
                addSetting(new BooleanSetting("Open DLSS Folder", "Opens .minecraft/config/starclient/dlss/ where optional Streamline/DLSS DLLs are placed", false));
                addSetting(new BooleanSetting("Copy Frame Gen JVM Arg", "Copies -Dorg.lwjgl.vulkan.libname=...sl.interposer.dll for Experimental Frame Gen", false));
                ResolutionScaleState.bindSettings();
                setEnabled(false);
            }

            @Override
            public void onDisable() {
                ResolutionScaleState.requestDispose();
            }
        });

        register(new Module("Waypoints", "Custom 3D in-world waypoints per server/world with beacon beams, auto death markers, Nether 8:1 sync, and an inline overview editor.", Category.WORLD) {
            {
                WaypointsState.setWaypointsModule(this);
                addSetting(new BooleanSetting("Show Beam", "Render vertical beacon beams at waypoint locations", true));
                addSetting(new BooleanSetting("Show Distance", "Display distance in meters next to waypoint labels", true));
                addSetting(new BooleanSetting("Auto Death Waypoint", "Automatically create or update a Last Death waypoint upon dying", true));
                addSetting(new BooleanSetting("Cross-Dimension Sync (8:1)", "Project Overworld waypoints into the Nether (÷8) and vice versa (×8)", false));
                addSetting(new NumberSetting("Scale", "Size multiplier of 3D in-world waypoint tags", 1.0, 0.5, 2.5, 0.1));
                addSetting(new NumberSetting("Max Distance", "Maximum render distance in blocks for 3D waypoints", 5000.0, 100.0, 30000.0, 100.0));
                addSetting(new ModeSetting("Quick Add Action", "Action triggered by the Quick-Add Waypoint hotkey", "Open Creator",
                        List.of("Open Creator", "Instant Save")));
                addSetting(new WaypointListSetting("Waypoints List", "Overview list to toggle, edit, or delete waypoints for this server/world"));
            }
        });

        register(new Module("Minimap", "Top-down HUD minimap with terrain shading, Square/Circle modes, entity radar toggles, and Waypoint pins.", Category.UI) {
            {
                addSetting(new ModeSetting("Shape", "Minimap frame shape", "Square", List.of("Square", "Circle")));
                addSetting(new NumberSetting("Size", "Minimap size on screen in pixels", 96.0, 64.0, 160.0, 4.0));
                addSetting(new NumberSetting("Zoom", "Terrain zoom level", 1.0, 0.5, 4.0, 0.25));
                addSetting(new BooleanSetting("Rotate with Player", "Rotate map with your camera yaw instead of locking North-Up", true));
                addSetting(new BooleanSetting("Show Waypoints", "Render active Waypoints as pins on the minimap", true));
                addSetting(new BooleanSetting("Show Players", "Display nearby players on the minimap radar", true));
                addSetting(new BooleanSetting("Show Hostile Mobs", "Display nearby hostile monsters on the minimap radar", true));
                addSetting(new BooleanSetting("Show Passive Mobs", "Display nearby passive animals & mobs on the minimap radar", false));
                addSetting(new BooleanSetting("Show Items", "Display nearby dropped item stacks on the minimap radar", false));
                addSetting(new BooleanSetting("Show Cardinals", "Display N / E / S / W cardinal markers around the border", true));
                addSetting(new BooleanSetting("Show Coordinates", "Display compact X, Y, Z readout under the minimap", true));
            }
        });

        register(new Module("World Info", "Displays current Biome, In-Game Day count, Light Level (with mob-spawn warning), Chunk coordinates, and World Seed.", Category.UI) {
            {
                addSetting(new BooleanSetting("Show Biome", "Display the current biome name", true));
                addSetting(new BooleanSetting("Show Day", "Display the current world day counter", true));
                addSetting(new BooleanSetting("Show Light Level", "Display block/sky light level with mob-spawn warning color", true));
                addSetting(new BooleanSetting("Show Chunk", "Display chunk coordinates and intra-chunk position", false));
                addSetting(new BooleanSetting("Show Seed", "Display the world seed", false));
                addSetting(new BooleanSetting("Compact Mode", "Combine enabled lines into a single horizontal bar", false));
            }
        });

        register(new Module("Item Counter", "Displays live total counts of Totems, Gapples, Pearls, Arrows, Potions, Crystals, and Blocks across your inventory.", Category.UI) {
            {
                addSetting(new ModeSetting("Orientation", "Widget item layout orientation", "Horizontal", List.of("Horizontal", "Vertical")));
                addSetting(new BooleanSetting("Hide Zero", "Hide tracked items when you currently have 0 in your inventory", true));
                addSetting(new BooleanSetting("Totems", "Count Totems of Undying", true));
                addSetting(new BooleanSetting("Golden Apples", "Count regular Golden Apples", true));
                addSetting(new BooleanSetting("Enchanted Gapples", "Count Enchanted Golden Apples", false));
                addSetting(new BooleanSetting("Ender Pearls", "Count Ender Pearls", true));
                addSetting(new BooleanSetting("Arrows", "Count all arrow types", true));
                addSetting(new BooleanSetting("Healing Potions", "Count Instant Health & Regeneration potions", false));
                addSetting(new BooleanSetting("XP Bottles", "Count Bottles o' Enchanting", false));
                addSetting(new BooleanSetting("End Crystals", "Count End Crystals", false));
                addSetting(new BooleanSetting("Building Blocks", "Count placeable building blocks", false));
            }
        });

        register(new Module("Chat", "Upgrades chat with Timestamps, Compact anti-spam stacking, Click-to-Copy, Ctrl+F History Search, Cross-Server History, Banned Words Filter, and Mention Highlights.", Category.UI) {
            {
                ChatPlusState.setModule(this);
                addSetting(new BooleanSetting("Timestamps", "Prepend local clock timestamps to incoming chat lines", true));
                addSetting(new ModeSetting("Time Format", "Timestamp clock format", "24h (HH:mm)",
                        List.of("24h (HH:mm)", "24h (HH:mm:ss)", "12h (hh:mm a)")));
                addSetting(new BooleanSetting("Compact Chat", "Stack consecutive duplicate chat messages with [x2], [x3] counters", true));
                addSetting(new BooleanSetting("Click to Copy", "Click chat messages to copy their text to the clipboard", true));
                addSetting(new BooleanSetting("Copy Server & Mod Info", "Also allow copying server announcements, system info, and mod chat messages", true));
                addSetting(new BooleanSetting("Chat Search (Ctrl+F)", "Press Ctrl+F or click the Search pill in chat to live-search and copy from your chat history", true));
                addSetting(new BooleanSetting("Save Chat History", "Keep chat messages across servers and worlds with a server name divider", true));
                addSetting(new NumberSetting("Extended History", "Maximum number of chat messages kept in scrollback history", 1000.0, 100.0, 5000.0, 100.0));
                addSetting(new BooleanSetting("Word Filter", "Censor banned words in chat by replacing each letter with '*'", true));
                addSetting(new BannedWordListSetting("Banned Words", "List of banned words or phrases to censor in chat"));
                addSetting(new BooleanSetting("Mention Highlight", "Color your username in chat when someone mentions you", true));
                addSetting(new ColorModeSetting("Mention Color", "Color applied to your username when someone mentions you in chat", "Yellow", ChatPlusState.MENTION_COLORS));
                addSetting(new BooleanSetting("Mention Sound", "Play a subtle ping sound when your username is mentioned", true));
            }
        });

        register(new Module("Scrollable Tooltips", "Scroll tall or wide item tooltips vertically and horizontally using the mouse wheel or arrow keys.", Category.UI) {
            {
                TooltipFeaturesState.setScrollableTooltipsModule(this);
                addSetting(new BooleanSetting("Vertical Scroll", "Allow scrolling tooltips up and down (Mouse Wheel or Up/Down Arrows)", true));
                addSetting(new BooleanSetting("Horizontal Scroll", "Allow scrolling tooltips left and right (Shift + Wheel or Left/Right Arrows)", true));
                addSetting(new NumberSetting("Scroll Speed", "Pixels scrolled per wheel notch or arrow press", 14.0, 4.0, 40.0, 2.0));
                addSetting(new BooleanSetting("Only When Overflowing", "Only scroll tooltips that exceed the screen bounds", false));
                addSetting(new BooleanSetting("Reset on New Item", "Reset tooltip scroll offset when hovering a different slot", true));
            }
        });

        register(new Module("Screenshots", "Async lag-free F2 screenshots with automatic Windows clipboard copy, custom resolutions (720p, 1080p, 1440p, 4K, 8K, Custom), and clickable chat buttons.", Category.PLAYER) {
            {
                BetterScreenshotsState.setModule(this);
                addSetting(new ModeSetting("Resolution", "Output resolution for screenshots (scales automatically from any window size)", "Native",
                        List.of("Native", "720p", "1080p", "1440p", "4K", "8K", "Custom")));
                addSetting(new BooleanSetting("Keep Aspect Ratio", "Preserve screen aspect ratio so images never stretch or squish", true));
                addSetting(new NumberSetting("Custom Width", "Custom screenshot width in pixels (when Resolution is Custom)", 1920.0, 320.0, 7680.0, 10.0));
                addSetting(new NumberSetting("Custom Height", "Custom screenshot height in pixels (when Resolution is Custom)", 1080.0, 240.0, 4320.0, 10.0));
                addSetting(new BooleanSetting("Auto Copy to Clipboard", "Automatically copy every F2 screenshot directly to the clipboard", true));
                addSetting(new BooleanSetting("Chat Action Buttons", "Append clickable [Open], [Folder], and [Copy] buttons in chat", true));
            }
        });

        register(new Module("Container Preview", "Renders an inline visual preview card when hovering Shulker Boxes, Ender Chests, or Filled Maps.", Category.PLAYER) {
            {
                TooltipFeaturesState.setContainerPreviewModule(this);
                addSetting(new ModeSetting("Display Mode", "Show preview automatically or only while holding a key", "Always",
                        List.of("Always", "Hold Key")));
                addSetting(new ModeSetting("Preview Key", "Modifier key required when Display Mode is set to Hold Key", "Shift",
                        List.of("Shift", "Ctrl", "Alt")));
                addSetting(new BooleanSetting("Shulker Boxes", "Show 3×9 item grid preview for Shulker Boxes", true));
                addSetting(new BooleanSetting("Filled Maps", "Show rendered map canvas preview for Filled Maps", true));
                addSetting(new BooleanSetting("Ender Chest", "Show last-known contents when hovering an Ender Chest item", true));
            }
        });

        register(new Module("Auto GG", "Automatically sends customizable GG / GLHF messages at match end or start on multiplayer servers.", Category.SERVER) {
            {
                AutoGgState.setModule(this);
                addSetting(new TextSetting("GG Message", "Chat message sent when a match ends", "gg"));
                addSetting(new NumberSetting("GG Delay", "Delay in seconds before sending GG", 1.0, 0.0, 5.0, 0.1));
                addSetting(new BooleanSetting("Auto GLHF", "Also send a message automatically when a match starts", false));
                addSetting(new TextSetting("GLHF Message", "Chat message sent when a match starts", "glhf"));
                addSetting(new NumberSetting("GLHF Delay", "Delay in seconds before sending GLHF", 1.0, 0.0, 5.0, 0.1));
                addSetting(new NumberSetting("Cooldown", "Minimum seconds between automatic triggers", 8.0, 3.0, 30.0, 1.0));
            }
        });

        register(new Module("Nametags", "Enhances player nametags with Health & Ping readouts, 3rd-person own nametag toggle, custom scale, and transparent backdrop.", Category.RENDER) {
            {
                NametagsPlusState.setModule(this);
                addSetting(new BooleanSetting("Own Nametag (3rd Person)", "Display your own nametag above your head in 3rd-person view", true));
                addSetting(new BooleanSetting("Show Health", "Append live health hearts readout next to player nametags", true));
                addSetting(new BooleanSetting("Show Ping", "Append network latency in ms next to player nametags", true));
                addSetting(new NumberSetting("Scale", "Nametag size multiplier", 1.0, 0.5, 2.5, 0.1));
                addSetting(new BooleanSetting("Distance Scale", "Automatically scale up distant nametags so they stay readable", false));
            }
        });

        register(new Module("Block Info", "Displays a WAILA HUD card for targeted blocks and entities: 3D icon, harvestability, optimal tool, break timer, and entity stats.", Category.UI) {
            {
                addSetting(new BooleanSetting("Show Icon", "Display the 3D block or entity icon next to the title", true));
                addSetting(new BooleanSetting("Show Entities", "Inspect targeted players, mobs, horses, and villagers when looking at an entity", true));
                addSetting(new BooleanSetting("Show Entity Health", "Display live health hearts and health bar on targeted living entities", true));
                addSetting(new BooleanSetting("Show Entity Stats", "Display horse speed/jump height, villager profession/tier, and pet tame status", true));
                addSetting(new BooleanSetting("Show Harvestability", "Show whether your held tool can harvest drops from this block", true));
                addSetting(new BooleanSetting("Show Optimal Tool", "Display the optimal tool type and minimum tier used to break this block", true));
                addSetting(new BooleanSetting("Show Break Time", "Display estimated mining duration and live breaking percentage", true));
                addSetting(new BooleanSetting("Show Block Details", "Show crop growth %, redstone power, honey level, repeater delay, and cauldron fill", true));
                addSetting(new BooleanSetting("Show Coordinates", "Display the targeted block or entity X, Y, Z coordinates", false));
                addSetting(new BooleanSetting("Include Fluids", "Also inspect Water and Lava source/flowing blocks", false));
                addSetting(new NumberSetting("Max Distance", "Maximum raycast reach distance in blocks", 5.5, 3.0, 20.0, 0.5));
            }
        });

        register(new Module("Hunger & Saturation", "AppleSkin-style golden saturation overlay, pulsing held-food restoration preview, exhaustion bar, and food tooltip stats.", Category.UI) {
            {
                HungerSaturationState.setModule(this);
                addSetting(new BooleanSetting("Show Saturation", "Render golden saturation outlines over saturated hunger shanks", true));
                addSetting(new BooleanSetting("Show Food Preview", "Flash a preview of restored hunger & saturation when holding edible food", true));
                addSetting(new BooleanSetting("Show Exhaustion Bar", "Render a subtle exhaustion progress bar behind the hunger bar", true));
                addSetting(new BooleanSetting("Food Tooltip Info", "Append hunger and saturation values to food item tooltips", true));
            }
        });

        register(new Module("Chat Calculator", "Evaluates live math expressions (= 27*64, = (1200+350)/8, 27*64=) and Nether/Overworld coord helpers (=nether, =ow) in chat with Tab-to-insert.", Category.UI) {
            {
                ChatCalculatorState.setModule(this);
                addSetting(new BooleanSetting("Math Expressions", "Evaluate math expressions starting or ending with '=' in chat", true));
                addSetting(new BooleanSetting("Show Item Stacks", "Show Minecraft 64-stack and Shulker Box breakdown next to whole results", true));
                addSetting(new BooleanSetting("Coord Converter", "Support '=nether [x z]' and '=ow [x z]' 8:1 coordinate helpers", true));
                addSetting(new BooleanSetting("Tab to Insert", "Press Tab to replace the expression in chat with the computed answer", true));
            }
        });

        register(new Module("Pinned Notes", "Draggable HUD checklist and sticky notes card for coordinates, build material goals, and reminders.", Category.UI) {
            {
                PinnedNotesState.setModule(this);
                addSetting(new TextSetting("Title", "Custom header title displayed at the top of the Pinned Notes card", "Pinned Notes"));
                addSetting(new NoteListSetting("Notes List", "Manage your pinned notes and to-do checklist items"));
                addSetting(new BooleanSetting("Show Checkboxes", "Display interactive completion status boxes next to each note", true));
                addSetting(new BooleanSetting("Show Completed", "Keep completed notes visible with strikethrough instead of hiding them", true));
                addSetting(new BooleanSetting("Hide When Empty", "Hide the HUD card during gameplay when no notes are pinned", false));
            }
        });

        register(new Module("Light Overlay", "Renders a 3D mob-spawn grid on nearby surfaces: Red = spawns anytime, Yellow = spawns at night.", Category.WORLD) {
            {
                addSetting(new ModeSetting("Style", "3D ground marker shape", "Cross", List.of("Cross", "Square", "Diamond")));
                addSetting(new NumberSetting("Range", "Horizontal scan radius around the player in blocks", 16.0, 6.0, 32.0, 2.0));
                addSetting(new BooleanSetting("Show Night Spawns", "Also render yellow markers where sky light prevents daytime spawns", true));
                addSetting(new NumberSetting("Max Safe Block Light", "Maximum block light at which hostile mobs can spawn (0 in vanilla 1.18+)", 0.0, 0.0, 7.0, 1.0));
                addSetting(new NumberSetting("Line Thickness", "3D marker line thickness in pixels", 1.5, 1.0, 3.5, 0.5));
            }

            @Override
            public void onDisable() {
                LightOverlayRenderer.clear();
            }
        });

        register(new Module("Chunk Borders", "Renders clean customizable 16x16 chunk borders, sub-chunk section rings, neighbor corners, and Slime Chunk highlights.", Category.WORLD) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match primary chunk border color to Client Menu Color", false));
                addSetting(new ColorModeSetting("Border Color", "Primary chunk corner/wall color when Use Client Color is off", "Yellow", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Show Sub-Chunks", "Draw horizontal 16x16 section rings every 16 Y levels", true));
                addSetting(new BooleanSetting("Show Wall Grid", "Draw vertical 4-block grid lines along the 4 chunk walls", true));
                addSetting(new BooleanSetting("Show Neighbor Corners", "Draw surrounding neighbor chunk corner pillars", true));
                addSetting(new BooleanSetting("Highlight Slime Chunks", "Highlight the chunk floor in green when standing inside an Overworld Slime Chunk (when seed is known)", true));
                addSetting(new NumberSetting("Height Range", "Vertical render height above and below your Y position", 32.0, 16.0, 96.0, 16.0));
                addSetting(new NumberSetting("Line Thickness", "3D wireframe line thickness in pixels", 1.5, 1.0, 4.0, 0.5));
            }
        });

        register(new Module("Stopwatch & Timer", "Draggable HUD stopwatch and countdown timer with start/pause/reset keybind controls.", Category.UI) {
            {
                StopwatchTimerState.setModule(this);
                addSetting(new ModeSetting("Mode", "Count up as a stopwatch or count down from Countdown Minutes", "Stopwatch", List.of("Stopwatch", "Countdown")));
                addSetting(new BooleanSetting("Running", "Start or pause the active stopwatch/timer", false));
                addSetting(new BooleanSetting("Reset Timer", "Click to immediately reset the stopwatch/timer back to zero", false));
                addSetting(new ModeSetting("Keybind Action", "What pressing this module's hotkey does in-game", "Start / Pause", List.of("Start / Pause", "Toggle Module")));
                addSetting(new BooleanSetting("Double-Tap Reset", "Double-press the hotkey quickly to reset the timer", true));
                addSetting(new NumberSetting("Countdown Minutes", "Target duration in minutes when Mode is set to Countdown", 5.0, 0.5, 120.0, 0.5));
                addSetting(new BooleanSetting("Show Milliseconds", "Display tenths of a second (.0) on the timer", true));
                addSetting(new BooleanSetting("Alert Sound", "Play a level-up chime when the countdown finishes", true));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return !StopwatchTimerState.isKeybindStartPause();
            }

            @Override
            public void onKeyPress(Minecraft client) {
                StopwatchTimerState.onKeyPress(client);
            }
        });

        register(new Module("Sound Radar", "Directional audio compass & HUD radar visualizing 3D in-game sounds (footsteps, explosions, chests, mobs).", Category.UI) {
            {
                SoundRadarState.setModule(this);
                addSetting(new ModeSetting("Display Mode", "How sound pings are presented", "Radar Card", List.of("Radar Card", "Crosshair Indicators", "Both")));
                addSetting(new NumberSetting("Range", "Maximum sound detection radius in blocks", 32.0, 8.0, 64.0, 4.0));
                addSetting(new NumberSetting("Fade Time (s)", "Seconds before sound pings disappear", 2.5, 1.0, 5.0, 0.5));
                addSetting(new BooleanSetting("Track Players", "Detect footsteps, swimming, pearls, and eating", true));
                addSetting(new BooleanSetting("Track Explosions", "Detect TNT, Creeper hisses, and explosions", true));
                addSetting(new BooleanSetting("Track Projectiles", "Detect bows, crossbows, and arrows", true));
                addSetting(new BooleanSetting("Track Chests & Blocks", "Detect chests, doors, and pistons", true));
                addSetting(new BooleanSetting("Track Mobs", "Detect hostile mob sounds", true));
                addSetting(new BooleanSetting("Show Distance", "Display distance in blocks next to sound pings", true));
                addSetting(new BooleanSetting("Show Sound Name", "Display sound type label", true));
            }
        });

        register(new Module("Item ESP", "Highlights dropped items with 2D/3D boxes, Chams, tracer lines, and item stack labels.", Category.CHEATS) {
            {
                addSetting(new ModeSetting("Style", "Item ESP render style", "Box 2D", List.of("Box 2D", "Box 3D", "Chams", "Glowing")));
                addSetting(new BooleanSetting("Boxes", "Draw bounding boxes around dropped items", true));
                addSetting(new BooleanSetting("Tracers", "Draw tracer lines from crosshair to dropped items", true));
                addSetting(new BooleanSetting("Labels", "Show item names, stack counts, and distances", true));
                addSetting(new BooleanSetting("Show Item Icon", "Render the item icon next to the floating label", true));
                addSetting(new BooleanSetting("Use Client Colors", "Match box/tracer lines to Client Menu Color and fill to Client Menu Background", true));
                addSetting(new ColorModeSetting("Line Color", "Custom box outline and tracer line color when Use Client Colors is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new ColorModeSetting("Fill Color", "Custom box interior and label plate color when Use Client Colors is off", "Slate", EntityEsp.ESP_FILL_COLORS));
                addSetting(new NumberSetting("Range", "Max Item ESP range in blocks", 32.0, 4.0, 100.0, 1.0));
            }

            @Override
            public void onEnable() {
                if ("Glowing".equals(getStyle())) {
                    ItemEsp.applyGlow(mc, getRange(), true);
                }
            }

            @Override
            public void onDisable() {
                ItemEsp.applyGlow(mc, 100.0, false);
            }

            @Override
            public void onTick(Minecraft client) {
                ItemEsp.applyGlow(client, getRange(), "Glowing".equals(getStyle()));
            }

            private String getStyle() {
                Setting<?> s = getSetting("Style");
                return s instanceof ModeSetting ms ? ms.getValue() : "Box 2D";
            }

            private double getRange() {
                Setting<?> s = getSetting("Range");
                return s instanceof NumberSetting ns ? ns.getValue() : 32.0;
            }
        });

        register(new Module("Spawner Overlay", "Highlights Mob Spawners, Trial Spawners, and Vaults with 3D boxes, mob type labels, and a 16-block activation radius ring.", Category.WORLD) {
            {
                addSetting(new BooleanSetting("Highlight Box", "Draw a 3D box around spawners and vaults", true));
                addSetting(new BooleanSetting("Activation Radius (16m)", "Draw the 16-block player activation radius ring around mob spawners", true));
                addSetting(new BooleanSetting("Show Info Label", "Display mob type, Active/Standby status, and distance above spawners", true));
                addSetting(new BooleanSetting("Include Trial & Vaults", "Also highlight Trial Spawners and Trial Vaults", true));
                addSetting(new BooleanSetting("Tracers", "Draw tracer lines to nearby spawners", false));
                addSetting(new BooleanSetting("Use Client Color", "Match spawner box color to Client Menu Color", false));
                addSetting(new ColorModeSetting("Color", "Custom spawner highlight color when Use Client Color is off", "Gold", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new NumberSetting("Range", "Maximum scan distance in blocks", 48.0, 16.0, 96.0, 8.0));
                addSetting(new NumberSetting("Line Thickness", "3D line thickness in pixels", 1.5, 1.0, 4.0, 0.5));
            }

            @Override
            public void onDisable() {
                SpawnerOverlayRenderer.clear();
            }
        });

        register(new Module("Low Health Vignette", "Renders a smooth pulsing vignette around the screen edges when your health drops low.", Category.RENDER) {
            {
                addSetting(new NumberSetting("Health Threshold", "Trigger vignette when health is at or below this HP (20 HP = 10 hearts)", 8.0, 2.0, 16.0, 1.0));
                addSetting(new NumberSetting("Max Opacity %", "Maximum vignette edge intensity at critical health", 55.0, 15.0, 90.0, 5.0));
                addSetting(new NumberSetting("Pulse Speed", "Heartbeat pulse animation speed multiplier", 2.0, 0.5, 5.0, 0.5));
                addSetting(new BooleanSetting("Use Client Color", "Use Client Menu Color instead of custom vignette color", false));
                addSetting(new ColorModeSetting("Color", "Vignette color when Use Client Color is off", "Crimson", BlockOutlineState.OUTLINE_COLORS));
            }
        });

        register(new Module("Bed Defense", "Scans nearby beds and displays their surrounding Bedwars defense block layers and exposed status.", Category.SERVER) {
            {
                addSetting(new BooleanSetting("Highlight Bed", "Draw a 3D outline box around detected beds", true));
                addSetting(new BooleanSetting("Show Block Icons", "Render 3D item icons for each detected defense layer", true));
                addSetting(new BooleanSetting("Show Layer Names", "Display the text order of defense layers (e.g. End Stone → Wood → Wool)", true));
                addSetting(new BooleanSetting("Show Exposed Alert", "Show a warning when any side of the bed is uncovered", true));
                addSetting(new NumberSetting("Max Layers", "Maximum number of defense block shells to inspect around each bed", 3.0, 1.0, 4.0, 1.0));
                addSetting(new NumberSetting("Range", "Maximum bed scan distance in blocks", 48.0, 8.0, 96.0, 8.0));
            }

            @Override
            public void onDisable() {
                BedDefenseRenderer.clear();
            }
        });

        register(new Module("Fireball Alert", "Alerts you with on-screen banners, 3D tracers, and warning chimes when fireballs fly towards you.", Category.SERVER) {
            {
                addSetting(new BooleanSetting("Sound Alert", "Play a warning chime when an incoming fireball is detected", true));
                addSetting(new ModeSetting("Sound Type", "Audio sound effect for the warning chime",
                        "Bell", List.of("Bell", "Pling", "Ding", "Anvil", "Bass")));
                addSetting(new BooleanSetting("Screen Warning", "Display a high-visibility warning card on screen with distance & ETA", true));
                addSetting(new BooleanSetting("Direction Arrow", "Show directional pointers (◀ Left, ▶ Right, ▲ Ahead, ▼ Behind) showing where the fireball is coming from", true));
                addSetting(new BooleanSetting("World Box", "Draw a 3D glowing box around the fireball in the world", true));
                addSetting(new BooleanSetting("Tracer Line", "Draw a tracer line from screen center towards the incoming fireball", true));
                addSetting(new NumberSetting("Detection Range", "Maximum block distance to track fireballs", 60.0, 20.0, 100.0, 5.0));
                addSetting(new BooleanSetting("Direct Threat Only", "Only trigger alerts for fireballs moving towards your position", true));
                addSetting(new BooleanSetting("Toast Alert", "Show a slide-in corner toast notification upon detection", false));
            }

            @Override
            public void onDisable() {
                FireballAlertRenderer.clear();
            }
        });

        register(new Module("Base Alert", "Auto-detects your team's bed in Bedwars and alerts you when enemy players approach your base.", Category.SERVER) {
            {
                addSetting(new NumberSetting("Alert Radius", "Block radius around your bed to trigger base alerts", 25.0, 10.0, 50.0, 1.0));
                addSetting(new BooleanSetting("Ignore NPCs", "Ignore Hypixel Shopkeepers, Upgrades NPCs, and server Citizens bots", true));
                addSetting(new BooleanSetting("Sound Alert", "Play an alarm sound when an enemy enters your base", true));
                addSetting(new ModeSetting("Sound Type", "Alarm sound effect", "Anvil", List.of("Anvil", "Bell", "Pling", "Bass", "Ding")));
                addSetting(new BooleanSetting("Screen Warning", "Display a high-visibility warning card on screen with enemy info & distance", true));
                addSetting(new BooleanSetting("Show Held Item", "Show what weapon, tool, or TNT the enemy is holding", true));
                addSetting(new BooleanSetting("Tracer to Enemy", "Draw a 3D tracer line towards enemies near your bed", true));
                addSetting(new BooleanSetting("Highlight Enemy", "Render a 3D glowing highlight box around enemies near your bed", true));
                addSetting(new BooleanSetting("Perimeter Ring", "Render a 3D circle on the ground showing your bed defense radius", true));
                addSetting(new BooleanSetting("Bed Status Tag", "Display a floating status tag above your bed (Safe / Under Attack / Destroyed)", true));
                addSetting(new BooleanSetting("Toast Notification", "Show slide-in corner toast notification when an enemy enters your base", false));
                addSetting(new BooleanSetting("Auto-Detect Bed", "Automatically detect and lock onto your team's bed at match start", true));
            }

            @Override
            public void onDisable() {
                BaseAlertRenderer.clear();
            }
        });

        register(new Module("Team Health", "RPG-style party HUD showing teammates' skin avatars, live HP bars, distance, and damage alerts.", Category.SERVER) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match team widget accent color to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Widget accent color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Show Distance", "Display teammate distance in meters", true));
                addSetting(new BooleanSetting("Show Health Bar", "Display colored health bar for each teammate", true));
                addSetting(new BooleanSetting("Show Health Text", "Display numerical HP text overlay", true));
                addSetting(new BooleanSetting("Show Absorption", "Display golden absorption hearts from golden apples", true));
                addSetting(new BooleanSetting("Damage Flash", "Pulse red border when a teammate takes damage", true));
                addSetting(new BooleanSetting("Include Friends", "Automatically track Star Client friends as teammates", true));
                addSetting(new BooleanSetting("Show Self", "Include your own player in the team health list", false));
                addSetting(new NumberSetting("Max Teammates", "Maximum number of teammates to display", 4.0, 1.0, 8.0, 1.0));
            }
        });

        register(new Module("Low Blocks", "Monitors bridging blocks and alerts you with on-screen warnings and audio chimes when blocks run low.", Category.PLAYER) {
            {
                addSetting(new NumberSetting("Warning Threshold", "Block count to trigger low blocks warning", 16.0, 4.0, 64.0, 4.0));
                addSetting(new NumberSetting("Critical Threshold", "Block count to trigger critical warning", 4.0, 2.0, 16.0, 2.0));
                addSetting(new BooleanSetting("Sound Alert", "Play an audio chime when block count drops low", true));
                addSetting(new ModeSetting("Sound Type", "Alert sound effect", "Pling", List.of("Pling", "Ding", "Bass", "Bell", "Anvil")));
                addSetting(new BooleanSetting("Screen Badge", "Render floating warning pill badge on screen", true));
                addSetting(new BooleanSetting("Actionbar Alert", "Send urgent actionbar alert message", false));
                addSetting(new BooleanSetting("Only When Holding", "Only warn while holding a bridge block", true));
                addSetting(new NumberSetting("Sound Cooldown", "Minimum cooldown between repeated audio alerts", 3.0, 1.0, 10.0, 0.5));
            }

            @Override
            public void onDisable() {
                LowBlocksWarningRenderer.reset();
            }
        });

        register(new Module("TNT Blast Radius", "Renders glowing 3D blast radius spheres, ground danger rings, and fuse timers around primed TNT.", Category.SERVER) {
            {
                addSetting(new NumberSetting("Blast Radius", "Explosion damage radius in blocks", 4.0, 2.0, 8.0, 0.5));
                addSetting(new ModeSetting("Style", "Wireframe rendering style", "Both", List.of("Both", "Ground Ring", "3D Sphere")));
                addSetting(new BooleanSetting("Show Fuse Timer", "Display floating 3D fuse seconds tag above TNT", true));
                addSetting(new BooleanSetting("Danger Alert", "Pulse danger red when standing inside blast radius", true));
                addSetting(new NumberSetting("Line Thickness", "Wireframe line thickness in pixels", 1.8, 1.0, 4.0, 0.2));
                addSetting(new NumberSetting("Range", "Maximum detection range in blocks", 36.0, 8.0, 64.0, 4.0));
                addSetting(new BooleanSetting("Use Client Color", "Color wireframe using Client Menu Color", false));
            }
        });

        register(new Module("Bedwars Timers", "Tracks Diamond & Emerald generator spawn timers, upgrade events, and countdowns.", Category.SERVER) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match card accent color to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Card accent color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new ModeSetting("Display Mode", "Visual layout style", "Full Card", List.of("Full Card", "Compact")));
                addSetting(new BooleanSetting("Audio Chimes", "Play a subtle audio chime 3 seconds before resources spawn", true));
                addSetting(new ModeSetting("Sound Type", "Alert sound effect", "Pling", List.of("Pling", "Ding", "Bell", "Bass")));
                addSetting(new BooleanSetting("Show Progress Bar", "Display smooth visual fill progress bars", true));
                addSetting(new BooleanSetting("Show Tier Badges", "Display [I], [II], [III] tier indicators", true));
                addSetting(new BooleanSetting("Show Next Event", "Display next game stage countdown (e.g. Diamond II in 3:24)", true));
                addSetting(new BooleanSetting("Only In Bedwars", "Hide widget when not playing in a Bedwars match", false));
            }

            @Override
            public void onDisable() {
                BedwarsTimersRenderer.reset();
            }
        });

        register(new Module("Loot Feed",
                "RPG-style animated notification feed displaying items as you pick them up (+X) or drop/use them (-X).",
                Category.UI) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match card border accent to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Accent color when Use Client Color is off", "Sky Blue", LootFeedRenderer.ACCENT_COLORS));
                addSetting(new BooleanSetting("Show Pickups", "Show items gained or picked up (+X)", true));
                addSetting(new BooleanSetting("Show Drops / Used", "Show items dropped, placed, or consumed (-X)", true));
                addSetting(new BooleanSetting("Merge Stacks", "Combine consecutive pickups or drops of the same item into one updating row", true));
                addSetting(new BooleanSetting("Show Item Name", "Display item name next to the 3D icon and count", true));
                addSetting(new BooleanSetting("Show Rarity Color", "Color item names according to item rarity and enchantment state", true));
                addSetting(new NumberSetting("Max Entries", "Maximum number of rows visible at once", 5.0, 2.0, 10.0, 1.0));
                addSetting(new NumberSetting("Duration", "Seconds each row stays visible before fading out", 4.0, 1.5, 10.0, 0.5));
                addSetting(new ModeSetting("Animation", "Row entry and exit animation style", "Slide", List.of("Slide", "Fade", "None")));
            }

            @Override
            public void onEnable() {
                LootFeedRenderer.reset();
            }

            @Override
            public void onTick(Minecraft client) {
                LootFeedRenderer.onTick(client, this);
            }

            @Override
            public void onDisable() {
                LootFeedRenderer.reset();
            }
        });

        register(new Module("Tactical Ping",
                "Apex-style 3D tactical crosshair ping marker (press hotkey, Sneak+Key to clear) identifying enemies, TNT, beds, loot, and locations.",
                Category.WORLD, InputConstants.KEY_Z) {
            {
                addSetting(new NumberSetting("Duration (s)", "Seconds each tactical ping remains active", 15.0, 5.0, 60.0, 5.0));
                addSetting(new NumberSetting("Max Range", "Maximum crosshair raycast distance in blocks", 150.0, 30.0, 250.0, 10.0));
                addSetting(new NumberSetting("Max Pings", "Maximum simultaneous ping markers before oldest expires", 4.0, 1.0, 6.0, 1.0));
                addSetting(new BooleanSetting("Show Beam", "Render a vertical 3D beacon beam at pinged markers", true));
                addSetting(new BooleanSetting("Show Coordinates", "Display XYZ coordinates inside floating ping tags", false));
                addSetting(new BooleanSetting("Off-Screen Arrows", "Show screen-edge directional arrows for pings behind or outside your view", true));
                addSetting(new BooleanSetting("Sound Effect", "Play a crisp sonar ping sound on placement", true));
                addSetting(new ModeSetting("Chat Callout", "Optional chat message or clipboard callout when placing a ping",
                        "Off", List.of("Off", "Send Chat Message", "Copy to Clipboard")));
                addSetting(new BooleanSetting("Use Client Color", "Match standard location pings to Client Menu Color", false));
                addSetting(new ColorModeSetting("Color", "Location ping color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Clear All Pings", "Click to immediately clear all active tactical pings", false));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                TacticalPingRenderer.onKeyPress(client, this);
            }

            @Override
            public void onTick(Minecraft client) {
                TacticalPingRenderer.onTick(client, this);
            }

            @Override
            public void onDisable() {
                TacticalPingRenderer.clear();
            }
        });

        register(new Module("Bedwars Upgrades",
                "Draggable HUD widget tracking your team's purchased Bedwars Upgrades (Sharpness, Protection, Haste, Forge, Heal Pool) and active Trap queue.",
                Category.SERVER) {
            {
                addSetting(new BooleanSetting("Use Client Color", "Match widget accent color to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Widget accent color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new ModeSetting("Display Mode", "Visual HUD card style", "Full Card", List.of("Full Card", "Compact")));
                addSetting(new BooleanSetting("Trap Trigger Alert", "Flash urgent alert banner & border when an enemy sets off a trap", true));
                addSetting(new BooleanSetting("Alert Sound", "Play a sound chime when upgrades are bought or traps trigger", true));
                addSetting(new ModeSetting("Sound Type", "Audio chime sound effect for trap triggers", "Bell", List.of("Bell", "Pling", "Ding", "Anvil", "Bass")));
                addSetting(new BooleanSetting("Toast Notifications", "Show a slide-in corner toast alert when a trap is triggered", true));
                addSetting(new BooleanSetting("Hide Unpurchased", "Compactly hide upgrades not yet purchased in the current match", false));
                addSetting(new BooleanSetting("Only In Bedwars", "Hide widget outside Bedwars matches (always visible in HUD Editor)", false));
                addSetting(new BooleanSetting("Reset Tracker", "Click to reset tracked team upgrades and traps", false));
            }

            @Override
            public void onTick(Minecraft client) {
                BedwarsUpgradesRenderer.onTick(this);
            }

            @Override
            public void onDisable() {
                BedwarsUpgradesRenderer.reset();
            }
        });

        register(new Module("Now Playing",
                "Draggable Media HUD showing currently playing music (Spotify, YouTube Music, Apple Music, browser) with animated equalizer bars and Alt+P / Alt+←/→ media hotkeys.",
                Category.UI) {
            {
                MediaHudState.setModule(this);
                addSetting(new ModeSetting("Style", "Visual layout of the Now Playing widget", "Card", List.of("Card", "Compact")));
                addSetting(new BooleanSetting("Use Client Color", "Match accent color and visualizer to Client Menu Color", true));
                addSetting(new ColorModeSetting("Accent Color", "Accent color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Show Visualizer", "Display animated audio equalizer bars while music plays", true));
                addSetting(new BooleanSetting("Show Duration", "Display song elapsed/total duration counter (e.g. 0:37/1:20)", true));
                addSetting(new ModeSetting("Bar Mode", "Whether the bottom bar fills up with elapsed progress or drains with remaining time", "Progress", List.of("Progress", "Remaining")));
                addSetting(new BooleanSetting("Show Artist", "Display the track artist name alongside the title", true));
                addSetting(new BooleanSetting("Show Source App", "Display the media source app name (e.g. Spotify, Chrome)", true));
                addSetting(new BooleanSetting("Hide When Idle", "Hide the HUD widget automatically when no media is playing", false));
                addSetting(new BooleanSetting("Media Hotkeys", "Enable in-game Alt+P (Play/Pause) and Alt+Left/Right (Prev/Next) shortcuts", true));
            }

            @Override
            public void onTick(Minecraft client) {
                MediaHudState.onTick(client);
            }

            @Override
            public void onDisable() {
                MediaHudState.stopWorker();
            }
        });

        register(new Module("Bottleneck HUD",
                "Draggable live CPU/GPU bottleneck badge, 1% low FPS, active Frame-Time Governor action, and mini frametime sparkline.",
                Category.UI) {
            {
                addSetting(new ModeSetting("Style", "Compact single-line pill or full card with sparkline", "Card + Sparkline", List.of("Card + Sparkline", "Pill")));
                addSetting(new BooleanSetting("Show Sparkline", "Show live 64-frame frametime sparkline in Card mode", true));
                addSetting(new BooleanSetting("Show Governor Action", "Show which adaptive knob the Frame-Time Governor is adjusting", true));
                addSetting(new BooleanSetting("Show CPU/GPU Split", "Show live CPU vs GPU phase milliseconds", true));
                addSetting(new BooleanSetting("Use Client Color", "Match accent border to Client Menu Color", true));
            }
        });

        register(new Module("Keyword Alerts",
                "Highlights custom chat keywords, triggers a slide-in Toast notification, and plays a configurable sound chime whenever matching messages arrive.",
                Category.UI) {
            {
                KeywordAlertsState.setModule(this);
                addSetting(new KeywordAlertListSetting("Keywords", "Manage custom alert keywords, phrases, and player names"));
                addSetting(new BooleanSetting("Use Client Color", "Match highlight and toast accent to Client Menu Color", false));
                addSetting(new ColorModeSetting("Highlight Color", "Highlight color for matched keywords when Use Client Color is off", "Gold", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Bold Highlight", "Render matched keywords in bold text inside chat", true));
                addSetting(new BooleanSetting("Whole Word Only", "Only match whole words rather than partial substrings", true));
                addSetting(new BooleanSetting("Ignore Own Messages", "Do not alert on chat messages sent by yourself", true));
                addSetting(new BooleanSetting("Toast Alert", "Show a slide-in corner Toast notification on match", true));
                addSetting(new BooleanSetting("Sound Alert", "Play a chime sound when a keyword matches", true));
                addSetting(new ModeSetting("Sound Type", "Chime sound played when a keyword matches", "Pling",
                        List.of("Pling", "Bell", "Ding", "Level Up", "Bass")));
            }
        });

        register(new Module("Slot Lock",
                "Lock hotbar, inventory, armor, or offhand slots (press hotkey while hovering a slot or holding it in-game) so you never accidentally drop, move, or swap prized items.",
                Category.PLAYER, InputConstants.KEY_L) {
            {
                SlotLockState.setModule(this);
                addSetting(new BooleanSetting("Block Dropping (Q)", "Prevent dropping locked items with Q / Ctrl+Q in-world or inside containers", true));
                addSetting(new BooleanSetting("Block Moving & Swapping", "Prevent picking up, Shift-clicking, or hotbar-swapping locked slots inside containers", true));
                addSetting(new BooleanSetting("Block Offhand Swap (F)", "Prevent swapping a locked hotbar or offhand slot with F", true));
                addSetting(new BooleanSetting("Show on Hotbar", "Display a subtle pixel padlock icon on locked hotbar & offhand slots on the HUD", true));
                addSetting(new BooleanSetting("Show Slot Border", "Draw a crisp colored outline around locked slots", true));
                addSetting(new BooleanSetting("Use Client Color", "Match lock badge & border color to Client Menu Color", false));
                addSetting(new ColorModeSetting("Lock Color", "Lock badge & border color when Use Client Color is off", "Gold", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Sound Feedback", "Play subtle audio chimes when locking, unlocking, or blocking a drop", true));
                addSetting(new BooleanSetting("Clear All Locks", "Click to immediately unlock every currently locked slot", false));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                SlotLockState.onHeldHotbarKeyPress(client);
            }

            @Override
            public void onTick(Minecraft client) {
                SlotLockState.onTick(this);
            }
        });

        register(new Module("Sound Muffler",
                "Selectively mute or quiet annoying Minecraft sounds (Nether Portals, Rain, Villagers, Endermen, Minecarts, Pistons, etc.) plus a 1-click Recent Sounds custom filter.",
                Category.PLAYER) {
            {
                SoundMufflerState.setModule(this);
                addSetting(new NumberSetting("Muffle Volume (%)", "0% silences matched sounds completely; higher values lower them quietly", 0.0, 0.0, 50.0, 5.0));
                addSetting(new MutedSoundListSetting("Custom Sounds", "Manage custom sound ID filters & 1-click mute recently played sounds"));
                addSetting(new BooleanSetting("Nether Portals", "Muffle loud Nether portal ambient and travel sounds", true));
                addSetting(new BooleanSetting("Rain & Thunder", "Muffle rain loop and lightning thunder strikes", false));
                addSetting(new BooleanSetting("Villagers", "Muffle Villager and Wandering Trader grunts", false));
                addSetting(new BooleanSetting("Endermen", "Muffle Enderman stares, screams, and teleports", false));
                addSetting(new BooleanSetting("Minecarts", "Muffle rolling minecart rail noise", false));
                addSetting(new BooleanSetting("Pistons", "Muffle piston extend and retract clicks", false));
                addSetting(new BooleanSetting("Fire & Lava", "Muffle fire crackling, campfires, and lava popping", false));
                addSetting(new BooleanSetting("Elytra Wind", "Muffle continuous wind rush while gliding with Elytra", false));
                addSetting(new BooleanSetting("Water & Cave Ambient", "Muffle underwater ambience, bubble columns, and eerie cave noises", false));
                addSetting(new BooleanSetting("Farm Animals", "Muffle cows, sheep, pigs, chickens, horses, bees, cats, and wolves", false));
                addSetting(new BooleanSetting("Beacon & Conduit", "Muffle continuous beacon and conduit hums", false));
            }
        });

        register(new Module("Villager Trades",
                "Highlights Max-Level & Rare Enchanted Books (Mending, Protection IV, Sharpness V, etc.), adds a Trade Inspector side panel with emerald price ratings, and alerts on Librarian rolls.",
                Category.WORLD) {
            {
                VillagerTradeHighlighter.setModule(this);
                addSetting(new BooleanSetting("Highlight Trade Rows", "Draw glowing borders & star icons on notable offers inside the Villager trade list", true));
                addSetting(new BooleanSetting("Show Inspector Panel", "Show a glassmorphic Trade Inspector panel listing all enchanted trades & prices at a glance", true));
                addSetting(new BooleanSetting("Only Show When Enchanted", "Hide the Inspector panel automatically for non-enchanted villagers (e.g. Farmers)", true));
                addSetting(new BooleanSetting("Include Enchanted Gear", "Also inspect enchanted armor, tools, and weapons from Smiths and Fletchers", true));
                addSetting(new BooleanSetting("Show Price Ratings", "Show GREAT / FAIR / PRICY emerald cost ratings based on vanilla Librarian price ranges", true));
                addSetting(new BooleanSetting("Highlight Only Max Level", "Only highlight max-level or treasure enchantments (and curses)", false));
                addSetting(new BooleanSetting("Roll Alert Sound", "Play a celebratory chime when a Villager offers a Max-Level or Treasure book", true));
                addSetting(new BooleanSetting("Roll Alert Toast", "Push a slide-in corner Toast summarizing the best Librarian roll", true));
                addSetting(new BooleanSetting("Alert Only Great Prices", "Only fire roll alerts when the book also has a GREAT emerald price", false));
            }

            @Override
            public void onDisable() {
                VillagerTradeHighlighter.resetAlertState();
            }
        });

        register(new Module("Anvil Helper",
                "Shows each item's Anvil Uses / Prior Work Penalty (PWP), reveals exact XP costs past vanilla's 'Too Expensive!' (40+) limit, warns of conflicting enchantments, and alerts when swapping inputs saves XP.",
                Category.WORLD) {
            {
                AnvilHelperRenderer.setModule(this);
                addSetting(new BooleanSetting("Show Slot Use Badges", "Display compact anvil-use badges (e.g. 2/6) below the Anvil input slots", true));
                addSetting(new BooleanSetting("Show True Cost (40+)", "Reveal the real XP level cost when vanilla displays 'Too Expensive!'", true));
                addSetting(new BooleanSetting("Swap Order Optimizer", "Alert when swapping the left and right inputs reduces the XP level cost", true));
                addSetting(new BooleanSetting("Show Helper Panel", "Display the glassmorphic Anvil Helper panel beside the Anvil UI", true));
                addSetting(new BooleanSetting("Always Show Panel", "Show the Anvil Helper panel even before placing items in the Anvil", false));
            }
        });

        register(new Module("Color Formatting Bar",
                "Adds a sleek 1-click Minecraft color & text formatting bar (&/§ colors, Bold, Italic, Underline, Strike, Reset) to Sign Editors, Book & Quill, and Anvil Rename screens.",
                Category.UI) {
            {
                ColorFormattingBarWidget.setModule(this);
                addSetting(new ModeSetting("Code Prefix", "Default formatting prefix ('Auto' uses § in Books and & in Signs/Anvils)", "Auto",
                        List.of("Auto", "& (Servers)", "§ (Vanilla)")));
                addSetting(new BooleanSetting("Show on Signs", "Show the Color Formatting Bar above the Sign Editor screen", true));
                addSetting(new BooleanSetting("Show on Books", "Show the Color Formatting Bar on the Book & Quill screen", true));
                addSetting(new BooleanSetting("Show on Anvil", "Show the Color Formatting Bar above the Anvil rename screen", true));
            }
        });

        register(new Module("Crafting Calculator",
                "Bulk Crafting Material Calculator (press hotkey in-game or while hovering any item in an inventory) showing exact raw materials, stack counts, and live inventory comparison.",
                Category.PLAYER, InputConstants.KEY_O) {
            {
                CraftingCalculatorScreen.setModule(this);
                addSetting(new BooleanSetting("Open Calculator", "Click to open the Crafting Material Calculator immediately", false));
                addSetting(new BooleanSetting("Default Raw Breakdown", "Automatically expand crafted intermediates (like Planks/Chests) into raw materials when opening", false));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse() && client != null) {
                    client.gui.setScreen(new CraftingCalculatorScreen(client.gui.screen()));
                }
            }

            @Override
            public void onTick(Minecraft client) {
                CraftingCalculatorScreen.onTick(client, this);
            }
        });

        register(new Module("Brewing Guide",
                "Interactive glassmorphic Potion Brewing Guide inside the Brewing Stand UI with ingredient icons, live inventory ownership checks, and Redstone/Glowstone/Corrupt modifiers.",
                Category.WORLD) {
            {
                BrewingGuidePanel.setModule(this);
                addSetting(new BooleanSetting("Highlight Owned", "Highlight potion ingredients you already have in your inventory or Brewing Stand", true));
                addSetting(new BooleanSetting("Show Modifier Legend", "Show the bottom legend explaining Redstone (+Time), Glowstone (+II), Gunpowder, and Dragon's Breath", true));
            }
        });

        register(new Module("Furnace Helper",
                "Shows exact stack smelt time remaining, burn progress, fuel requirements (Coal, Blaze Rods, Kelp, Lava), and Fuel Waste Warnings in Furnaces, Blast Furnaces, and Smokers.",
                Category.WORLD) {
            {
                FurnaceHelperRenderer.setModule(this);
                addSetting(new BooleanSetting("Fuel Waste Warning", "Warn when high-value fuel (Lava, Coal Blocks, Kelp, Coal) would waste burn capacity on a small input stack", true));
                addSetting(new BooleanSetting("Always Show Panel", "Display the Furnace Helper panel even when the furnace is empty and idle", false));
            }
        });

        register(new Module("Enchant & Grindstone",
                "Counts active Bookshelves (0-15) & detects torch/carpet obstructions at Enchanting Tables, and previews exact XP orb/level returns & Treasure Enchant warnings at Grindstones.",
                Category.WORLD) {
            {
                EnchantGrindstoneHelper.setModule(this);
                addSetting(new BooleanSetting("Enchanting Table Helper", "Show Bookshelf Power (0-15) and obstructed-gap warnings beside the Enchanting Table UI", true));
                addSetting(new BooleanSetting("Grindstone Helper", "Preview exact XP orb/level returns and warnings beside the Grindstone UI", true));
                addSetting(new BooleanSetting("Treasure Enchant Warning", "Warn before disenchanting rare treasure enchantments like Mending, Soul Speed, Swift Sneak, or Wind Burst", true));
            }
        });

        register(new Module("Beacon Helper",
                "Displays Beacon Pyramid Tier (0-4), exact blocks needed for the next tier, and active effects in Beacon UI, plus glowing 3D Beacon coverage boundaries in the world.",
                Category.WORLD) {
            {
                BeaconHelperRenderer.setModule(this);
                addSetting(new BooleanSetting("Show Beacon UI Panel", "Display the glassmorphic Pyramid & Range helper panel beside the Beacon UI", true));
                addSetting(new BooleanSetting("Show 3D Range Box", "Render glowing 3D coverage boundaries (±20m to ±50m) around nearby Beacons", true));
                addSetting(new BooleanSetting("Show Beacon Label", "Display floating Beacon tier, range, and Inside/Outside badges above Beacons", true));
                addSetting(new NumberSetting("Scan Range", "Maximum distance in blocks to scan for Beacons", 96.0, 24.0, 160.0, 8.0));
                addSetting(new BooleanSetting("Use Client Color", "Match 3D Beacon boundary lines to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "3D Beacon boundary color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new NumberSetting("Line Thickness", "3D boundary line thickness in pixels", 1.5, 1.0, 4.0, 0.5));
            }

            @Override
            public void onDisable() {
                BeaconHelperRenderer.clear();
            }
        });

        register(new Module("Redstone Inspector",
                "Clean crosshair HUD badge showing exact Redstone signal strength (0-15), Repeater delay/lock, Comparator mode, Note Block pitch & instrument, and Composter/Cauldron/Cake/Beehive/Anchor levels.",
                Category.WORLD) {
            {
                RedstoneInspectorRenderer.setModule(this);
                addSetting(new ModeSetting("Position", "Screen position for the Redstone Inspector badge", "Below Crosshair",
                        List.of("Below Crosshair", "Top Center")));
                addSetting(new BooleanSetting("Show Signal Bar", "Display a 15-segment color-coded Redstone signal strength bar", true));
                addSetting(new BooleanSetting("Show Note Pitch", "Display exact musical note pitch (F#3 - F#5) alongside Note Block numbers", true));
                addSetting(new BooleanSetting("Show Containers & Misc", "Also inspect Composter, Cauldron, Cake, Beehive, Respawn Anchor, Chiseled Bookshelf, End Portal Frame, Jukebox, and Lectern", true));
            }
        });

        register(new Module("World Map",
                "Fullscreen zoomable & pannable interactive World Map (Hotkey: M) that caches explored terrain per world/dimension, displays Waypoints & players, shows biome & coords under cursor, and supports right-click Waypoint creation.",
                Category.WORLD, InputConstants.KEY_M) {
            {
                WorldMapManager.setModule(this);
                addSetting(new BooleanSetting("Open World Map", "Click to open the Fullscreen Interactive World Map immediately", false));
                addSetting(new BooleanSetting("Show Waypoints", "Render saved Waypoints (including 8:1 Nether sync) on the World Map", true));
                addSetting(new BooleanSetting("Show Players", "Display other loaded players and friends on the World Map", true));
                addSetting(new BooleanSetting("Show Chunk Grid", "Overlay subtle 16x16 chunk boundaries across explored terrain (toggleable with G)", false));
                addSetting(new BooleanSetting("Show Coordinates & Biome", "Show live cursor coordinates, biome, distance, and Nether/Overworld conversion bar", true));
                addSetting(new BooleanSetting("Save Explored Map", "Persist explored chunks to disk per world/server and dimension", true));
                addSetting(new BooleanSetting("Clear Map Cache", "Click to clear cached terrain for the current world and dimension", false));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse() && client != null && client.level != null && client.player != null) {
                    WorldMapManager.scanLoadedNow(client);
                    client.gui.setScreen(new WorldMapScreen(null));
                }
            }
        });

        register(new Module("Gear Comparison",
                "Displays a sleek side-by-side comparison card next to tooltips when hovering armor, weapons, or tools — highlighting green/red Damage, DPS, Armor, Toughness, Mining Speed, Durability, and Enchantment diffs against your equipped gear.",
                Category.UI) {
            {
                GearComparisonRenderer.setModule(this);
                addSetting(new ModeSetting("Display Mode", "Show comparison automatically or only while holding a key", "Always",
                        List.of("Always", "Hold Key")));
                addSetting(new ModeSetting("Compare Key", "Modifier key required when Display Mode is set to Hold Key", "Shift",
                        List.of("Shift", "Ctrl", "Alt")));
                addSetting(new BooleanSetting("Compare Armor", "Compare hovered Helmets, Chestplates, Leggings, Boots, and Elytras against equipped armor", true));
                addSetting(new BooleanSetting("Compare Weapons & Tools", "Compare hovered Swords, Axes, Pickaxes, Shovels, Hoes, Bows, Maces, and Shields", true));
                addSetting(new BooleanSetting("Smart Hotbar Match", "Compare tools/weapons against the matching tool in your hotbar when not holding one in your main hand", true));
                addSetting(new BooleanSetting("Show Enchantment Diffs", "Highlight gained, upgraded, downgraded, and lost enchantments", true));
                addSetting(new BooleanSetting("Show Durability Diff", "Compare remaining durability points", true));
                addSetting(new BooleanSetting("Include Enchant Bonuses", "Factor Sharpness damage and Efficiency mining speed into comparison stats", true));
            }
        });

        register(new Module("Storage Finder",
                "Automatically indexes opened Chests, Double Chests, Barrels, Shulker Boxes (including nested Shulker items), Hoppers, and Dispensers — press X to search any item, enchant, or potion and highlight matching containers in 3D.",
                Category.WORLD, InputConstants.KEY_X) {
            {
                StorageFinderManager.setModule(this);
                addSetting(new BooleanSetting("Open Storage Finder", "Click to open the Base Storage Search overlay immediately", false));
                addSetting(new BooleanSetting("Clear Active Highlight", "Click to immediately clear active 3D container highlights", false));
                addSetting(new BooleanSetting("Index Nested Shulkers", "Also index items stored inside Shulker Boxes placed inside chests or barrels", true));
                addSetting(new BooleanSetting("Show 3D Boxes", "Draw pulsing 3D outline boxes around matching containers through walls", true));
                addSetting(new BooleanSetting("Show Labels", "Display floating item count and distance badges above matching containers", true));
                addSetting(new BooleanSetting("Tracers", "Draw tracer lines from crosshair to matching containers", false));
                addSetting(new NumberSetting("Highlight Duration (s)", "Seconds to keep 3D highlights visible (0 = stay until manually cleared)", 90.0, 0.0, 300.0, 15.0));
                addSetting(new BooleanSetting("Auto-Clear When Opened", "Automatically clear active highlights once you open a matching container", false));
                addSetting(new NumberSetting("Max Range", "Maximum block distance to render 3D highlights", 128.0, 16.0, 256.0, 16.0));
                addSetting(new BooleanSetting("Use Client Color", "Match 3D box and tracer color to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "3D highlight color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new NumberSetting("Line Thickness", "3D outline thickness in pixels", 2.0, 1.0, 4.0, 0.5));
                addSetting(new BooleanSetting("Clear Storage Cache", "Click to clear all indexed containers for the current world and dimension", false));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse() && client != null && client.level != null && client.player != null) {
                    client.gui.setScreen(new StorageFinderScreen(null));
                }
            }

            @Override
            public void onDisable() {
                StorageFinderManager.clearActiveHighlight();
            }
        });

        register(new Module("Death History",
                "Persistent per-world timeline logging every death — killer/cause, coordinates, dimension, lost XP, and a full visual snapshot of dropped armor & inventory items with 1-click Waypoint restore (Hotkey: ]).",
                Category.PLAYER, InputConstants.KEY_RBRACKET) {
            {
                DeathHistoryManager.setModule(this);
                addSetting(new BooleanSetting("Open Death History", "Click to open the Death History & Loot Log immediately", false));
                addSetting(new BooleanSetting("Record Dropped Loot", "Snapshot your carried armor, offhand, and inventory stacks on every death", true));
                addSetting(new NumberSetting("Max Saved Deaths", "Maximum number of death records kept in history", 50.0, 10.0, 200.0, 10.0));
                addSetting(new BooleanSetting("Clear History", "Click to delete all saved death history entries", false));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse() && client != null) {
                    client.gui.setScreen(new DeathHistoryScreen(client.gui.screen()));
                }
            }
        });

        register(new Module("Sign Templates",
                "Adds Copy, Paste, Save, Templates, and Clear controls to the Sign Editor plus a quick-copy hotkey ([) when aiming at any placed Sign (front or back).",
                Category.WORLD, InputConstants.KEY_LBRACKET) {
            {
                SignTemplatesManager.setModule(this);
                addSetting(new BooleanSetting("Show Sign Editor Bar", "Display the glassmorphic Copy/Paste/Templates toolbar inside the Sign Editor", true));
                addSetting(new BooleanSetting("Sync OS Clipboard", "Also copy sign text to your Windows clipboard when copying a sign", true));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse() && client != null) {
                    SignTemplatesManager.copyLookedAtSign(client);
                }
            }
        });

        register(new Module("Lag Inspector",
                "Pinpoints FPS killers in your base or server lobby by breaking down loaded Entities, Block Entities, and Hottest Chunks with 1-click 3D hotspot highlighting (Hotkey: ;).",
                Category.WORLD, InputConstants.KEY_SEMICOLON) {
            {
                LagInspectorManager.setModule(this);
                addSetting(new BooleanSetting("Open Lag Inspector", "Click to scan and open the Lag & Entity Hotspot Inspector immediately", false));
                addSetting(new BooleanSetting("Clear 3D Highlight", "Click to immediately clear active 3D hotspot highlights", false));
                addSetting(new NumberSetting("Scan Range", "Radius in blocks around the player to inspect", 96.0, 32.0, 256.0, 16.0));
                addSetting(new NumberSetting("Top Highlighted Chunks", "Number of hottest chunks highlighted when using Top Chunks 3D mode", 5.0, 1.0, 15.0, 1.0));
                addSetting(new NumberSetting("Line Thickness", "3D hotspot wireframe line thickness in pixels", 1.8, 1.0, 4.0, 0.2));
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse() && client != null && client.level != null && client.player != null) {
                    LagInspectorManager.scanNow(client);
                    client.gui.setScreen(new LagInspectorScreen(null));
                }
            }

            @Override
            public void onDisable() {
                LagInspectorManager.clearHighlight();
            }
        });

        register(new Module("Loom Designer",
                "Interactive glassmorphic Banner Designer & Pattern Guide beside Minecraft's Loom UI with 3D banner previews, 10 built-in designs, 1-click Save Banner, live step tracking, Dye checks, and 1-click Auto-Select Pattern.",
                Category.WORLD) {
            {
                LoomDesignerManager.setModule(this);
                addSetting(new BooleanSetting("Check Inventory Dyes", "Show live inventory availability badges for required banners, dyes, and pattern items", true));
                addSetting(new BooleanSetting("Auto-Select Pattern", "Click any recipe step to automatically select that exact pattern inside the Loom", true));
            }
        });

        register(new Module("Mount Inspector",
                "Shows exact Speed (b/s), Jump Height (blocks), Max Health, Chest Slots, Armor, and a 0-100% quality tier rating for Horses, Donkeys, Mules, Camels, Llamas, Happy Ghasts, Wolves, Cats, and Parrots on the HUD, mount inventory screen, and herd highlight badges.",
                Category.WORLD) {
            {
                MountInspectorState.setModule(this);
                addSetting(new BooleanSetting("Show HUD Overlay", "Display the glassmorphic stat card when aiming at a mount or pet", true));
                addSetting(new ModeSetting("HUD Position", "Screen anchor for the Mount Inspector HUD card", "Top Center",
                        List.of("Top Center", "Crosshair Right", "Bottom Left", "Bottom Right")));
                addSetting(new NumberSetting("Inspect Range", "Maximum distance in blocks to inspect a mount or pet under your crosshair", 12.0, 4.0, 24.0, 1.0));
                addSetting(new BooleanSetting("Show While Riding", "Show your current mount's stats while riding it", true));
                addSetting(new BooleanSetting("Show Inventory Panel", "Render the detailed stat & vanilla range panel beside Horse/Llama/Camel inventories", true));
                addSetting(new BooleanSetting("Inspect Pets", "Also inspect Wolves, Cats, and Parrots (Health, Owner, Collar, Armor, Sitting/Following)", true));
                addSetting(new BooleanSetting("Highlight Best in Herd", "Float a gold ★ BEST badge above the highest-rated mount when 2+ mounts are nearby", true));
                addSetting(new BooleanSetting("Show All Herd Tiers", "Also display compact tier badges above all other nearby mounts", false));
                addSetting(new NumberSetting("Herd Highlight Range", "Radius in blocks to scan nearby mounts for the Best Herd highlight", 24.0, 8.0, 48.0, 4.0));
                addSetting(new BooleanSetting("Use Client Color", "Match overlay border, stat bars, and highlight color to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Overlay border, stat bars, and highlight color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                MountInspectorState.bindSettings();
            }
        });

        register(new Module("Mob Cap & Spheres",
                "Displays live nearby Hostile/Passive/Water/Ambient mob counts against Minecraft's mob caps (70/10/25/15) and draws 3D 24m no-spawn, 32m random-despawn, and 128m instant-despawn spheres around you or a pinned AFK spot (press ' to pin/unpin).",
                Category.WORLD, InputConstants.KEY_APOSTROPHE) {
            {
                MobCapState.setModule(this);
                addSetting(new BooleanSetting("Show Mob Cap HUD", "Display the live local mob cap progress card on your HUD", true));
                addSetting(new ModeSetting("HUD Position", "Screen anchor for the Mob Cap HUD card", "Top Right",
                        List.of("Top Right", "Top Left", "Bottom Right", "Bottom Left")));
                addSetting(new BooleanSetting("Show All Categories", "Show Passive, Water, and Ambient mob caps alongside Hostile", true));
                addSetting(new BooleanSetting("Exclude Named & Riding", "Exclude nametagged, passenger, and persistent mobs from local mob cap counts", true));

                addSetting(new BooleanSetting("Show 3D Spheres", "Render 3D spawn and despawn spheres around the active center", true));
                addSetting(new ModeSetting("Sphere Style", "Geometry style for the 3D spheres", "Rings",
                        List.of("Rings", "Full Wireframe", "Equatorial Only")));
                addSetting(new BooleanSetting("Show 24m No-Spawn", "Render the 24-block minimum spawn distance sphere", true));
                addSetting(new BooleanSetting("Show 32m Despawn Ring", "Render the 32-block wander and random-despawn ring", true));
                addSetting(new BooleanSetting("Show 128m Instant Despawn", "Render the 128-block instant despawn sphere", true));
                addSetting(new BooleanSetting("Show 3D Labels", "Float distance labels along the sphere rims ahead of your camera", true));
                addSetting(new NumberSetting("Line Thickness", "3D sphere wireframe thickness in pixels", 1.5, 1.0, 4.0, 0.5));

                addSetting(new BooleanSetting("Use Client Color", "Match HUD accent, borders, and pinned marker to Client Menu Color", true));
                addSetting(new ColorModeSetting("Color", "Overlay accent color when Use Client Color is off", "Sky Blue", BlockOutlineState.OUTLINE_COLORS));
                addSetting(new BooleanSetting("Distinct Sphere Colors", "Color 24m Green, 32m Amber, and 128m Red (turn off to tint all spheres with your chosen Color)", true));

                addSetting(new BooleanSetting("Pin Current Position", "Click to pin the sphere center at your current AFK position", false));
                addSetting(new BooleanSetting("Clear Pinned Spot", "Click to unpin the AFK center so spheres follow you again", false));
                MobCapState.bindSettings();
            }

            @Override
            public boolean isKeyBindToggleable() {
                return false;
            }

            @Override
            public void onKeyPress(Minecraft client) {
                if (this.isEnabled() && this.canUse()) {
                    MobCapState.togglePinAtPlayer(client);
                }
            }

            @Override
            public void onDisable() {
                MobCapState.clearPin(null, false);
            }
        });
    }

    private void register(Module module) {
        module.markDefaultEnabled(module.isEnabled());
        modules.add(module);
        if (module.getName() != null) {
            modulesByExactName.put(module.getName(), module);
            modulesByName.put(module.getName().toLowerCase(Locale.ROOT), module);
        }
        activeModulesDirty = true;
        enabledTickListDirty = true;
        keyBindModulesDirty = true;
    }

    public List<Module> getModules() {
        return modules;
    }

    public List<Module> getSortedActiveModules() {
        if (activeModulesDirty) {
            cachedSortedActiveModules = modules.stream()
                    .filter(Module::isEnabled)
                    .sorted(Comparator.comparing(m -> m.getName().toLowerCase(Locale.ROOT)))
                    .toList();
            activeModulesDirty = false;
        }
        return cachedSortedActiveModules;
    }

    public List<Module> getModulesByCategory(Category category) {
        return modules.stream().filter(m -> m.getCategory() == category).collect(Collectors.toList());
    }

    public Module getModuleByName(String name) {
        if (name == null) {
            return null;
        }
        Module exact = modulesByExactName.get(name);
        if (exact != null) {
            return exact;
        }
        Module cached = modulesByName.get(name.toLowerCase(Locale.ROOT));
        if (cached != null) {
            return cached;
        }
        for (int i = 0, len = modules.size(); i < len; i++) {
            Module m = modules.get(i);
            if (m.getName().equalsIgnoreCase(name)) {
                return m;
            }
        }
        return null;
    }

    private Module[] getEnabledTickModules() {
        if (enabledTickListDirty) {
            List<Module> active = new ArrayList<>();
            for (int i = 0, len = modules.size(); i < len; i++) {
                Module m = modules.get(i);
                if (m.isEnabled()) {
                    active.add(m);
                }
            }
            cachedEnabledModules = active.toArray(new Module[0]);
            enabledTickListDirty = false;
        }
        return cachedEnabledModules;
    }

    private void rebuildKeyBindCachesIfDirty() {
        if (!keyBindModulesDirty) return;
        List<Module> bound = new ArrayList<>();
        List<Module> hold = new ArrayList<>();
        for (int i = 0, len = modules.size(); i < len; i++) {
            Module m = modules.get(i);
            if (m.getKeyBind() != InputCompat.KEY_UNKNOWN || m.isHoldKey()) {
                bound.add(m);
            }
            if (m.isHoldKey()) {
                hold.add(m);
            }
        }
        cachedBoundKeyModules = bound.toArray(new Module[0]);
        cachedHoldModules = hold.toArray(new Module[0]);
        keyBindModulesDirty = false;
    }

    public void onTick(Minecraft client) {
        long startNs = System.nanoTime();
        CombatStatsTracker.updateOnTick(client.player);
        Module[] active = getEnabledTickModules();
        for (int i = 0; i < active.length; i++) {
            Module module = active[i];
            if (!module.isEnabled()) continue;
            if (!module.canUse()) {
                module.setEnabled(false);
                continue;
            }
            module.onTick(client);
        }
        ClientProfiler.recordModuleTickNs(System.nanoTime() - startNs);
    }

    public void handleKeybinds(Minecraft client) {
        rebuildKeyBindCachesIfDirty();
        Module[] bound = cachedBoundKeyModules;
        for (int i = 0; i < bound.length; i++) {
            Module module = bound[i];
            if (!module.canUse()) {
                if (module.isEnabled()) {
                    module.setEnabled(false);
                }
                module.setKeyDownLastTick(false);
                continue;
            }
            int key = module.getKeyBind();
            boolean down = false;
            if (key != InputCompat.KEY_UNKNOWN) {
                down = InputCompat.isKeyDown(client.getWindow(), key);
            }
            boolean pressed = down && !module.isKeyDownLastTick();
            if (module.isHoldKey()) {
                module.setEnabled(down);
            } else if (pressed && module.isKeyBindToggleable()) {
                boolean wasEnabled = module.isEnabled();
                module.toggle();
                if (module.isEnabled() != wasEnabled) {
                    ToastNotificationManager.pushModuleToggle(module);
                }
            } else if (pressed) {
                // Action modules decide for themselves whether they can run, so a disabled one
                // gets the chance to tell the user instead of silently eating the keypress.
                module.onKeyPress(client);
            }
            module.setKeyDownLastTick(down);
        }
        QuickCommandsState.handleKeybinds(client);
        if (StarClient.getInstance() != null && StarClient.getInstance().getProfileManager() != null) {
            StarClient.getInstance().getProfileManager().handleHotkeys(client);
        }
    }

    public void releaseHoldModules() {
        rebuildKeyBindCachesIfDirty();
        Module[] holds = cachedHoldModules;
        for (int i = 0; i < holds.length; i++) {
            Module module = holds[i];
            if (module.isHoldKey() && module.isEnabled()) {
                module.setEnabled(false);
            }
        }
    }
}

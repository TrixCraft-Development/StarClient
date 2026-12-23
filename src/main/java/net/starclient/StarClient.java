package net.starclient;

import net.starclient.util.InputCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.starclient.account.AccountManager;
import net.starclient.config.ClientProfile;
import net.starclient.config.ConfigManager;
import net.starclient.config.ProfileManager;
import net.starclient.cosmetics.CosmeticAuraManager;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.cosmetics.PresetCosmetics;
import net.starclient.gui.ClickGuiScreen;
import net.starclient.gui.HudEditorScreen;
import net.starclient.gui.HudLayout;
import net.starclient.gui.HudOverlay;
import net.starclient.mod.FabricModManager;
import net.starclient.module.ModuleManager;
import net.starclient.rank.RankManager;
import net.starclient.stats.ClientStatsManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class StarClient implements ClientModInitializer {
    public static final String MOD_ID = "starclient";
    public static final String CLIENT_NAME = "Star Client";
    public static final String CONFIG_FOLDER = "config/starclient";
    public static final String MOD_VERSION = getModVersion();
    public static final String CLIENT_VERSION = "v" + MOD_VERSION;
    public static final String MC_VERSION = Minecraft.getInstance().getLaunchedVersion();
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static StarClient instance;
    private RankManager rankManager;
    private AccountManager accountManager;
    private ModuleManager moduleManager;
    private ConfigManager configManager;
    private ProfileManager profileManager;
    private CosmeticManager cosmeticManager;
    private FabricModManager modManager;
    private HudLayout hudLayout;
    private ClientSettings clientSettings;
    private KeyMapping clickGuiKeyBind;
    private KeyMapping stutterShieldKeyBind;
    private KeyMapping emoteWheelKeyBind;
    private KeyMapping hideAllHudsKeyBind;
    private KeyMapping chatPeekKeyBind;
    private volatile boolean configLoaded;
    private boolean clickGuiKeyHeld;

    @Override
    public void onInitializeClient() {
        long initStartNs = System.nanoTime();
        instance = this;
        LOGGER.info("Initializing Star Client {} for Minecraft {}...", CLIENT_VERSION, MC_VERSION);

        // Initialize Managers
        boolean deferIo = StartupOptimizer.isDeferNonEssentialClientInit();
        this.rankManager = new RankManager(deferIo);
        this.accountManager = new AccountManager(deferIo);
        this.moduleManager = new ModuleManager();
        this.profileManager = new ProfileManager();
        this.configManager = new ConfigManager();
        this.cosmeticManager = new CosmeticManager();
        this.modManager = new FabricModManager();
        this.hudLayout = new HudLayout();
        this.clientSettings = new ClientSettings();

        if (deferIo) {
            StartupOptimizer.markAsyncManagersStart();
            StartupOptimizer.submitBackgroundTask("async-managers-init", () -> {
                try {
                    this.rankManager.ensureLoaded();
                    this.accountManager.ensureLoaded();
                    net.starclient.cosmetics.CosmeticEconomyManager.getInstance().init();
                    ClientStatsManager.getInstance().init();
                    net.starclient.pass.StarPassManager.getInstance().init();
                    net.starclient.cosmetics.PresetCosmetics.exportDefaultTexturesIfMissing();
                } finally {
                    StartupOptimizer.markAsyncManagersDone();
                }
            });
            StartupOptimizer.scheduleDeferredGuiPreload();
        } else {
            net.starclient.cosmetics.CosmeticEconomyManager.getInstance().init();
            net.starclient.cosmetics.PresetCosmetics.exportDefaultTexturesIfMissing();
            ClientStatsManager.getInstance().init();
            net.starclient.pass.StarPassManager.getInstance().init();
            try {
                Class.forName(net.starclient.gui.StatsViewRenderer.class.getName());
                Class.forName(net.starclient.gui.StatsViewRenderer.StatSection.class.getName());
                Class.forName(net.starclient.gui.StatsViewRenderer.StatCard.class.getName());
                Class.forName(net.starclient.gui.StatsViewRenderer.ModalStat.class.getName());
                Class.forName(net.starclient.gui.StatsViewRenderer.StatsTab.class.getName());
                Class.forName(net.starclient.gui.ProfilesViewRenderer.class.getName());
                Class.forName(net.starclient.gui.ProfilesViewRenderer.FocusedInput.class.getName());
                Class.forName(ClientProfile.class.getName());
                Class.forName(ProfileManager.class.getName());
                Class.forName(ProfileManager.SavedServerInfo.class.getName());
                Class.forName(net.starclient.gui.CosmeticsScreen.class.getName());
                Class.forName(net.starclient.gui.ClickGuiScreen.class.getName());
            } catch (Throwable t) {
                LOGGER.warn("Failed to eagerly preload GUI classes", t);
            }
        }

        // Register ClickGUI & Micro-Stutter Shield Keybinds
        KeyMapping.Category generalCategory = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "general"));
        this.clickGuiKeyBind = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.starclient.clickgui",
                InputCompat.keyboardType(),
                InputConstants.KEY_RSHIFT,
                generalCategory
        ));
        this.stutterShieldKeyBind = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.starclient.stutter_shield",
                InputCompat.keyboardType(),
                InputConstants.UNKNOWN.getValue(),
                generalCategory
        ));
        this.emoteWheelKeyBind = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.starclient.emote_wheel",
                InputCompat.keyboardType(),
                InputConstants.KEY_B,
                generalCategory
        ));
        this.hideAllHudsKeyBind = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.starclient.hide_all_huds",
                InputCompat.keyboardType(),
                InputConstants.UNKNOWN.getValue(),
                generalCategory
        ));
        this.chatPeekKeyBind = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.starclient.chat_peek",
                InputCompat.keyboardType(),
                InputConstants.UNKNOWN.getValue(),
                generalCategory
        ));

        // Save configuration on game shutdown
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            net.starclient.module.AsyncWorldSaveManager.waitForAllSaves();
            net.starclient.module.DistantHorizonsBridge.restore();
            DiscordRpcManager.shutdown();
            net.starclient.network.StarBackendClient.shutdown();
            net.starclient.module.WorldMapManager.saveAllDirtySync();
            net.starclient.module.StorageFinderManager.saveSync();
            net.starclient.module.DeathHistoryManager.saveSync();
            net.starclient.module.SignTemplatesManager.saveSync();
            net.starclient.module.LoomDesignerManager.saveSync();
            net.starclient.module.ServerMetadataManager.saveSync();
            net.starclient.module.WorldMetadataManager.saveSync();
            net.starclient.cosmetics.CosmeticEconomyManager.getInstance().save();
            net.starclient.pass.StarPassManager.getInstance().save();
            if (this.configLoaded) {
                this.configManager.saveConfig();
                net.starclient.friend.FriendManager.save();
            } else {
                LOGGER.warn("Skipping config save on shutdown because configuration was not loaded yet.");
            }
        }));

        // Scan installed mods in .minecraft/mods (deferred post-window when enabled)
        if (deferIo) {
            StartupOptimizer.registerPostWindowTask(() -> this.modManager.scanInstalledMods());
        } else {
            this.modManager.scanInstalledMods();
        }

        // Register Client Tick Callback (config loaded on first tick when Minecraft is fully ready)
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ensureConfigLoaded();
            net.starclient.module.ScannerBudget.beginTick();
            DiscordRpcManager.onClientTick(client);
            ClientStatsManager.getInstance().onTick(client);
            net.starclient.social.StarSocialClient.getInstance().tick(client);
            while (this.emoteWheelKeyBind != null && this.emoteWheelKeyBind.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new net.starclient.gui.EmoteWheelScreen(null));
                }
            }
            while (this.hideAllHudsKeyBind != null && this.hideAllHudsKeyBind.consumeClick()) {
                boolean hidden = HudLayout.toggleAllHudsHidden();
                net.starclient.gui.ToastNotificationManager.pushToast("hud_vis",
                        hidden ? "HUDs Hidden" : "HUDs Visible",
                        "Press Hide All HUDs keybind to toggle", "HUD",
                        hidden ? 0xFFF59E0B : 0xFF34D399);
            }
            net.starclient.cosmetics.CosmeticEconomyManager.getInstance().onClientTick(client);
            net.starclient.pass.StarPassManager.getInstance().onClientTick();
            net.starclient.network.StarBackendClient.onClientTick(client);
            net.starclient.module.AutoRespawnReconnectState.onClientTick(client);
            net.starclient.module.PerformanceState.onClientTick(client);
            net.starclient.friend.FriendManager.onClientTick(client);
            net.starclient.module.StopwatchTimerState.onClientTick(client);
            boolean inGame = client.player != null && client.level != null;
            if (inGame) {
                net.starclient.module.ServerSessionTracker.sampleClientTick(client);
                net.starclient.module.WaypointsState.onClientTick(client);
                net.starclient.module.WorldMapManager.onClientTick(client);
                net.starclient.module.StorageFinderManager.onClientTick(client);
                net.starclient.module.DeathHistoryManager.onClientTick(client);
                net.starclient.module.LagInspectorManager.onClientTick(client);
                net.starclient.module.MobCapState.onClientTick(client);
                net.starclient.module.WorldEngineState.onClientTick(client);
                net.starclient.module.ResolutionScaleState.onClientTick(client);
                net.starclient.module.AutoGgState.onClientTick(client);
                net.starclient.module.SoundRadarState.onClientTick(client);
                net.starclient.module.PotionAlertsState.onClientTick(client);
                if (client.gui.screen() == null) {
                    this.moduleManager.handleKeybinds(client);
                } else {
                    this.moduleManager.releaseHoldModules();
                }
                this.moduleManager.onTick(client);
                long cosStartNs = System.nanoTime();
                net.starclient.cosmetics.CosmeticAuraManager.tick(client);
                net.starclient.cosmetics.PetCompanionManager.onClientTick(client);
                net.starclient.module.ClientProfiler.recordCosmeticsNs(System.nanoTime() - cosStartNs);
            } else {
                this.moduleManager.releaseHoldModules();
                net.starclient.cosmetics.CosmeticAuraManager.reset();
                net.starclient.cosmetics.PetCompanionManager.reset();
            }
            long cosAnimStartNs = System.nanoTime();
            PresetCosmetics.tickAnimations(System.currentTimeMillis() / 50, client);
            net.starclient.module.ClientProfiler.recordCosmeticsNs(System.nanoTime() - cosAnimStartNs);

            boolean clickGuiKeyDown = clickGuiKeyBind.isDown()
                    || InputCompat.isKeyDown(client.getWindow(), InputConstants.KEY_RSHIFT);
            if (clickGuiKeyDown && !this.clickGuiKeyHeld && !(client.gui.screen() instanceof ClickGuiScreen)) {
                LOGGER.info("Opening ClickGUI from screen: {}", client.gui.screen());
                client.gui.setScreen(new ClickGuiScreen(client.gui.screen()));
            }
            this.clickGuiKeyHeld = clickGuiKeyDown;

            if (this.stutterShieldKeyBind != null) {
                while (this.stutterShieldKeyBind.consumeClick()) {
                    if (client.gui.screen() == null) {
                        net.starclient.module.MicroStutterShield.toggleManual();
                    }
                }
            }
        });

        // Register HUD Element
        //? if >=26.4 {
        /*
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), extractor -> {
        */
        //?} else {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), (extractor, deltaTracker) -> {
        //?}
            Minecraft client = Minecraft.getInstance();
            if (client.player != null && client.level != null && !client.gui.hud.isHidden()
                    && !(client.gui.screen() instanceof ClickGuiScreen)
                    && !(client.gui.screen() instanceof HudEditorScreen)) {
                HudOverlay.render(extractor);
            }
        });

        StartupOptimizer.recordStarClientInitNs(System.nanoTime() - initStartNs);
        LOGGER.info("Star Client initialized successfully!");
    }

    private static String getModVersion() {
        return FabricLoader.getInstance()
                .getModContainer(BuildEdition.FABRIC_MOD_ID)
                .or(() -> FabricLoader.getInstance().getModContainer(MOD_ID))
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("Stable");
    }

    public static StarClient getInstance() {
        return instance;
    }

    public RankManager getRankManager() {
        return rankManager;
    }

    public AccountManager getAccountManager() {
        return accountManager;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public ProfileManager getProfileManager() {
        return profileManager;
    }

    public CosmeticManager getCosmeticManager() {
        return cosmeticManager;
    }

    public FabricModManager getModManager() {
        return modManager;
    }

    public boolean isChatPeekKeyHeld() {
        return this.chatPeekKeyBind != null && this.chatPeekKeyBind.isDown();
    }

    public HudLayout getHudLayout() {
        return hudLayout;
    }

    public ClientSettings getClientSettings() {
        return clientSettings;
    }

    public void ensureConfigLoaded() {
        //? if >=26.3 {
        /*
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.options.keyMappings != null) {
            boolean fixed = false;
            for (KeyMapping km : mc.options.keyMappings) {
                if (km == null) continue;
                String saved = km.saveString();
                if (saved != null && !saved.isEmpty()) {
                    int val = InputConstants.getKey(saved).getValue();
                    if (val < 0 || val >= 512) {
                        km.setKey(InputConstants.UNKNOWN);
                        fixed = true;
                    }
                }
            }
            if (fixed) {
                KeyMapping.resetMapping();
            }
        }
        */
        //?}
        if (!this.configLoaded && this.configManager != null) {
            long cfgStartNs = System.nanoTime();
            this.configManager.loadConfig();
            net.starclient.friend.FriendManager.load();
            this.configLoaded = true;
            StartupOptimizer.recordConfigLoadNs(System.nanoTime() - cfgStartNs);
        }
    }
}

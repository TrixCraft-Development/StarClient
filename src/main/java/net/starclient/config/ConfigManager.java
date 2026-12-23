package net.starclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;
import net.starclient.changelog.ChangelogManager;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.module.Module;
import net.starclient.setting.*;
import net.starclient.util.PlatformCompat;
import net.starclient.setting.BannedWordListSetting;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.FriendListSetting;
import net.starclient.setting.KeywordAlertListSetting;
import net.starclient.setting.MacroListSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.MutedSoundListSetting;
import net.starclient.setting.NickEntryListSetting;
import net.starclient.setting.NoteListSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;
import net.starclient.setting.TextSetting;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ConfigManager {
    private static final String LEGACY_FOLDER = "config/starclient";
    private static final String LAST_GOOD_BAK_NAME = "client_config.json.bak";
    private static final long AUTO_BACKUP_INTERVAL_MS = 5L * 60L * 1000L;
    private static final int MAX_AUTO_BACKUPS = 15;
    private static final int MAX_MANUAL_BACKUPS = 20;
    private static final DateTimeFormatter BACKUP_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").withZone(ZoneId.systemDefault());

    public record BackupEntry(
            String fileName,
            String kind,
            long lastModifiedMs,
            long sizeBytes,
            int enabledModules,
            int profileCount,
            boolean isLastGoodBak
    ) {}

    private final File configDir;
    private final File configFile;
    private final File lastGoodBakFile;
    private final File backupsDir;
    private final Gson gson;
    private final Object ioLock = new Object();

    private volatile boolean loaded = false;
    private volatile boolean onboardingCompleted = true;
    private long lastAutoBackupMs = 0L;
    private String lastSavedHash = "";
    private volatile long backupListVersion = 0L;

    public ConfigManager() {
        migrateLegacyFolder(Minecraft.getInstance().gameDirectory);
        File dir = new File(Minecraft.getInstance().gameDirectory, StarClient.CONFIG_FOLDER);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        this.configDir = dir;
        this.configFile = new File(dir, "client_config.json");
        this.lastGoodBakFile = new File(dir, LAST_GOOD_BAK_NAME);
        this.backupsDir = new File(dir, "backups");
        if (!this.backupsDir.exists()) {
            this.backupsDir.mkdirs();
        }
        this.gson = new GsonBuilder().setPrettyPrinting().create();
    }

    private static void migrateLegacyFolder(File gameDir) {
        Path legacy = gameDir.toPath().resolve(LEGACY_FOLDER).normalize();
        Path target = gameDir.toPath().resolve(StarClient.CONFIG_FOLDER).normalize();
        if (legacy.equals(target) || !Files.isDirectory(legacy) || Files.exists(target)) return;
        try {
            Files.move(legacy, target);
            StarClient.LOGGER.info("Migrated {} -> {}", LEGACY_FOLDER, StarClient.CONFIG_FOLDER);
        } catch (IOException e) {
            StarClient.LOGGER.error("Failed to migrate {} to {}", LEGACY_FOLDER, target, e);
        }
    }

    public @NonNull JsonObject captureStateJson() {
        JsonObject root = new JsonObject();
        root.add("modules", getJsonObject());
        root.add("hudLayout", StarClient.getInstance().getHudLayout().toJson());
        root.add("clientSettings", getClientSettingsJson());
        root.add("lockedSlots", net.starclient.module.SlotLockState.toJsonArray());
        root.add("customTextHuds", net.starclient.module.CustomTextHudManager.toJson());
        root.add("customCrosshair", net.starclient.module.CustomCrosshairState.toJson());

        // Per-account cosmetics
        JsonObject perAccountObj = new JsonObject();
        for (java.util.Map.Entry<String, net.starclient.cosmetics.CosmeticManager.AccountCosmetics> entry :
                StarClient.getInstance().getCosmeticManager().getAllAccountCosmetics().entrySet()) {
            JsonObject accObj = new JsonObject();
            net.starclient.cosmetics.CosmeticManager.AccountCosmetics c = entry.getValue();
            accObj.addProperty("equippedCape", c.equippedCape == null ? "" : c.equippedCape);
            accObj.addProperty("equippedWings", c.equippedWings == null ? "" : c.equippedWings);
            accObj.addProperty("equippedHeadwear", c.equippedHeadwear == null ? "" : c.equippedHeadwear);
            accObj.addProperty("equippedPet", c.equippedPet == null ? "" : c.equippedPet);
            accObj.addProperty("equippedAura", c.equippedAura == null ? "" : c.equippedAura);
            accObj.addProperty("equippedBadge", c.equippedBadge == null ? "" : c.equippedBadge);
            accObj.addProperty("auraMode", net.starclient.cosmetics.CosmeticManager.normalizeAuraMode(c.auraMode));
            accObj.addProperty("auraIntensity", net.starclient.cosmetics.CosmeticManager.normalizeAuraIntensity(c.auraIntensity));
            accObj.addProperty("hideAuraInFirstPerson", c.hideAuraInFirstPerson);
            accObj.addProperty("capeWaveSpeed", c.capeWaveSpeed);
            accObj.addProperty("capeWaveAmplitude", c.capeWaveAmplitude);
            accObj.addProperty("capeWindSway", c.capeWindSway);
            accObj.addProperty("autoHideHelmetHeadwear", c.autoHideHelmetHeadwear);
            accObj.addProperty("autoHideElytraWings", c.autoHideElytraWings);
            perAccountObj.add(entry.getKey(), accObj);
        }
        root.add("accountCosmetics", perAccountObj);

        String equippedCape = StarClient.getInstance().getCosmeticManager().getEquippedCape();
        root.addProperty("equippedCape", equippedCape == null ? "" : equippedCape);
        String equippedWings = StarClient.getInstance().getCosmeticManager().getEquippedWings();
        root.addProperty("equippedWings", equippedWings == null ? "" : equippedWings);
        String equippedHeadwear = StarClient.getInstance().getCosmeticManager().getEquippedHeadwear();
        root.addProperty("equippedHeadwear", equippedHeadwear == null ? "" : equippedHeadwear);
        String equippedPet = StarClient.getInstance().getCosmeticManager().getEquippedPet();
        root.addProperty("equippedPet", equippedPet == null ? "" : equippedPet);
        String equippedAura = StarClient.getInstance().getCosmeticManager().getEquippedAura();
        root.addProperty("equippedAura", equippedAura == null ? "" : equippedAura);
        String equippedBadge = StarClient.getInstance().getCosmeticManager().getEquippedBadge();
        root.addProperty("equippedBadge", equippedBadge == null ? "" : equippedBadge);
        root.addProperty("auraMode", StarClient.getInstance().getCosmeticManager().getAuraMode());
        root.addProperty("auraIntensity", StarClient.getInstance().getCosmeticManager().getAuraIntensity());
        root.addProperty("hideAuraInFirstPerson", StarClient.getInstance().getCosmeticManager().isHideAuraInFirstPerson());
        root.addProperty("capeWaveSpeed", StarClient.getInstance().getCosmeticManager().getCapeWaveSpeed());
        root.addProperty("capeWaveAmplitude", StarClient.getInstance().getCosmeticManager().getCapeWaveAmplitude());
        root.addProperty("capeWindSway", StarClient.getInstance().getCosmeticManager().isCapeWindSway());
        root.addProperty("autoHideHelmetHeadwear", StarClient.getInstance().getCosmeticManager().isAutoHideHelmetHeadwear());
        root.addProperty("autoHideElytraWings", StarClient.getInstance().getCosmeticManager().isAutoHideElytraWings());
        return root;
    }

    public void applyStateJson(JsonObject root) {
        if (root == null) return;

        if (root.has("clientSettings") && root.get("clientSettings").isJsonObject()) {
            StarClient.getInstance().getClientSettings().resetToDefaults();
            JsonObject settingsObj = root.getAsJsonObject("clientSettings");
            for (Setting<?> setting : StarClient.getInstance().getClientSettings().getSettings()) {
                if (settingsObj.has(setting.getName())) {
                    switch (setting) {
                        case BooleanSetting bs ->
                                bs.setValue(settingsObj.get(setting.getName()).getAsBoolean());
                        case NumberSetting ns ->
                                ns.setValue(settingsObj.get(setting.getName()).getAsDouble());
                        case ModeSetting ms ->
                                ms.setValue(settingsObj.get(setting.getName()).getAsString());
                        case TextSetting ts ->
                                ts.setValue(settingsObj.get(setting.getName()).getAsString());
                        case FriendListSetting fls -> {
                            // Friends are stored client-wide globally in friends.json and never wiped per profile
                        }
                        default -> {
                        }
                    }
                }
            }
        }

        if (root.has("modules") && root.get("modules").isJsonObject()) {
            JsonObject modulesObj = root.getAsJsonObject("modules");
            for (Module module : StarClient.getInstance().getModuleManager().getModules()) {
                if (modulesObj.has(module.getName())) {
                    JsonObject modObj = modulesObj.getAsJsonObject(module.getName());
                    if (modObj.has("favorite")) {
                        module.setFavorite(modObj.get("favorite").getAsBoolean());
                    } else {
                        module.setFavorite(false);
                    }
                    if (modObj.has("keybind")) {
                        module.setKeyBind(modObj.get("keybind").getAsInt());
                    } else {
                        module.setKeyBind(module.getDefaultKeyBind());
                    }
                    if (modObj.has("settings") && modObj.get("settings").isJsonObject()) {
                        JsonObject settingsObj = modObj.getAsJsonObject("settings");
                        for (Setting<?> setting : module.getSettings()) {
                            if (settingsObj.has(setting.getName())) {
                                switch (setting) {
                                    case BooleanSetting bs ->
                                            bs.setValue(settingsObj.get(setting.getName()).getAsBoolean());
                                    case NumberSetting ns ->
                                            ns.setValue(settingsObj.get(setting.getName()).getAsDouble());
                                    case ModeSetting ms ->
                                            ms.setValue(settingsObj.get(setting.getName()).getAsString());
                                    case TextSetting ts ->
                                            ts.setValue(settingsObj.get(setting.getName()).getAsString());
                                    case NickEntryListSetting nl -> {
                                        nl.getValue().clear();
                                        if (settingsObj.get(nl.getName()).isJsonArray()) {
                                            for (var elem : settingsObj.get(nl.getName()).getAsJsonArray()) {
                                                JsonObject obj = elem.getAsJsonObject();
                                                String real = obj.has("real") ? obj.get("real").getAsString() : "";
                                                String nick = obj.has("nick") ? obj.get("nick").getAsString() : "";
                                                nl.getValue().add(new NickEntryListSetting.NickEntry(real, nick));
                                            }
                                        }
                                    }
                                    case MacroListSetting ml -> {
                                        ml.getValue().clear();
                                        if (settingsObj.get(ml.getName()).isJsonArray()) {
                                            for (var elem : settingsObj.get(ml.getName()).getAsJsonArray()) {
                                                JsonObject obj = elem.getAsJsonObject();
                                                String cmd = obj.has("command") ? obj.get("command").getAsString() : "";
                                                int keyBind = obj.has("keyBind") ? obj.get("keyBind").getAsInt() : -1;
                                                boolean enabled = !obj.has("enabled") || obj.get("enabled").getAsBoolean();
                                                if (!cmd.isBlank()) {
                                                    ml.getValue().add(new MacroListSetting.MacroEntry(cmd, keyBind, enabled));
                                                }
                                            }
                                        }
                                    }
                                    case BannedWordListSetting bwl -> {
                                        bwl.getValue().clear();
                                        if (settingsObj.get(bwl.getName()).isJsonArray()) {
                                            for (var elem : settingsObj.get(bwl.getName()).getAsJsonArray()) {
                                                if (elem.isJsonPrimitive()) {
                                                    bwl.addWord(elem.getAsString());
                                                }
                                            }
                                        }
                                    }
                                    case KeywordAlertListSetting kal -> {
                                        kal.getValue().clear();
                                        if (settingsObj.get(kal.getName()).isJsonArray()) {
                                            for (var elem : settingsObj.get(kal.getName()).getAsJsonArray()) {
                                                if (elem.isJsonPrimitive()) {
                                                    kal.addKeyword(elem.getAsString());
                                                }
                                            }
                                        }
                                    }
                                    case MutedSoundListSetting msl -> {
                                        msl.getValue().clear();
                                        if (settingsObj.get(msl.getName()).isJsonArray()) {
                                            for (var elem : settingsObj.get(msl.getName()).getAsJsonArray()) {
                                                if (elem.isJsonPrimitive()) {
                                                    msl.addFilter(elem.getAsString());
                                                }
                                            }
                                        }
                                    }
                                    case NoteListSetting nls -> {
                                        nls.getValue().clear();
                                        if (settingsObj.get(nls.getName()).isJsonArray()) {
                                            for (var elem : settingsObj.get(nls.getName()).getAsJsonArray()) {
                                                if (elem.isJsonObject()) {
                                                    JsonObject obj = elem.getAsJsonObject();
                                                    String text = obj.has("text") ? obj.get("text").getAsString() : "";
                                                    boolean done = obj.has("done") && obj.get("done").getAsBoolean();
                                                    if (!text.isBlank()) {
                                                        nls.getValue().add(new NoteListSetting.NoteEntry(text, done));
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    default -> {
                                    }
                                }
                            }
                        }
                    }
                    if (modObj.has("enabled")) {
                        boolean enabled = !module.isHoldKey() && modObj.get("enabled").getAsBoolean();
                        module.setEnabled(enabled);
                    }
                } else {
                    module.resetToFullDefault();
                }
            }
        }
        net.starclient.module.PerformanceState.onConfigLoaded();

        StarClient.getInstance().getHudLayout().reset();
        if (root.has("hudLayout") && root.get("hudLayout").isJsonObject()) {
            StarClient.getInstance().getHudLayout().fromJson(root.getAsJsonObject("hudLayout"));
        }

        if (root.has("lockedSlots") && root.get("lockedSlots").isJsonArray()) {
            net.starclient.module.SlotLockState.fromJsonArray(root.getAsJsonArray("lockedSlots"));
        } else {
            net.starclient.module.SlotLockState.fromJsonArray(null);
        }

        if (root.has("customTextHuds") && root.get("customTextHuds").isJsonObject()) {
            net.starclient.module.CustomTextHudManager.fromJson(root.getAsJsonObject("customTextHuds"));
        }
        if (root.has("customCrosshair") && root.get("customCrosshair").isJsonObject()) {
            net.starclient.module.CustomCrosshairState.fromJson(root.getAsJsonObject("customCrosshair"));
        }

        StarClient.getInstance().getCosmeticManager().clearAllAccountCosmetics();
        if (root.has("accountCosmetics") && root.get("accountCosmetics").isJsonObject()) {
            JsonObject perAccountObj = root.getAsJsonObject("accountCosmetics");
            for (String key : perAccountObj.keySet()) {
                if (perAccountObj.get(key).isJsonObject()) {
                    JsonObject accObj = perAccountObj.getAsJsonObject(key);
                    net.starclient.cosmetics.CosmeticManager.AccountCosmetics c = new net.starclient.cosmetics.CosmeticManager.AccountCosmetics();
                    if (accObj.has("equippedCape")) c.equippedCape = accObj.get("equippedCape").getAsString();
                    if (accObj.has("equippedWings")) c.equippedWings = accObj.get("equippedWings").getAsString();
                    if (accObj.has("equippedHeadwear")) c.equippedHeadwear = accObj.get("equippedHeadwear").getAsString();
                    if (accObj.has("equippedPet")) c.equippedPet = accObj.get("equippedPet").getAsString();
                    if (accObj.has("equippedAura")) c.equippedAura = accObj.get("equippedAura").getAsString();
                    else if (accObj.has("equippedTrail")) c.equippedAura = accObj.get("equippedTrail").getAsString();
                    if (accObj.has("equippedBadge")) c.equippedBadge = accObj.get("equippedBadge").getAsString();
                    if (accObj.has("auraMode")) c.auraMode = net.starclient.cosmetics.CosmeticManager.normalizeAuraMode(accObj.get("auraMode").getAsString());
                    else if (accObj.has("trailMode")) c.auraMode = net.starclient.cosmetics.CosmeticManager.normalizeAuraMode(accObj.get("trailMode").getAsString());
                    if (accObj.has("auraIntensity")) c.auraIntensity = net.starclient.cosmetics.CosmeticManager.normalizeAuraIntensity(accObj.get("auraIntensity").getAsString());
                    if (accObj.has("hideAuraInFirstPerson")) c.hideAuraInFirstPerson = accObj.get("hideAuraInFirstPerson").getAsBoolean();
                    if (accObj.has("capeWaveSpeed")) c.capeWaveSpeed = accObj.get("capeWaveSpeed").getAsFloat();
                    if (accObj.has("capeWaveAmplitude")) c.capeWaveAmplitude = accObj.get("capeWaveAmplitude").getAsFloat();
                    if (accObj.has("capeWindSway")) c.capeWindSway = accObj.get("capeWindSway").getAsBoolean();
                    if (accObj.has("autoHideHelmetHeadwear")) c.autoHideHelmetHeadwear = accObj.get("autoHideHelmetHeadwear").getAsBoolean();
                    if (accObj.has("autoHideElytraWings")) c.autoHideElytraWings = accObj.get("autoHideElytraWings").getAsBoolean();
                    StarClient.getInstance().getCosmeticManager().setAccountCosmetics(key, c);
                }
            }
        }
        if (root.has("equippedCape")) {
            net.starclient.cosmetics.CosmeticManager.AccountCosmetics c = StarClient.getInstance().getCosmeticManager().getActiveCosmetics();
            c.equippedCape = root.get("equippedCape").getAsString();
            if (root.has("equippedWings")) c.equippedWings = root.get("equippedWings").getAsString();
            if (root.has("equippedHeadwear")) c.equippedHeadwear = root.get("equippedHeadwear").getAsString();
            if (root.has("equippedPet")) c.equippedPet = root.get("equippedPet").getAsString();
            if (root.has("equippedAura")) c.equippedAura = root.get("equippedAura").getAsString();
            else if (root.has("equippedTrail")) c.equippedAura = root.get("equippedTrail").getAsString();
            if (root.has("equippedBadge")) c.equippedBadge = root.get("equippedBadge").getAsString();
            if (root.has("auraMode")) c.auraMode = net.starclient.cosmetics.CosmeticManager.normalizeAuraMode(root.get("auraMode").getAsString());
            else if (root.has("trailMode")) c.auraMode = net.starclient.cosmetics.CosmeticManager.normalizeAuraMode(root.get("trailMode").getAsString());
            if (root.has("auraIntensity")) c.auraIntensity = net.starclient.cosmetics.CosmeticManager.normalizeAuraIntensity(root.get("auraIntensity").getAsString());
            if (root.has("hideAuraInFirstPerson")) c.hideAuraInFirstPerson = root.get("hideAuraInFirstPerson").getAsBoolean();
            if (root.has("capeWaveSpeed")) c.capeWaveSpeed = root.get("capeWaveSpeed").getAsFloat();
            if (root.has("capeWaveAmplitude")) c.capeWaveAmplitude = root.get("capeWaveAmplitude").getAsFloat();
            if (root.has("capeWindSway")) c.capeWindSway = root.get("capeWindSway").getAsBoolean();
            if (root.has("autoHideHelmetHeadwear")) c.autoHideHelmetHeadwear = root.get("autoHideHelmetHeadwear").getAsBoolean();
            if (root.has("autoHideElytraWings")) c.autoHideElytraWings = root.get("autoHideElytraWings").getAsBoolean();
        }
    }

    private @NonNull JsonObject buildFullConfigJson() {
        JsonObject root = captureStateJson();
        root.addProperty("lastSeenChangelogVersion", ChangelogManager.getInstance().getLastSeenVersion());
        root.addProperty("onboardingCompleted", onboardingCompleted);

        ProfileManager pm = StarClient.getInstance().getProfileManager();
        if (pm != null) {
            root.addProperty("activeProfileId", pm.getActiveProfileId());
            root.add("profiles", pm.toJsonArray());
        }
        return root;
    }

    public void saveConfig() {
        synchronized (ioLock) {
            if (!loaded) {
                StarClient.LOGGER.warn("Skipping saveConfig(): configuration has not been loaded yet.");
                return;
            }
            try {
                JsonObject root = buildFullConfigJson();
                if (!isValidConfigRoot(root)) {
                    StarClient.LOGGER.warn("Skipping saveConfig(): captured configuration failed validation.");
                    return;
                }
                String json = gson.toJson(root);
                if (json == null || json.isBlank()) {
                    return;
                }

                // Preserve previous valid config as .bak before atomic swap
                if (configFile.isFile() && configFile.length() > 0L) {
                    try {
                        Files.copy(configFile.toPath(), lastGoodBakFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        backupListVersion++;
                    } catch (IOException bakEx) {
                        StarClient.LOGGER.warn("Failed updating last-good backup {}: {}", lastGoodBakFile.getName(), bakEx.getMessage());
                    }
                }

                writeFileAtomically(configFile, json);

                String hash = hashContent(json);
                long now = System.currentTimeMillis();
                if ((now - lastAutoBackupMs) >= AUTO_BACKUP_INTERVAL_MS && !hash.equals(lastSavedHash)) {
                    writeBackupInternal("auto", json, true);
                    lastAutoBackupMs = now;
                }
                lastSavedHash = hash;

                net.starclient.friend.FriendManager.save();
                StarClient.LOGGER.info("Client configuration saved successfully.");
            } catch (Exception e) {
                StarClient.LOGGER.error("Failed to save client configuration!", e);
            }
        }
    }

    private static @NonNull JsonObject getJsonObject() {
        JsonObject modulesObj = new JsonObject();

        for (Module module : StarClient.getInstance().getModuleManager().getModules()) {
            JsonObject modObj = new JsonObject();
            modObj.addProperty("enabled", module.isEnabled());
            modObj.addProperty("favorite", module.isFavorite());
            modObj.addProperty("keybind", module.getKeyBind());

            if (!module.getSettings().isEmpty()) {
                JsonObject settingsObj = getJsonObject(module);
                modObj.add("settings", settingsObj);
            }

            modulesObj.add(module.getName(), modObj);
        }
        return modulesObj;
    }

    private static @NonNull JsonObject getJsonObject(Module module) {
        JsonObject settingsObj = new JsonObject();
        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof BooleanSetting bs) {
                settingsObj.addProperty(setting.getName(), bs.getValue());
            } else if (setting instanceof NumberSetting ns) {
                settingsObj.addProperty(setting.getName(), ns.getValue());
            } else if (setting instanceof ModeSetting ms) {
                settingsObj.addProperty(setting.getName(), ms.getValue());
            } else if (setting instanceof TextSetting ts) {
                settingsObj.addProperty(setting.getName(), ts.getValue());
            } else if (setting instanceof NickEntryListSetting nl) {
                JsonArray entries = new JsonArray();
                for (NickEntryListSetting.NickEntry entry : nl.getValue()) {
                    JsonObject entryObj = new JsonObject();
                    entryObj.addProperty("real", entry.real());
                    entryObj.addProperty("nick", entry.nick());
                    entries.add(entryObj);
                }
                settingsObj.add(setting.getName(), entries);
            } else if (setting instanceof MacroListSetting ml) {
                JsonArray entries = new JsonArray();
                for (MacroListSetting.MacroEntry entry : ml.getValue()) {
                    JsonObject entryObj = new JsonObject();
                    entryObj.addProperty("command", entry.getCommand());
                    entryObj.addProperty("keyBind", entry.getKeyBind());
                    entryObj.addProperty("enabled", entry.isEnabled());
                    entries.add(entryObj);
                }
                settingsObj.add(setting.getName(), entries);
            } else if (setting instanceof BannedWordListSetting bwl) {
                JsonArray words = new JsonArray();
                for (String w : bwl.getValue()) {
                    if (w != null && !w.isBlank()) {
                        words.add(w);
                    }
                }
                settingsObj.add(setting.getName(), words);
            } else if (setting instanceof KeywordAlertListSetting kal) {
                JsonArray keywords = new JsonArray();
                for (String kw : kal.getValue()) {
                    if (kw != null && !kw.isBlank()) {
                        keywords.add(kw);
                    }
                }
                settingsObj.add(setting.getName(), keywords);
            } else if (setting instanceof MutedSoundListSetting msl) {
                JsonArray sounds = new JsonArray();
                for (String s : msl.getValue()) {
                    if (s != null && !s.isBlank()) {
                        sounds.add(s);
                    }
                }
                settingsObj.add(setting.getName(), sounds);
            } else if (setting instanceof NoteListSetting nls) {
                JsonArray notes = new JsonArray();
                for (NoteListSetting.NoteEntry entry : nls.getValue()) {
                    if (entry != null && !entry.getText().isBlank()) {
                        JsonObject noteObj = new JsonObject();
                        noteObj.addProperty("text", entry.getText());
                        noteObj.addProperty("done", entry.isDone());
                        notes.add(noteObj);
                    }
                }
                settingsObj.add(setting.getName(), notes);
            }
        }
        return settingsObj;
    }

    private static @NonNull JsonObject getClientSettingsJson() {
        JsonObject settingsObj = new JsonObject();
        for (Setting<?> setting : StarClient.getInstance().getClientSettings().getSettings()) {
            if (setting instanceof BooleanSetting bs) {
                settingsObj.addProperty(setting.getName(), bs.getValue());
            } else if (setting instanceof NumberSetting ns) {
                settingsObj.addProperty(setting.getName(), ns.getValue());
            } else if (setting instanceof ModeSetting ms) {
                settingsObj.addProperty(setting.getName(), ms.getValue());
            } else if (setting instanceof TextSetting ts) {
                settingsObj.addProperty(setting.getName(), ts.getValue());
            } else if (setting instanceof FriendListSetting fls) {
                JsonArray friends = new JsonArray();
                for (String f : fls.getValue()) {
                    if (f != null && !f.isBlank()) {
                        friends.add(f);
                    }
                }
                settingsObj.add(setting.getName(), friends);
            }
        }
        return settingsObj;
    }

    public void loadConfig() {
        synchronized (ioLock) {
            // Step A: Try primary client_config.json
            if (configFile.isFile() && configFile.length() > 0L) {
                JsonObject root = tryReadValidConfig(configFile);
                if (root != null) {
                    applyLoadedRoot(root);
                    loaded = true;
                    try {
                        String raw = Files.readString(configFile.toPath(), StandardCharsets.UTF_8);
                        lastSavedHash = hashContent(raw);
                        if (StartupOptimizer.isDeferNonEssentialClientInit()) {
                            StartupOptimizer.submitBackgroundTask("startup-config-backup", () -> {
                                synchronized (ioLock) {
                                    try {
                                        if (!lastGoodBakFile.isFile() || lastGoodBakFile.length() == 0L) {
                                            Files.copy(configFile.toPath(), lastGoodBakFile.toPath(),
                                                    StandardCopyOption.REPLACE_EXISTING);
                                            backupListVersion++;
                                        }
                                        writeBackupInternal("startup", raw, true);
                                    } catch (Exception ignored) {
                                    }
                                }
                            });
                        } else {
                            if (!lastGoodBakFile.isFile() || lastGoodBakFile.length() == 0L) {
                                Files.copy(configFile.toPath(), lastGoodBakFile.toPath(),
                                        StandardCopyOption.REPLACE_EXISTING);
                                backupListVersion++;
                            }
                            writeBackupInternal("startup", raw, true);
                        }
                    } catch (Exception ignored) {
                    }
                    lastAutoBackupMs = System.currentTimeMillis();
                    StarClient.LOGGER.info("Client configuration loaded successfully.");
                    return;
                }

                // Preserve broken/corrupt config for forensics before recovering
                try {
                    if (!backupsDir.exists()) backupsDir.mkdirs();
                    String corruptName = "corrupted_" + BACKUP_TS_FMT.format(Instant.now()) + ".json";
                    Files.copy(configFile.toPath(), new File(backupsDir, corruptName).toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                    StarClient.LOGGER.warn("[Config Backup] Detected invalid or corrupted {}; saved copy as backups/{}.",
                            configFile.getName(), corruptName);
                } catch (Exception copyEx) {
                    StarClient.LOGGER.warn("[Config Backup] Primary {} was invalid and could not be archived: {}",
                            configFile.getName(), copyEx.getMessage());
                }
            }

            // Step B: Auto-recover from .bak or newest valid rolling backup
            List<File> recoveryCandidates = collectRecoveryCandidates();
            for (File candidate : recoveryCandidates) {
                JsonObject root = tryReadValidConfig(candidate);
                if (root != null) {
                    try {
                        applyLoadedRoot(root);
                        loaded = true;
                        String raw = Files.readString(candidate.toPath(), StandardCharsets.UTF_8);
                        writeFileAtomically(configFile, raw);
                        if (!candidate.equals(lastGoodBakFile)) {
                            Files.copy(candidate.toPath(), lastGoodBakFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        }
                        lastSavedHash = hashContent(raw);
                        lastAutoBackupMs = System.currentTimeMillis();
                        backupListVersion++;
                        StarClient.LOGGER.warn("[Config Backup] Auto-recovered client configuration from backup: {}",
                                candidate.getName());
                        ToastNotificationManager.pushToast(
                                "config:recovered",
                                "Config Auto-Recovered",
                                "Restored from " + candidate.getName(),
                                "BACKUP",
                                0xFF34D399,
                                5000L
                        );
                        return;
                    } catch (Exception recoverEx) {
                        StarClient.LOGGER.warn("[Config Backup] Failed applying backup {}: {}",
                                candidate.getName(), recoverEx.getMessage());
                    }
                }
            }

            // Step C: True fresh install (no config file and no backups)
            onboardingCompleted = false;
            loaded = true;
            lastAutoBackupMs = System.currentTimeMillis();
            saveConfig();
        }
    }

    public BackupEntry createBackup(String kind) {
        synchronized (ioLock) {
            String normalizedKind = sanitizeKind(kind);
            try {
                String jsonToWrite = null;
                boolean deduplicate = "startup".equals(normalizedKind) || "auto".equals(normalizedKind);
                if ("manual".equals(normalizedKind) && loaded) {
                    JsonObject root = buildFullConfigJson();
                    if (isValidConfigRoot(root)) {
                        jsonToWrite = gson.toJson(root);
                    }
                }
                if (jsonToWrite == null && configFile.isFile() && configFile.length() > 0L) {
                    JsonObject diskRoot = tryReadValidConfig(configFile);
                    if (diskRoot != null) {
                        jsonToWrite = Files.readString(configFile.toPath(), StandardCharsets.UTF_8);
                    }
                }
                if (jsonToWrite == null && loaded) {
                    JsonObject root = buildFullConfigJson();
                    if (isValidConfigRoot(root)) {
                        jsonToWrite = gson.toJson(root);
                    }
                }
                if (jsonToWrite == null || jsonToWrite.isBlank()) {
                    return null;
                }
                File written = writeBackupInternal(normalizedKind, jsonToWrite, deduplicate);
                return written != null ? inspectBackupFile(written, false) : null;
            } catch (Exception e) {
                StarClient.LOGGER.warn("[Config Backup] Failed to create {} backup: {}", normalizedKind, e.getMessage());
                return null;
            }
        }
    }

    public List<BackupEntry> listBackups() {
        synchronized (ioLock) {
            List<BackupEntry> entries = new ArrayList<>();
            if (lastGoodBakFile.isFile() && lastGoodBakFile.length() > 0L) {
                BackupEntry bakEntry = inspectBackupFile(lastGoodBakFile, true);
                if (bakEntry != null) {
                    entries.add(bakEntry);
                }
            }
            if (backupsDir.isDirectory()) {
                File[] files = backupsDir.listFiles(file ->
                        file.isFile()
                                && file.getName().endsWith(".json")
                                && !file.getName().startsWith("corrupted_"));
                if (files != null) {
                    for (File f : files) {
                        BackupEntry entry = inspectBackupFile(f, false);
                        if (entry != null) {
                            entries.add(entry);
                        }
                    }
                }
            }
            entries.sort(Comparator.comparingLong(BackupEntry::lastModifiedMs).reversed());
            return entries;
        }
    }

    public boolean restoreBackup(String fileName) {
        synchronized (ioLock) {
            File target = resolveSafeBackupFile(fileName);
            if (target == null || !target.isFile()) {
                return false;
            }
            JsonObject root = tryReadValidConfig(target);
            if (root == null) {
                return false;
            }
            try {
                // Save a safety pre-restore snapshot first so restores can always be undone
                if (loaded) {
                    JsonObject currentRoot = buildFullConfigJson();
                    if (isValidConfigRoot(currentRoot)) {
                        writeBackupInternal("pre_restore", gson.toJson(currentRoot), false);
                    }
                } else if (configFile.isFile() && configFile.length() > 0L && tryReadValidConfig(configFile) != null) {
                    String prevRaw = Files.readString(configFile.toPath(), StandardCharsets.UTF_8);
                    writeBackupInternal("pre_restore", prevRaw, false);
                }

                applyLoadedRoot(root);
                loaded = true;

                String restoredRaw = Files.readString(target.toPath(), StandardCharsets.UTF_8);
                writeFileAtomically(configFile, restoredRaw);
                if (!target.equals(lastGoodBakFile)) {
                    Files.copy(target.toPath(), lastGoodBakFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                lastSavedHash = hashContent(restoredRaw);
                backupListVersion++;
                net.starclient.friend.FriendManager.save();

                StarClient.LOGGER.info("[Config Backup] Restored client configuration from {}.", target.getName());
                ToastNotificationManager.pushToast(
                        "config:restored",
                        "Config Restored",
                        "Restored from " + target.getName(),
                        "BACKUP",
                        0xFF34D399,
                        3500L
                );
                return true;
            } catch (Exception e) {
                StarClient.LOGGER.error("[Config Backup] Failed to restore backup {}", fileName, e);
                return false;
            }
        }
    }

    public boolean deleteBackup(String fileName) {
        synchronized (ioLock) {
            if (LAST_GOOD_BAK_NAME.equals(fileName)) {
                return false;
            }
            File target = resolveSafeBackupFile(fileName);
            if (target == null || !target.isFile()) {
                return false;
            }
            if (target.delete()) {
                backupListVersion++;
                return true;
            }
            return false;
        }
    }

    public void openBackupsFolder() {
        try {
            if (!backupsDir.exists()) {
                backupsDir.mkdirs();
            }
            PlatformCompat.openFile(backupsDir);
            ToastNotificationManager.pushToast(
                    "config:backupdir",
                    "Backups Folder Opened",
                    backupsDir.getAbsolutePath(),
                    "BACKUP",
                    0xFF38BDF8,
                    3000L
            );
        } catch (Throwable t) {
            ToastNotificationManager.pushToast(
                    "config:backupdir",
                    "Backups Folder",
                    backupsDir.getAbsolutePath(),
                    "BACKUP",
                    0xFF38BDF8,
                    3000L
            );
        }
    }

    public long getBackupListVersion() {
        return backupListVersion;
    }

    public boolean isOnboardingCompleted() {
        return onboardingCompleted;
    }

    public void setOnboardingCompleted(boolean completed) {
        this.onboardingCompleted = completed;
        if (loaded) {
            saveConfig();
        }
    }

    public boolean isConfigLoaded() {
        return loaded;
    }

    public File getBackupsDirectory() {
        if (!backupsDir.exists()) {
            backupsDir.mkdirs();
        }
        return backupsDir;
    }

    private void applyLoadedRoot(JsonObject root) {
        if (root.has("lastSeenChangelogVersion")) {
            ChangelogManager.getInstance().setLastSeenVersion(root.get("lastSeenChangelogVersion").getAsString());
        }
        if (root.has("onboardingCompleted") && root.get("onboardingCompleted").isJsonPrimitive()) {
            this.onboardingCompleted = root.get("onboardingCompleted").getAsBoolean();
        } else {
            this.onboardingCompleted = true;
        }

        // First apply top-level state as baseline
        applyStateJson(root);

        // Load profiles and apply active profile's snapshot if present
        ProfileManager pm = StarClient.getInstance().getProfileManager();
        if (pm != null) {
            JsonObject baselineSnapshot = captureStateJson();
            pm.loadFromJson(root, baselineSnapshot);
            ClientProfile active = pm.getActiveProfile();
            if (active != null && active.getData() != null && !active.getData().entrySet().isEmpty()) {
                applyStateJson(active.getData());
            } else if (active != null) {
                active.setData(baselineSnapshot);
            }
        }
    }

    private File writeBackupInternal(String kind, String content, boolean deduplicate) throws IOException {
        if (!backupsDir.exists()) {
            backupsDir.mkdirs();
        }
        String newHash = hashContent(content);
        if (deduplicate) {
            File newest = findNewestNonCorruptBackupFile();
            if (newest != null && newest.isFile()) {
                try {
                    String existing = Files.readString(newest.toPath(), StandardCharsets.UTF_8);
                    if (newHash.equals(hashContent(existing))) {
                        return newest;
                    }
                } catch (IOException ignored) {
                }
            }
        }

        String ts = BACKUP_TS_FMT.format(Instant.now());
        String baseName = kind + "_" + ts;
        File outFile = new File(backupsDir, baseName + ".json");
        int seq = 2;
        while (outFile.exists() && seq < 100) {
            outFile = new File(backupsDir, baseName + "_" + seq + ".json");
            seq++;
        }

        writeFileAtomically(outFile, content);
        pruneBackups();
        backupListVersion++;
        return outFile;
    }

    private File findNewestNonCorruptBackupFile() {
        if (!backupsDir.isDirectory()) return null;
        File[] files = backupsDir.listFiles(file ->
                file.isFile()
                        && file.getName().endsWith(".json")
                        && !file.getName().startsWith("corrupted_"));
        if (files == null || files.length == 0) return null;
        File newest = files[0];
        for (int i = 1; i < files.length; i++) {
            if (files[i].lastModified() > newest.lastModified()) {
                newest = files[i];
            }
        }
        return newest;
    }

    private List<File> collectRecoveryCandidates() {
        List<File> candidates = new ArrayList<>();
        if (lastGoodBakFile.isFile() && lastGoodBakFile.length() > 0L) {
            candidates.add(lastGoodBakFile);
        }
        if (backupsDir.isDirectory()) {
            File[] files = backupsDir.listFiles(file ->
                    file.isFile()
                            && file.getName().endsWith(".json")
                            && !file.getName().startsWith("corrupted_"));
            if (files != null && files.length > 0) {
                List<File> rolling = new ArrayList<>(List.of(files));
                rolling.sort(Comparator.comparingLong(File::lastModified).reversed());
                candidates.addAll(rolling);
            }
        }
        return candidates;
    }

    private void pruneBackups() {
        if (!backupsDir.isDirectory()) return;
        File[] files = backupsDir.listFiles(file ->
                file.isFile()
                        && file.getName().endsWith(".json")
                        && !file.getName().startsWith("corrupted_"));
        if (files == null) return;

        List<File> manuals = new ArrayList<>();
        List<File> autos = new ArrayList<>();
        for (File f : files) {
            if (f.getName().startsWith("manual_")) {
                manuals.add(f);
            } else {
                autos.add(f);
            }
        }

        Comparator<File> newestFirst = Comparator.comparingLong(File::lastModified).reversed();
        manuals.sort(newestFirst);
        autos.sort(newestFirst);

        for (int i = MAX_MANUAL_BACKUPS; i < manuals.size(); i++) {
            manuals.get(i).delete();
        }
        for (int i = MAX_AUTO_BACKUPS; i < autos.size(); i++) {
            autos.get(i).delete();
        }
    }

    private BackupEntry inspectBackupFile(File file, boolean isLastGoodBak) {
        JsonObject root = tryReadValidConfig(file);
        if (root == null) {
            return null;
        }
        int enabledModules = 0;
        if (root.has("modules") && root.get("modules").isJsonObject()) {
            JsonObject modulesObj = root.getAsJsonObject("modules");
            for (Map.Entry<String, JsonElement> entry : modulesObj.entrySet()) {
                if (entry.getValue().isJsonObject()) {
                    JsonObject modObj = entry.getValue().getAsJsonObject();
                    if (modObj.has("enabled") && modObj.get("enabled").getAsBoolean()) {
                        enabledModules++;
                    }
                }
            }
        }
        int profileCount = 1;
        if (root.has("profiles") && root.get("profiles").isJsonArray()) {
            profileCount = Math.max(1, root.getAsJsonArray("profiles").size());
        }
        String name = file.getName();
        String kind;
        if (isLastGoodBak) {
            kind = "LAST GOOD";
        } else if (name.startsWith("manual_")) {
            kind = "MANUAL";
        } else if (name.startsWith("startup_")) {
            kind = "STARTUP";
        } else if (name.startsWith("pre_restore_")) {
            kind = "PRE-RESTORE";
        } else {
            kind = "AUTO";
        }
        return new BackupEntry(
                name,
                kind,
                file.lastModified(),
                file.length(),
                enabledModules,
                profileCount,
                isLastGoodBak
        );
    }

    private File resolveSafeBackupFile(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }
        if (LAST_GOOD_BAK_NAME.equals(fileName)) {
            return lastGoodBakFile;
        }
        try {
            Path base = backupsDir.toPath().toAbsolutePath().normalize();
            Path resolved = base.resolve(fileName).normalize();
            if (!resolved.startsWith(base) || !resolved.getFileName().toString().endsWith(".json")) {
                return null;
            }
            return resolved.toFile();
        } catch (Exception e) {
            return null;
        }
    }

    private JsonObject tryReadValidConfig(File file) {
        if (file == null || !file.isFile() || file.length() == 0L) {
            return null;
        }
        try {
            String raw = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                return null;
            }
            JsonElement el = JsonParser.parseString(raw);
            if (el == null || !el.isJsonObject()) {
                return null;
            }
            JsonObject obj = el.getAsJsonObject();
            return isValidConfigRoot(obj) ? obj : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isValidConfigRoot(JsonObject root) {
        return root != null
                && root.has("modules")
                && root.get("modules").isJsonObject()
                && !root.getAsJsonObject("modules").entrySet().isEmpty();
    }

    private static void writeFileAtomically(File target, String content) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File tmpFile = new File(parent, target.getName() + ".tmp");
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
            fos.write(bytes);
            fos.flush();
            fos.getFD().sync();
        }
        try {
            Files.move(tmpFile.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmpFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String hashContent(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return Integer.toHexString(text.hashCode()) + ":" + text.length();
        }
    }

    private static String sanitizeKind(String kind) {
        if (kind == null || kind.isBlank()) return "manual";
        String clean = kind.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
        return clean.isBlank() ? "manual" : clean;
    }
}

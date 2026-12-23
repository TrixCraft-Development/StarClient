package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.WindChargeItem;
import net.starclient.StarClient;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;
import net.starclient.util.SoundCompat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CustomCrosshairState {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Module module;
    private static boolean loaded = false;
    private static int[] customGrid = CrosshairPreset.getPresetRows("Plus");

    private static volatile long lastHitTimeMs = 0L;
    private static volatile boolean lastHitCrit = false;
    private static volatile long lastRangedHitMs = 0L;

    private CustomCrosshairState() {
    }

    public static void setModule(Module mod) {
        module = mod;
    }

    public static Module getModule() {
        return module;
    }

    public static boolean isActive() {
        return module != null && module.isEnabled();
    }

    private static Path getFile() {
        Minecraft mc = Minecraft.getInstance();
        Path base = (mc != null && mc.gameDirectory != null) ? mc.gameDirectory.toPath() : Path.of(".");
        return base.resolve(StarClient.CONFIG_FOLDER).resolve("crosshair.json");
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path file = getFile();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                fromJson(parsed.getAsJsonObject());
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed loading crosshair.json: {}", e.toString());
        }
    }

    public static synchronized void save() {
        Path file = getFile();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(toJson()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            StarClient.LOGGER.warn("Failed saving crosshair.json: {}", e.toString());
        }
    }

    public static synchronized JsonObject toJson() {
        JsonObject root = new JsonObject();
        JsonArray arr = new JsonArray();
        for (int y = 0; y < CrosshairPreset.GRID_SIZE; y++) {
            arr.add(customGrid[y]);
        }
        root.add("grid", arr);
        return root;
    }

    public static synchronized void fromJson(JsonObject root) {
        if (root == null || !root.has("grid") || !root.get("grid").isJsonArray()) return;
        JsonArray arr = root.getAsJsonArray("grid");
        int fullMask = (1 << CrosshairPreset.GRID_SIZE) - 1;
        int[] next = new int[CrosshairPreset.GRID_SIZE];
        for (int y = 0; y < Math.min(CrosshairPreset.GRID_SIZE, arr.size()); y++) {
            next[y] = arr.get(y).getAsInt() & fullMask;
        }
        customGrid = next;
    }

    public static synchronized int[] getCustomGridCopy() {
        ensureLoaded();
        return CrosshairPreset.copyRows(customGrid);
    }

    public static synchronized void setCustomGrid(int[] rows) {
        ensureLoaded();
        customGrid = CrosshairPreset.copyRows(rows);
        save();
    }

    public static synchronized int[] getGridForPreset(String presetOrGrid) {
        ensureLoaded();
        if (CrosshairPreset.isBuiltIn(presetOrGrid)) {
            return CrosshairPreset.getPresetRows(presetOrGrid);
        }
        return customGrid;
    }

    public static void onPlayerHit(boolean isCrit) {
        triggerHitmarker(isCrit);
    }

    public static void onRangedHit(boolean isCrit) {
        long now = System.currentTimeMillis();
        // Deduplicate if both DamageEvent and PLAY_ARROW_HIT_SOUND arrive for the same shot
        if (now - lastRangedHitMs < 80L) {
            if (isCrit && !lastHitCrit) {
                lastHitCrit = true;
            }
            return;
        }
        lastRangedHitMs = now;
        triggerHitmarker(isCrit);
    }

    private static void triggerHitmarker(boolean isCrit) {
        lastHitTimeMs = System.currentTimeMillis();
        lastHitCrit = isCrit;

        if (!isActive() || module == null) return;
        if (!getBool(module, "Hitmarker", true) || !getBool(module, "Hitmarker Sound", false)) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getSoundManager() != null) {
            float pitch = isCrit ? 1.85F : 1.45F;
            mc.execute(() -> mc.getSoundManager().play(SoundCompat.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch)));
        }
    }

    public static float getHitmarkerAlpha() {
        if (module == null || !getBool(module, "Hitmarker", true)) return 0.0F;
        long durationMs = (long) Math.max(40.0, getNum(module, "Hitmarker Duration", 180.0));
        long elapsed = System.currentTimeMillis() - lastHitTimeMs;
        if (elapsed < 0L || elapsed >= durationMs) return 0.0F;
        return 1.0F - ((float) elapsed / (float) durationMs);
    }

    public static boolean isLastHitCrit() {
        return lastHitCrit;
    }

    public static String resolveActiveShapeOrPreset(Minecraft client, Module mod) {
        String baseShape = getStr(mod, "Shape", "Cross");
        if (client == null || client.player == null || !getBool(mod, "Weapon Auto-Switch", false)) {
            return baseShape;
        }
        ItemStack stack = client.player.getMainHandItem();
        if (stack.isEmpty()) {
            String melee = getStr(mod, "Melee Preset", "Default");
            return "Default".equals(melee) ? baseShape : melee;
        }
        Item item = stack.getItem();
        if (item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem) {
            String ranged = getStr(mod, "Ranged Preset", "Sniper");
            return "Default".equals(ranged) ? baseShape : ranged;
        }
        if (item instanceof SnowballItem
                || item instanceof EggItem
                || item instanceof EnderpearlItem
                || item instanceof ThrowablePotionItem
                || item instanceof ExperienceBottleItem
                || item instanceof WindChargeItem
                || item instanceof FishingRodItem) {
            String throwable = getStr(mod, "Throwable Preset", "Brackets");
            return "Default".equals(throwable) ? baseShape : throwable;
        }
        String melee = getStr(mod, "Melee Preset", "Default");
        return "Default".equals(melee) ? baseShape : melee;
    }

    private static boolean getBool(Module mod, String name, boolean def) {
        Setting<?> s = mod.getSetting(name);
        return s == null ? def : Boolean.TRUE.equals(s.getValue());
    }

    private static String getStr(Module mod, String name, String def) {
        Setting<?> s = mod.getSetting(name);
        return s != null && s.getValue() instanceof String str ? str : def;
    }

    private static double getNum(Module mod, String name, double def) {
        return mod.getSetting(name) instanceof NumberSetting ns ? ns.getValue() : def;
    }
}

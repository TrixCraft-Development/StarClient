package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.starclient.StarClient;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.Setting;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages built-in & custom saved Banner recipes for the "Loom Designer" WORLD module.
 * Persists custom saved banners to .minecraft/config/starclient/banner_presets.json
 * and constructs real 3D Banner preview ItemStacks using Minecraft's BannerPattern registry.
 */
public final class LoomDesignerManager {

    public record BannerLayer(String patternPath, String colorName) {
        public DyeColor dyeColor() {
            return DyeColor.byName(colorName, DyeColor.WHITE);
        }
    }

    public record BannerPreset(
            String id,
            String name,
            String baseColor,
            List<BannerLayer> layers,
            boolean builtIn
    ) {
        public DyeColor baseDyeColor() {
            return DyeColor.byName(baseColor, DyeColor.WHITE);
        }
    }

    private static Module module;
    private static List<BannerPreset> BUILT_INS;
    private static final List<BannerPreset> CUSTOM_PRESETS = new ArrayList<>();
    private static boolean loaded = false;

    private LoomDesignerManager() {
    }

    public static void setModule(Module mod) {
        module = mod;
    }

    public static Module getModule() {
        return module;
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    public static boolean getBool(String name, boolean def) {
        if (module == null) return def;
        Setting<?> s = module.getSetting(name);
        return s instanceof BooleanSetting bs ? bs.getValue() : def;
    }

    private static String keyPath(ResourceKey<BannerPattern> key) {
        return key.identifier().getPath();
    }

    private static List<BannerPreset> getBuiltIns() {
        if (BUILT_INS != null) return BUILT_INS;
        List<BannerPreset> list = new ArrayList<>();

        list.add(new BannerPreset("builtin_starclient", "Star Client Crest", "blue", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT_UP), "black"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_SMALL), "cyan"),
                new BannerLayer(keyPath(BannerPatterns.RHOMBUS_MIDDLE), "light_blue"),
                new BannerLayer(keyPath(BannerPatterns.CIRCLE_MIDDLE), "white"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "black")
        ), true));

        list.add(new BannerPreset("builtin_celestial", "Celestial Star", "black", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "blue"),
                new BannerLayer(keyPath(BannerPatterns.RHOMBUS_MIDDLE), "cyan"),
                new BannerLayer(keyPath(BannerPatterns.FLOWER), "white"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "black")
        ), true));

        list.add(new BannerPreset("builtin_royal_crown", "Royal Crown", "purple", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "magenta"),
                new BannerLayer(keyPath(BannerPatterns.TRIANGLES_BOTTOM), "yellow"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_BOTTOM), "yellow"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "black")
        ), true));

        list.add(new BannerPreset("builtin_sunset", "Sunset Horizon", "orange", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "red"),
                new BannerLayer(keyPath(BannerPatterns.CIRCLE_MIDDLE), "yellow"),
                new BannerLayer(keyPath(BannerPatterns.GRADIENT_UP), "purple"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_BOTTOM), "black")
        ), true));

        list.add(new BannerPreset("builtin_knight", "Knight Shield", "gray", List.of(
                new BannerLayer(keyPath(BannerPatterns.HALF_VERTICAL), "light_gray"),
                new BannerLayer(keyPath(BannerPatterns.STRAIGHT_CROSS), "white"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "red"),
                new BannerLayer(keyPath(BannerPatterns.CURLY_BORDER), "black")
        ), true));

        list.add(new BannerPreset("builtin_sword", "Crimson Blade", "black", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "red"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_CENTER), "white"),
                new BannerLayer(keyPath(BannerPatterns.TRIANGLE_TOP), "light_gray"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_BOTTOM), "brown"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "black")
        ), true));

        list.add(new BannerPreset("builtin_emerald", "Emerald Portal", "black", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "green"),
                new BannerLayer(keyPath(BannerPatterns.RHOMBUS_MIDDLE), "lime"),
                new BannerLayer(keyPath(BannerPatterns.CIRCLE_MIDDLE), "white"),
                new BannerLayer(keyPath(BannerPatterns.CURLY_BORDER), "green")
        ), true));

        list.add(new BannerPreset("builtin_creeper", "Creeper Banner", "lime", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "green"),
                new BannerLayer(keyPath(BannerPatterns.CREEPER), "black"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "green")
        ), true));

        list.add(new BannerPreset("builtin_pirate", "Pirate Skull", "black", List.of(
                new BannerLayer(keyPath(BannerPatterns.GRADIENT), "gray"),
                new BannerLayer(keyPath(BannerPatterns.SKULL), "white"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "black")
        ), true));

        list.add(new BannerPreset("builtin_checker", "Checkered Flag", "white", List.of(
                new BannerLayer(keyPath(BannerPatterns.STRIPE_SMALL), "black"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_MIDDLE), "black"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_TOP), "black"),
                new BannerLayer(keyPath(BannerPatterns.STRIPE_BOTTOM), "black"),
                new BannerLayer(keyPath(BannerPatterns.BORDER), "black")
        ), true));

        BUILT_INS = list;
        return BUILT_INS;
    }

    public static synchronized List<BannerPreset> getAllPresets() {
        ensureLoaded();
        List<BannerPreset> all = new ArrayList<>(CUSTOM_PRESETS.size() + getBuiltIns().size());
        all.addAll(CUSTOM_PRESETS);
        all.addAll(getBuiltIns());
        return all;
    }

    public static synchronized BannerPreset saveFromBannerStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BannerItem bannerItem)) {
            return null;
        }
        ensureLoaded();
        String baseColor = bannerItem.getColor().getName();
        BannerPatternLayers comp = stack.get(DataComponents.BANNER_PATTERNS);
        List<BannerLayer> layers = new ArrayList<>();
        if (comp != null) {
            for (BannerPatternLayers.Layer layer : comp.layers()) {
                String path = layer.pattern().unwrapKey()
                        .map(k -> k.identifier().getPath())
                        .orElse(layer.pattern().value().assetId().getPath());
                layers.add(new BannerLayer(path, layer.color().getName()));
            }
        }
        String rawName = stack.getHoverName().getString().replaceAll("§[0-9a-fk-orxA-FK-ORX]", "").trim();
        if (rawName.isEmpty() || rawName.endsWith("Banner")) {
            rawName = "My Banner #" + (CUSTOM_PRESETS.size() + 1);
        }
        if (rawName.length() > 22) rawName = rawName.substring(0, 22).trim();

        BannerPreset preset = new BannerPreset(UUID.randomUUID().toString(), rawName, baseColor, layers, false);
        CUSTOM_PRESETS.add(0, preset);
        saveAsync();
        return preset;
    }

    public static synchronized void deleteCustomPreset(String id) {
        ensureLoaded();
        if (CUSTOM_PRESETS.removeIf(p -> !p.builtIn() && p.id().equals(id))) {
            saveAsync();
        }
    }

    /**
     * Builds an authentic Banner ItemStack populated with real BannerPatternLayers
     * so Minecraft renders the exact miniature 3D banner design inside the Loom Designer panel.
     */
    public static ItemStack buildPreviewStack(Minecraft client, BannerPreset preset) {
        Item bannerItem = getBannerItem(preset.baseDyeColor());
        ItemStack stack = new ItemStack(bannerItem);
        if (client == null || client.level == null || preset.layers().isEmpty()) {
            return stack;
        }
        try {
            Registry<BannerPattern> reg = client.level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            List<BannerPatternLayers.Layer> resolved = new ArrayList<>();
            for (BannerLayer layer : preset.layers()) {
                ResourceKey<BannerPattern> key = ResourceKey.create(
                        Registries.BANNER_PATTERN, Identifier.withDefaultNamespace(layer.patternPath()));
                Optional<Holder.Reference<BannerPattern>> holder = reg.get(key);
                holder.ifPresent(h -> resolved.add(new BannerPatternLayers.Layer(h, layer.dyeColor())));
            }
            if (!resolved.isEmpty()) {
                stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(resolved));
            }
        } catch (Throwable ignored) {
        }
        return stack;
    }

    public static Item getBannerItem(DyeColor color) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(color.getName() + "_banner"));
        return item != Items.AIR ? item : Items.BANNER.white();
    }

    public static Item getDyeItem(DyeColor color) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(color.getName() + "_dye"));
        return item != Items.AIR ? item : Items.DYE.white();
    }

    /**
     * Returns the special Loom Banner Pattern item needed for non-standard patterns,
     * or null if the pattern is built directly into the Loom without a pattern item.
     */
    public static Item getRequiredPatternItem(String patternPath) {
        if (patternPath == null) return null;
        String itemPath = switch (patternPath) {
            case "flower" -> "flower_banner_pattern";
            case "creeper" -> "creeper_banner_pattern";
            case "skull" -> "skull_banner_pattern";
            case "mojang" -> "mojang_banner_pattern";
            case "globe" -> "globe_banner_pattern";
            case "piglin" -> "piglin_banner_pattern";
            case "flow" -> "flow_banner_pattern";
            case "guster" -> "guster_banner_pattern";
            case "bricks" -> "field_masoned_banner_pattern";
            case "curly_border" -> "bordure_indented_banner_pattern";
            default -> null;
        };
        if (itemPath == null) return null;
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(itemPath));
        return item != Items.AIR ? item : null;
    }

    public static String formatPatternName(String path) {
        if (path == null || path.isEmpty()) return "Pattern";
        return switch (path) {
            case "rhombus" -> "Lozenge (Diamond)";
            case "circle" -> "Roundel (Circle)";
            case "gradient" -> "Gradient (Top)";
            case "gradient_up" -> "Base Gradient";
            case "stripe_small" -> "Small Stripes";
            case "stripe_center" -> "Center Pale";
            case "stripe_middle" -> "Middle Fess";
            case "stripe_top" -> "Top Chief";
            case "stripe_bottom" -> "Bottom Base";
            case "straight_cross" -> "Cross";
            case "cross" -> "Saltire (X)";
            case "curly_border" -> "Bordure Indented";
            case "bricks" -> "Field Masoned";
            case "flower" -> "Flower Charge";
            case "creeper" -> "Creeper Charge";
            case "skull" -> "Skull Charge";
            case "mojang" -> "Thing (Mojang)";
            default -> prettify(path);
        };
    }

    public static String formatColorName(String colorName) {
        return prettify(colorName);
    }

    private static String prettify(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String[] parts = raw.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Persistence (.minecraft/config/starclient/banner_presets.json)
    // -------------------------------------------------------------------------

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        File file = getStorageFile();
        if (file == null || !file.isFile()) return;
        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonArray()) return;
            CUSTOM_PRESETS.clear();
            for (JsonElement elem : parsed.getAsJsonArray()) {
                if (!elem.isJsonObject()) continue;
                JsonObject o = elem.getAsJsonObject();
                String id = o.has("id") ? o.get("id").getAsString() : UUID.randomUUID().toString();
                String name = o.has("name") ? o.get("name").getAsString() : "Banner";
                String base = o.has("base") ? o.get("base").getAsString() : "white";
                List<BannerLayer> layers = new ArrayList<>();
                if (o.has("layers") && o.get("layers").isJsonArray()) {
                    for (JsonElement le : o.getAsJsonArray("layers")) {
                        if (!le.isJsonObject()) continue;
                        JsonObject lo = le.getAsJsonObject();
                        layers.add(new BannerLayer(
                                lo.has("p") ? lo.get("p").getAsString() : "border",
                                lo.has("c") ? lo.get("c").getAsString() : "white"
                        ));
                    }
                }
                CUSTOM_PRESETS.add(new BannerPreset(id, name, base, layers, false));
            }
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed to load banner_presets.json", t);
        }
    }

    public static void saveAsync() {
        Thread t = new Thread(LoomDesignerManager::saveSync, "StarClient-LoomDesigner-Save");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized void saveSync() {
        if (!loaded) return;
        File file = getStorageFile();
        if (file == null) return;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            JsonArray arr = new JsonArray();
            for (BannerPreset p : CUSTOM_PRESETS) {
                JsonObject o = new JsonObject();
                o.addProperty("id", p.id());
                o.addProperty("name", p.name());
                o.addProperty("base", p.baseColor());
                JsonArray la = new JsonArray();
                for (BannerLayer l : p.layers()) {
                    JsonObject lo = new JsonObject();
                    lo.addProperty("p", l.patternPath());
                    lo.addProperty("c", l.colorName());
                    la.add(lo);
                }
                o.add("layers", la);
                arr.add(o);
            }
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            File tmp = new File(parent, file.getName() + ".tmp");
            try (FileWriter writer = new FileWriter(tmp, StandardCharsets.UTF_8)) {
                gson.toJson(arr, writer);
            }
            if (file.exists()) file.delete();
            tmp.renameTo(file);
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed to save banner_presets.json", t);
        }
    }

    private static File getStorageFile() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameDirectory == null) return null;
        return new File(new File(mc.gameDirectory, StarClient.CONFIG_FOLDER), "banner_presets.json");
    }
}

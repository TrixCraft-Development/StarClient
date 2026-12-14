package net.starclient.cosmetics;

import net.starclient.util.DynamicTextureCompat;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class PresetCosmetics {
    private static final Map<String, DynamicTextureCompat> PRESET_TEXTURES = new HashMap<>();

    private PresetCosmetics() {
    }

    public static int toAbgr(int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) a = 255;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    public static Identifier getOrRegisterCape(String id) {
        Identifier fileId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/capes/" + id + ".png");
        Minecraft client = Minecraft.getInstance();
        client.getResourceManager();
        try {
            if (client.getResourceManager().getResource(fileId).isPresent()) {
                return fileId;
            }
        } catch (Exception ignored) {
        }
        if (PresetCosmetics.class.getResource("/assets/starclient/textures/capes/" + id + ".png") != null) {
            return fileId;
        }

        Identifier textureId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/capes/preset_" + id);
        if (PRESET_TEXTURES.containsKey("cape_" + id)) {
            return textureId;
        }

        NativeImage img = new NativeImage(64, 32, true);

        switch (id) {
            case "galaxy_nebula" -> generateGalaxyCape(img);
            case "cyber_neon" -> generateCyberNeonCape(img);
            case "crimson_flame" -> generateFlameCape(img);
            case "sakura_blossom" -> generateSakuraCape(img);
            case "void_abyssal" -> generateVoidCape(img);
            case "emerald_matrix" -> generateMatrixCape(img);
            case "animated_chroma" -> generateChromaCape(img, 0.0f);
            case "animated_cosmic" -> generateCosmicCape(img, 0.0f);
            case "pass_frostfall_mythic" -> generateSeasonalPassCape(img, 0.0f, 0xFF0B1F3A, 0xFF38BDF8, 0xFFE0F2FE);
            case "pass_astral_nova" -> generateSeasonalPassCape(img, 0.0f, 0xFF1A103D, 0xFFA855F7, 0xFF22D3EE);
            case "pass_solstice_flare" -> generateSeasonalPassCape(img, 0.0f, 0xFF291406, 0xFFF97316, 0xFFFDE047);
            case "pass_phantom_eclipse" -> generateSeasonalPassCape(img, 0.0f, 0xFF1E0B18, 0xFFEF4444, 0xFFFBBF24);
            default -> generateStarClientCape(img);
        }
        populateElytraFromCape(img);

        DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_preset_cape_" + id, img);
        tex.register(client.getTextureManager(), textureId);
        PRESET_TEXTURES.put("cape_" + id, tex);
        return textureId;
    }

    public static Identifier getOrRegisterWing(String id) {
        Identifier fileId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/wings/" + id + ".png");
        Minecraft client = Minecraft.getInstance();
        client.getResourceManager();
        try {
            if (client.getResourceManager().getResource(fileId).isPresent()) {
                return fileId;
            }
        } catch (Exception ignored) {
        }

        Identifier textureId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/wings/preset_" + id);
        if (PRESET_TEXTURES.containsKey("wing_" + id)) {
            return textureId;
        }

        NativeImage img = new NativeImage(64, 64, true);

        switch (id) {
            case "dragon_void" -> generateDragonWings(img);
            case "demon_flame" -> generateDemonWings(img);
            case "fairy_prismatic" -> generateFairyWings(img);
            case "cyber_mecha" -> generateStyledWingIcon(img, 0xFF0F172A, 0xFF22D3EE, 0xFF38BDF8, true);
            case "phoenix_solar" -> generateStyledWingIcon(img, 0xFF7C2D12, 0xFFF97316, 0xFFFDE047, true);
            case "frost_crystal" -> generateStyledWingIcon(img, 0xFF0C4A6E, 0xFF38BDF8, 0xFFE0F2FE, true);
            case "celestial_starlight" -> generateStyledWingIcon(img, 0xFF1E1B4B, 0xFFA855F7, 0xFF7DD3FC, true);
            case "monarch_butterfly" -> generateButterflyWingIcon(img);
            case "bone_wither" -> generateStyledWingIcon(img, 0xFF18181B, 0xFFD6D3D1, 0xFF52525B, false);
            case "sakura_petals" -> generateStyledWingIcon(img, 0xFF831843, 0xFFF472B6, 0xFFFCE7F3, true);
            case "steampunk_clockwork" -> generateStyledWingIcon(img, 0xFF451A03, 0xFFD97706, 0xFFFBBF24, false);
            default -> generateAngelWings(img);
        }

        DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_preset_wing_" + id, img);
        tex.register(client.getTextureManager(), textureId);
        PRESET_TEXTURES.put("wing_" + id, tex);
        return textureId;
    }

    public static Identifier getOrRegisterHeadwear(String id) {
        Identifier fileId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/headwear/" + id + ".png");
        Minecraft client = Minecraft.getInstance();
        client.getResourceManager();
        try {
            if (client.getResourceManager().getResource(fileId).isPresent()) {
                return fileId;
            }
        } catch (Exception ignored) {
        }

        Identifier textureId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/headwear/preset_" + id);
        if (PRESET_TEXTURES.containsKey("head_" + id)) {
            return textureId;
        }

        NativeImage img = new NativeImage(32, 32, true);

        switch (id) {
            case "demon_horns" -> generateHornsTexture(img);
            case "ninja_bandana" -> generateBandanaTexture(img);
            case "cat_ears" -> generateCatEarsTexture(img);
            case "royal_crown" -> generateRoyalCrownIcon(img);
            case "gaming_headset" -> generateGamingHeadsetIcon(img);
            case "wizard_hat" -> generateWizardHatIcon(img);
            case "samurai_kabuto" -> generateSamuraiKabutoIcon(img);
            case "cyber_visor" -> generateCyberVisorIcon(img);
            case "straw_hat" -> generateStrawHatIcon(img);
            case "bunny_ears" -> generateBunnyEarsIcon(img);
            case "astral_orbit" -> generateAstralOrbitIcon(img);
            default -> generateHaloTexture(img);
        }

        DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_preset_head_" + id, img);
        tex.register(client.getTextureManager(), textureId);
        PRESET_TEXTURES.put("head_" + id, tex);
        return textureId;
    }

    public static Identifier getOrRegisterPet(String id) {
        Identifier textureId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/pets/preset_" + id);
        if (PRESET_TEXTURES.containsKey("pet_" + id)) {
            return textureId;
        }

        Minecraft client = Minecraft.getInstance();
        NativeImage img = new NativeImage(32, 32, true);
        generatePetIcon(img, id);
        DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_preset_pet_" + id, img);
        tex.register(client.getTextureManager(), textureId);
        PRESET_TEXTURES.put("pet_" + id, tex);
        return textureId;
    }

    public static Identifier getOrRegisterAura(String id) {
        Identifier textureId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/auras/preset_" + id);
        if (PRESET_TEXTURES.containsKey("aura_" + id)) {
            return textureId;
        }

        Minecraft client = Minecraft.getInstance();
        NativeImage img = new NativeImage(32, 32, true);
        generateAuraIcon(img, id);
        DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_preset_aura_" + id, img);
        tex.register(client.getTextureManager(), textureId);
        PRESET_TEXTURES.put("aura_" + id, tex);
        return textureId;
    }

    public static Identifier getWhiteVoxelTexture() {
        Identifier textureId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/cosmetics/voxel_white");
        if (PRESET_TEXTURES.containsKey("voxel_white")) {
            return textureId;
        }
        Minecraft client = Minecraft.getInstance();
        NativeImage img = new NativeImage(16, 16, true);
        int white = toAbgr(0xFFFFFFFF);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.setPixel(x, y, white);
            }
        }
        DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_voxel_white", img);
        tex.register(client.getTextureManager(), textureId);
        PRESET_TEXTURES.put("voxel_white", tex);
        return textureId;
    }

    // Exact vanilla 24x22 Elytra UV silhouette mask (x: 22..45, y: 0..21 on a 64x32 cape sheet)
    private static final String[] ELYTRA_WING_MASK = {
            ".........#########......",
            "..........##............",
            "............########....",
            "............#########...",
            ".............#########..",
            ".............#########..",
            ".............#########..",
            ".............##########.",
            ".............##########.",
            ".............##########.",
            ".............##########.",
            "#.............##########",
            "#.............##########",
            "#.............##########",
            "#.............##########",
            "#.............##########",
            "#..............#########",
            "#..............#########",
            "#..............#########",
            "#...............########",
            "#...............########",
            "#................#######"
    };

    /**
     * Populates the vanilla Elytra wing UV region (x: 22..45, y: 0..21) on a 64x32 cape texture
     * by projecting the cape's outer face artwork (x: 1..10, y: 1..16) onto the authentic Elytra
     * wing silhouette so custom procedural capes seamlessly transform into matching Elytras.
     */
    private static void populateElytraFromCape(NativeImage img) {
        if (img == null || img.getWidth() < 46 || img.getHeight() < 22) return;
        int trimCol = img.getPixel(1, 1);

        for (int dy = 0; dy < ELYTRA_WING_MASK.length; dy++) {
            String row = ELYTRA_WING_MASK[dy];
            int minFill = -1;
            int maxFill = -1;
            for (int dx = 12; dx < row.length(); dx++) {
                if (row.charAt(dx) == '#') {
                    if (minFill < 0) minFill = dx;
                    maxFill = dx;
                }
            }

            for (int dx = 0; dx < row.length(); dx++) {
                int x = 22 + dx;
                if (row.charAt(dx) != '#') {
                    img.setPixel(x, dy, 0);
                    continue;
                }
                if (dy < 2 || dx == 0) {
                    // Top shoulder seam and thin outer wing edge
                    img.setPixel(x, dy, trimCol);
                } else {
                    int span = Math.max(1, maxFill - minFill);
                    int srcX = 1 + Math.clamp(((dx - minFill) * 9) / span, 0, 9);
                    int srcY = 1 + Math.clamp(((dy - 2) * 15) / 19, 0, 15);
                    int col = img.getPixel(srcX, srcY);
                    if (dx == minFill || dx == maxFill || dy == 2 || dy == 21) {
                        col = trimCol;
                    }
                    img.setPixel(x, dy, col);
                }
            }
        }
    }

    public static void tickAnimations(long ticks, Minecraft client) {
        if (PRESET_TEXTURES.isEmpty()) {
            return;
        }
        CosmeticManager cm = StarClient.getInstance() != null ? StarClient.getInstance().getCosmeticManager() : null;
        String activeCape = cm != null ? cm.getEquippedCape() : null;
        String previewCape = cm != null ? cm.getPreviewOverride(CosmeticType.CAPE) : null;
        if (!isAnimatedCapeId(activeCape) && !isAnimatedCapeId(previewCape)) {
            return;
        }
        // First-person gameplay cannot see own cape unless an inventory/cosmetic screen is open.
        if (client != null && client.gui.screen() == null && client.options != null
                && client.options.getCameraType().isFirstPerson()) {
            return;
        }
        // MC 26.3+ RenderPearl uploads go through GPU command encoders; throttle to 10 Hz to avoid buffer churn.
        if (net.starclient.mixin.StarMixinPlugin.isMinecraftAtLeast(26, 3) && (ticks & 1L) != 0L) {
            return;
        }

        // Animated Chroma Cape (shifts colors smoothly)
        DynamicTextureCompat chromaTex = PRESET_TEXTURES.get("cape_animated_chroma");
        if (chromaTex != null && ("animated_chroma".equals(activeCape) || "animated_chroma".equals(previewCape))) {
            float phase = (ticks % 100) / 100.0f;
            generateChromaCape(chromaTex.getPixels(), phase);
            populateElytraFromCape(chromaTex.getPixels());
            chromaTex.upload();
        }

        // Animated Cosmic Cape (pulsing star shimmer)
        DynamicTextureCompat cosmicTex = PRESET_TEXTURES.get("cape_animated_cosmic");
        if (cosmicTex != null && ("animated_cosmic".equals(activeCape) || "animated_cosmic".equals(previewCape))) {
            float pulse = (float) (Math.sin(ticks * 0.12) * 0.5 + 0.5);
            generateCosmicCape(cosmicTex.getPixels(), pulse);
            populateElytraFromCape(cosmicTex.getPixels());
            cosmicTex.upload();
        }

        // Seasonal Star Pass Mythic Capes
        if ("pass_frostfall_mythic".equals(activeCape) || "pass_frostfall_mythic".equals(previewCape)) {
            tickSeasonalCape("cape_pass_frostfall_mythic", ticks, 0xFF0B1F3A, 0xFF38BDF8, 0xFFE0F2FE);
        }
        if ("pass_astral_nova".equals(activeCape) || "pass_astral_nova".equals(previewCape)) {
            tickSeasonalCape("cape_pass_astral_nova", ticks, 0xFF1A103D, 0xFFA855F7, 0xFF22D3EE);
        }
        if ("pass_solstice_flare".equals(activeCape) || "pass_solstice_flare".equals(previewCape)) {
            tickSeasonalCape("cape_pass_solstice_flare", ticks, 0xFF291406, 0xFFF97316, 0xFFFDE047);
        }
        if ("pass_phantom_eclipse".equals(activeCape) || "pass_phantom_eclipse".equals(previewCape)) {
            tickSeasonalCape("cape_pass_phantom_eclipse", ticks, 0xFF1E0B18, 0xFFEF4444, 0xFFFBBF24);
        }
    }

    private static boolean isAnimatedCapeId(String id) {
        return id != null && (id.startsWith("animated_") || id.startsWith("pass_"));
    }

    /**
     * Releases GPU resources for unused dynamic cosmetic textures (animated/previewed capes, wings, headwear)
     * when leaving a world or changing dimensions so GPU memory stays lean.
     */
    public static int releaseInactiveDynamicTextures(Minecraft client) {
        if (PRESET_TEXTURES.isEmpty()) {
            return 0;
        }
        CosmeticManager cm = StarClient.getInstance() != null ? StarClient.getInstance().getCosmeticManager() : null;
        String keepCape = cm != null ? cm.getEquippedCape() : null;
        String keepWing = cm != null ? cm.getEquippedWings() : null;
        String keepHead = cm != null ? cm.getEquippedHeadwear() : null;

        int released = 0;
        java.util.Iterator<Map.Entry<String, DynamicTextureCompat>> it = PRESET_TEXTURES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, DynamicTextureCompat> entry = it.next();
            String key = entry.getKey();
            Identifier texId = null;
            if (key.startsWith("cape_")) {
                String id = key.substring(5);
                if (id.equals(keepCape)) continue;
                texId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/capes/preset_" + id);
            } else if (key.startsWith("wing_")) {
                String id = key.substring(5);
                if (id.equals(keepWing)) continue;
                texId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/wings/preset_" + id);
            } else if (key.startsWith("head_")) {
                String id = key.substring(5);
                if (id.equals(keepHead)) continue;
                texId = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/headwear/preset_" + id);
            }
            it.remove();
            if (client != null && texId != null) {
                try {
                    client.getTextureManager().release(texId);
                } catch (Throwable ignored) {}
            }
            try {
                entry.getValue().close();
            } catch (Throwable ignored) {}
            released++;
        }
        return released;
    }

    private static void tickSeasonalCape(String key, long ticks, int bgArgb, int primaryArgb, int accentArgb) {
        DynamicTextureCompat tex = PRESET_TEXTURES.get(key);
        if (tex != null) {
            float phase = (ticks % 120) / 120.0f;
            generateSeasonalPassCape(tex.getPixels(), phase, bgArgb, primaryArgb, accentArgb);
            populateElytraFromCape(tex.getPixels());
            tex.upload();
        }
    }

    private static void generateSeasonalPassCape(NativeImage img, float phase, int bgArgb, int primaryArgb, int accentArgb) {
        fillBaseCape(img, bgArgb, primaryArgb);
        int pR = (primaryArgb >>> 16) & 0xFF;
        int pG = (primaryArgb >>> 8) & 0xFF;
        int pB = primaryArgb & 0xFF;
        int aR = (accentArgb >>> 16) & 0xFF;
        int aG = (accentArgb >>> 8) & 0xFF;
        int aB = accentArgb & 0xFF;
        for (int y = 2; y <= 15; y++) {
            float wave = (float) (Math.sin((phase * 6.283185f) + (y * 0.45f)) * 0.5 + 0.5);
            int r = Math.clamp(Math.round(pR * (1.0f - wave) + aR * wave), 0, 255);
            int g = Math.clamp(Math.round(pG * (1.0f - wave) + aG * wave), 0, 255);
            int b = Math.clamp(Math.round(pB * (1.0f - wave) + aB * wave), 0, 255);
            int rowCol = toAbgr(0xFF000000 | (r << 16) | (g << 8) | b);
            for (int x = 2; x <= 9; x++) {
                img.setPixel(x, y, rowCol);
            }
            for (int x = 13; x <= 20; x++) {
                img.setPixel(x, y, rowCol);
            }
        }
        int starCol = toAbgr(accentArgb);
        drawCosmicStar(img, 5, starCol, toAbgr(primaryArgb));
        drawCosmicStar(img, 16, starCol, toAbgr(primaryArgb));
    }

    private static void fillBaseCape(NativeImage img, int bgArgb, int trimArgb) {
        int bg = toAbgr(bgArgb);
        int trim = toAbgr(trimArgb);

        // Fill all cape surfaces (0..21, 0..16)
        for (int x = 0; x <= 21; x++) {
            for (int y = 0; y <= 16; y++) {
                img.setPixel(x, y, bg);
            }
        }

        // Outer surface trim (x: 1..10, y: 1..16) - this faces OUTWARD (top)
        for (int x = 1; x <= 10; x++) {
            img.setPixel(x, 1, trim);
            img.setPixel(x, 16, trim);
        }
        for (int y = 1; y <= 16; y++) {
            img.setPixel(1, y, trim);
            img.setPixel(10, y, trim);
        }

        // Inner surface trim (x: 12..21, y: 1..16) - underside facing player back
        for (int x = 12; x <= 21; x++) {
            img.setPixel(x, 1, trim);
            img.setPixel(x, 16, trim);
        }
        for (int y = 1; y <= 16; y++) {
            img.setPixel(12, y, trim);
            img.setPixel(21, y, trim);
        }
    }

    private static void drawStarEmblem(NativeImage img, int cx, int cyan, int white, int darkBlue) {
        img.setPixel(cx, 8, white);
        img.setPixel(cx + 1, 8, white);
        img.setPixel(cx, 8 + 1, white);
        img.setPixel(cx + 1, 8 + 1, white);

        img.setPixel(cx, 8 - 2, cyan);
        img.setPixel(cx + 1, 8 - 2, cyan);
        img.setPixel(cx, 8 - 1, cyan);
        img.setPixel(cx + 1, 8 - 1, cyan);

        img.setPixel(cx, 8 + 2, cyan);
        img.setPixel(cx + 1, 8 + 2, cyan);
        img.setPixel(cx, 8 + 3, cyan);
        img.setPixel(cx + 1, 8 + 3, cyan);

        img.setPixel(cx - 2, 8, cyan);
        img.setPixel(cx - 1, 8, cyan);
        img.setPixel(cx - 2, 8 + 1, cyan);
        img.setPixel(cx - 1, 8 + 1, cyan);

        img.setPixel(cx + 2, 8, cyan);
        img.setPixel(cx + 3, 8, cyan);
        img.setPixel(cx + 2, 8 + 1, cyan);
        img.setPixel(cx + 3, 8 + 1, cyan);

        img.setPixel(cx - 1, 8 - 1, darkBlue);
        img.setPixel(cx + 2, 8 - 1, darkBlue);
        img.setPixel(cx - 1, 8 + 2, darkBlue);
        img.setPixel(cx + 2, 8 + 2, darkBlue);
    }

    private static void generateStarClientCape(NativeImage img) {
        fillBaseCape(img, 0xFF0F172A, 0xFF38BDF8); // Slate 900 background, Sky blue trim

        int cyan = toAbgr(0xFF38BDF8);
        int white = toAbgr(0xFFFFFFFF);
        int darkBlue = toAbgr(0xFF1E293B);

        // Outer surface (cx=5, cy=8) - Top / Outside face
        drawStarEmblem(img, 5, cyan, white, darkBlue);
        // Inner surface (cx=16, cy=8) - Underside face
        drawStarEmblem(img, 16, cyan, white, darkBlue);
    }

    private static void generateGalaxyCape(NativeImage img) {
        fillBaseCape(img, 0xFF1E112A, 0xFFA855F7);
        int star1 = toAbgr(0xFFE9D5FF);
        int star2 = toAbgr(0xFF38BDF8);
        int violet = toAbgr(0xFF7E22CE);
        int pink = toAbgr(0xFFEC4899);

        // Nebula cloud on outer (x: 2..9) & inner (x: 13..20)
        for (int y = 3; y <= 14; y++) {
            for (int x = 2; x <= 9; x++) {
                img.setPixel(x, y, ((x + y) % 3 == 0) ? violet : pink);
            }
            for (int x = 13; x <= 20; x++) {
                img.setPixel(x, y, ((x + y) % 3 == 0) ? violet : pink);
            }
        }
        // Outer stars
        img.setPixel(3, 4, star1);
        img.setPixel(7, 6, star2);
        img.setPixel(4, 10, star1);
        img.setPixel(8, 12, star2);
        img.setPixel(5, 14, star1);

        // Inner stars
        img.setPixel(14, 4, star1);
        img.setPixel(18, 6, star2);
        img.setPixel(15, 10, star1);
        img.setPixel(19, 12, star2);
        img.setPixel(16, 14, star1);
    }

    private static void generateCyberNeonCape(NativeImage img) {
        fillBaseCape(img, 0xFF090D16, 0xFF06B6D4);
        int magenta = toAbgr(0xFFEC4899);
        int cyan = toAbgr(0xFF06B6D4);

        for (int y = 3; y <= 15; y += 3) {
            for (int x = 2; x <= 9; x++) img.setPixel(x, y, magenta);
            for (int x = 13; x <= 20; x++) img.setPixel(x, y, magenta);
        }
        for (int y = 2; y <= 15; y++) {
            img.setPixel(3, y, cyan);
            img.setPixel(6, y, cyan);
            img.setPixel(9, y, cyan);
            img.setPixel(14, y, cyan);
            img.setPixel(17, y, cyan);
            img.setPixel(20, y, cyan);
        }
    }

    private static void generateFlameCape(NativeImage img) {
        fillBaseCape(img, 0xFF1C0A0A, 0xFFEA580C);
        int gold = toAbgr(0xFFFACC15);
        int orange = toAbgr(0xFFF97316);
        int red = toAbgr(0xFFDC2626);

        // Outer surface (x: 2..9)
        for (int x = 2; x <= 9; x++) {
            img.setPixel(x, 15, gold);
            img.setPixel(x, 14, gold);
            img.setPixel(x, 13, orange);
            img.setPixel(x, 12, orange);
            img.setPixel(x, 11, red);
            if (x % 2 == 1) {
                img.setPixel(x, 10, orange);
                img.setPixel(x, 9, red);
                img.setPixel(x, 7, gold);
            }
        }
        // Inner surface (x: 13..20)
        for (int x = 13; x <= 20; x++) {
            img.setPixel(x, 15, gold);
            img.setPixel(x, 14, gold);
            img.setPixel(x, 13, orange);
            img.setPixel(x, 12, orange);
            img.setPixel(x, 11, red);
            if (x % 2 == 0) {
                img.setPixel(x, 10, orange);
                img.setPixel(x, 9, red);
                img.setPixel(x, 7, gold);
            }
        }
    }

    private static void generateSakuraCape(NativeImage img) {
        fillBaseCape(img, 0xFF2A1520, 0xFFF472B6);
        int petal1 = toAbgr(0xFFFBCFE8);
        int petal2 = toAbgr(0xFFF472B6);
        int white = toAbgr(0xFFFFFFFF);

        // Outer blossoms
        img.setPixel(4, 4, petal1);
        img.setPixel(5, 4, white);
        img.setPixel(4, 5, petal2);
        img.setPixel(7, 7, petal1);
        img.setPixel(8, 8, petal2);
        img.setPixel(3, 10, petal2);
        img.setPixel(3, 11, petal1);
        img.setPixel(6, 13, petal1);
        img.setPixel(7, 13, white);
        img.setPixel(6, 14, petal2);

        // Inner blossoms
        img.setPixel(15, 4, petal1);
        img.setPixel(16, 4, white);
        img.setPixel(15, 5, petal2);
        img.setPixel(18, 7, petal1);
        img.setPixel(19, 8, petal2);
        img.setPixel(14, 10, petal2);
        img.setPixel(14, 11, petal1);
        img.setPixel(17, 13, petal1);
        img.setPixel(18, 13, white);
        img.setPixel(17, 14, petal2);
    }

    private static void drawVoidEye(NativeImage img, int cx, int tealGlow, int tealCore, int purple) {
        img.setPixel(cx, 8, purple);
        img.setPixel(cx + 1, 8, purple);
        img.setPixel(cx, 8 + 1, purple);
        img.setPixel(cx + 1, 8 + 1, purple);

        img.setPixel(cx - 1, 8, tealGlow);
        img.setPixel(cx + 2, 8, tealGlow);
        img.setPixel(cx - 1, 8 + 1, tealGlow);
        img.setPixel(cx + 2, 8 + 1, tealGlow);

        img.setPixel(cx, 8 - 1, tealCore);
        img.setPixel(cx + 1, 8 - 1, tealCore);
        img.setPixel(cx, 8 + 2, tealCore);
        img.setPixel(cx + 1, 8 + 2, tealCore);
    }

    private static void generateVoidCape(NativeImage img) {
        fillBaseCape(img, 0xFF050508, 0xFF14B8A6);
        int tealGlow = toAbgr(0xFF2DD4BF);
        int tealCore = toAbgr(0xFF5EEAD4);
        int purple = toAbgr(0xFF6B21A8);

        drawVoidEye(img, 5, tealGlow, tealCore, purple);
        drawVoidEye(img, 16, tealGlow, tealCore, purple);
    }

    private static void generateMatrixCape(NativeImage img) {
        fillBaseCape(img, 0xFF030704, 0xFF22C55E);
        int neonGreen = toAbgr(0xFF4ADE80);
        int darkGreen = toAbgr(0xFF15803D);

        // Outer (x: 2..9)
        for (int x = 2; x <= 9; x += 2) {
            for (int y = 2; y <= 15; y++) {
                img.setPixel(x, y, ((x + y) % 3 == 0) ? neonGreen : darkGreen);
            }
        }
        // Inner (x: 13..20)
        for (int x = 13; x <= 20; x += 2) {
            for (int y = 2; y <= 15; y++) {
                img.setPixel(x, y, ((x + y) % 3 == 0) ? neonGreen : darkGreen);
            }
        }
    }

    private static void generateChromaCape(NativeImage img, float phase) {
        fillBaseCape(img, 0xFF0F172A, 0xFFFFFFFF);
        for (int y = 2; y <= 15; y++) {
            float hue = (phase + (y / 14.0f)) % 1.0f;
            int rgb = java.awt.Color.HSBtoRGB(hue, 0.85f, 1.0f);
            int abgr = toAbgr(0xFF000000 | (rgb & 0x00FFFFFF));
            for (int x = 1; x <= 10; x++) {
                img.setPixel(x, y, abgr);
            }
            for (int x = 12; x <= 21; x++) {
                img.setPixel(x, y, abgr);
            }
        }
    }

    private static void drawCosmicStar(NativeImage img, int cx, int starCol, int cyan) {
        img.setPixel(cx, 8, starCol);
        img.setPixel(cx + 1, 8, starCol);
        img.setPixel(cx, 8 + 1, starCol);
        img.setPixel(cx + 1, 8 + 1, starCol);

        img.setPixel(cx, 8 - 2, cyan);
        img.setPixel(cx + 1, 8 - 2, cyan);
        img.setPixel(cx, 8 + 3, cyan);
        img.setPixel(cx + 1, 8 + 3, cyan);
        img.setPixel(cx - 2, 8, cyan);
        img.setPixel(cx + 3, 8, cyan);
    }

    private static void generateCosmicCape(NativeImage img, float pulse) {
        fillBaseCape(img, 0xFF0B0F19, 0xFF38BDF8);
        int starCol = toAbgr(0xFF000000 | (Math.round(255 * (0.4f + pulse * 0.6f)) << 16) | (Math.round(255 * (0.7f + pulse * 0.3f)) << 8) | 255);
        int cyan = toAbgr(0xFF38BDF8);

        drawCosmicStar(img, 5, starCol, cyan);
        drawCosmicStar(img, 16, starCol, cyan);
    }

    // --- WINGS TEXTURE GENERATORS ---

    private static void generateDragonWings(NativeImage img) {
        int darkPurple = toAbgr(0xFF1E0A3C);
        int deepViolet = toAbgr(0xFF3B0764);
        int neonPurple = toAbgr(0xFFA855F7);
        int boneCol = toAbgr(0xFF11071F);

        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                img.setPixel(x, y, 0); // Transparent base
            }
        }

        for (int y = 4; y < 60; y++) {
            for (int x = 4; x < 60; x++) {
                if (x + y > 30 && x - y < 40) {
                    int col = ((x * y) % 7 == 0) ? neonPurple : (x % 4 == 0 ? deepViolet : darkPurple);
                    img.setPixel(x, y, col);
                }
            }
        }
        for (int i = 4; i < 56; i++) {
            img.setPixel(i, 4 + (i / 4), boneCol);
            img.setPixel(i, 5 + (i / 4), boneCol);
            img.setPixel(20 + (i / 2), i, boneCol);
        }
    }

    private static void generateAngelWings(NativeImage img) {
        int pureWhite = toAbgr(0xFFFFFFFF);
        int softBlue = toAbgr(0xFFBAE6FD);
        int skyCyan = toAbgr(0xFF38BDF8);

        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                if (x + y > 24 && x - y < 45) {
                    int col = (y % 6 < 3) ? pureWhite : ((x + y) % 4 == 0 ? skyCyan : softBlue);
                    img.setPixel(x, y, col);
                } else {
                    img.setPixel(x, y, 0);
                }
            }
        }
    }

    private static void generateDemonWings(NativeImage img) {
        int deepBlack = toAbgr(0xFF18181B);
        int darkRed = toAbgr(0xFF7F1D1D);
        int fieryOrange = toAbgr(0xFFEA580C);
        int moltenYellow = toAbgr(0xFFFACC15);

        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                if (x + y > 28 && x - y < 42) {
                    int col = ((x + y) % 9 == 0) ? moltenYellow : ((x * y) % 5 == 0 ? fieryOrange : (y % 3 == 0 ? darkRed : deepBlack));
                    img.setPixel(x, y, col);
                } else {
                    img.setPixel(x, y, 0);
                }
            }
        }
    }

    private static void generateFairyWings(NativeImage img) {
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                if (x + y > 25 && x - y < 45) {
                    float hue = ((x * 0.03f) + (y * 0.02f)) % 1.0f;
                    int rgb = java.awt.Color.HSBtoRGB(hue, 0.6f, 1.0f);
                    int abgr = (180 << 24) | toAbgr(0xFF000000 | (rgb & 0x00FFFFFF));
                    img.setPixel(x, y, abgr);
                } else {
                    img.setPixel(x, y, 0);
                }
            }
        }
    }

    // --- HEADWEAR TEXTURE GENERATORS ---

    private static void generateHaloTexture(NativeImage img) {
        int gold = toAbgr(0xFFFACC15);
        int lightGold = toAbgr(0xFFFEF08A);
        int amber = toAbgr(0xFFD97706);

        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                int col = (y < 4 || y > 28 || x < 4 || x > 28) ? amber : ((x + y) % 2 == 0 ? gold : lightGold);
                img.setPixel(x, y, col);
            }
        }
    }

    private static void generateHornsTexture(NativeImage img) {
        int darkObsidian = toAbgr(0xFF09090B);
        int crimson = toAbgr(0xFFDC2626);
        int red = toAbgr(0xFF991B1B);

        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                int col = (y < 12) ? crimson : (y < 22 ? red : darkObsidian);
                img.setPixel(x, y, col);
            }
        }
    }

    private static void generateBandanaTexture(NativeImage img) {
        int darkCloth = toAbgr(0xFF0F172A);
        int cyan = toAbgr(0xFF38BDF8);

        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                int col = (y >= 12 && y <= 20) ? ((x >= 12 && x <= 20) ? cyan : darkCloth) : darkCloth;
                img.setPixel(x, y, col);
            }
        }
    }

    private static void generateCatEarsTexture(NativeImage img) {
        int outerFur = toAbgr(0xFF1E293B);
        int innerPink = toAbgr(0xFFF472B6);
        int softWhite = toAbgr(0xFFFFFFFF);

        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                if (x >= 6 && x <= 26 && y >= 8 && y <= 28) {
                    img.setPixel(x, y, (x >= 10 && x <= 22 && y >= 12 && y <= 24) ? innerPink : softWhite);
                } else {
                    img.setPixel(x, y, outerFur);
                }
            }
        }
    }

    private static void fillRect(NativeImage img, int x0, int y0, int w, int h, int argb) {
        int col = toAbgr(argb);
        int maxX = Math.min(img.getWidth(), x0 + w);
        int maxY = Math.min(img.getHeight(), y0 + h);
        for (int y = Math.max(0, y0); y < maxY; y++) {
            for (int x = Math.max(0, x0); x < maxX; x++) {
                img.setPixel(x, y, col);
            }
        }
    }

    private static void generateStyledWingIcon(NativeImage img, int outerArgb, int midArgb, int glowArgb, boolean semiTransparent) {
        int alphaPrefix = semiTransparent ? 0xD8000000 : 0xFF000000;
        int outer = (alphaPrefix) | toAbgr(outerArgb) & 0x00FFFFFF;
        int mid = (alphaPrefix) | toAbgr(midArgb) & 0x00FFFFFF;
        int glow = toAbgr(glowArgb);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                if (x + y > 24 && x - y < 44 && x > 4 && y < 60) {
                    int c = ((x + y) % 11 == 0 || y < 12) ? glow : ((x % 5 == 0 || y % 6 < 2) ? mid : outer);
                    img.setPixel(x, y, c);
                } else {
                    img.setPixel(x, y, 0);
                }
            }
        }
    }

    private static void generateButterflyWingIcon(NativeImage img) {
        int border = toAbgr(0xFF18181B);
        int orange = toAbgr(0xFFF97316);
        int gold = toAbgr(0xFFFACC15);
        int spot = toAbgr(0xFFFEF3C7);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                boolean upper = (x > 8 && y > 6 && y < 34 && x + y > 24);
                boolean lower = (x > 16 && y >= 34 && y < 56 && x - y < 22);
                if (upper || lower) {
                    boolean edge = x < 12 || x > 56 || y < 9 || y > 53 || (x + y) % 13 == 0;
                    int c = edge ? border : (((x - 28) * (x - 28) + (y - 20) * (y - 20)) < 16 ? spot : (y < 28 ? orange : gold));
                    img.setPixel(x, y, c);
                } else {
                    img.setPixel(x, y, 0);
                }
            }
        }
    }

    private static void generateRoyalCrownIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF18181B);
        fillRect(img, 3, 17, 26, 10, 0xFFFACC15);
        fillRect(img, 3, 9, 5, 9, 0xFFFACC15);
        fillRect(img, 13, 6, 6, 12, 0xFFFEF08A);
        fillRect(img, 24, 9, 5, 9, 0xFFFACC15);
        fillRect(img, 14, 19, 4, 5, 0xFFEF4444);
        fillRect(img, 6, 20, 3, 3, 0xFF38BDF8);
        fillRect(img, 23, 20, 3, 3, 0xFF38BDF8);
    }

    private static void generateGamingHeadsetIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF0F172A);
        fillRect(img, 6, 4, 20, 4, 0xFF334155);
        fillRect(img, 4, 8, 5, 16, 0xFF1E293B);
        fillRect(img, 23, 8, 5, 16, 0xFF1E293B);
        fillRect(img, 5, 11, 3, 10, 0xFF22D3EE);
        fillRect(img, 24, 11, 3, 10, 0xFFA855F7);
        fillRect(img, 7, 22, 10, 2, 0xFF64748B);
    }

    private static void generateWizardHatIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF1E1B4B);
        fillRect(img, 13, 3, 6, 7, 0xFF6D28D9);
        fillRect(img, 9, 10, 14, 10, 0xFF7C3AED);
        fillRect(img, 6, 19, 20, 3, 0xFFFACC15);
        fillRect(img, 2, 22, 28, 5, 0xFF5B21B6);
    }

    private static void generateSamuraiKabutoIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF1C1917);
        fillRect(img, 4, 10, 24, 16, 0xFF991B1B);
        fillRect(img, 7, 13, 18, 12, 0xFF18181B);
        fillRect(img, 6, 4, 4, 9, 0xFFFACC15);
        fillRect(img, 22, 4, 4, 9, 0xFFFACC15);
        fillRect(img, 10, 8, 12, 3, 0xFFFEF08A);
    }

    private static void generateCyberVisorIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF090D16);
        fillRect(img, 2, 10, 28, 12, 0xFF06B6D4);
        fillRect(img, 4, 12, 24, 8, 0xFF38BDF8);
        fillRect(img, 6, 14, 8, 2, 0xFFFFFFFF);
    }

    private static void generateStrawHatIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF1E293B);
        fillRect(img, 7, 7, 18, 12, 0xFFFDE047);
        fillRect(img, 7, 16, 18, 3, 0xFFDC2626);
        fillRect(img, 2, 19, 28, 5, 0xFFEAB308);
    }

    private static void generateBunnyEarsIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF312E81);
        fillRect(img, 6, 3, 7, 24, 0xFFF8FAFC);
        fillRect(img, 19, 3, 7, 24, 0xFFF8FAFC);
        fillRect(img, 8, 7, 3, 17, 0xFFF472B6);
        fillRect(img, 21, 7, 3, 17, 0xFFF472B6);
    }

    private static void generateAstralOrbitIcon(NativeImage img) {
        fillRect(img, 0, 0, 32, 32, 0xFF0B0F19);
        fillRect(img, 11, 11, 10, 10, 0xFF22D3EE);
        fillRect(img, 4, 6, 5, 5, 0xFFFACC15);
        fillRect(img, 23, 6, 5, 5, 0xFFA855F7);
        fillRect(img, 5, 22, 4, 4, 0xFF38BDF8);
        fillRect(img, 23, 22, 4, 4, 0xFFFDE047);
    }

    private static void generatePetIcon(NativeImage img, String id) {
        switch (id) {
            case "pet_star_wisp" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF090D1E);
                fillRect(img, 9, 9, 14, 14, 0xFF38BDF8);
                fillRect(img, 12, 5, 8, 22, 0xFFFDE047);
                fillRect(img, 5, 12, 22, 8, 0xFFFDE047);
                fillRect(img, 12, 12, 8, 8, 0xFFFFFFFF);
            }
            case "pet_mini_dragon" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF140C24);
                fillRect(img, 6, 8, 20, 18, 0xFF1E1B2E);
                fillRect(img, 8, 15, 5, 4, 0xFFC084FC);
                fillRect(img, 19, 15, 5, 4, 0xFFC084FC);
                fillRect(img, 9, 4, 4, 5, 0xFF475569);
                fillRect(img, 19, 4, 4, 5, 0xFF475569);
            }
            case "pet_cyber_drone" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF0B1120);
                fillRect(img, 3, 5, 8, 3, 0xFF22D3EE);
                fillRect(img, 21, 5, 8, 3, 0xFF22D3EE);
                fillRect(img, 7, 10, 18, 14, 0xFF334155);
                fillRect(img, 10, 14, 12, 6, 0xFF38BDF8);
            }
            case "pet_phoenix_chick" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF2B0E07);
                fillRect(img, 7, 8, 18, 17, 0xFFF97316);
                fillRect(img, 10, 12, 12, 10, 0xFFFACC15);
                fillRect(img, 13, 18, 6, 4, 0xFFFDE047);
                fillRect(img, 10, 14, 3, 3, 0xFF18181B);
                fillRect(img, 19, 14, 3, 3, 0xFF18181B);
            }
            case "pet_mini_wolf" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF1E293B);
                fillRect(img, 6, 8, 20, 18, 0xFFE2E8F0);
                fillRect(img, 6, 4, 6, 5, 0xFFCBD5E1);
                fillRect(img, 20, 4, 6, 5, 0xFFCBD5E1);
                fillRect(img, 11, 18, 10, 7, 0xFF94A3B8);
                fillRect(img, 9, 13, 3, 3, 0xFF0F172A);
                fillRect(img, 20, 13, 3, 3, 0xFF0F172A);
                fillRect(img, 8, 26, 16, 4, 0xFFDC2626);
            }
            case "pet_arctic_fox" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF0F172A);
                fillRect(img, 6, 9, 20, 17, 0xFFF8FAFC);
                fillRect(img, 5, 4, 6, 6, 0xFFBAE6FD);
                fillRect(img, 21, 4, 6, 6, 0xFFBAE6FD);
                fillRect(img, 11, 18, 10, 6, 0xFFE2E8F0);
                fillRect(img, 9, 14, 3, 3, 0xFF0284C7);
                fillRect(img, 20, 14, 3, 3, 0xFF0284C7);
            }
            case "pet_calico_cat" -> {
                fillRect(img, 0, 0, 32, 32, 0xFF1E1B2E);
                fillRect(img, 6, 9, 20, 17, 0xFFFEF3C7);
                fillRect(img, 6, 9, 9, 9, 0xFFF97316);
                fillRect(img, 18, 16, 8, 10, 0xFF292524);
                fillRect(img, 7, 5, 5, 5, 0xFFF97316);
                fillRect(img, 20, 5, 5, 5, 0xFF292524);
                fillRect(img, 14, 18, 4, 3, 0xFFF472B6);
            }
            default -> { // pet_mini_golem
                fillRect(img, 0, 0, 32, 32, 0xFF1E293B);
                fillRect(img, 6, 6, 20, 21, 0xFFCBD5E1);
                fillRect(img, 10, 14, 3, 3, 0xFFDC2626);
                fillRect(img, 19, 14, 3, 3, 0xFFDC2626);
                fillRect(img, 13, 18, 6, 8, 0xFF94A3B8);
                fillRect(img, 7, 7, 6, 4, 0xFF22C55E);
            }
        }
    }

    private static void generateAuraIcon(NativeImage img, String id) {
        int bg;
        int primary;
        int secondary;
        switch (id) {
            case "stardust" -> { bg = 0xFF0B1026; primary = 0xFFFDE047; secondary = 0xFFFFFFFF; }
            case "hearts" -> { bg = 0xFF270B18; primary = 0xFFFB7185; secondary = 0xFFFDA4AF; }
            case "flame" -> { bg = 0xFF270D06; primary = 0xFFF97316; secondary = 0xFFFACC15; }
            case "snow" -> { bg = 0xFF0A1E30; primary = 0xFF7DD3FC; secondary = 0xFFE0F2FE; }
            case "portal" -> { bg = 0xFF16092B; primary = 0xFFA855F7; secondary = 0xFFE9D5FF; }
            case "chroma" -> { bg = 0xFF0E1328; primary = 0xFF22D3EE; secondary = 0xFFC084FC; }
            case "sakura_swirl" -> { bg = 0xFF2B0F1E; primary = 0xFFF472B6; secondary = 0xFFFCE7F3; }
            case "emerald_wisps" -> { bg = 0xFF062319; primary = 0xFF10B981; secondary = 0xFFA7F3D0; }
            case "cyber_matrix" -> { bg = 0xFF071923; primary = 0xFF22D3EE; secondary = 0xFF10B981; }
            case "lightning_storm" -> { bg = 0xFF0F172A; primary = 0xFF38BDF8; secondary = 0xFFE0F2FE; }
            case "solar_eclipse" -> { bg = 0xFF1C1004; primary = 0xFFFBBF24; secondary = 0xFF18181B; }
            default -> { bg = 0xFF0F0B28; primary = 0xFF818CF8; secondary = 0xFF38BDF8; } // celestial_nova
        }
        fillRect(img, 0, 0, 32, 32, bg);
        // Outer orbital ring
        for (int i = 0; i < 24; i++) {
            double a = (Math.PI * 2.0 * i) / 24.0;
            int rx = (int) Math.round(16 + Math.cos(a) * 10);
            int ry = (int) Math.round(16 + Math.sin(a) * 10);
            fillRect(img, rx - 1, ry - 1, 2, 2, (i % 4 == 0) ? secondary : primary);
        }
        // Orbiting particle nodes & bright center core
        fillRect(img, 4, 14, 4, 4, secondary);
        fillRect(img, 24, 14, 4, 4, secondary);
        fillRect(img, 14, 4, 4, 4, primary);
        fillRect(img, 14, 24, 4, 4, primary);
        fillRect(img, 13, 13, 6, 6, primary);
        fillRect(img, 14, 14, 4, 4, secondary);
    }

    public static void exportDefaultTexturesIfMissing() {
        if (StartupOptimizer.isDeferNonEssentialClientInit()
                && !FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        Path capesDir = Path.of("src/main/resources/assets/starclient/textures/capes");
        Path wingsDir = Path.of("src/main/resources/assets/starclient/textures/wings");
        Path headwearDir = Path.of("src/main/resources/assets/starclient/textures/headwear");
        try {
            if (!Files.exists(Path.of("src/main/resources"))) return;
            Files.createDirectories(capesDir);
            Files.createDirectories(wingsDir);
            Files.createDirectories(headwearDir);

            // Capes (64x32)
            exportCapeIfMissing(capesDir, "starclient_official", PresetCosmetics::generateStarClientCape);
            exportCapeIfMissing(capesDir, "galaxy_nebula", PresetCosmetics::generateGalaxyCape);
            exportCapeIfMissing(capesDir, "cyber_neon", PresetCosmetics::generateCyberNeonCape);
            exportCapeIfMissing(capesDir, "crimson_flame", PresetCosmetics::generateFlameCape);
            exportCapeIfMissing(capesDir, "sakura_blossom", PresetCosmetics::generateSakuraCape);
            exportCapeIfMissing(capesDir, "void_abyssal", PresetCosmetics::generateVoidCape);
            exportCapeIfMissing(capesDir, "emerald_matrix", PresetCosmetics::generateMatrixCape);
            exportCapeIfMissing(capesDir, "animated_chroma", img -> generateChromaCape(img, 0.0f));
            exportCapeIfMissing(capesDir, "animated_cosmic", img -> generateCosmicCape(img, 0.0f));
            exportCapeIfMissing(capesDir, "pass_frostfall_mythic", img -> generateSeasonalPassCape(img, 0.0f, 0xFF0B1F3A, 0xFF38BDF8, 0xFFE0F2FE));
            exportCapeIfMissing(capesDir, "pass_astral_nova", img -> generateSeasonalPassCape(img, 0.0f, 0xFF1A103D, 0xFFA855F7, 0xFF22D3EE));
            exportCapeIfMissing(capesDir, "pass_solstice_flare", img -> generateSeasonalPassCape(img, 0.0f, 0xFF291406, 0xFFF97316, 0xFFFDE047));
            exportCapeIfMissing(capesDir, "pass_phantom_eclipse", img -> generateSeasonalPassCape(img, 0.0f, 0xFF1E0B18, 0xFFEF4444, 0xFFFBBF24));

            // Wings (64x64)
            exportWingIfMissing(wingsDir, "dragon_void", PresetCosmetics::generateDragonWings);
            exportWingIfMissing(wingsDir, "angel_light", PresetCosmetics::generateAngelWings);
            exportWingIfMissing(wingsDir, "demon_flame", PresetCosmetics::generateDemonWings);
            exportWingIfMissing(wingsDir, "fairy_prismatic", PresetCosmetics::generateFairyWings);

            // Headwear (32x32)
            exportHeadwearIfMissing(headwearDir, "angel_halo", PresetCosmetics::generateHaloTexture);
            exportHeadwearIfMissing(headwearDir, "demon_horns", PresetCosmetics::generateHornsTexture);
            exportHeadwearIfMissing(headwearDir, "ninja_bandana", PresetCosmetics::generateBandanaTexture);
            exportHeadwearIfMissing(headwearDir, "cat_ears", PresetCosmetics::generateCatEarsTexture);
        } catch (Exception ignored) {}
    }

    private static void exportCapeIfMissing(Path dir, String id, java.util.function.Consumer<NativeImage> generator) {
        Path target = dir.resolve(id + ".png");
        if (Files.exists(target)) return;
        try (NativeImage img = new NativeImage(64, 32, true)) {
            generator.accept(img);
            populateElytraFromCape(img);
            img.writeToFile(target);
        } catch (Exception ignored) {}
    }

    private static void exportWingIfMissing(Path dir, String id, java.util.function.Consumer<NativeImage> generator) {
        Path target = dir.resolve(id + ".png");
        if (Files.exists(target)) return;
        try (NativeImage img = new NativeImage(64, 64, true)) {
            generator.accept(img);
            img.writeToFile(target);
        } catch (Exception ignored) {}
    }

    private static void exportHeadwearIfMissing(Path dir, String id, java.util.function.Consumer<NativeImage> generator) {
        Path target = dir.resolve(id + ".png");
        if (Files.exists(target)) return;
        try (NativeImage img = new NativeImage(32, 32, true)) {
            generator.accept(img);
            img.writeToFile(target);
        } catch (Exception ignored) {}
    }
}

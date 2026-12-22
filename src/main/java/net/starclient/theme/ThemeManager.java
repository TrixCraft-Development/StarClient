package net.starclient.theme;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.config.ProfileManager;
import net.starclient.gui.HudLayout;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Coordinates Star Client theme presets, chroma accent animation, scaled corner rounding,
 * and {@code STAR-THEME:...} clipboard export/import share codes.
 */
public final class ThemeManager {
    public static final String SHARE_PREFIX = "STAR-THEME:";

    public record ImportResult(boolean ok, boolean includedHudLayout, boolean fontMissingFallback, String message) {
    }

    private ThemeManager() {
    }

    public static int getChromaColor(long offsetMs) {
        StarClient sc = StarClient.getInstance();
        double speed = (sc != null && sc.getClientSettings() != null)
                ? sc.getClientSettings().getChromaSpeed()
                : 1.5;
        float periodMs = (float) Math.max(800.0, 5500.0 / Math.max(0.25, speed));
        float hue = ((System.currentTimeMillis() + offsetMs) % (long) periodMs) / periodMs;
        return 0xFF000000 | (Color.HSBtoRGB(hue, 0.72F, 0.98F) & 0x00FFFFFF);
    }

    /**
     * Scales a base UI radius according to the user's global {@code UI Corner Radius} setting
     * (default {@code 6}). Setting radius to {@code 0} yields crisp sharp corners everywhere.
     */
    public static int scaleRadius(int defaultRadius) {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) {
            return defaultRadius;
        }
        int global = sc.getClientSettings().getUiCornerRadius();
        if (global <= 0) {
            return 0;
        }
        return Math.max(0, Math.round(defaultRadius * (global / 6.0F)));
    }

    public static void applyPreset(ThemePreset preset) {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null || preset == null) {
            return;
        }
        ClientSettings cs = sc.getClientSettings();
        cs.setUiThemePreset(preset.displayName);
        cs.setMenuBackgroundColorName(preset.bgColorName);
        cs.setMenuAccentColorName(preset.accentColorName);
        cs.setHudStylePreset(preset.hudStyle);
        cs.setUiCornerRadius(preset.cornerRadius);
        cs.setHudBgOpacity(preset.hudBgOpacity);
        cs.setHudBorderOpacity(preset.hudBorderOpacity);
        cs.setHudDropShadow(preset.hudDropShadow);
        cs.setChromaAccent(preset.chromaAccent);
        cs.setChromaSpeed(preset.chromaSpeed);
        if (CustomFontManager.hasFont(preset.fontId)) {
            cs.setClientFontId(preset.fontId);
        } else {
            cs.setClientFontId(CustomFontManager.VANILLA_ID);
        }
        cs.setClientFontSize(preset.fontSize);
        persistAndSync();
    }

    public static void markCustom() {
        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getClientSettings() != null) {
            sc.getClientSettings().setUiThemePreset("Custom");
        }
    }

    public static JsonObject serializeCurrentTheme() {
        JsonObject obj = new JsonObject();
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) {
            return obj;
        }
        ClientSettings cs = sc.getClientSettings();
        obj.addProperty("preset", cs.getUiThemePreset());
        obj.addProperty("accent", cs.getMenuAccentColorName());
        obj.addProperty("background", cs.getMenuBackgroundColorName());
        obj.addProperty("hudStyle", cs.getHudStylePreset());
        obj.addProperty("cornerRadius", cs.getUiCornerRadius());
        obj.addProperty("hudBgOpacity", cs.getHudBgOpacity());
        obj.addProperty("hudBorderOpacity", cs.getHudBorderOpacity());
        obj.addProperty("hudDropShadow", cs.isHudDropShadow());
        obj.addProperty("chromaAccent", cs.isChromaAccent());
        obj.addProperty("chromaSpeed", cs.getChromaSpeed());
        obj.addProperty("fontId", cs.getClientFontId());
        obj.addProperty("fontSize", cs.getClientFontSize());
        return obj;
    }

    public static boolean exportThemeToClipboard(boolean includeHudLayout) {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) {
            return false;
        }
        try {
            JsonObject bundle = new JsonObject();
            bundle.addProperty("version", 1);
            bundle.add("theme", serializeCurrentTheme());
            if (includeHudLayout && sc.getHudLayout() != null) {
                bundle.add("hudLayout", sc.getHudLayout().toJson());
            }
            String jsonStr = bundle.toString();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(baos)) {
                gzip.write(jsonStr.getBytes(StandardCharsets.UTF_8));
            }
            String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(baos.toByteArray());
            Minecraft.getInstance().keyboardHandler.setClipboard(SHARE_PREFIX + encoded);
            return true;
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed exporting theme share code: {}", e.toString());
            return false;
        }
    }

    public static ImportResult importThemeFromClipboard() {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) {
            return new ImportResult(false, false, false, "Client not ready.");
        }
        try {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (clip == null || clip.isBlank()) {
                return new ImportResult(false, false, false, "Clipboard is empty.");
            }
            String trimmed = clip.trim();
            String jsonStr;
            if (trimmed.startsWith(SHARE_PREFIX)) {
                String b64 = trimmed.substring(SHARE_PREFIX.length()).trim();
                byte[] compressed = Base64.getUrlDecoder().decode(b64);
                try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
                    jsonStr = new String(gis.readAllBytes(), StandardCharsets.UTF_8);
                }
            } else if (trimmed.startsWith("{")) {
                jsonStr = trimmed;
            } else {
                return new ImportResult(false, false, false, "Clipboard does not contain a STAR-THEME code.");
            }

            JsonObject root = JsonParser.parseString(jsonStr).getAsJsonObject();
            JsonObject theme = root.has("theme") && root.get("theme").isJsonObject()
                    ? root.getAsJsonObject("theme")
                    : root;

            ClientSettings cs = sc.getClientSettings();
            if (theme.has("preset")) cs.setUiThemePreset(theme.get("preset").getAsString());
            if (theme.has("accent")) cs.setMenuAccentColorName(theme.get("accent").getAsString());
            if (theme.has("background")) cs.setMenuBackgroundColorName(theme.get("background").getAsString());
            if (theme.has("hudStyle")) cs.setHudStylePreset(theme.get("hudStyle").getAsString());
            if (theme.has("cornerRadius")) cs.setUiCornerRadius(theme.get("cornerRadius").getAsInt());
            if (theme.has("hudBgOpacity")) cs.setHudBgOpacity(theme.get("hudBgOpacity").getAsInt());
            if (theme.has("hudBorderOpacity")) cs.setHudBorderOpacity(theme.get("hudBorderOpacity").getAsInt());
            if (theme.has("hudDropShadow")) cs.setHudDropShadow(theme.get("hudDropShadow").getAsBoolean());
            if (theme.has("chromaAccent")) cs.setChromaAccent(theme.get("chromaAccent").getAsBoolean());
            if (theme.has("chromaSpeed")) cs.setChromaSpeed(theme.get("chromaSpeed").getAsDouble());

            boolean fontFallback = false;
            if (theme.has("fontId")) {
                String wantedFont = theme.get("fontId").getAsString();
                if (CustomFontManager.hasFont(wantedFont)) {
                    cs.setClientFontId(wantedFont);
                } else {
                    cs.setClientFontId(CustomFontManager.VANILLA_ID);
                    fontFallback = true;
                }
            }
            if (theme.has("fontSize")) cs.setClientFontSize(theme.get("fontSize").getAsDouble());

            boolean appliedHud = false;
            if (root.has("hudLayout") && root.get("hudLayout").isJsonObject() && sc.getHudLayout() != null) {
                HudLayout layout = sc.getHudLayout();
                layout.fromJson(root.getAsJsonObject("hudLayout"));
                appliedHud = true;
            }

            persistAndSync();
            String msg = "Imported theme"
                    + (appliedHud ? " + HUD layout" : "")
                    + (fontFallback ? " (missing font -> Vanilla)" : "")
                    + ".";
            return new ImportResult(true, appliedHud, fontFallback, msg);
        } catch (Exception e) {
            return new ImportResult(false, false, false, "Invalid STAR-THEME code.");
        }
    }

    public static void persistAndSync() {
        StarClient sc = StarClient.getInstance();
        if (sc == null) {
            return;
        }
        if (sc.getConfigManager() != null) {
            sc.getConfigManager().saveConfig();
        }
        ProfileManager pm = sc.getProfileManager();
        if (pm != null) {
            pm.syncActiveProfileSnapshot();
        }
    }
}

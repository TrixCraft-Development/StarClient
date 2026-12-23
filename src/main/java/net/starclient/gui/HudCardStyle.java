package net.starclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.theme.ThemeManager;

/**
 * Unified HUD card renderer driven by {@link ClientSettings}, global Theme Engine controls,
 * and optional per-widget {@link HudLayout.WidgetStyleOverride} overrides.
 */
public final class HudCardStyle {
    private HudCardStyle() {
    }

    public static String currentPreset() {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) {
            return "Glass";
        }
        String preset = sc.getClientSettings().getHudStylePreset();
        return preset == null || preset.isBlank() ? "Glass" : preset;
    }

    public static void drawCard(GuiGraphicsExtractor extractor, int x, int y, int w, int h,
                                int baseBgColor, int accentColor, boolean moduleTransparent) {
        drawCard(extractor, null, x, y, w, h, baseBgColor, accentColor, moduleTransparent);
    }

    public static void drawCard(GuiGraphicsExtractor extractor, String hudId, int x, int y, int w, int h,
                                int baseBgColor, int accentColor, boolean moduleTransparent) {
        if (moduleTransparent || w <= 0 || h <= 0) {
            return;
        }
        String preset = currentPreset();
        if ("Transparent Text".equals(preset)) {
            return;
        }

        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getHudLayout() != null && hudId != null
                && sc.getHudLayout().isBackgroundMergedByGroup(hudId)) {
            return;
        }
        ClientSettings cs = sc != null ? sc.getClientSettings() : null;
        HudLayout.WidgetStyleOverride ov = (sc != null && sc.getHudLayout() != null && hudId != null)
                ? sc.getHudLayout().getStyleOverride(hudId)
                : null;

        int bgPct = (ov != null && ov.bgOpacity != null)
                ? ov.bgOpacity
                : (cs != null ? cs.getHudBgOpacity() : 80);
        int borderPct = (ov != null && ov.borderOpacity != null)
                ? ov.borderOpacity
                : (cs != null ? cs.getHudBorderOpacity() : 50);
        boolean dropShadow = (ov != null && ov.dropShadow != null)
                ? ov.dropShadow
                : (cs == null || cs.isHudDropShadow());
        boolean chroma = (ov != null && ov.chromaBorder != null)
                ? ov.chromaBorder
                : (cs != null && cs.isChromaAccent());
        int globalRadius = (ov != null && ov.cornerRadius != null)
                ? ov.cornerRadius
                : (cs != null ? cs.getUiCornerRadius() : 6);

        int bgAlpha = Math.clamp(Math.round(bgPct * 2.55F), 0, 255);
        int borderAlpha = Math.clamp(Math.round(borderPct * 2.55F), 0, 255);

        int rgb = baseBgColor & 0x00FFFFFF;
        int effAccent = chroma ? ThemeManager.getChromaColor(x * 8L + y * 4L) : accentColor;
        int accentRgb = effAccent & 0x00FFFFFF;
        int fillCol = (bgAlpha << 24) | rgb;
        int whiteBorderCol = (borderAlpha << 24) | 0x00FFFFFF;
        int accentBorderCol = (borderAlpha << 24) | accentRgb;

        switch (preset) {
            case "Pill" -> {
                int maxR = Math.min(h / 2, w / 2);
                int r = (ov != null && ov.cornerRadius != null)
                        ? Math.min(ov.cornerRadius, maxR)
                        : Math.min(Math.max(globalRadius, 6), maxR);
                if (dropShadow && bgAlpha > 0) {
                    GuiRenderUtils.drawDropShadow(extractor, x, y, w, h, r, 3, Math.min(95, bgAlpha / 3 + 20));
                }
                GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, r, fillCol);
                if (borderAlpha > 0) {
                    GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, r, accentBorderCol);
                }
            }
            case "Flat Minimal" -> {
                int r = Math.min(globalRadius == 6 ? 2 : globalRadius, Math.min(w / 2, h / 2));
                if (dropShadow && bgAlpha > 0) {
                    GuiRenderUtils.drawDropShadow(extractor, x, y, w, h, r, 2, Math.min(70, bgAlpha / 4 + 10));
                }
                GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, r, fillCol);
                if (borderAlpha > 0) {
                    GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, r,
                            chroma ? accentBorderCol : ((Math.min(borderAlpha, 110) << 24) | 0x00FFFFFF));
                }
            }
            case "Classic Box" -> {
                extractor.fill(x, y, x + w, y + h, (bgAlpha << 24));
                if (borderAlpha > 0) {
                    extractor.fill(x, y, x + 2, y + h, 0xFF000000 | accentRgb);
                }
            }
            default -> { // "Glass"
                int r = Math.min(Math.max(0, globalRadius - 1), Math.min(w / 2, h / 2));
                if (ov != null && ov.cornerRadius != null) {
                    r = Math.min(ov.cornerRadius, Math.min(w / 2, h / 2));
                }
                if (dropShadow && bgAlpha > 0) {
                    GuiRenderUtils.drawDropShadow(extractor, x, y, w, h, r, 3, Math.min(100, bgAlpha / 3 + 20));
                }
                GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, r, fillCol);
                if (borderAlpha > 0) {
                    GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, r,
                            chroma ? accentBorderCol : whiteBorderCol);
                }
            }
        }
    }
}

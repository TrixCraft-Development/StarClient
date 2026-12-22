package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.theme.CustomFontManager;
import net.starclient.theme.ThemeManager;
import net.starclient.theme.ThemePreset;
import net.starclient.util.InputCompat;
import net.starclient.util.PlatformCompat;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Map;

/**
 * Glassmorphic Theme & Font Studio for configuring OneClient-style UI/HUD presets,
 * accent/background palettes, rounding, opacity, drop shadows, chroma effects, custom TTF/OTF fonts,
 * and {@code STAR-THEME:...} clipboard share codes.
 */
public class ThemeStudioScreen extends Screen {
    private static final int PRESET_CARD_H = 54;
    private static final int FONT_ROW_H = 30;
    private static final int FONT_ROW_GAP = 4;

    private final Screen parent;
    private double fontScroll = 0.0;
    private double targetFontScroll = 0.0;
    private String statusText = "";
    private int statusColor = 0xFF34D399;
    private long statusAtMs = 0L;

    public ThemeStudioScreen(Screen parent) {
        super(Component.literal("Theme & Font Studio"));
        this.parent = parent;
        CustomFontManager.getAvailableFonts();
    }

    private void setStatus(String msg, int color) {
        this.statusText = msg;
        this.statusColor = color;
        this.statusAtMs = System.currentTimeMillis();
    }

    private int[] computeBounds() {
        int panelW = Math.min(720, this.width - 32);
        int panelH = Math.min(440, this.height - 28);
        int startX = (this.width - panelW) / 2;
        int startY = (this.height - panelH) / 2;
        int headerH = 42;
        int presetY = startY + headerH + 18;
        int tuneY = presetY + PRESET_CARD_H + 18;
        int fontHeaderY = tuneY + 114;
        int fontListTop = fontHeaderY + 22;
        int fontListBottom = startY + panelH - 26;
        return new int[]{startX, startY, panelW, panelH, headerH, presetY, tuneY, fontHeaderY, fontListTop, fontListBottom};
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor) {
        int mouseX = extractor.mouseX();
        int mouseY = extractor.mouseY();
        float delta = extractor.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
    //?}
        this.fontScroll += (this.targetFontScroll - this.fontScroll) * 0.28;

        StarClient sc = StarClient.getInstance();
        ClientSettings cs = sc.getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bgMain = cs.getMenuBackgroundColor();
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();
        int rPanel = ThemeManager.scaleRadius(10);
        int rCard = ThemeManager.scaleRadius(6);

        extractor.fill(0, 0, this.width, this.height, 0xA8020617);

        int[] b = computeBounds();
        int startX = b[0], startY = b[1], panelW = b[2], panelH = b[3], headerH = b[4];
        int presetY = b[5], tuneY = b[6], fontHeaderY = b[7], fontListTop = b[8], fontListBottom = b[9];

        if (cs.isHudDropShadow()) {
            GuiRenderUtils.drawDropShadow(extractor, startX, startY, panelW, panelH, rPanel, 8, 125);
        }
        GuiRenderUtils.fillRoundedRect(extractor, startX, startY, panelW, panelH, rPanel, bgMain);
        GuiRenderUtils.drawRoundedOutline(extractor, startX, startY, panelW, panelH, rPanel, border);

        // Header
        GuiRenderUtils.fillRoundedRect(extractor, startX, startY, panelW, headerH, rPanel, bgDark);
        extractor.fill(startX, startY + headerH - 1, startX + panelW, startY + headerH, border);

        int btnY = startY + 10;
        int backW = 54;
        boolean backHov = isHovered(mouseX, mouseY, startX + 10, btnY, backW, 22);
        GuiRenderUtils.fillRoundedRect(extractor, startX + 10, btnY, backW, 22, rCard, backHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, startX + 10, btnY, backW, 22, rCard, backHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", startX + 10 + backW / 2, btnY + 7, 0xFFF8FAFC);

        GuiRenderUtils.drawText(extractor, this.font, "🎨 Theme & Font Studio", startX + 74, startY + 11, 0xFFF8FAFC, true);
        GuiRenderUtils.drawText(extractor, this.font, "Preset: " + cs.getUiThemePreset(), startX + 74, startY + 24, accent);

        // Header share-code buttons
        int importW = 64, expHudW = 68, expThemeW = 68;
        int importX = startX + panelW - 10 - importW;
        int expHudX = importX - 5 - expHudW;
        int expThemeX = expHudX - 5 - expThemeW;

        drawActionBtn(extractor, expThemeX, btnY, expThemeW, 22, "📤 Theme", rCard, false,
                isHovered(mouseX, mouseY, expThemeX, btnY, expThemeW, 22), accent, accentDark, surface, surfaceHover, border);
        drawActionBtn(extractor, expHudX, btnY, expHudW, 22, "📤 +HUD", rCard, false,
                isHovered(mouseX, mouseY, expHudX, btnY, expHudW, 22), accent, accentDark, surface, surfaceHover, border);
        drawActionBtn(extractor, importX, btnY, importW, 22, "📥 Import", rCard, true,
                isHovered(mouseX, mouseY, importX, btnY, importW, 22), accent, accentDark, surface, surfaceHover, border);

        int innerX = startX + 12;
        int innerW = panelW - 24;

        // Section 1: Style Presets
        GuiRenderUtils.drawText(extractor, this.font, "STYLE PRESETS", innerX, presetY - 11, accent, true);
        ThemePreset[] presets = ThemePreset.values();
        int gap = 7;
        int cardW = (innerW - gap * (presets.length - 1)) / presets.length;
        String activePresetName = cs.getUiThemePreset();

        for (int i = 0; i < presets.length; i++) {
            ThemePreset p = presets[i];
            int cx = innerX + i * (cardW + gap);
            boolean selected = p.displayName.equalsIgnoreCase(activePresetName);
            boolean hov = isHovered(mouseX, mouseY, cx, presetY, cardW, PRESET_CARD_H);
            int pr = Math.min(p.cornerRadius, 8);
            GuiRenderUtils.fillRoundedRect(extractor, cx, presetY, cardW, PRESET_CARD_H, pr, p.previewBg);
            int outlineCol = selected ? (p.chromaAccent ? ThemeManager.getChromaColor(i * 300L) : p.previewAccent)
                    : (hov ? p.previewAccent : border);
            GuiRenderUtils.drawRoundedOutline(extractor, cx, presetY, cardW, PRESET_CARD_H, pr, outlineCol);

            // Mini preview bar inside preset card
            int barCol = p.chromaAccent ? ThemeManager.getChromaColor(i * 300L) : p.previewAccent;
            GuiRenderUtils.fillRoundedRect(extractor, cx + 6, presetY + 6, cardW - 12, 10, Math.min(pr, 4), barCol);
            GuiRenderUtils.fillRoundedRect(extractor, cx + 6, presetY + 20, cardW - 36, 5, 2, 0x44FFFFFF);
            GuiRenderUtils.drawCenteredText(extractor, this.font, p.displayName, cx + cardW / 2, presetY + 31, 0xFFF8FAFC, true);
            String meta = p.cornerRadius + "px • " + p.hudStyle;
            GuiRenderUtils.drawCenteredText(extractor, this.font,
                    GuiRenderUtils.truncate(this.font, meta, cardW - 8),
                    cx + cardW / 2, presetY + 42, 0xFF94A3B8);
        }

        // Section 2: Fine-Tune Style & HUD Controls
        GuiRenderUtils.drawText(extractor, this.font, "FINE-TUNE PALETTE & HUD", innerX, tuneY - 11, accent, true);
        int tuneCardH = 100;
        GuiRenderUtils.fillRoundedRect(extractor, innerX, tuneY, innerW, tuneCardH, rCard, surface);
        GuiRenderUtils.drawRoundedOutline(extractor, innerX, tuneY, innerW, tuneCardH, rCard, border);

        // Row 1: Accent Swatches (left) + Background Swatches (right)
        int row1Y = tuneY + 8;
        GuiRenderUtils.drawText(extractor, this.font, "Accent", innerX + 8, row1Y + 4, 0xFFCBD5E1);
        int swX = innerX + 52;
        for (Map.Entry<String, Integer> entry : cs.getMenuAccentColorSetting().getColors().entrySet()) {
            boolean sel = entry.getKey().equals(cs.getMenuAccentColorName()) && !cs.isChromaAccent();
            int col = entry.getValue();
            GuiRenderUtils.fillRoundedRect(extractor, swX, row1Y, 15, 15, 4, col);
            if (sel) {
                GuiRenderUtils.drawRoundedOutline(extractor, swX - 1, row1Y - 1, 17, 17, 5, 0xFFFFFFFF);
            }
            swX += 19;
        }

        int bgLabelX = innerX + innerW / 2 + 6;
        GuiRenderUtils.drawText(extractor, this.font, "Surface", bgLabelX, row1Y + 4, 0xFFCBD5E1);
        int bSwX = bgLabelX + 46;
        for (Map.Entry<String, Integer> entry : cs.getMenuBackgroundColorSetting().getColors().entrySet()) {
            boolean sel = entry.getKey().equals(cs.getMenuBackgroundColorName());
            int col = entry.getValue();
            GuiRenderUtils.fillRoundedRect(extractor, bSwX, row1Y, 14, 15, 4, col);
            GuiRenderUtils.drawRoundedOutline(extractor, bSwX, row1Y, 14, 15, 4, sel ? accent : 0xFF475569);
            bSwX += 17;
        }

        // Row 2: HUD Style Pills
        int row2Y = tuneY + 30;
        GuiRenderUtils.drawText(extractor, this.font, "HUD Card", innerX + 8, row2Y + 5, 0xFFCBD5E1);
        int px = innerX + 60;
        for (String style : ClientSettings.HUD_STYLE_PRESETS) {
            int pw = GuiRenderUtils.textWidth(this.font, style) + 12;
            boolean sel = style.equals(cs.getHudStylePreset());
            boolean hov = isHovered(mouseX, mouseY, px, row2Y, pw, 18);
            GuiRenderUtils.fillRoundedRect(extractor, px, row2Y, pw, 18, rCard,
                    sel ? GuiRenderUtils.withAlpha(accent, 48) : (hov ? surfaceHover : bgDark));
            GuiRenderUtils.drawRoundedOutline(extractor, px, row2Y, pw, 18, rCard, sel ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, style, px + pw / 2, row2Y + 5,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1);
            px += pw + 5;
        }

        // Row 3: Numeric steppers (Radius, BG Opacity, Border Opacity) + Toggles (Shadow, Chroma, Chroma Speed)
        int row3Y = tuneY + 56;
        int colW = (innerW - 24) / 3;
        drawStepperControl(extractor, innerX + 8, row3Y, colW, "Radius", cs.getUiCornerRadius() + "px",
                rCard, accent, surfaceHover, bgDark, border, mouseX, mouseY);
        drawStepperControl(extractor, innerX + 12 + colW, row3Y, colW, "BG Alpha", cs.getHudBgOpacity() + "%",
                rCard, accent, surfaceHover, bgDark, border, mouseX, mouseY);
        drawStepperControl(extractor, innerX + 16 + colW * 2, row3Y, colW, "Border", cs.getHudBorderOpacity() + "%",
                rCard, accent, surfaceHover, bgDark, border, mouseX, mouseY);

        int row4Y = tuneY + 78;
        int shW = 104;
        drawTogglePill(extractor, innerX + 8, row4Y, shW, 17, "Drop Shadow", cs.isHudDropShadow(),
                rCard, accent, accentDark, bgDark, border);
        int chW = 114;
        drawTogglePill(extractor, innerX + 8 + shW + 6, row4Y, chW, 17, "Chroma Accent", cs.isChromaAccent(),
                rCard, accent, accentDark, bgDark, border);
        drawStepperControl(extractor, innerX + 8 + shW + 6 + chW + 10, row4Y, 172, "Speed",
                String.format(java.util.Locale.ROOT, "%.1fx", cs.getChromaSpeed()),
                rCard, accent, surfaceHover, bgDark, border, mouseX, mouseY);

        // Section 3: Custom Font Picker
        GuiRenderUtils.drawText(extractor, this.font, "CUSTOM FONTS (BUNDLED + config/starclient/fonts/)",
                innerX, fontHeaderY + 5, accent, true);

        int folderBtnW = 58, rescanBtnW = 58, fSizeCtrlW = 94;
        int folderBtnX = innerX + innerW - folderBtnW;
        int rescanBtnX = folderBtnX - 5 - rescanBtnW;
        int fSizeX = rescanBtnX - 8 - fSizeCtrlW;

        drawStepperControl(extractor, fSizeX, fontHeaderY, fSizeCtrlW, "Size",
                String.format(java.util.Locale.ROOT, "%.1f", cs.getClientFontSize()),
                rCard, accent, surfaceHover, bgDark, border, mouseX, mouseY);
        drawActionBtn(extractor, rescanBtnX, fontHeaderY, rescanBtnW, 18, "↻ Scan", rCard, false,
                isHovered(mouseX, mouseY, rescanBtnX, fontHeaderY, rescanBtnW, 18), accent, accentDark, surface, surfaceHover, border);
        drawActionBtn(extractor, folderBtnX, fontHeaderY, folderBtnW, 18, "📂 Folder", rCard, false,
                isHovered(mouseX, mouseY, folderBtnX, fontHeaderY, folderBtnW, 18), accent, accentDark, surface, surfaceHover, border);

        // Scrollable Font Rows
        List<CustomFontManager.FontOptionEntry> fonts = CustomFontManager.getAvailableFonts();
        int totalFontsH = fonts.size() * (FONT_ROW_H + FONT_ROW_GAP) + 6;
        double maxScroll = Math.max(0.0, totalFontsH - (fontListBottom - fontListTop));
        this.targetFontScroll = Math.clamp(this.targetFontScroll, 0.0, maxScroll);
        this.fontScroll = Math.clamp(this.fontScroll, 0.0, maxScroll);

        String activeFontId = cs.getClientFontId();
        int listW = innerW - (maxScroll > 0 ? 10 : 0);
        extractor.enableScissor(innerX - 2, fontListTop, innerX + innerW + 2, fontListBottom);
        int curY = (int) Math.round(fontListTop - fontScroll);
        for (CustomFontManager.FontOptionEntry entry : fonts) {
            if (curY + FONT_ROW_H >= fontListTop && curY <= fontListBottom) {
                boolean selected = entry.id().equalsIgnoreCase(activeFontId);
                boolean hov = isHovered(mouseX, mouseY, innerX, curY, listW, FONT_ROW_H);
                GuiRenderUtils.fillRoundedRect(extractor, innerX, curY, listW, FONT_ROW_H, rCard,
                        selected ? GuiRenderUtils.withAlpha(accent, 42) : (hov ? surfaceHover : surface));
                GuiRenderUtils.drawRoundedOutline(extractor, innerX, curY, listW, FONT_ROW_H, rCard,
                        selected ? accent : border);

                String tag = entry.bundled() ? "Built-in" : "Custom";
                int tagCol = entry.bundled() ? 0xFF94A3B8 : 0xFF34D399;
                GuiRenderUtils.drawText(extractor, this.font, entry.displayName(), innerX + 9, curY + 5,
                        selected ? 0xFFFFFFFF : 0xFFE2E8F0, true);
                GuiRenderUtils.drawText(extractor, this.font, tag, innerX + 9, curY + 17, tagCol);

                // Live preview sample rendered using that exact font!
                Font previewFont = CustomFontManager.getFontById(entry.id(), (float) cs.getClientFontSize(), this.font);
                String sample = "Star Client • 240 FPS • XYZ: 128, 64, -42";
                int sampleW = previewFont.width(sample);
                int sampleX = innerX + listW - sampleW - 10;
                if (sampleX > innerX + 140) {
                    extractor.text(previewFont, sample, sampleX, curY + 11, selected ? accent : 0xFFCBD5E1, cs.isHudTextShadow());
                }
            }
            curY += FONT_ROW_H + FONT_ROW_GAP;
        }
        extractor.disableScissor();

        if (maxScroll > 0.0) {
            int trackX = innerX + innerW - 4;
            int trackH = fontListBottom - fontListTop;
            int thumbH = Math.max(20, (int) Math.round((double) trackH * trackH / (trackH + maxScroll)));
            int thumbY = fontListTop + (int) Math.round((trackH - thumbH) * (fontScroll / maxScroll));
            GuiRenderUtils.fillRoundedRect(extractor, trackX, fontListTop, 4, trackH, 2, GuiRenderUtils.withAlpha(border, 100));
            GuiRenderUtils.fillRoundedRect(extractor, trackX, thumbY, 4, thumbH, 2, accent);
        }

        // Footer
        extractor.fill(startX + 10, startY + panelH - 22, startX + panelW - 10, startY + panelH - 21, border);
        boolean showStatus = !statusText.isEmpty() && (System.currentTimeMillis() - statusAtMs) < 4000L;
        String footer = showStatus
                ? statusText
                : "Themes & fonts apply live and save automatically inside your active profile.";
        GuiRenderUtils.drawText(extractor, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, footer, panelW - 24),
                startX + 12, startY + panelH - 15, showStatus ? statusColor : 0xFF64748B);
    }

    private void drawActionBtn(GuiGraphicsExtractor extractor, int x, int y, int w, int h, String label, int r,
                               boolean primary, boolean hover, int accent, int accentDark,
                               int surface, int surfaceHover, int border) {
        int bg = primary ? (hover ? accent : accentDark) : (hover ? surfaceHover : surface);
        int bd = primary ? accent : (hover ? accent : border);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, r, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, r, bd);
        GuiRenderUtils.drawCenteredText(extractor, this.font, label, x + w / 2, y + (h - 8) / 2,
                primary || hover ? 0xFFFFFFFF : 0xFFE2E8F0);
    }

    private void drawTogglePill(GuiGraphicsExtractor extractor, int x, int y, int w, int h, String label, boolean on,
                                int r, int accent, int accentDark, int bgDark, int border) {
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, r, on ? accentDark : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, r, on ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, label + (on ? ": ON" : ": OFF"),
                x + w / 2, y + (h - 8) / 2, on ? 0xFFFFFFFF : 0xFF94A3B8);
    }

    private void drawStepperControl(GuiGraphicsExtractor extractor, int x, int y, int w, String label, String valText,
                                    int r, int accent, int surfaceHover, int bgDark, int border, int mouseX, int mouseY) {
        int h = 17;
        GuiRenderUtils.drawText(extractor, this.font, label, x, y + 5, 0xFF94A3B8);
        int plusX = x + w - 16;
        int valW = 36;
        int valX = plusX - 2 - valW;
        int minusX = valX - 2 - 16;

        boolean mHov = isHovered(mouseX, mouseY, minusX, y, 16, h);
        GuiRenderUtils.fillRoundedRect(extractor, minusX, y, 16, h, Math.min(r, 4), mHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, minusX, y, 16, h, Math.min(r, 4), mHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "-", minusX + 8, y + 5, 0xFFF8FAFC);

        GuiRenderUtils.drawCenteredText(extractor, this.font, valText, valX + valW / 2, y + 5, 0xFFF8FAFC);

        boolean pHov = isHovered(mouseX, mouseY, plusX, y, 16, h);
        GuiRenderUtils.fillRoundedRect(extractor, plusX, y, 16, h, Math.min(r, 4), pHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, plusX, y, 16, h, Math.min(r, 4), pHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "+", plusX + 8, y + 5, 0xFFF8FAFC);
    }

    private int stepperHit(double mx, double my, int x, int y, int w) {
        int h = 17;
        int plusX = x + w - 16;
        int valX = plusX - 2 - 36;
        int minusX = valX - 2 - 16;
        if (isHovered(mx, my, minusX, y, 16, h)) return -1;
        if (isHovered(mx, my, plusX, y, 16, h)) return 1;
        return 0;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, action);
        }

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int[] b = computeBounds();
        int startX = b[0], startY = b[1], panelW = b[2];
        int presetY = b[5], tuneY = b[6], fontHeaderY = b[7], fontListTop = b[8], fontListBottom = b[9];
        int btnY = startY + 10;

        // Back
        if (isHovered(mouseX, mouseY, startX + 10, btnY, 54, 22)) {
            playClick();
            onClose();
            return true;
        }

        // Export / Import
        int importW = 64, expHudW = 68, expThemeW = 68;
        int importX = startX + panelW - 10 - importW;
        int expHudX = importX - 5 - expHudW;
        int expThemeX = expHudX - 5 - expThemeW;

        if (isHovered(mouseX, mouseY, expThemeX, btnY, expThemeW, 22)) {
            playClick();
            boolean ok = ThemeManager.exportThemeToClipboard(false);
            setStatus(ok ? "Copied STAR-THEME share code to clipboard." : "Export failed.", ok ? 0xFF34D399 : 0xFFF87171);
            return true;
        }
        if (isHovered(mouseX, mouseY, expHudX, btnY, expHudW, 22)) {
            playClick();
            boolean ok = ThemeManager.exportThemeToClipboard(true);
            setStatus(ok ? "Copied STAR-THEME (+HUD layout) code to clipboard." : "Export failed.", ok ? 0xFF34D399 : 0xFFF87171);
            return true;
        }
        if (isHovered(mouseX, mouseY, importX, btnY, importW, 22)) {
            playClick();
            ThemeManager.ImportResult res = ThemeManager.importThemeFromClipboard();
            setStatus(res.message(), res.ok() ? 0xFF34D399 : 0xFFF87171);
            return true;
        }

        int innerX = startX + 12;
        int innerW = panelW - 24;

        // Preset cards
        ThemePreset[] presets = ThemePreset.values();
        int gap = 7;
        int cardW = (innerW - gap * (presets.length - 1)) / presets.length;
        for (int i = 0; i < presets.length; i++) {
            int cx = innerX + i * (cardW + gap);
            if (isHovered(mouseX, mouseY, cx, presetY, cardW, PRESET_CARD_H)) {
                playClick();
                ThemeManager.applyPreset(presets[i]);
                setStatus("Applied " + presets[i].displayName + " preset.", 0xFF34D399);
                return true;
            }
        }

        // Accent Swatches
        int row1Y = tuneY + 8;
        int swX = innerX + 52;
        for (Map.Entry<String, Integer> entry : cs.getMenuAccentColorSetting().getColors().entrySet()) {
            if (isHovered(mouseX, mouseY, swX, row1Y, 15, 15)) {
                playClick();
                cs.setChromaAccent(false);
                cs.setMenuAccentColorName(entry.getKey());
                ThemeManager.markCustom();
                ThemeManager.persistAndSync();
                return true;
            }
            swX += 19;
        }

        // Background Swatches
        int bSwX = innerX + innerW / 2 + 52;
        for (Map.Entry<String, Integer> entry : cs.getMenuBackgroundColorSetting().getColors().entrySet()) {
            if (isHovered(mouseX, mouseY, bSwX, row1Y, 14, 15)) {
                playClick();
                cs.setMenuBackgroundColorName(entry.getKey());
                ThemeManager.markCustom();
                ThemeManager.persistAndSync();
                return true;
            }
            bSwX += 17;
        }

        // HUD Style Pills
        int row2Y = tuneY + 30;
        int px = innerX + 60;
        for (String style : ClientSettings.HUD_STYLE_PRESETS) {
            int pw = GuiRenderUtils.textWidth(this.font, style) + 12;
            if (isHovered(mouseX, mouseY, px, row2Y, pw, 18)) {
                playClick();
                cs.setHudStylePreset(style);
                ThemeManager.markCustom();
                ThemeManager.persistAndSync();
                return true;
            }
            px += pw + 5;
        }

        // Row 3 steppers
        int row3Y = tuneY + 56;
        int colW = (innerW - 24) / 3;
        int radHit = stepperHit(mouseX, mouseY, innerX + 8, row3Y, colW);
        if (radHit != 0) {
            playClick();
            cs.setUiCornerRadius(cs.getUiCornerRadius() + radHit);
            ThemeManager.markCustom();
            ThemeManager.persistAndSync();
            return true;
        }
        int bgHit = stepperHit(mouseX, mouseY, innerX + 12 + colW, row3Y, colW);
        if (bgHit != 0) {
            playClick();
            cs.setHudBgOpacity(cs.getHudBgOpacity() + bgHit * 5);
            ThemeManager.markCustom();
            ThemeManager.persistAndSync();
            return true;
        }
        int bdHit = stepperHit(mouseX, mouseY, innerX + 16 + colW * 2, row3Y, colW);
        if (bdHit != 0) {
            playClick();
            cs.setHudBorderOpacity(cs.getHudBorderOpacity() + bdHit * 5);
            ThemeManager.markCustom();
            ThemeManager.persistAndSync();
            return true;
        }

        // Row 4 toggles & chroma speed
        int row4Y = tuneY + 78;
        int shW = 104, chW = 114;
        if (isHovered(mouseX, mouseY, innerX + 8, row4Y, shW, 17)) {
            playClick();
            cs.setHudDropShadow(!cs.isHudDropShadow());
            ThemeManager.markCustom();
            ThemeManager.persistAndSync();
            return true;
        }
        if (isHovered(mouseX, mouseY, innerX + 8 + shW + 6, row4Y, chW, 17)) {
            playClick();
            cs.setChromaAccent(!cs.isChromaAccent());
            ThemeManager.markCustom();
            ThemeManager.persistAndSync();
            return true;
        }
        int spdHit = stepperHit(mouseX, mouseY, innerX + 8 + shW + 6 + chW + 10, row4Y, 172);
        if (spdHit != 0) {
            playClick();
            cs.setChromaSpeed(cs.getChromaSpeed() + spdHit * 0.5);
            ThemeManager.persistAndSync();
            return true;
        }

        // Font header controls
        int folderBtnW = 58, rescanBtnW = 58, fSizeCtrlW = 94;
        int folderBtnX = innerX + innerW - folderBtnW;
        int rescanBtnX = folderBtnX - 5 - rescanBtnW;
        int fSizeX = rescanBtnX - 8 - fSizeCtrlW;

        int fSizeHit = stepperHit(mouseX, mouseY, fSizeX, fontHeaderY, fSizeCtrlW);
        if (fSizeHit != 0) {
            playClick();
            cs.setClientFontSize(cs.getClientFontSize() + fSizeHit * 0.5);
            ThemeManager.persistAndSync();
            return true;
        }
        if (isHovered(mouseX, mouseY, rescanBtnX, fontHeaderY, rescanBtnW, 18)) {
            playClick();
            CustomFontManager.reloadFonts();
            setStatus("Rescanned fonts (" + CustomFontManager.getAvailableFonts().size() + " available).", 0xFF34D399);
            return true;
        }
        if (isHovered(mouseX, mouseY, folderBtnX, fontHeaderY, folderBtnW, 18)) {
            playClick();
            PlatformCompat.openPath(CustomFontManager.getFontsDirectory());
            return true;
        }

        // Font list rows
        if (mouseY >= fontListTop && mouseY <= fontListBottom && mouseX >= innerX && mouseX <= innerX + innerW) {
            int curY = (int) Math.round(fontListTop - fontScroll);
            for (CustomFontManager.FontOptionEntry entry : CustomFontManager.getAvailableFonts()) {
                if (mouseY >= curY && mouseY < curY + FONT_ROW_H) {
                    playClick();
                    cs.setClientFontId(entry.id());
                    ThemeManager.markCustom();
                    ThemeManager.persistAndSync();
                    setStatus("Active font: " + entry.displayName(), 0xFF34D399);
                    return true;
                }
                curY += FONT_ROW_H + FONT_ROW_GAP;
            }
        }

        return super.mouseClicked(event, action);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int[] b = computeBounds();
        int totalH = CustomFontManager.getAvailableFonts().size() * (FONT_ROW_H + FONT_ROW_GAP) + 6;
        double maxScroll = Math.max(0.0, totalH - (b[9] - b[8]));
        this.targetFontScroll = Math.clamp(this.targetFontScroll - verticalAmount * 24.0, 0.0, maxScroll);
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}

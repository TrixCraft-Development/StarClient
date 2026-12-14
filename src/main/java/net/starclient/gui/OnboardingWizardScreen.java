package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.config.ConfigManager;
import net.starclient.module.Module;
import net.starclient.module.ModuleManager;
import net.starclient.setting.ColorModeSetting;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * 10-second First-Launch Onboarding Wizard allowing players to choose a starting
 * playstyle preset, clean HUD layout, and accent theme before diving in.
 */
public class OnboardingWizardScreen extends Screen {

    private static final int CARD_WIDTH = 540;
    private static final int CARD_HEIGHT = 336;
    private static final List<String> THEME_SWATCHES = List.of(
            "Sky Blue", "Cyan", "Green", "Purple", "Pink", "Orange"
    );

    private enum Preset {
        PVP("⚔", "PvP & Competitive",
                "Combats, FPS/Ping/CPS, Keystrokes, Armor, Target HUD & smooth PvP visuals",
                List.of(
                        "FPS Display", "Ping Display", "CPS Display", "Keystrokes",
                        "Armor HUD", "Potion Effects", "Target HUD", "Combo Counter",
                        "Reach Display", "Toggle Sprint", "Fullbright", "Low Fire",
                        "Low Shield", "No Hurt Cam", "Custom Crosshair", "Hit Color", "Zoom"
                )),
        SURVIVAL("🌍", "Survival & SMP",
                "Coords, WAILA Block Info, Saturation, Waypoints, World Map & Pinned Notes",
                List.of(
                        "Coordinates", "FPS Display", "Armor HUD", "Block Info",
                        "Hunger & Saturation", "Waypoints", "World Map", "Container Preview",
                        "Fullbright", "Zoom", "Toggle Sprint", "Pinned Notes"
                )),
        PERFORMANCE("⚡", "Performance Only",
                "Maximum FPS with zero HUD clutter — keeps only FPS, Fullbright & Zoom",
                List.of(
                        "FPS Display", "Fullbright", "Zoom", "Performance"
                )),
        MINIMAL("✦", "Minimalist",
                "Ultra-clean vanilla-plus feel with FPS, Coords, Fullbright, Zoom & Sprint",
                List.of(
                        "FPS Display", "Coordinates", "Fullbright", "Zoom", "Toggle Sprint"
                ));

        final String icon;
        final String title;
        final String desc;
        final List<String> moduleNames;

        Preset(String icon, String title, String desc, List<String> moduleNames) {
            this.icon = icon;
            this.title = title;
            this.desc = desc;
            this.moduleNames = moduleNames;
        }
    }

    private static boolean autoShownThisSession = false;

    private final Screen parent;
    private int step = 0; // 0 = Playstyle Preset, 1 = Accent Theme & Confirm
    private Preset selectedPreset = Preset.PVP;
    private String selectedTheme;

    public OnboardingWizardScreen(Screen parent) {
        super(Component.literal("Star Client Quick Setup"));
        this.parent = parent;
        String currentAccent = "Sky Blue";
        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getClientSettings() != null
                && sc.getClientSettings().getMenuAccentColorSetting() != null) {
            currentAccent = sc.getClientSettings().getMenuAccentColorSetting().getValue();
        }
        this.selectedTheme = currentAccent;
    }

    public static boolean wasAutoShownThisSession() {
        return autoShownThisSession;
    }

    public static void markAutoShownThisSession() {
        autoShownThisSession = true;
    }

    private int activeAccentColor() {
        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getClientSettings() != null
                && sc.getClientSettings().getMenuAccentColorSetting() != null) {
            return sc.getClientSettings().getMenuAccentColorSetting().getColorFor(this.selectedTheme);
        }
        return 0xFF38BDF8;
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
        Minecraft client = Minecraft.getInstance();
        StarClient sc = StarClient.getInstance();
        ClientSettings cs = sc != null ? sc.getClientSettings() : null;

        if (client.level == null) {
            String bgMode = cs != null ? cs.getTitleBackground() : ClientSettings.BG_MODERN;
            TitleBackgroundOverlay.renderBackground(extractor, this.width, this.height, delta, bgMode);
        }

        extractor.fill(0, 0, this.width, this.height, 0xBF050914);

        int accent = activeAccentColor();
        int cardW = Math.min(CARD_WIDTH, this.width - 24);
        int cardH = Math.min(CARD_HEIGHT, this.height - 24);
        int cardX = (this.width - cardW) / 2;
        int cardY = (this.height - cardH) / 2;

        GuiRenderUtils.drawDropShadow(extractor, cardX, cardY, cardW, cardH, 12, 6, 150);
        GuiRenderUtils.fillRoundedRect(extractor, cardX, cardY, cardW, cardH, 10, 0xF70B1324);
        GuiRenderUtils.drawRoundedOutline(extractor, cardX, cardY, cardW, cardH, 10, accent);

        // Header
        String title = step == 0
                ? "✦ Welcome to Star Client — Choose Your Setup"
                : "✦ Pick Your Accent Color & Finish";
        GuiRenderUtils.drawText(extractor, this.font, title, cardX + 18, cardY + 16, 0xFFF8FAFC, true);

        String stepBadge = "Step " + (step + 1) + " of 2";
        int stepW = GuiRenderUtils.textWidth(this.font, stepBadge) + 14;
        int stepX = cardX + cardW - stepW - 16;
        int stepY = cardY + 13;
        GuiRenderUtils.fillRoundedRect(extractor, stepX, stepY, stepW, 16, 5, 0x26000000 | (accent & 0x00FFFFFF));
        GuiRenderUtils.drawRoundedOutline(extractor, stepX, stepY, stepW, 16, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, stepBadge, stepX + stepW / 2, stepY + 4, accent);

        GuiRenderUtils.drawText(extractor, this.font,
                "10-second setup — you can customize every module & HUD box anytime with Right Shift.",
                cardX + 18, cardY + 32, 0xFF94A3B8);

        extractor.fill(cardX + 16, cardY + 48, cardX + cardW - 16, cardY + 49, 0x2864748B);

        if (step == 0) {
            drawStepPresets(extractor, cardX, cardY, cardW, cardH, mouseX, mouseY, accent);
        } else {
            drawStepThemeAndSummary(extractor, cardX, cardY, cardW, cardH, mouseX, mouseY, accent);
        }

        // Footer bar
        int footY = cardY + cardH - 42;
        extractor.fill(cardX + 16, footY - 8, cardX + cardW - 16, footY - 7, 0x2864748B);

        // Skip button (left)
        int skipW = 76;
        int btnH = 24;
        int skipX = cardX + 18;
        boolean skipHov = isHovered(mouseX, mouseY, skipX, footY, skipW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, skipX, footY, skipW, btnH, 6, skipHov ? 0xFF1E293B : 0xFF111827);
        GuiRenderUtils.drawRoundedOutline(extractor, skipX, footY, skipW, btnH, 6, 0xFF334155);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Skip", skipX + skipW / 2, footY + 8, 0xFF94A3B8);

        // Next / Apply button (right)
        String primaryLabel = step == 0 ? "Next →" : "✦ Apply & Start";
        int primW = step == 0 ? 96 : 126;
        int primX = cardX + cardW - primW - 18;
        boolean primHov = isHovered(mouseX, mouseY, primX, footY, primW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, primX, footY, primW, btnH, 6,
                primHov ? accent : (0xCC000000 | (accent & 0x00FFFFFF)));
        GuiRenderUtils.drawRoundedOutline(extractor, primX, footY, primW, btnH, 6, 0xFFFFFFFF);
        GuiRenderUtils.drawCenteredText(extractor, this.font, primaryLabel,
                primX + primW / 2, footY + 8, 0xFF06101F);

        if (step == 1) {
            int backW = 76;
            int backX = primX - backW - 8;
            boolean backHov = isHovered(mouseX, mouseY, backX, footY, backW, btnH);
            GuiRenderUtils.fillRoundedRect(extractor, backX, footY, backW, btnH, 6, backHov ? 0xFF1E293B : 0xFF111827);
            GuiRenderUtils.drawRoundedOutline(extractor, backX, footY, backW, btnH, 6, backHov ? accent : 0xFF334155);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", backX + backW / 2, footY + 8, 0xFFE2E8F0);
        }
    }

    private void drawStepPresets(GuiGraphicsExtractor extractor, int cardX, int cardY, int cardW, int cardH,
                                 int mouseX, int mouseY, int accent) {
        Preset[] presets = Preset.values();
        int gridX = cardX + 18;
        int gridY = cardY + 60;
        int gap = 10;
        int tileW = (cardW - 36 - gap) / 2;
        int tileH = (cardH - 122 - gap) / 2;

        for (int i = 0; i < presets.length; i++) {
            Preset p = presets[i];
            int col = i % 2;
            int row = i / 2;
            int tx = gridX + col * (tileW + gap);
            int ty = gridY + row * (tileH + gap);

            boolean selected = (selectedPreset == p);
            boolean hov = isHovered(mouseX, mouseY, tx, ty, tileW, tileH);

            int bg = selected
                    ? (0x2E000000 | (accent & 0x00FFFFFF))
                    : (hov ? 0xFF17233B : 0xFF10192D);
            int border = selected ? accent : (hov ? 0xFF475569 : 0xFF23304A);

            GuiRenderUtils.fillRoundedRect(extractor, tx, ty, tileW, tileH, 8, bg);
            GuiRenderUtils.drawRoundedOutline(extractor, tx, ty, tileW, tileH, 8, border);

            GuiRenderUtils.drawText(extractor, this.font, p.icon + " " + p.title,
                    tx + 12, ty + 12, selected ? 0xFFFFFFFF : 0xFFE2E8F0, true);

            String countBadge = p.moduleNames.size() + " mods";
            int cw = GuiRenderUtils.textWidth(this.font, countBadge) + 10;
            int cx = tx + tileW - cw - 10;
            GuiRenderUtils.fillRoundedRect(extractor, cx, ty + 10, cw, 13, 4, 0xFF0B1324);
            GuiRenderUtils.drawCenteredText(extractor, this.font, countBadge, cx + cw / 2, ty + 13,
                    selected ? accent : 0xFF94A3B8);

            drawWrapped(extractor, p.desc, tx + 12, ty + 30, tileW - 24, 0xFF94A3B8);

            if (selected) {
                GuiRenderUtils.drawText(extractor, this.font, "● Selected", tx + 12, ty + tileH - 16, accent);
            }
        }
    }

    private void drawStepThemeAndSummary(GuiGraphicsExtractor extractor, int cardX, int cardY, int cardW, int cardH,
                                         int mouseX, int mouseY, int accent) {
        int leftX = cardX + 18;
        int curY = cardY + 62;

        GuiRenderUtils.drawText(extractor, this.font, "Menu Accent Theme", leftX, curY, 0xFFE2E8F0, true);
        curY += 16;

        ColorModeSetting accentSetting = StarClient.getInstance() != null && StarClient.getInstance().getClientSettings() != null
                ? StarClient.getInstance().getClientSettings().getMenuAccentColorSetting()
                : null;

        int swGap = 8;
        int swW = (cardW - 36 - (THEME_SWATCHES.size() - 1) * swGap) / THEME_SWATCHES.size();
        int swH = 38;
        for (int i = 0; i < THEME_SWATCHES.size(); i++) {
            String themeName = THEME_SWATCHES.get(i);
            int sx = leftX + i * (swW + swGap);
            int swatchColor = accentSetting != null ? accentSetting.getColorFor(themeName) : 0xFF38BDF8;
            boolean sel = themeName.equals(this.selectedTheme);
            boolean hov = isHovered(mouseX, mouseY, sx, curY, swW, swH);

            GuiRenderUtils.fillRoundedRect(extractor, sx, curY, swW, swH, 7,
                    sel ? (0x33000000 | (swatchColor & 0x00FFFFFF)) : (hov ? 0xFF17233B : 0xFF10192D));
            GuiRenderUtils.drawRoundedOutline(extractor, sx, curY, swW, swH, 7,
                    sel ? swatchColor : (hov ? 0xFF475569 : 0xFF23304A));
            GuiRenderUtils.fillRoundedRect(extractor, sx + 8, curY + 7, swW - 16, 10, 4, swatchColor);
            GuiRenderUtils.drawCenteredText(extractor, this.font, themeName,
                    sx + swW / 2, curY + 23, sel ? 0xFFFFFFFF : 0xFF94A3B8);
        }

        curY += swH + 18;

        int boxW = cardW - 36;
        int boxH = cardH - (curY - cardY) - 62;
        GuiRenderUtils.fillRoundedRect(extractor, leftX, curY, boxW, boxH, 8, 0xFF0E172A);
        GuiRenderUtils.drawRoundedOutline(extractor, leftX, curY, boxW, boxH, 8, 0xFF23304A);

        GuiRenderUtils.drawText(extractor, this.font,
                "Ready to apply: " + selectedPreset.icon + " " + selectedPreset.title,
                leftX + 12, curY + 12, accent, true);

        String joinedMods = String.join(" • ", selectedPreset.moduleNames);
        drawWrapped(extractor, "Modules: " + joinedMods, leftX + 12, curY + 30, boxW - 24, 0xFFCBD5E1);

        GuiRenderUtils.drawText(extractor, this.font,
                "Tip: Open ClickGUI (Right Shift) → Settings → ⌨ Keybinds to spot any conflicting keys.",
                leftX + 12, curY + boxH - 18, 0xFF94A3B8);
    }

    private void drawWrapped(GuiGraphicsExtractor extractor, String text, int x, int y, int maxWidth, int color) {
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = cur.isEmpty() ? word : (cur + " " + word);
            if (!cur.isEmpty() && this.font.width(candidate) > maxWidth) {
                lines.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
            } else {
                cur.setLength(0);
                cur.append(candidate);
            }
        }
        if (!cur.isEmpty()) {
            lines.add(cur.toString());
        }
        int maxLines = 3;
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            String line = lines.get(i);
            if (i == maxLines - 1 && lines.size() > maxLines) {
                line = GuiRenderUtils.truncateWithEllipsis(this.font, line + "...", maxWidth);
            }
            GuiRenderUtils.drawText(extractor, this.font, line, x, y + i * 11, color);
        }
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mouseX = event.x();
            double mouseY = event.y();

            int cardW = Math.min(CARD_WIDTH, this.width - 24);
            int cardH = Math.min(CARD_HEIGHT, this.height - 24);
            int cardX = (this.width - cardW) / 2;
            int cardY = (this.height - cardH) / 2;

            if (step == 0) {
                Preset[] presets = Preset.values();
                int gridX = cardX + 18;
                int gridY = cardY + 60;
                int gap = 10;
                int tileW = (cardW - 36 - gap) / 2;
                int tileH = (cardH - 122 - gap) / 2;

                for (int i = 0; i < presets.length; i++) {
                    int col = i % 2;
                    int row = i / 2;
                    int tx = gridX + col * (tileW + gap);
                    int ty = gridY + row * (tileH + gap);
                    if (isHovered(mouseX, mouseY, tx, ty, tileW, tileH)) {
                        playClick();
                        this.selectedPreset = presets[i];
                        return true;
                    }
                }
            } else {
                int leftX = cardX + 18;
                int swY = cardY + 78;
                int swGap = 8;
                int swW = (cardW - 36 - (THEME_SWATCHES.size() - 1) * swGap) / THEME_SWATCHES.size();
                int swH = 38;
                for (int i = 0; i < THEME_SWATCHES.size(); i++) {
                    int sx = leftX + i * (swW + swGap);
                    if (isHovered(mouseX, mouseY, sx, swY, swW, swH)) {
                        playClick();
                        this.selectedTheme = THEME_SWATCHES.get(i);
                        return true;
                    }
                }
            }

            // Footer buttons
            int footY = cardY + cardH - 42;
            int btnH = 24;
            int skipW = 76;
            int skipX = cardX + 18;
            if (isHovered(mouseX, mouseY, skipX, footY, skipW, btnH)) {
                playClick();
                finishWizard(false);
                return true;
            }

            int primW = step == 0 ? 96 : 126;
            int primX = cardX + cardW - primW - 18;
            if (isHovered(mouseX, mouseY, primX, footY, primW, btnH)) {
                playClick();
                if (step == 0) {
                    step = 1;
                } else {
                    finishWizard(true);
                }
                return true;
            }

            if (step == 1) {
                int backW = 76;
                int backX = primX - backW - 8;
                if (isHovered(mouseX, mouseY, backX, footY, backW, btnH)) {
                    playClick();
                    step = 0;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            playClick();
            finishWizard(false);
            return true;
        }
        return super.keyPressed(event);
    }

    private void finishWizard(boolean applySelection) {
        StarClient sc = StarClient.getInstance();
        if (sc != null) {
            if (applySelection) {
                applyPreset(sc);
            }
            ConfigManager cm = sc.getConfigManager();
            if (cm != null) {
                cm.setOnboardingCompleted(true);
            }
            if (applySelection) {
                ToastNotificationManager.pushToast(
                        "onboarding:done",
                        "Setup Applied",
                        selectedPreset.icon + " " + selectedPreset.title + " • " + selectedTheme,
                        "SETUP",
                        activeAccentColor(),
                        4000L
                );
            }
        }
        Minecraft client = Minecraft.getInstance();
        if (this.parent != null) {
            client.gui.setScreen(this.parent);
        } else {
            this.onClose();
        }
    }

    private void applyPreset(StarClient sc) {
        ModuleManager mm = sc.getModuleManager();
        if (mm != null) {
            for (Module mod : mm.getModules()) {
                if (mod.isEnabled()) {
                    mod.setEnabled(false);
                }
            }
            for (String modName : selectedPreset.moduleNames) {
                Module target = mm.getModuleByName(modName);
                if (target != null && !target.isEnabled()) {
                    target.setEnabled(true);
                }
            }
        }

        ClientSettings cs = sc.getClientSettings();
        if (cs != null && cs.getMenuAccentColorSetting() != null && this.selectedTheme != null) {
            cs.getMenuAccentColorSetting().setValue(this.selectedTheme);
        }

        HudLayout layout = sc.getHudLayout();
        if (layout != null) {
            layout.reset();
            Minecraft client = Minecraft.getInstance();
            int sw = client.getWindow() != null && client.getWindow().getGuiScaledWidth() > 0
                    ? client.getWindow().getGuiScaledWidth()
                    : Math.max(480, this.width);
            int sh = client.getWindow() != null && client.getWindow().getGuiScaledHeight() > 0
                    ? client.getWindow().getGuiScaledHeight()
                    : Math.max(320, this.height);

            if (selectedPreset == Preset.PVP) {
                layout.setPosition(HudLayout.FPS, 8, 8);
                layout.setPosition(HudLayout.PING, 8, 28);
                layout.setPosition(HudLayout.CPS, 8, 48);
                layout.setPosition(HudLayout.KEYSTROKES, sw - 92, 8);
                layout.setPosition(HudLayout.ARMOR, Math.max(8, (sw - 96) / 2), sh - 54);
                layout.setPosition(HudLayout.POTIONS, 8, Math.max(76, sh / 2 - 40));
                layout.setPosition(HudLayout.TARGET_HUD, sw / 2 + 24, sh / 2 + 12);
            } else if (selectedPreset == Preset.SURVIVAL) {
                layout.setPosition(HudLayout.COORDINATES, 8, 8);
                layout.setPosition(HudLayout.FPS, 8, 28);
                layout.setPosition(HudLayout.BLOCK_INFO, Math.max(8, (sw - 154) / 2), 8);
                layout.setPosition(HudLayout.ARMOR, Math.max(8, (sw - 96) / 2), sh - 54);
                layout.setPosition(HudLayout.PINNED_NOTES, sw - 168, 8);
            } else {
                layout.setPosition(HudLayout.FPS, 8, 8);
                layout.setPosition(HudLayout.COORDINATES, 8, 28);
            }
        }
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

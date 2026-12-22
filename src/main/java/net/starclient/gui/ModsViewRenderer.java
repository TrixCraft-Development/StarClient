package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.mod.FabricModManager;
import net.starclient.util.DynamicTextureCompat;
import net.starclient.util.InputCompat;
import net.starclient.util.PlatformCompat;
import net.starclient.util.SoundCompat;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ClickGUI "Mods" tab view — OneConfig-style unified hub for browsing installed Fabric mods,
 * pinning favorites, opening third-party config screens via {@link net.starclient.mod.ModConfigBridge},
 * and editing config files in {@link ModConfigEditorScreen}.
 */
public class ModsViewRenderer {
    private static final int CONTROL_BAR_HEIGHT = 32;
    private static final int CARD_HEIGHT = 48;
    private static final int CARD_GAP = 6;
    private static final int ICON_SIZE = 24;

    private static final AtomicInteger ICON_SEQ = new AtomicInteger(1);
    private static final Map<String, Identifier> ICON_CACHE = new HashMap<>();
    private static final Set<String> FAILED_ICONS = new HashSet<>();
    private static final List<DynamicTextureCompat> ICON_TEXTURES = new ArrayList<>();

    public enum ModFilter {
        ALL("All"),
        PINNED("★ Pinned"),
        CONFIG("⚙ Config");

        final String label;

        ModFilter(String label) {
            this.label = label;
        }
    }

    private String searchQuery = "";
    private boolean searchFocused = false;
    private ModFilter activeFilter = ModFilter.ALL;
    private boolean showLibraries = false;

    public boolean hasFocusedInput() {
        return searchFocused;
    }

    public void clearFocus() {
        searchFocused = false;
    }

    private List<FabricModManager.InstalledModInfo> getFilteredMods() {
        FabricModManager mm = StarClient.getInstance().getModManager();
        if (mm == null) {
            return List.of();
        }
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<FabricModManager.InstalledModInfo> out = new ArrayList<>();
        for (FabricModManager.InstalledModInfo mod : mm.getInstalledMods()) {
            if (!showLibraries && mod.isLibrary()) {
                continue;
            }
            if (activeFilter == ModFilter.PINNED && !mm.isPinned(mod.id())) {
                continue;
            }
            if (activeFilter == ModFilter.CONFIG && !mod.isConfigurable()) {
                continue;
            }
            if (!q.isEmpty()) {
                boolean match = mod.name().toLowerCase(Locale.ROOT).contains(q)
                        || mod.id().toLowerCase(Locale.ROOT).contains(q)
                        || mod.description().toLowerCase(Locale.ROOT).contains(q);
                if (!match) {
                    for (String author : mod.authors()) {
                        if (author.toLowerCase(Locale.ROOT).contains(q)) {
                            match = true;
                            break;
                        }
                    }
                }
                if (!match) {
                    continue;
                }
            }
            out.add(mod);
        }

        out.sort(Comparator
                .comparing((FabricModManager.InstalledModInfo m) -> !mm.isPinned(m.id()))
                .thenComparing(m -> !m.isStarClient())
                .thenComparing(m -> !m.isConfigurable())
                .thenComparing(m -> m.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    public double computeMaxScroll(int contentWidth, int viewportHeight) {
        List<FabricModManager.InstalledModInfo> mods = getFilteredMods();
        int totalH = CONTROL_BAR_HEIGHT + 8 + Math.max(1, mods.size()) * (CARD_HEIGHT + CARD_GAP) + 8;
        return Math.max(0.0, totalH - viewportHeight);
    }

    public void draw(GuiGraphicsExtractor extractor, Font font, int contentLeft, int contentWidth,
                     int panelTop, int panelBottom, int mouseX, int mouseY, double scroll) {
        FabricModManager mm = StarClient.getInstance().getModManager();
        if (mm == null) {
            return;
        }
        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int bgDark = cs.getMenuBackgroundDarkColor();
        int border = cs.getMenuBorderColor();

        int curY = (int) Math.round(panelTop - scroll);

        // 1. Top Control Bar (Search + Filter Chips + Libs Toggle + Rescan + Open Folder)
        drawControlBar(extractor, font, contentLeft, curY, contentWidth, mouseX, mouseY,
                accent, accentDark, surface, surfaceHover, bgDark, border);
        curY += CONTROL_BAR_HEIGHT + 8;

        // 2. Mod Cards
        List<FabricModManager.InstalledModInfo> mods = getFilteredMods();
        if (mods.isEmpty()) {
            GuiRenderUtils.fillRoundedRect(extractor, contentLeft, curY, contentWidth, 56, 6, surface);
            GuiRenderUtils.drawRoundedOutline(extractor, contentLeft, curY, contentWidth, 56, 6, border);
            GuiRenderUtils.drawCenteredText(extractor, font, "No matching installed mods found.",
                    contentLeft + contentWidth / 2, curY + 24, 0xFF94A3B8);
            return;
        }

        for (FabricModManager.InstalledModInfo mod : mods) {
            if (curY + CARD_HEIGHT >= panelTop && curY <= panelBottom) {
                drawModCard(extractor, font, mm, mod, contentLeft, curY, contentWidth, mouseX, mouseY,
                        accent, accentDark, surface, surfaceHover, bgDark, border);
            }
            curY += CARD_HEIGHT + CARD_GAP;
        }
    }

    private void drawControlBar(GuiGraphicsExtractor extractor, Font font, int x, int y, int w,
                                int mouseX, int mouseY, int accent, int accentDark,
                                int surface, int surfaceHover, int bgDark, int border) {
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, CONTROL_BAR_HEIGHT, 6, surface);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, CONTROL_BAR_HEIGHT, 6, border);

        int btnH = 20;
        int btnY = y + (CONTROL_BAR_HEIGHT - btnH) / 2;

        // Right utility buttons: Folder, Rescan, Libs
        int folderW = 22;
        int folderX = x + w - 6 - folderW;
        int rescanW = 22;
        int rescanX = folderX - 4 - rescanW;
        int libsW = GuiRenderUtils.textWidth(font, "Libs") + 12;
        int libsX = rescanX - 4 - libsW;

        // Filter chips left of Libs
        int chipsTotalW = 0;
        for (ModFilter f : ModFilter.values()) {
            chipsTotalW += GuiRenderUtils.textWidth(font, f.label) + 12 + 4;
        }
        int chipsStartX = libsX - chipsTotalW - 2;

        // Search box fills remaining width on left
        int searchX = x + 6;
        int searchW = Math.max(80, chipsStartX - searchX - 6);
        boolean sHov = isHovered(mouseX, mouseY, searchX, btnY, searchW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, searchX, btnY, searchW, btnH, 5, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, searchX, btnY, searchW, btnH, 5,
                searchFocused ? accent : (sHov ? 0xFF64748B : border));
        String cursor = (searchFocused && (System.currentTimeMillis() / 500) % 2 == 0) ? "|" : "";
        if (searchQuery.isEmpty() && !searchFocused) {
            GuiRenderUtils.drawText(extractor, font,
                    GuiRenderUtils.truncate(font, "Search mods, authors, IDs...", searchW - 12),
                    searchX + 7, btnY + 6, 0xFF64748B);
        } else {
            GuiRenderUtils.drawText(extractor, font,
                    GuiRenderUtils.truncate(font, searchQuery + cursor, searchW - 12),
                    searchX + 7, btnY + 6, 0xFFF8FAFC);
        }

        // Filter Chips
        int cx = chipsStartX;
        for (ModFilter f : ModFilter.values()) {
            int pw = GuiRenderUtils.textWidth(font, f.label) + 12;
            boolean sel = (activeFilter == f);
            boolean hov = isHovered(mouseX, mouseY, cx, btnY, pw, btnH);
            GuiRenderUtils.fillRoundedRect(extractor, cx, btnY, pw, btnH, 5,
                    sel ? GuiRenderUtils.withAlpha(accent, 48) : (hov ? surfaceHover : bgDark));
            GuiRenderUtils.drawRoundedOutline(extractor, cx, btnY, pw, btnH, 5, sel ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, font, f.label, cx + pw / 2, btnY + 6,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1);
            cx += pw + 4;
        }

        // Libs toggle
        boolean libsHov = isHovered(mouseX, mouseY, libsX, btnY, libsW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, libsX, btnY, libsW, btnH, 5,
                showLibraries ? accentDark : (libsHov ? surfaceHover : bgDark));
        GuiRenderUtils.drawRoundedOutline(extractor, libsX, btnY, libsW, btnH, 5,
                showLibraries ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, font, "Libs", libsX + libsW / 2, btnY + 6,
                showLibraries ? 0xFFFFFFFF : 0xFF94A3B8);

        // Rescan button
        boolean reHov = isHovered(mouseX, mouseY, rescanX, btnY, rescanW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, rescanX, btnY, rescanW, btnH, 5, reHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, rescanX, btnY, rescanW, btnH, 5, reHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, font, "↻", rescanX + rescanW / 2, btnY + 6,
                reHov ? accent : 0xFFCBD5E1);

        // Open mods folder button
        boolean fHov = isHovered(mouseX, mouseY, folderX, btnY, folderW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, folderX, btnY, folderW, btnH, 5, fHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, folderX, btnY, folderW, btnH, 5, fHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, font, "📂", folderX + folderW / 2, btnY + 6,
                fHov ? accent : 0xFFCBD5E1);
    }

    private void drawModCard(GuiGraphicsExtractor extractor, Font font, FabricModManager mm,
                             FabricModManager.InstalledModInfo mod, int x, int y, int w,
                             int mouseX, int mouseY, int accent, int accentDark,
                             int surface, int surfaceHover, int bgDark, int border) {
        boolean cardHover = isHovered(mouseX, mouseY, x, y, w, CARD_HEIGHT);
        boolean pinned = mm.isPinned(mod.id());
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, CARD_HEIGHT, 6, cardHover ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, CARD_HEIGHT, 6,
                pinned ? GuiRenderUtils.withAlpha(0xFFFACC15, 130) : (cardHover ? GuiRenderUtils.withAlpha(accent, 110) : border));

        // Left: 24x24 Icon or Monogram
        int ix = x + 9;
        int iy = y + (CARD_HEIGHT - ICON_SIZE) / 2;
        Identifier iconId = resolveModIcon(mod);
        if (iconId != null) {
            extractor.blit(iconId, ix, iy, ix + ICON_SIZE, iy + ICON_SIZE, 0.0F, 1.0F, 0.0F, 1.0F);
        } else {
            GuiRenderUtils.fillRoundedRect(extractor, ix, iy, ICON_SIZE, ICON_SIZE, 5,
                    GuiRenderUtils.withAlpha(accent, 38));
            GuiRenderUtils.drawRoundedOutline(extractor, ix, iy, ICON_SIZE, ICON_SIZE, 5,
                    GuiRenderUtils.withAlpha(accent, 100));
            String mono = monogramFor(mod.name());
            GuiRenderUtils.drawCenteredText(extractor, font, mono, ix + ICON_SIZE / 2, iy + 8, accent, true);
        }

        // Right Action Buttons layout (compute widths first so middle text never overlaps)
        int btnH = 20;
        int btnY = y + (CARD_HEIGHT - btnH) / 2;
        int rightEdge = x + w - 8;

        int pinW = 20;
        int pinX = rightEdge - pinW;
        int curBtnRight = pinX - 4;

        boolean showLink = !mod.homepageUrl().isEmpty();
        int linkW = 20;
        int linkX = -1;
        if (showLink) {
            linkX = curBtnRight - linkW;
            curBtnRight = linkX - 4;
        }

        boolean showFileBtn = mod.configFiles() != null && !mod.configFiles().isEmpty();
        int fileW = showFileBtn ? (GuiRenderUtils.textWidth(font, "✎ File") + 12) : 0;
        int fileX = -1;
        if (showFileBtn) {
            fileX = curBtnRight - fileW;
            curBtnRight = fileX - 4;
        }

        boolean showGuiBtn = mod.isStarClient() || mod.hasNativeConfig();
        int guiW = showGuiBtn ? (GuiRenderUtils.textWidth(font, "⚙ Config") + 12) : 0;
        int guiX = -1;
        if (showGuiBtn) {
            guiX = curBtnRight - guiW;
            curBtnRight = guiX - 4;
        }

        // Draw Action Buttons
        if (showGuiBtn) {
            boolean hov = isHovered(mouseX, mouseY, guiX, btnY, guiW, btnH);
            GuiRenderUtils.fillRoundedRect(extractor, guiX, btnY, guiW, btnH, 5, hov ? accent : accentDark);
            GuiRenderUtils.drawRoundedOutline(extractor, guiX, btnY, guiW, btnH, 5, accent);
            GuiRenderUtils.drawCenteredText(extractor, font, "⚙ Config", guiX + guiW / 2, btnY + 6, 0xFFFFFFFF);
        }
        if (showFileBtn) {
            boolean hov = isHovered(mouseX, mouseY, fileX, btnY, fileW, btnH);
            GuiRenderUtils.fillRoundedRect(extractor, fileX, btnY, fileW, btnH, 5, hov ? surfaceHover : bgDark);
            GuiRenderUtils.drawRoundedOutline(extractor, fileX, btnY, fileW, btnH, 5, hov ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, font, "✎ File", fileX + fileW / 2, btnY + 6,
                    hov ? 0xFFFFFFFF : accent);
        }
        if (showLink) {
            boolean hov = isHovered(mouseX, mouseY, linkX, btnY, linkW, btnH);
            GuiRenderUtils.fillRoundedRect(extractor, linkX, btnY, linkW, btnH, 5, hov ? surfaceHover : bgDark);
            GuiRenderUtils.drawRoundedOutline(extractor, linkX, btnY, linkW, btnH, 5, hov ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, font, "↗", linkX + linkW / 2, btnY + 6,
                    hov ? accent : 0xFF94A3B8);
        }

        boolean pinHov = isHovered(mouseX, mouseY, pinX, btnY, pinW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, pinX, btnY, pinW, btnH, 5,
                pinned ? 0x33FACC15 : (pinHov ? surfaceHover : bgDark));
        GuiRenderUtils.drawRoundedOutline(extractor, pinX, btnY, pinW, btnH, 5,
                pinned ? 0xFFFACC15 : border);
        GuiRenderUtils.drawCenteredText(extractor, font, pinned ? "★" : "☆", pinX + pinW / 2, btnY + 6,
                pinned ? 0xFFFACC15 : 0xFF64748B);

        // Middle: Title + Version + Badges + Author/Description
        int textX = ix + ICON_SIZE + 9;
        int textMaxW = Math.max(80, curBtnRight - textX - 4);

        String titleText = GuiRenderUtils.truncateWithEllipsis(font, mod.name(), Math.max(50, textMaxW - 85));
        GuiRenderUtils.drawText(extractor, font, titleText, textX, y + 9, 0xFFF8FAFC, true);

        int badgeX = textX + GuiRenderUtils.textWidth(font, titleText) + 6;
        String verText = "v" + mod.version();
        int verW = GuiRenderUtils.textWidth(font, verText) + 8;
        if (badgeX + verW < curBtnRight) {
            GuiRenderUtils.fillRoundedRect(extractor, badgeX, y + 8, verW, 11, 3, bgDark);
            GuiRenderUtils.drawCenteredText(extractor, font, verText, badgeX + verW / 2, y + 10, 0xFF94A3B8);
            badgeX += verW + 4;
        }
        if (mod.isLibrary()) {
            String libTag = "Lib";
            int lw = GuiRenderUtils.textWidth(font, libTag) + 8;
            if (badgeX + lw < curBtnRight) {
                GuiRenderUtils.fillRoundedRect(extractor, badgeX, y + 8, lw, 11, 3, 0x3364748B);
                GuiRenderUtils.drawCenteredText(extractor, font, libTag, badgeX + lw / 2, y + 10, 0xFFCBD5E1);
                badgeX += lw + 4;
            }
        }
        if (mod.hasNativeConfig() || mod.isStarClient()) {
            String guiTag = "GUI";
            int gw = GuiRenderUtils.textWidth(font, guiTag) + 8;
            if (badgeX + gw < curBtnRight) {
                GuiRenderUtils.fillRoundedRect(extractor, badgeX, y + 8, gw, 11, 3, GuiRenderUtils.withAlpha(accent, 42));
                GuiRenderUtils.drawCenteredText(extractor, font, guiTag, badgeX + gw / 2, y + 10, accent);
                badgeX += gw + 4;
            }
        }
        if (mod.configFiles() != null && !mod.configFiles().isEmpty()) {
            String fTag = mod.configFiles().size() + "f";
            int fw = GuiRenderUtils.textWidth(font, fTag) + 8;
            if (badgeX + fw < curBtnRight) {
                GuiRenderUtils.fillRoundedRect(extractor, badgeX, y + 8, fw, 11, 3, 0x2A34D399);
                GuiRenderUtils.drawCenteredText(extractor, font, fTag, badgeX + fw / 2, y + 10, 0xFF34D399);
            }
        }

        String authorStr = mod.authors().isEmpty() ? "" : ("by " + String.join(", ", mod.authors()));
        String descStr = mod.description().replace('\n', ' ').replace('\r', ' ').trim();
        String subLine;
        if (!authorStr.isEmpty() && !descStr.isEmpty()) {
            subLine = authorStr + " • " + descStr;
        } else if (!descStr.isEmpty()) {
            subLine = descStr;
        } else if (!authorStr.isEmpty()) {
            subLine = authorStr;
        } else {
            subLine = mod.id();
        }
        GuiRenderUtils.drawText(extractor, font,
                GuiRenderUtils.truncateWithEllipsis(font, subLine, textMaxW),
                textX, y + 25, 0xFF94A3B8);
    }

    /**
     * Handles clicks inside the Mods tab.
     *
     * @return {@code true} if handled; calls {@code onOpenStarSettings} when clicking Star Client's own Configure button.
     */
    public boolean mouseClicked(Screen parentScreen, Runnable onOpenStarSettings, Font font,
                                int contentLeft, int contentWidth, int panelTop, double scroll,
                                double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        FabricModManager mm = StarClient.getInstance().getModManager();
        if (mm == null) {
            return false;
        }

        int curY = (int) Math.round(panelTop - scroll);
        int btnH = 20;
        int btnY = curY + (CONTROL_BAR_HEIGHT - btnH) / 2;

        // Control Bar hit test
        if (mouseY >= curY && mouseY < curY + CONTROL_BAR_HEIGHT) {
            int folderW = 22;
            int folderX = contentLeft + contentWidth - 6 - folderW;
            int rescanW = 22;
            int rescanX = folderX - 4 - rescanW;
            int libsW = GuiRenderUtils.textWidth(font, "Libs") + 12;
            int libsX = rescanX - 4 - libsW;

            int chipsTotalW = 0;
            for (ModFilter f : ModFilter.values()) {
                chipsTotalW += GuiRenderUtils.textWidth(font, f.label) + 12 + 4;
            }
            int chipsStartX = libsX - chipsTotalW - 2;
            int searchX = contentLeft + 6;
            int searchW = Math.max(80, chipsStartX - searchX - 6);

            if (isHovered(mouseX, mouseY, searchX, btnY, searchW, btnH)) {
                searchFocused = true;
                return true;
            }
            searchFocused = false;

            int cx = chipsStartX;
            for (ModFilter f : ModFilter.values()) {
                int pw = GuiRenderUtils.textWidth(font, f.label) + 12;
                if (isHovered(mouseX, mouseY, cx, btnY, pw, btnH)) {
                    playClick();
                    activeFilter = f;
                    return true;
                }
                cx += pw + 4;
            }

            if (isHovered(mouseX, mouseY, libsX, btnY, libsW, btnH)) {
                playClick();
                showLibraries = !showLibraries;
                return true;
            }
            if (isHovered(mouseX, mouseY, rescanX, btnY, rescanW, btnH)) {
                playClick();
                mm.rescan();
                ToastNotificationManager.pushToast("mods_rescan", "Mods Rescanned",
                        mm.getVisibleModCount() + " mods • " + mm.getConfigurableVisibleModCount() + " configurable",
                        "SYNC", StarClient.getInstance().getClientSettings().getMenuAccentColor());
                return true;
            }
            if (isHovered(mouseX, mouseY, folderX, btnY, folderW, btnH)) {
                playClick();
                PlatformCompat.openPath(mm.getModsDirectory());
                return true;
            }
            return true;
        }

        searchFocused = false;
        curY += CONTROL_BAR_HEIGHT + 8;

        for (FabricModManager.InstalledModInfo mod : getFilteredMods()) {
            if (mouseY >= curY && mouseY < curY + CARD_HEIGHT) {
                int cBtnY = curY + (CARD_HEIGHT - btnH) / 2;
                int rightEdge = contentLeft + contentWidth - 8;

                int pinW = 20;
                int pinX = rightEdge - pinW;
                int curBtnRight = pinX - 4;

                boolean showLink = !mod.homepageUrl().isEmpty();
                int linkW = 20;
                int linkX = -1;
                if (showLink) {
                    linkX = curBtnRight - linkW;
                    curBtnRight = linkX - 4;
                }

                boolean showFileBtn = mod.configFiles() != null && !mod.configFiles().isEmpty();
                int fileW = showFileBtn ? (GuiRenderUtils.textWidth(font, "✎ File") + 12) : 0;
                int fileX = -1;
                if (showFileBtn) {
                    fileX = curBtnRight - fileW;
                    curBtnRight = fileX - 4;
                }

                boolean showGuiBtn = mod.isStarClient() || mod.hasNativeConfig();
                int guiW = showGuiBtn ? (GuiRenderUtils.textWidth(font, "⚙ Config") + 12) : 0;
                int guiX = -1;
                if (showGuiBtn) {
                    guiX = curBtnRight - guiW;
                }

                if (isHovered(mouseX, mouseY, pinX, cBtnY, pinW, btnH)) {
                    playClick();
                    mm.togglePinned(mod.id());
                    return true;
                }
                if (showLink && isHovered(mouseX, mouseY, linkX, cBtnY, linkW, btnH)) {
                    playClick();
                    PlatformCompat.openUri(mod.homepageUrl());
                    return true;
                }
                if (showFileBtn && isHovered(mouseX, mouseY, fileX, cBtnY, fileW, btnH)) {
                    playClick();
                    Minecraft.getInstance().gui.setScreen(new ModConfigEditorScreen(parentScreen, mod));
                    return true;
                }
                if (showGuiBtn && isHovered(mouseX, mouseY, guiX, cBtnY, guiW, btnH)) {
                    playClick();
                    if (mod.isStarClient()) {
                        if (onOpenStarSettings != null) {
                            onOpenStarSettings.run();
                        }
                    } else {
                        Screen configScreen = mm.getConfigBridge().createConfigScreen(mod.id(), parentScreen);
                        if (configScreen != null) {
                            Minecraft.getInstance().gui.setScreen(configScreen);
                        } else if (showFileBtn) {
                            Minecraft.getInstance().gui.setScreen(new ModConfigEditorScreen(parentScreen, mod));
                        } else {
                            ToastNotificationManager.pushToast("mod_cfg_fail_" + mod.id(),
                                    mod.name(), "Config screen could not be opened.", "WARN", 0xFFF59E0B);
                        }
                    }
                    return true;
                }
                return true;
            }
            curY += CARD_HEIGHT + CARD_GAP;
        }
        return false;
    }

    public boolean keyPressed(KeyEvent event) {
        if (!searchFocused) {
            return false;
        }
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN) {
            searchFocused = false;
            return true;
        }
        if (key == InputConstants.KEY_BACKSPACE && !searchQuery.isEmpty()) {
            searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
            return true;
        }
        return true;
    }

    public boolean charTyped(CharacterEvent event) {
        if (!searchFocused) {
            return false;
        }
        if (searchQuery.length() < 64) {
            searchQuery += event.codepointAsString();
        }
        return true;
    }

    private static Identifier resolveModIcon(FabricModManager.InstalledModInfo mod) {
        String id = mod.id();
        Identifier cached = ICON_CACHE.get(id);
        if (cached != null) {
            return cached;
        }
        if (FAILED_ICONS.contains(id) || mod.iconFile() == null) {
            return null;
        }
        Path iconPath = mod.iconFile();
        try (InputStream is = Files.newInputStream(iconPath)) {
            NativeImage image = NativeImage.read(is);
            String safeId = id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
            Identifier texId = Identifier.fromNamespaceAndPath(
                    StarClient.MOD_ID, "mod_icon_" + safeId + "_" + ICON_SEQ.getAndIncrement());
            DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_mod_icon_" + safeId, image);
            tex.register(Minecraft.getInstance().getTextureManager(), texId);
            ICON_TEXTURES.add(tex);
            ICON_CACHE.put(id, texId);
            return texId;
        } catch (Throwable t) {
            FAILED_ICONS.add(id);
            return null;
        }
    }

    private static String monogramFor(String name) {
        if (name == null || name.isBlank()) {
            return "M";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}

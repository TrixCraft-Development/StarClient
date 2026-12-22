package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.mod.FabricModManager;
import net.starclient.mod.ModConfigFileModel;
import net.starclient.util.InputCompat;
import net.starclient.util.PlatformCompat;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Glassmorphic in-game editor for third-party mod configuration files
 * ({@code .json}, {@code .json5}, {@code .toml}, {@code .properties}, {@code .cfg}).
 */
public class ModConfigEditorScreen extends Screen {
    private static final int ROW_HEIGHT = 28;
    private static final int SECTION_HEIGHT = 20;
    private static final int ROW_GAP = 4;

    private final Screen parent;
    private final FabricModManager.InstalledModInfo modInfo;
    private final Path configDir;

    private int activeFileIndex = 0;
    private ModConfigFileModel model;
    private String searchQuery = "";
    private boolean searchFocused = false;
    private ModConfigFileModel.ConfigEntry editingEntry = null;
    private String editBuffer = "";

    private double scroll = 0.0;
    private double targetScroll = 0.0;
    private String statusText = "";
    private int statusColor = 0xFF34D399;
    private long statusAtMs = 0L;

    private record RenderRow(boolean isSection, String sectionTitle, ModConfigFileModel.ConfigEntry entry, int y, int h) {
    }

    public ModConfigEditorScreen(Screen parent, FabricModManager.InstalledModInfo modInfo) {
        super(Component.literal(modInfo.name() + " Config"));
        this.parent = parent;
        this.modInfo = modInfo;
        this.configDir = StarClient.getInstance().getModManager().getConfigDirectory();
        loadActiveFile();
    }

    private Path activeFile() {
        List<Path> files = modInfo.configFiles();
        if (files == null || files.isEmpty()) {
            return null;
        }
        int idx = Math.clamp(activeFileIndex, 0, files.size() - 1);
        return files.get(idx);
    }

    private void loadActiveFile() {
        Path file = activeFile();
        this.editingEntry = null;
        this.editBuffer = "";
        this.scroll = 0.0;
        this.targetScroll = 0.0;
        if (file != null) {
            this.model = ModConfigFileModel.load(file, configDir);
        } else {
            this.model = null;
        }
    }

    private void setStatus(String msg, int color) {
        this.statusText = msg;
        this.statusColor = color;
        this.statusAtMs = System.currentTimeMillis();
    }

    private int[] computeBounds() {
        int panelW = Math.min(720, this.width - 36);
        int panelH = Math.min(440, this.height - 32);
        int startX = (this.width - panelW) / 2;
        int startY = (this.height - panelH) / 2;
        boolean multiFile = modInfo.configFiles().size() > 1;
        int tabsH = multiFile ? 24 : 0;
        int listTop = startY + 46 + tabsH + 30;
        int listBottom = startY + panelH - 26;
        return new int[]{startX, startY, panelW, panelH, listTop, listBottom, tabsH};
    }

    private List<RenderRow> buildRows(int listTop) {
        List<RenderRow> rows = new ArrayList<>();
        if (model == null) {
            return rows;
        }
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        String lastSection = null;
        int curY = (int) Math.round(listTop - scroll);

        for (ModConfigFileModel.ConfigEntry entry : model.getEntries()) {
            if (!q.isEmpty()) {
                boolean match = entry.key.toLowerCase(Locale.ROOT).contains(q)
                        || entry.section.toLowerCase(Locale.ROOT).contains(q)
                        || entry.value.toLowerCase(Locale.ROOT).contains(q);
                if (!match) {
                    continue;
                }
            }
            if (!entry.section.equals(lastSection)) {
                lastSection = entry.section;
                rows.add(new RenderRow(true, entry.section, null, curY, SECTION_HEIGHT));
                curY += SECTION_HEIGHT + 2;
            }
            rows.add(new RenderRow(false, null, entry, curY, ROW_HEIGHT));
            curY += ROW_HEIGHT + ROW_GAP;
        }
        return rows;
    }

    private double computeMaxScroll(int listTop, int listBottom) {
        List<RenderRow> rows = buildRows(0);
        if (rows.isEmpty()) {
            return 0.0;
        }
        RenderRow last = rows.getLast();
        int totalH = last.y + last.h + 8;
        return Math.max(0.0, totalH - (listBottom - listTop));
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
        this.scroll += (this.targetScroll - this.scroll) * 0.28;

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bgMain = cs.getMenuBackgroundColor();
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        // Soft dimmed backdrop
        extractor.fill(0, 0, this.width, this.height, 0xA8020617);

        int[] b = computeBounds();
        int startX = b[0], startY = b[1], panelW = b[2], panelH = b[3], listTop = b[4], listBottom = b[5], tabsH = b[6];

        GuiRenderUtils.drawDropShadow(extractor, startX, startY, panelW, panelH, 10, 8, 120);
        GuiRenderUtils.fillRoundedRect(extractor, startX, startY, panelW, panelH, 10, bgMain);
        GuiRenderUtils.drawRoundedOutline(extractor, startX, startY, panelW, panelH, 10, border);

        // Header
        int headerH = 42;
        GuiRenderUtils.fillRoundedRect(extractor, startX, startY, panelW, headerH, 10, bgDark);
        extractor.fill(startX, startY + headerH - 1, startX + panelW, startY + headerH, border);

        int backW = 54;
        int backX = startX + 10;
        int btnY = startY + 10;
        boolean backHov = isHovered(mouseX, mouseY, backX, btnY, backW, 22);
        GuiRenderUtils.fillRoundedRect(extractor, backX, btnY, backW, 22, 5, backHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, backX, btnY, backW, 22, 5, backHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", backX + backW / 2, btnY + 7, 0xFFF8FAFC);

        Path active = activeFile();
        String fileLabel = active != null ? active.getFileName().toString() : "No file";
        boolean dirty = model != null && model.isDirty();
        int titleX = backX + backW + 10;
        String title = modInfo.name() + " — " + fileLabel + (dirty ? "  ●" : "");
        GuiRenderUtils.drawText(extractor, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, title, panelW - 310),
                titleX, startY + 12, dirty ? 0xFFFACC15 : 0xFFF8FAFC, true);
        if (active != null) {
            String relLabel = getRelativeLabel(active);
            GuiRenderUtils.drawText(extractor, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, relLabel, panelW - 310),
                    titleX, startY + 25, 0xFF64748B);
        }

        // Header action buttons (right aligned)
        int openW = 58;
        int restoreW = 64;
        int saveW = 58;
        int openX = startX + panelW - 10 - openW;
        int restoreX = openX - 5 - restoreW;
        int saveX = restoreX - 5 - saveW;

        boolean saveHov = isHovered(mouseX, mouseY, saveX, btnY, saveW, 22);
        GuiRenderUtils.fillRoundedRect(extractor, saveX, btnY, saveW, 22, 5,
                dirty ? (saveHov ? accent : accentDark) : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, saveX, btnY, saveW, 22, 5,
                dirty ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "💾 Save", saveX + saveW / 2, btnY + 7,
                dirty ? 0xFFFFFFFF : 0xFF94A3B8);

        boolean canRestore = active != null && ModConfigFileModel.hasBackup(active, configDir);
        boolean resHov = canRestore && isHovered(mouseX, mouseY, restoreX, btnY, restoreW, 22);
        GuiRenderUtils.fillRoundedRect(extractor, restoreX, btnY, restoreW, 22, 5, resHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, restoreX, btnY, restoreW, 22, 5, resHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "↩ Backup", restoreX + restoreW / 2, btnY + 7,
                canRestore ? 0xFFE2E8F0 : 0xFF475569);

        boolean openHov = active != null && isHovered(mouseX, mouseY, openX, btnY, openW, 22);
        GuiRenderUtils.fillRoundedRect(extractor, openX, btnY, openW, 22, 5, openHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, openX, btnY, openW, 22, 5, openHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "📂 Open", openX + openW / 2, btnY + 7, 0xFFE2E8F0);

        // Multi-file tab strip
        if (tabsH > 0) {
            int tabY = startY + 46;
            int tabX = startX + 12;
            int maxTabX = startX + panelW - 12;
            List<Path> files = modInfo.configFiles();
            for (int i = 0; i < files.size(); i++) {
                String label = GuiRenderUtils.truncateWithEllipsis(this.font, files.get(i).getFileName().toString(), 130);
                int tw = GuiRenderUtils.textWidth(this.font, label) + 14;
                if (tabX + tw > maxTabX) {
                    break;
                }
                boolean selected = (i == activeFileIndex);
                boolean hov = isHovered(mouseX, mouseY, tabX, tabY, tw, 18);
                GuiRenderUtils.fillRoundedRect(extractor, tabX, tabY, tw, 18, 4,
                        selected ? GuiRenderUtils.withAlpha(accent, 48) : (hov ? surfaceHover : surface));
                GuiRenderUtils.drawRoundedOutline(extractor, tabX, tabY, tw, 18, 4,
                        selected ? accent : border);
                GuiRenderUtils.drawCenteredText(extractor, this.font, label, tabX + tw / 2, tabY + 5,
                        selected ? 0xFFFFFFFF : 0xFFCBD5E1);
                tabX += tw + 5;
            }
        }

        // Search Bar
        int searchY = startY + 46 + tabsH;
        int searchX = startX + 12;
        int searchW = panelW - 24;
        GuiRenderUtils.fillRoundedRect(extractor, searchX, searchY, searchW, 22, 5, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, searchX, searchY, searchW, 22, 5,
                searchFocused ? accent : border);
        String cursor = (searchFocused && (System.currentTimeMillis() / 500) % 2 == 0) ? "|" : "";
        if (searchQuery.isEmpty() && !searchFocused) {
            GuiRenderUtils.drawText(extractor, this.font, "Search keys, sections, or values...",
                    searchX + 8, searchY + 7, 0xFF64748B);
        } else {
            GuiRenderUtils.drawText(extractor, this.font, searchQuery + cursor,
                    searchX + 8, searchY + 7, 0xFFF8FAFC);
        }

        // Entries List
        int contentLeft = startX + 12;
        int contentW = panelW - 30;
        double maxScroll = computeMaxScroll(listTop, listBottom);
        this.targetScroll = Math.clamp(this.targetScroll, 0.0, maxScroll);
        this.scroll = Math.clamp(this.scroll, 0.0, maxScroll);

        extractor.enableScissor(contentLeft - 2, listTop, startX + panelW - 8, listBottom);

        if (model == null) {
            GuiRenderUtils.drawCenteredText(extractor, this.font, "No config file found for this mod.",
                    startX + panelW / 2, listTop + 40, 0xFF94A3B8);
        } else if (model.getParseError() != null) {
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Could not parse config file:",
                    startX + panelW / 2, listTop + 34, 0xFFF87171);
            GuiRenderUtils.drawCenteredText(extractor, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, model.getParseError(), contentW - 20),
                    startX + panelW / 2, listTop + 48, 0xFF94A3B8);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Click '📂 Open' above to edit in your system editor.",
                    startX + panelW / 2, listTop + 66, 0xFF64748B);
        } else {
            List<RenderRow> rows = buildRows(listTop);
            if (rows.isEmpty()) {
                GuiRenderUtils.drawCenteredText(extractor, this.font, "No matching config entries found.",
                        startX + panelW / 2, listTop + 40, 0xFF94A3B8);
            } else {
                for (RenderRow row : rows) {
                    if (row.y + row.h < listTop || row.y > listBottom) {
                        continue;
                    }
                    if (row.isSection) {
                        GuiRenderUtils.drawText(extractor, this.font, row.sectionTitle.toUpperCase(Locale.ROOT),
                                contentLeft + 2, row.y + 6, accent, true);
                        extractor.fill(contentLeft, row.y + row.h - 2, contentLeft + contentW, row.y + row.h - 1,
                                GuiRenderUtils.withAlpha(accent, 75));
                    } else {
                        drawEntryRow(extractor, row.entry, contentLeft, row.y, contentW, row.h,
                                mouseX, mouseY, accent, accentDark, surface, surfaceHover, bgDark, border);
                    }
                }
            }
        }

        extractor.disableScissor();

        // Scrollbar
        if (maxScroll > 0.0) {
            int trackX = startX + panelW - 14;
            int trackH = listBottom - listTop;
            int thumbH = Math.max(24, (int) Math.round((double) trackH * trackH / (trackH + maxScroll)));
            int thumbY = listTop + (int) Math.round((trackH - thumbH) * (scroll / maxScroll));
            GuiRenderUtils.fillRoundedRect(extractor, trackX, listTop, 4, trackH, 2, GuiRenderUtils.withAlpha(border, 100));
            GuiRenderUtils.fillRoundedRect(extractor, trackX, thumbY, 4, thumbH, 2, accent);
        }

        // Footer bar
        extractor.fill(startX + 10, startY + panelH - 22, startX + panelW - 10, startY + panelH - 21, border);
        boolean showStatus = !statusText.isEmpty() && (System.currentTimeMillis() - statusAtMs) < 4000L;
        String footer = showStatus
                ? statusText
                : "Auto-backup saved before first edit. Some mods require a restart or /reload to apply file edits.";
        GuiRenderUtils.drawText(extractor, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, footer, panelW - 24),
                startX + 12, startY + panelH - 15, showStatus ? statusColor : 0xFF64748B);
    }

    private void drawEntryRow(GuiGraphicsExtractor extractor, ModConfigFileModel.ConfigEntry entry,
                              int x, int y, int w, int h, int mouseX, int mouseY,
                              int accent, int accentDark, int surface, int surfaceHover, int bgDark, int border) {
        boolean hovered = isHovered(mouseX, mouseY, x, y, w, h);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 5, hovered ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 5, entry.isDirty() ? accent : border);

        String keyLabel = entry.displayKey + (entry.isDirty() ? " *" : "");
        GuiRenderUtils.drawText(extractor, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, keyLabel, w - 210),
                x + 9, y + 10, entry.type == ModConfigFileModel.ValueType.READONLY ? 0xFF94A3B8 : 0xFFE2E8F0);

        int ctrlRight = x + w - 8;
        int ctrlY = y + 4;
        int ctrlH = 20;

        switch (entry.type) {
            case BOOLEAN -> {
                boolean on = Boolean.parseBoolean(entry.value);
                int toggleW = 48;
                int tx = ctrlRight - toggleW;
                GuiRenderUtils.fillRoundedRect(extractor, tx, ctrlY, toggleW, ctrlH, 10, on ? accentDark : bgDark);
                GuiRenderUtils.drawRoundedOutline(extractor, tx, ctrlY, toggleW, ctrlH, 10, on ? accent : border);
                int knobX = on ? (tx + toggleW - 17) : (tx + 3);
                GuiRenderUtils.fillRoundedRect(extractor, knobX, ctrlY + 3, 14, 14, 7, on ? 0xFFFFFFFF : 0xFF64748B);
                GuiRenderUtils.drawText(extractor, this.font, on ? "ON" : "OFF",
                        on ? tx + 7 : tx + 21, ctrlY + 6, on ? 0xFFFFFFFF : 0xFF94A3B8);
            }
            case INTEGER, DECIMAL -> {
                int stepW = 20;
                int plusX = ctrlRight - stepW;
                int boxW = 92;
                int boxX = plusX - 4 - boxW;
                int minusX = boxX - 4 - stepW;

                boolean minusHov = isHovered(mouseX, mouseY, minusX, ctrlY, stepW, ctrlH);
                GuiRenderUtils.fillRoundedRect(extractor, minusX, ctrlY, stepW, ctrlH, 4, minusHov ? surfaceHover : bgDark);
                GuiRenderUtils.drawRoundedOutline(extractor, minusX, ctrlY, stepW, ctrlH, 4, minusHov ? accent : border);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "-", minusX + stepW / 2, ctrlY + 6, 0xFFF8FAFC);

                boolean editing = (editingEntry == entry);
                String text = editing ? (editBuffer + ((System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "")) : entry.value;
                GuiRenderUtils.fillRoundedRect(extractor, boxX, ctrlY, boxW, ctrlH, 4, bgDark);
                GuiRenderUtils.drawRoundedOutline(extractor, boxX, ctrlY, boxW, ctrlH, 4, editing ? accent : border);
                GuiRenderUtils.drawCenteredText(extractor, this.font,
                        GuiRenderUtils.truncate(this.font, text, boxW - 8),
                        boxX + boxW / 2, ctrlY + 6, 0xFFF8FAFC);

                boolean plusHov = isHovered(mouseX, mouseY, plusX, ctrlY, stepW, ctrlH);
                GuiRenderUtils.fillRoundedRect(extractor, plusX, ctrlY, stepW, ctrlH, 4, plusHov ? surfaceHover : bgDark);
                GuiRenderUtils.drawRoundedOutline(extractor, plusX, ctrlY, stepW, ctrlH, 4, plusHov ? accent : border);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "+", plusX + stepW / 2, ctrlY + 6, 0xFFF8FAFC);
            }
            case STRING -> {
                int boxW = 180;
                int boxX = ctrlRight - boxW;
                boolean editing = (editingEntry == entry);
                String text = editing ? (editBuffer + ((System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "")) : entry.value;
                GuiRenderUtils.fillRoundedRect(extractor, boxX, ctrlY, boxW, ctrlH, 4, bgDark);
                GuiRenderUtils.drawRoundedOutline(extractor, boxX, ctrlY, boxW, ctrlH, 4, editing ? accent : border);
                GuiRenderUtils.drawText(extractor, this.font,
                        GuiRenderUtils.truncate(this.font, text, boxW - 10),
                        boxX + 6, ctrlY + 6, 0xFFF8FAFC);
            }
            case READONLY -> {
                String badge = GuiRenderUtils.truncateWithEllipsis(this.font, entry.value, 170);
                GuiRenderUtils.drawText(extractor, this.font, badge,
                        ctrlRight - GuiRenderUtils.textWidth(this.font, badge), ctrlY + 6, 0xFF64748B);
            }
        }
    }

    private void commitActiveEdit() {
        if (editingEntry == null) {
            return;
        }
        String trimmed = editBuffer.trim();
        if (editingEntry.type == ModConfigFileModel.ValueType.INTEGER) {
            try {
                editingEntry.value = String.valueOf(Long.parseLong(trimmed));
            } catch (NumberFormatException ignored) {
                setStatus("Invalid integer value: " + trimmed, 0xFFF87171);
            }
        } else if (editingEntry.type == ModConfigFileModel.ValueType.DECIMAL) {
            try {
                editingEntry.value = String.valueOf(Double.parseDouble(trimmed));
            } catch (NumberFormatException ignored) {
                setStatus("Invalid decimal value: " + trimmed, 0xFFF87171);
            }
        } else if (editingEntry.type == ModConfigFileModel.ValueType.STRING) {
            editingEntry.value = editBuffer;
        }
        editingEntry = null;
        editBuffer = "";
    }

    private void stepNumeric(ModConfigFileModel.ConfigEntry entry, int dir) {
        if (entry.type == ModConfigFileModel.ValueType.INTEGER) {
            try {
                long v = Long.parseLong(entry.value.trim());
                entry.value = String.valueOf(v + dir);
            } catch (NumberFormatException ignored) {
            }
        } else if (entry.type == ModConfigFileModel.ValueType.DECIMAL) {
            try {
                double v = Double.parseDouble(entry.value.trim());
                double next = Math.round((v + dir * 0.1) * 1000.0) / 1000.0;
                entry.value = String.valueOf(next);
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private String getRelativeLabel(Path file) {
        try {
            return "config/" + configDir.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
        } catch (Exception e) {
            return file.toString();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, action);
        }

        int[] b = computeBounds();
        int startX = b[0], startY = b[1], panelW = b[2], panelH = b[3], listTop = b[4], listBottom = b[5], tabsH = b[6];
        int btnY = startY + 10;

        // Back
        if (isHovered(mouseX, mouseY, startX + 10, btnY, 54, 22)) {
            playClick();
            onClose();
            return true;
        }

        // Save / Restore / Open
        int openW = 58, restoreW = 64, saveW = 58;
        int openX = startX + panelW - 10 - openW;
        int restoreX = openX - 5 - restoreW;
        int saveX = restoreX - 5 - saveW;
        Path active = activeFile();

        if (isHovered(mouseX, mouseY, saveX, btnY, saveW, 22)) {
            playClick();
            commitActiveEdit();
            if (model != null && model.isDirty()) {
                try {
                    model.save(configDir);
                    setStatus("Saved changes (backup created in config/starclient/mod_config_backups/).", 0xFF34D399);
                } catch (Exception e) {
                    setStatus("Save failed: " + e.getMessage(), 0xFFF87171);
                }
            } else {
                setStatus("No unsaved changes.", 0xFF94A3B8);
            }
            return true;
        }

        if (active != null && ModConfigFileModel.hasBackup(active, configDir)
                && isHovered(mouseX, mouseY, restoreX, btnY, restoreW, 22)) {
            playClick();
            if (ModConfigFileModel.restoreBackup(active, configDir)) {
                loadActiveFile();
                setStatus("Restored original file from backup.", 0xFF34D399);
            } else {
                setStatus("Failed to restore backup.", 0xFFF87171);
            }
            return true;
        }

        if (active != null && isHovered(mouseX, mouseY, openX, btnY, openW, 22)) {
            playClick();
            PlatformCompat.openPath(active);
            return true;
        }

        // File tabs
        if (tabsH > 0) {
            int tabY = startY + 46;
            int tabX = startX + 12;
            int maxTabX = startX + panelW - 12;
            List<Path> files = modInfo.configFiles();
            for (int i = 0; i < files.size(); i++) {
                String label = GuiRenderUtils.truncateWithEllipsis(this.font, files.get(i).getFileName().toString(), 130);
                int tw = GuiRenderUtils.textWidth(this.font, label) + 14;
                if (tabX + tw > maxTabX) {
                    break;
                }
                if (isHovered(mouseX, mouseY, tabX, tabY, tw, 18)) {
                    playClick();
                    commitActiveEdit();
                    this.activeFileIndex = i;
                    loadActiveFile();
                    return true;
                }
                tabX += tw + 5;
            }
        }

        // Search box
        int searchY = startY + 46 + tabsH;
        if (isHovered(mouseX, mouseY, startX + 12, searchY, panelW - 24, 22)) {
            commitActiveEdit();
            this.searchFocused = true;
            return true;
        }
        this.searchFocused = false;

        // Entry controls
        if (model != null && mouseY >= listTop && mouseY <= listBottom) {
            int contentLeft = startX + 12;
            int contentW = panelW - 30;
            for (RenderRow row : buildRows(listTop)) {
                if (row.isSection || row.y + row.h < listTop || row.y > listBottom) {
                    continue;
                }
                if (!isHovered(mouseX, mouseY, contentLeft, row.y, contentW, row.h)) {
                    continue;
                }
                ModConfigFileModel.ConfigEntry entry = row.entry;
                int ctrlRight = contentLeft + contentW - 8;
                int ctrlY = row.y + 4;
                int ctrlH = 20;

                if (entry.type == ModConfigFileModel.ValueType.BOOLEAN) {
                    int toggleW = 48;
                    if (isHovered(mouseX, mouseY, ctrlRight - toggleW, ctrlY, toggleW, ctrlH)) {
                        commitActiveEdit();
                        playClick();
                        boolean on = Boolean.parseBoolean(entry.value);
                        entry.value = String.valueOf(!on);
                        return true;
                    }
                } else if (entry.type == ModConfigFileModel.ValueType.INTEGER
                        || entry.type == ModConfigFileModel.ValueType.DECIMAL) {
                    int stepW = 20;
                    int plusX = ctrlRight - stepW;
                    int boxW = 92;
                    int boxX = plusX - 4 - boxW;
                    int minusX = boxX - 4 - stepW;
                    if (isHovered(mouseX, mouseY, minusX, ctrlY, stepW, ctrlH)) {
                        commitActiveEdit();
                        playClick();
                        stepNumeric(entry, -1);
                        return true;
                    }
                    if (isHovered(mouseX, mouseY, plusX, ctrlY, stepW, ctrlH)) {
                        commitActiveEdit();
                        playClick();
                        stepNumeric(entry, 1);
                        return true;
                    }
                    if (isHovered(mouseX, mouseY, boxX, ctrlY, boxW, ctrlH)) {
                        commitActiveEdit();
                        this.editingEntry = entry;
                        this.editBuffer = entry.value;
                        return true;
                    }
                } else if (entry.type == ModConfigFileModel.ValueType.STRING) {
                    int boxW = 180;
                    int boxX = ctrlRight - boxW;
                    if (isHovered(mouseX, mouseY, boxX, ctrlY, boxW, ctrlH)) {
                        commitActiveEdit();
                        this.editingEntry = entry;
                        this.editBuffer = entry.value;
                        return true;
                    }
                }
            }
        }

        commitActiveEdit();
        return super.mouseClicked(event, action);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int[] b = computeBounds();
        this.targetScroll = Math.clamp(this.targetScroll - verticalAmount * 28.0, 0.0, computeMaxScroll(b[4], b[5]));
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (searchFocused) {
            if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN) {
                searchFocused = false;
                return true;
            }
            if (key == InputConstants.KEY_BACKSPACE && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                targetScroll = 0.0;
                return true;
            }
            return true;
        }
        if (editingEntry != null) {
            if (key == InputConstants.KEY_RETURN) {
                commitActiveEdit();
                return true;
            }
            if (key == InputConstants.KEY_ESCAPE) {
                editingEntry = null;
                editBuffer = "";
                return true;
            }
            if (key == InputConstants.KEY_BACKSPACE && !editBuffer.isEmpty()) {
                editBuffer = editBuffer.substring(0, editBuffer.length() - 1);
                return true;
            }
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        String s = event.codepointAsString();
        if (searchFocused) {
            if (searchQuery.length() < 64) {
                searchQuery += s;
                targetScroll = 0.0;
            }
            return true;
        }
        if (editingEntry != null) {
            if (editingEntry.type == ModConfigFileModel.ValueType.INTEGER) {
                if (s.matches("[0-9\\-]")) {
                    editBuffer += s;
                }
            } else if (editingEntry.type == ModConfigFileModel.ValueType.DECIMAL) {
                if (s.matches("[0-9.\\-eE]")) {
                    editBuffer += s;
                }
            } else {
                editBuffer += s;
            }
            return true;
        }
        return super.charTyped(event);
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

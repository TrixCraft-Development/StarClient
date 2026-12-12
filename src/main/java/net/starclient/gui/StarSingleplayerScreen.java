package net.starclient.gui;

import net.starclient.util.GuiCompat;
import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FileUtil;
import net.minecraft.util.Util;
import net.starclient.util.PlatformCompat;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.CreateWorldPrewarmer;
import net.starclient.module.WorldMetadataManager;
import org.jspecify.annotations.NonNull;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Star Client's custom glassmorphic Singleplayer world browser.
 * Preserves all vanilla WorldOpenFlows / Upgrade / Backup safety flows while storing
 * folders, pins, notes, and seed bookmarks separately in config/starclient/world_meta.json.
 */
public class StarSingleplayerScreen extends Screen {

    private enum FilterMode {
        ALL("All"),
        PINNED("★ Pinned"),
        SURVIVAL("Survival"),
        CREATIVE("Creative"),
        HARDCORE("Hardcore");

        final String label;

        FilterMode(String label) {
            this.label = label;
        }
    }

    private enum SortMode {
        LAST_PLAYED("Last Played"),
        NAME_ASC("Name A–Z"),
        DISK_SIZE("Disk Size");

        final String label;

        SortMode(String label) {
            this.label = label;
        }

        SortMode next() {
            SortMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    private enum ModalMode {
        NONE,
        CREATE_FOLDER,
        RENAME_FOLDER,
        WORLD_DETAILS
    }

    private record BrowserRow(
            boolean isFolderHeader,
            WorldMetadataManager.FolderEntry folder,
            LevelSummary summary,
            boolean indented,
            int folderMemberCount
    ) {}

    private record ButtonRect(String id, int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private static volatile boolean bypassRedirectOnce = false;
    private static Screen rememberedLastScreen = null;
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

    private final Screen lastScreen;
    private final AccountSwitcherOverlay accountSwitcher = new AccountSwitcherOverlay();
    private final Map<String, FaviconEntry> faviconCache = new HashMap<>();

    private List<LevelSummary> loadedWorlds = new ArrayList<>();
    private boolean loadingWorlds = true;
    private EditBox searchBox;
    private String lastSearchQuery = "";
    private FilterMode filterMode = FilterMode.ALL;
    private SortMode sortMode = SortMode.LAST_PLAYED;

    private LevelSummary selectedWorld;
    private long lastClickMs = 0L;
    private String lastClickedLevelId = "";

    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;

    // Drag world onto folder header
    private String dragLevelId = null;
    private double dragStartY = 0.0;
    private boolean draggingActive = false;

    // Feedback toast pill
    private String statusToast = "";
    private long statusToastUntilMs = 0L;

    // Inline modal state
    private ModalMode modalMode = ModalMode.NONE;
    private EditBox modalInput;
    private String modalTargetFolderId = "";
    private String modalWorldLevelId = "";
    private String modalWorldName = "";
    private String modalSelectedFolderId = "";

    private final List<BrowserRow> renderedRows = new ArrayList<>();
    private final List<ButtonRect> clickableRegions = new ArrayList<>();

    public StarSingleplayerScreen(Screen lastScreen) {
        super(Component.literal("Singleplayer"));
        this.lastScreen = lastScreen != null ? lastScreen : new TitleScreen();
        rememberedLastScreen = this.lastScreen;
    }

    public static void rememberLastScreen(Screen screen) {
        if (screen != null) {
            rememberedLastScreen = screen;
        }
    }

    public static boolean consumeBypassRedirectOnce() {
        boolean v = bypassRedirectOnce;
        bypassRedirectOnce = false;
        return v;
    }

    public static void openVanillaSingleplayer(Screen lastScreen) {
        bypassRedirectOnce = true;
        Screen parent = lastScreen != null ? lastScreen : new TitleScreen();
        Minecraft.getInstance().gui.setScreen(new SelectWorldScreen(parent));
    }

    public static void openFromVanilla(Screen vanillaScreen) {
        Screen parent = rememberedLastScreen != null ? rememberedLastScreen : new TitleScreen();
        Minecraft.getInstance().gui.setScreen(new StarSingleplayerScreen(parent));
    }

    @Override
    protected void init() {
        super.init();
        WorldMetadataManager.ensureLoaded();
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        CreateWorldPrewarmer.startPrewarmIfNeeded(client);

        String prevSearch = this.searchBox != null ? this.searchBox.getValue() : this.lastSearchQuery;
        PanelBounds pb = computePanelBounds();
        int searchY = pb.y + 38;
        int searchW = Math.max(120, Math.min(200, pb.w - 430));
        this.searchBox = new EditBox(this.font, pb.x + 18, searchY + 4, searchW, 12, Component.literal(""));
        this.searchBox.setMaxLength(80);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(0xFFF8FAFC);
        this.searchBox.setHint(Component.literal("Search worlds, notes..."));
        this.searchBox.setValue(prevSearch);
        addWidget(this.searchBox);

        reloadWorlds();

        if (this.modalMode != ModalMode.NONE) {
            initModalWidget();
        }
    }

    private void reloadWorlds() {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        this.loadingWorlds = true;
        try {
            LevelStorageSource source = client.getLevelSource();
            var candidates = source.findLevelCandidates();
            source.loadLevelSummaries(candidates).thenAcceptAsync(list -> {
                this.loadedWorlds = list != null ? new ArrayList<>(list) : new ArrayList<>();
                this.loadingWorlds = false;
                if (this.selectedWorld != null) {
                    String selId = this.selectedWorld.getLevelId();
                    this.selectedWorld = this.loadedWorlds.stream()
                            .filter(w -> w.getLevelId().equals(selId))
                            .findFirst()
                            .orElse(null);
                }
                for (LevelSummary s : this.loadedWorlds) {
                    WorldMetadataManager.requestInspect(source.getLevelPath(s.getLevelId()), s.getLevelId(), s.getLastPlayed());
                }
            }, client);
        } catch (Exception e) {
            this.loadingWorlds = false;
            showToast("Failed to load worlds: " + e.getMessage());
        }
    }

    private void initModalWidget() {
        PanelBounds pb = computePanelBounds();
        int mw = 320;
        int mh = this.modalMode == ModalMode.WORLD_DETAILS ? 150 : 112;
        int mx = pb.x + (pb.w - mw) / 2;
        int my = pb.y + (pb.h - mh) / 2;

        String prev = this.modalInput != null ? this.modalInput.getValue() : "";
        this.modalInput = new EditBox(this.font, mx + 18, my + 44, mw - 36, 12, Component.literal(""));
        this.modalInput.setMaxLength(96);
        this.modalInput.setBordered(false);
        this.modalInput.setTextColor(0xFFF8FAFC);
        this.modalInput.setHint(Component.literal(
                this.modalMode == ModalMode.WORLD_DETAILS ? "Optional world note..." : "Folder name..."));
        this.modalInput.setValue(prev);
        addWidget(this.modalInput);
    }

    @Override
    public void removed() {
        closeFavicons();
        WorldMetadataManager.saveSync();
        super.removed();
    }

    private void closeFavicons() {
        for (FaviconEntry entry : this.faviconCache.values()) {
            entry.texture.close();
        }
        this.faviconCache.clear();
    }

    @Override
    public void onClose() {
        WorldMetadataManager.saveSync();
        Minecraft.getInstance().gui.setScreen(this.lastScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private PanelBounds computePanelBounds() {
        int pw = Math.min(820, this.width - 32);
        int topMargin = 34;
        int bottomMargin = 14;
        int ph = Math.max(250, this.height - topMargin - bottomMargin);
        int px = (this.width - pw) / 2;
        return new PanelBounds(px, topMargin, pw, ph);
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    //?}
        //? if >=26.4 {
        /*
        super.extractRenderState(graphics);
        */
        //?} else {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        //?}
        graphics.fill(0, 0, this.width, this.height, 0x88040814);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bg = 0xEE000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        PanelBounds pb = computePanelBounds();
        this.clickableRegions.clear();

        // Glass Frame
        GuiRenderUtils.drawDropShadow(graphics, pb.x, pb.y, pb.w, pb.h, 10, 10, 145);
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, pb.h, 10, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, pb.x, pb.y, pb.w, pb.h, 10, border);

        // Header Bar
        int headerH = 32;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, headerH, 10, surface);
        graphics.fill(pb.x, pb.y + headerH - 1, pb.x + pb.w, pb.y + headerH, border);

        GuiRenderUtils.drawText(graphics, this.font, "✦ Singleplayer", pb.x + 14, pb.y + 11, accent, true);
        String countText = this.loadedWorlds.size() + (this.loadedWorlds.size() == 1 ? " world" : " worlds");
        int titleRight = pb.x + 14 + this.font.width("✦ Singleplayer") + 10;
        GuiRenderUtils.fillRoundedRect(graphics, titleRight, pb.y + 8, this.font.width(countText) + 12, 16, 4, 0x331E293B);
        GuiRenderUtils.drawText(graphics, this.font, countText, titleRight + 6, pb.y + 12, 0xFF94A3B8, false);

        // Header Right Buttons: [⚡ Quick Test], [+ Folder], [⟳ Refresh], [Vanilla View]
        int btnY = pb.y + 7;
        int btnH = 18;
        int vanillaW = 78;
        int refreshW = 62;
        int folderW = 60;
        int quickW = 78;
        int bx = pb.x + pb.w - 12 - vanillaW;
        drawChipButton(graphics, "btn_vanilla", "Vanilla View", bx, btnY, vanillaW, btnH, bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        bx -= (refreshW + 6);
        drawChipButton(graphics, "btn_refresh", "⟳ Refresh", bx, btnY, refreshW, btnH, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        bx -= (folderW + 6);
        drawChipButton(graphics, "btn_add_folder", "+ Folder", bx, btnY, folderW, btnH, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        bx -= (quickW + 6);
        drawChipButton(graphics, "btn_quick_test", "⚡ Quick Test", bx, btnY, quickW, btnH, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);

        // Search, Filters & Sort Row
        int searchRowY = pb.y + 38;
        int searchW = Math.max(120, Math.min(200, pb.w - 430));
        GuiRenderUtils.fillRoundedRect(graphics, pb.x + 12, searchRowY, searchW + 12, 20, 5, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, pb.x + 12, searchRowY, searchW + 12, 20, 5,
                this.searchBox != null && this.searchBox.isFocused() ? accent : border);
        if (this.searchBox != null) {
            this.searchBox.setX(pb.x + 18);
            this.searchBox.setY(searchRowY + 6);
            this.searchBox.setWidth(searchW);
            GuiCompat.extractWidget(this.searchBox, graphics, mouseX, mouseY, delta);
        }

        int chipX = pb.x + 12 + searchW + 18;
        String sortLabel = "↕ " + this.sortMode.label;
        int sortW = this.font.width(sortLabel) + 14;
        int sortX = pb.x + pb.w - 12 - sortW;

        for (FilterMode mode : FilterMode.values()) {
            int cw = this.font.width(mode.label) + 12;
            if (chipX + cw + 6 > sortX) break;
            boolean active = this.filterMode == mode;
            drawChipButton(graphics, "filter_" + mode.name(), mode.label, chipX, searchRowY + 1, cw, 18,
                    active ? accentDark : bgDark,
                    active ? accent : surfaceHover,
                    active ? accent : border,
                    active ? 0xFFFFFFFF : 0xFFCBD5E1,
                    mouseX, mouseY);
            chipX += cw + 4;
        }
        drawChipButton(graphics, "btn_sort", sortLabel, sortX, searchRowY + 1, sortW, 18,
                bgDark, surfaceHover, border, 0xFF7DD3FC, mouseX, mouseY);

        int listTop = searchRowY + 26;

        // Last Played Quick-Continue Banner
        LevelSummary lastPlayedWorld = findMostRecentPlayableWorld();
        if (lastPlayedWorld != null) {
            int lpH = 24;
            int lpX = pb.x + 12;
            int lpW = pb.w - 24;
            GuiRenderUtils.fillRoundedRect(graphics, lpX, listTop, lpW, lpH, 5, surface);
            GuiRenderUtils.drawRoundedOutline(graphics, lpX, listTop, lpW, lpH, 5, (0x55 << 24) | (accent & 0x00FFFFFF));
            String modeTag = formatModeShort(lastPlayedWorld);
            String lpLabel = "⏱ Last Played: " + lastPlayedWorld.getLevelName() + "  •  " + modeTag;
            GuiRenderUtils.drawText(graphics, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, lpLabel, lpW - 110),
                    lpX + 10, listTop + 8, 0xFFE2E8F0, false);
            drawChipButton(graphics, "btn_quick_continue", "▶ Continue", lpX + lpW - 86 - 6, listTop + 3, 86, 18,
                    accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);
            listTop += lpH + 6;
        }

        // Bottom Action Dock
        int dockH = 34;
        int dockY = pb.y + pb.h - dockH;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, dockY, pb.w, dockH, 10, surface);
        graphics.fill(pb.x, dockY, pb.x + pb.w, dockY + 1, border);
        renderBottomDock(graphics, pb.x, dockY, pb.w, dockH, accent, accentDark, bgDark, surfaceHover, border, mouseX, mouseY);

        // World List Viewport
        int listBottom = dockY - 6;
        int listH = Math.max(40, listBottom - listTop);
        int listX = pb.x + 12;
        int listW = pb.w - 24;

        rebuildRows();
        int contentHeight = computeTotalRowsHeight();
        this.maxScroll = Math.max(0.0, contentHeight - listH);
        this.scrollOffset = Math.clamp(this.scrollOffset, 0.0, this.maxScroll);

        graphics.enableScissor(listX, listTop, listX + listW, listBottom);
        String hoveredTooltip = null;
        int ry = (int) Math.round(listTop - this.scrollOffset);

        for (BrowserRow row : this.renderedRows) {
            int rh = row.isFolderHeader() ? 24 : 50;
            if (ry + rh >= listTop && ry <= listBottom) {
                if (row.isFolderHeader()) {
                    renderFolderRow(graphics, row, listX, ry, listW - (this.maxScroll > 0 ? 8 : 0), accent, surface, surfaceHover, border, mouseX, mouseY);
                } else {
                    String tip = renderWorldRow(graphics, row, listX, ry, listW - (this.maxScroll > 0 ? 8 : 0),
                            accent, accentDark, bgDark, surface, surfaceHover, border, mouseX, mouseY);
                    if (tip != null && this.modalMode == ModalMode.NONE) {
                        hoveredTooltip = tip;
                    }
                }
            }
            ry += rh + 4;
        }

        if (this.renderedRows.isEmpty()) {
            String emptyMsg = this.loadingWorlds
                    ? "Scanning saves folder..."
                    : (this.loadedWorlds.isEmpty()
                    ? "No worlds yet. Click '+ Create New World' or '⚡ Quick Test'!"
                    : "No worlds match your current search or filter.");
            GuiRenderUtils.drawCenteredText(graphics, this.font, emptyMsg, listX + listW / 2, listTop + listH / 2 - 4, 0xFF94A3B8);
        }
        graphics.disableScissor();

        // Scrollbar
        if (this.maxScroll > 0.0) {
            int sbX = listX + listW - 4;
            graphics.fill(sbX, listTop, sbX + 3, listBottom, 0x22FFFFFF);
            int thumbH = Math.max(18, (int) Math.round((listH / (double) contentHeight) * listH));
            int thumbY = listTop + (int) Math.round((this.scrollOffset / this.maxScroll) * (listH - thumbH));
            GuiRenderUtils.fillRoundedRect(graphics, sbX, thumbY, 3, thumbH, 1, accent);
        }

        // Top-right Account Switcher
        this.accountSwitcher.render(graphics, mouseX, mouseY);

        // Feedback Toast Pill
        if (!this.statusToast.isEmpty() && System.currentTimeMillis() < this.statusToastUntilMs) {
            int tw = this.font.width(this.statusToast) + 18;
            int tx = (this.width - tw) / 2;
            int ty = pb.y - 24;
            GuiRenderUtils.fillRoundedRect(graphics, tx, ty, tw, 18, 5, 0xEE0F172A);
            GuiRenderUtils.drawRoundedOutline(graphics, tx, ty, tw, 18, 5, accent);
            GuiRenderUtils.drawCenteredText(graphics, this.font, this.statusToast, tx + tw / 2, ty + 5, 0xFFF8FAFC);
        }

        if (hoveredTooltip != null) {
            int tw = this.font.width(hoveredTooltip) + 14;
            int tx = Math.min(mouseX + 10, this.width - tw - 8);
            int ty = Math.max(8, mouseY - 22);
            GuiRenderUtils.fillRoundedRect(graphics, tx, ty, tw, 18, 4, 0xF00B1220);
            GuiRenderUtils.drawRoundedOutline(graphics, tx, ty, tw, 18, 4, accent);
            GuiRenderUtils.drawText(graphics, this.font, hoveredTooltip, tx + 7, ty + 5, 0xFFF8FAFC, false);
        }

        if (this.modalMode != ModalMode.NONE) {
            renderModal(graphics, pb, accent, accentDark, bg, bgDark, surface, surfaceHover, border, mouseX, mouseY, delta);
        }
    }

    private void renderFolderRow(
            GuiGraphicsExtractor graphics, BrowserRow row,
            int x, int y, int w, int accent, int surface, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        WorldMetadataManager.FolderEntry folder = row.folder();
        boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + 24;
        boolean dropHighlight = this.draggingActive && hov;
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, 24, 5, hov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, 24, 5,
                dropHighlight ? accent : ((0x50 << 24) | (folder.colorRgb & 0x00FFFFFF)));

        String arrow = folder.collapsed ? "▶" : "▼";
        GuiRenderUtils.drawText(graphics, this.font, arrow + "  " + folder.name + "  (" + row.folderMemberCount() + ")",
                x + 10, y + 8, dropHighlight ? accent : 0xFFE2E8F0, true);

        if (hov) {
            int delW = 36;
            int renW = 48;
            int delX = x + w - delW - 6;
            int renX = delX - renW - 4;
            drawChipButton(graphics, "f_del_" + folder.id, "Del", delX, y + 4, delW, 16, 0x331E293B, 0x55EF4444, 0x44F87171, 0xFFFCA5A5, mouseX, mouseY);
            drawChipButton(graphics, "f_ren_" + folder.id, "Rename", renX, y + 4, renW, 16, 0x331E293B, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        }
    }

    private String renderWorldRow(
            GuiGraphicsExtractor graphics, BrowserRow row,
            int x, int y, int w,
            int accent, int accentDark, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        LevelSummary summary = row.summary();
        String id = summary.getLevelId();
        int rowX = row.indented() ? (x + 12) : x;
        int rowW = row.indented() ? (w - 12) : w;
        int rowH = 50;

        boolean isSelected = this.selectedWorld != null && this.selectedWorld.getLevelId().equals(id);
        boolean hov = mouseX >= rowX && mouseX <= rowX + rowW && mouseY >= y && mouseY <= y + rowH;

        int cardBg = isSelected ? ((0x28 << 24) | (accent & 0x00FFFFFF)) : (hov ? surfaceHover : surface);
        int cardBorder = isSelected ? accent : border;
        GuiRenderUtils.fillRoundedRect(graphics, rowX, y, rowW, rowH, 6, cardBg);
        GuiRenderUtils.drawRoundedOutline(graphics, rowX, y, rowW, rowH, 6, cardBorder);

        // Drag grip
        GuiRenderUtils.drawText(graphics, this.font, "⋮⋮", rowX + 6, y + 21, hov ? 0xFFCBD5E1 : 0xFF64748B, false);

        // World Icon (36x36)
        int iconX = rowX + 16;
        int iconY = y + 7;
        drawWorldIcon(graphics, summary, iconX, iconY, 36, bgDark, border, accent);

        WorldMetadataManager.WorldMeta meta = WorldMetadataManager.getMeta(id);
        boolean pinned = meta != null && meta.pinned;
        String note = meta != null && meta.note != null ? meta.note : "";
        WorldMetadataManager.WorldInspectResult inspect = WorldMetadataManager.getCachedInspect(id, summary.getLastPlayed());

        // Right-side Quick Icons: [★] [📋] [💾] [📁] [✎]
        int rightEdge = rowX + rowW - 8;
        int bx = rightEdge - 18;
        drawChipButton(graphics, "w_details_" + id, "✎", bx, y + 6, 18, 16, bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        bx -= 21;
        drawChipButton(graphics, "w_open_" + id, "📁", bx, y + 6, 18, 16, bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        bx -= 21;
        drawChipButton(graphics, "w_backup_" + id, "💾", bx, y + 6, 18, 16, bgDark, surfaceHover, border, 0xFF7DD3FC, mouseX, mouseY);
        bx -= 21;
        boolean hasSeed = inspect != null && inspect.hasSeed;
        drawChipButton(graphics, "w_seed_" + id, "📋", bx, y + 6, 18, 16,
                bgDark, hasSeed ? surfaceHover : bgDark, border, hasSeed ? 0xFF34D399 : 0xFF64748B, mouseX, mouseY);
        bx -= 21;
        drawChipButton(graphics, "w_pin_" + id, pinned ? "★" : "☆", bx, y + 6, 18, 16,
                pinned ? 0x33FACC15 : bgDark, surfaceHover, pinned ? 0xFFFACC15 : border,
                pinned ? 0xFFFACC15 : 0xFF94A3B8, mouseX, mouseY);

        // Disk size & last played (bottom right)
        String sizeStr = inspect != null ? inspect.formattedSize : "...";
        String dateStr = summary.getLastPlayed() > 0L ? DATE_FMT.format(new Date(summary.getLastPlayed())) : "Never played";
        String rightMeta = sizeStr + "  •  " + dateStr;
        int rmW = this.font.width(rightMeta);
        GuiRenderUtils.drawText(graphics, this.font, rightMeta, rightEdge - rmW, y + 32, 0xFF94A3B8, false);

        // Main Text Block
        int textX = iconX + 44;
        int rightBoundary = bx - 8;
        int maxTitleW = Math.max(80, rightBoundary - textX - 90);

        String worldName = summary.getLevelName();
        GuiRenderUtils.drawText(graphics, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, worldName, maxTitleW),
                textX, y + 7, summary.isLocked() ? 0xFFF87171 : 0xFFF8FAFC, true);

        int afterNameX = textX + Math.min(maxTitleW, this.font.width(worldName)) + 8;

        // Mode & Version Badges on Line 1
        String modeStr = formatModeShort(summary);
        int modeW = this.font.width(modeStr) + 8;
        int modeCol = summary.isHardcore() ? 0xFFF87171 : (summary.getGameMode() == GameType.CREATIVE ? 0xFF38BDF8 : 0xFF34D399);
        if (afterNameX + modeW < rightBoundary) {
            GuiRenderUtils.fillRoundedRect(graphics, afterNameX, y + 5, modeW, 12, 3, (0x2A << 24) | (modeCol & 0x00FFFFFF));
            GuiRenderUtils.drawText(graphics, this.font, modeStr, afterNameX + 4, y + 7, modeCol, false);
            afterNameX += modeW + 4;
        }

        String verStr = summary.getWorldVersionName().getString();
        if (!verStr.isBlank()) {
            boolean warnVer = summary.shouldBackup() || !summary.isCompatible();
            int vw = this.font.width(verStr) + 8;
            if (afterNameX + vw < rightBoundary) {
                int vCol = warnVer ? 0xFFFB923C : 0xFF94A3B8;
                GuiRenderUtils.fillRoundedRect(graphics, afterNameX, y + 5, vw, 12, 3, warnVer ? 0x33FB923C : 0x221E293B);
                GuiRenderUtils.drawText(graphics, this.font, verStr, afterNameX + 4, y + 7, vCol, false);
            }
        }

        // Line 2: Folder ID + Cheats/Locked + Seed preview
        List<String> infoBits = new ArrayList<>();
        infoBits.add(id);
        if (summary.hasCommands()) infoBits.add("Commands");
        if (summary.isLocked()) infoBits.add("Locked");
        if (hasSeed) infoBits.add("Seed: " + inspect.seedText);
        String line2 = String.join("  •  ", infoBits);
        GuiRenderUtils.drawText(graphics, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, line2, Math.max(80, rightEdge - rmW - textX - 10)),
                textX, y + 20, 0xFF94A3B8, false);

        // Line 3: Note or status info
        if (!note.isBlank()) {
            GuiRenderUtils.drawText(graphics, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, "📝 " + note, Math.max(80, rightEdge - rmW - textX - 10)),
                    textX, y + 33, 0xFF7DD3FC, false);
        }

        if (hov) {
            if (isHoverRegion(mouseX, mouseY, rightEdge - 18, y + 6, 18, 16)) return "Edit Note & Folder";
            if (isHoverRegion(mouseX, mouseY, rightEdge - 39, y + 6, 18, 16)) return "Open World Folder";
            if (isHoverRegion(mouseX, mouseY, rightEdge - 60, y + 6, 18, 16)) return "Create .zip Backup";
            if (isHoverRegion(mouseX, mouseY, rightEdge - 81, y + 6, 18, 16)) return hasSeed ? ("Copy Seed (" + inspect.seedText + ")") : "Inspecting seed...";
            if (isHoverRegion(mouseX, mouseY, rightEdge - 102, y + 6, 18, 16)) return pinned ? "Unpin World" : "Pin World";
        }
        return null;
    }

    private void drawWorldIcon(
            GuiGraphicsExtractor graphics, LevelSummary summary,
            int x, int y, int size, int bgDark, int border, int accent
    ) {
        String id = summary.getLevelId();
        Path iconPath = summary.getIcon();
        FaviconEntry entry = this.faviconCache.get(id);
        if (entry == null) {
            Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
            entry = new FaviconEntry(FaviconTexture.forWorld(client.getTextureManager(), id));
            this.faviconCache.put(id, entry);
        }
        if (!entry.checkedDisk) {
            entry.checkedDisk = true;
            if (iconPath != null && Files.isRegularFile(iconPath)) {
                try (InputStream in = Files.newInputStream(iconPath)) {
                    entry.texture.upload(NativeImage.read(in));
                    entry.hasImage = true;
                } catch (Throwable ignored) {
                    entry.texture.clear();
                    entry.hasImage = false;
                }
            }
        }
        if (entry.hasImage) {
            graphics.blit(entry.texture.textureLocation(), x, y, x + size, y + size, 0.0F, 1.0F, 0.0F, 1.0F);
            GuiRenderUtils.drawRoundedOutline(graphics, x, y, size, size, 3, border);
        } else {
            GuiRenderUtils.fillRoundedRect(graphics, x, y, size, size, 5, bgDark);
            GuiRenderUtils.drawRoundedOutline(graphics, x, y, size, size, 5, border);
            String name = summary.getLevelName();
            String initial = (name != null && !name.isBlank()) ? name.substring(0, 1).toUpperCase(Locale.ROOT) : "W";
            GuiRenderUtils.drawCenteredText(graphics, this.font, initial, x + size / 2, y + size / 2 - 4, accent);
        }
    }

    private void renderBottomDock(
            GuiGraphicsExtractor graphics, int x, int y, int w, int h,
            int accent, int accentDark, int bgDark, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        boolean canPlay = this.selectedWorld != null && this.selectedWorld.primaryActionActive();
        boolean canEdit = this.selectedWorld != null && this.selectedWorld.canEdit();
        boolean canRecreate = this.selectedWorld != null && this.selectedWorld.canRecreate();
        boolean canDelete = this.selectedWorld != null && this.selectedWorld.canDelete();

        int by = y + 8;
        int bh = 18;
        int cx = x + 12;

        drawChipButton(graphics, "dock_play", "▶ Play Selected", cx, by, 92, bh,
                canPlay ? accentDark : bgDark, canPlay ? accent : bgDark,
                canPlay ? accent : border, canPlay ? 0xFFFFFFFF : 0xFF64748B, mouseX, mouseY);
        cx += 98;
        drawChipButton(graphics, "dock_create", "+ Create New World", cx, by, 108, bh, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        cx += 114;
        drawChipButton(graphics, "dock_edit", "Edit", cx, by, 44, bh, bgDark, canEdit ? surfaceHover : bgDark, border,
                canEdit ? 0xFFE2E8F0 : 0xFF64748B, mouseX, mouseY);
        cx += 50;
        drawChipButton(graphics, "dock_recreate", "Recreate", cx, by, 60, bh, bgDark, canRecreate ? surfaceHover : bgDark, border,
                canRecreate ? 0xFFE2E8F0 : 0xFF64748B, mouseX, mouseY);
        cx += 66;
        drawChipButton(graphics, "dock_delete", "Delete", cx, by, 52, bh, bgDark, canDelete ? 0x44EF4444 : bgDark,
                canDelete ? 0x66F87171 : border, canDelete ? 0xFFFCA5A5 : 0xFF64748B, mouseX, mouseY);

        drawChipButton(graphics, "dock_back", "Back", x + w - 68, by, 56, bh, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
    }

    private void renderModal(
            GuiGraphicsExtractor graphics, PanelBounds pb,
            int accent, int accentDark, int bg, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY, float delta
    ) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int mw = 320;
        int mh = this.modalMode == ModalMode.WORLD_DETAILS ? 150 : 112;
        int mx = pb.x + (pb.w - mw) / 2;
        int my = pb.y + (pb.h - mh) / 2;

        GuiRenderUtils.drawDropShadow(graphics, mx, my, mw, mh, 8, 8, 160);
        GuiRenderUtils.fillRoundedRect(graphics, mx, my, mw, mh, 8, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, mx, my, mw, mh, 8, accent);

        String title = switch (this.modalMode) {
            case CREATE_FOLDER -> "Create World Folder";
            case RENAME_FOLDER -> "Rename Folder";
            case WORLD_DETAILS -> "World Details (" + GuiRenderUtils.truncateWithEllipsis(this.font, this.modalWorldName, 170) + ")";
            default -> "";
        };
        GuiRenderUtils.drawText(graphics, this.font, title, mx + 14, my + 12, accent, true);

        String label = this.modalMode == ModalMode.WORLD_DETAILS ? "Custom Note:" : "Folder Name:";
        GuiRenderUtils.drawText(graphics, this.font, label, mx + 14, my + 29, 0xFFCBD5E1, false);
        GuiRenderUtils.fillRoundedRect(graphics, mx + 14, my + 39, mw - 28, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, mx + 14, my + 39, mw - 28, 20, 4,
                this.modalInput != null && this.modalInput.isFocused() ? accent : border);
        if (this.modalInput != null) {
            this.modalInput.setX(mx + 18);
            this.modalInput.setY(my + 45);
            this.modalInput.setWidth(mw - 36);
            GuiCompat.extractWidget(this.modalInput, graphics, mouseX, mouseY, delta);
        }

        if (this.modalMode == ModalMode.WORLD_DETAILS) {
            GuiRenderUtils.drawText(graphics, this.font, "Folder:", mx + 14, my + 69, 0xFFCBD5E1, false);
            int fx = mx + 14;
            int fy = my + 81;
            boolean noneSel = this.modalSelectedFolderId == null || this.modalSelectedFolderId.isEmpty();
            drawChipButton(graphics, "modal_folder_none", "Ungrouped", fx, fy, 64, 18,
                    noneSel ? accentDark : bgDark, noneSel ? accent : surfaceHover, noneSel ? accent : border,
                    noneSel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            fx += 68;
            for (WorldMetadataManager.FolderEntry f : WorldMetadataManager.getFolders()) {
                int fw = Math.min(82, this.font.width(f.name) + 14);
                if (fx + fw > mx + mw - 14) break;
                boolean sel = f.id.equals(this.modalSelectedFolderId);
                drawChipButton(graphics, "modal_folder_" + f.id,
                        GuiRenderUtils.truncateWithEllipsis(this.font, f.name, fw - 10),
                        fx, fy, fw, 18,
                        sel ? accentDark : bgDark, sel ? accent : surfaceHover, sel ? accent : border,
                        sel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
                fx += fw + 4;
            }
        }

        int btnY = my + mh - 28;
        drawChipButton(graphics, "modal_cancel", "Cancel", mx + mw - 144, btnY, 62, 18, bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        drawChipButton(graphics, "modal_save", "Save", mx + mw - 76, btnY, 62, 18, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);
    }

    private void drawChipButton(
            GuiGraphicsExtractor graphics, String id, String label,
            int x, int y, int w, int h,
            int fill, int hoverFill, int border, int textCol,
            int mouseX, int mouseY
    ) {
        boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, h, 4, hov ? hoverFill : fill);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, h, 4, border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, label, x + w / 2, y + (h - this.font.lineHeight) / 2 + 1, textCol);
        this.clickableRegions.add(new ButtonRect(id, x, y, w, h));
    }

    private void rebuildRows() {
        this.renderedRows.clear();
        String query = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        this.lastSearchQuery = query;

        List<LevelSummary> filtered = new ArrayList<>();
        for (LevelSummary s : this.loadedWorlds) {
            if (matchesSearchAndFilter(s, query)) {
                filtered.add(s);
            }
        }
        filtered.sort(buildSortComparator());

        List<WorldMetadataManager.FolderEntry> folders = WorldMetadataManager.getFolders();
        Map<String, List<LevelSummary>> folderMembers = new HashMap<>();
        for (WorldMetadataManager.FolderEntry f : folders) {
            folderMembers.put(f.id, new ArrayList<>());
        }
        List<LevelSummary> ungrouped = new ArrayList<>();

        for (LevelSummary s : filtered) {
            WorldMetadataManager.WorldMeta meta = WorldMetadataManager.getMeta(s.getLevelId());
            String fid = meta != null ? meta.folderId : "";
            if (!fid.isEmpty() && folderMembers.containsKey(fid)) {
                folderMembers.get(fid).add(s);
            } else {
                ungrouped.add(s);
            }
        }

        for (WorldMetadataManager.FolderEntry folder : folders) {
            List<LevelSummary> members = folderMembers.get(folder.id);
            if (members.isEmpty() && (!query.isEmpty() || this.filterMode != FilterMode.ALL)) {
                continue;
            }
            this.renderedRows.add(new BrowserRow(true, folder, null, false, members.size()));
            if (!folder.collapsed || !query.isEmpty() || this.filterMode != FilterMode.ALL) {
                for (LevelSummary s : members) {
                    this.renderedRows.add(new BrowserRow(false, folder, s, true, 0));
                }
            }
        }

        for (LevelSummary s : ungrouped) {
            if (WorldMetadataManager.isPinned(s.getLevelId())) {
                this.renderedRows.add(new BrowserRow(false, null, s, false, 0));
            }
        }
        for (LevelSummary s : ungrouped) {
            if (!WorldMetadataManager.isPinned(s.getLevelId())) {
                this.renderedRows.add(new BrowserRow(false, null, s, false, 0));
            }
        }
    }

    private Comparator<LevelSummary> buildSortComparator() {
        return switch (this.sortMode) {
            case NAME_ASC -> Comparator.comparing(LevelSummary::getLevelName, String.CASE_INSENSITIVE_ORDER);
            case DISK_SIZE -> (a, b) -> {
                var ia = WorldMetadataManager.getCachedInspect(a.getLevelId(), a.getLastPlayed());
                var ib = WorldMetadataManager.getCachedInspect(b.getLevelId(), b.getLastPlayed());
                long ba = ia != null ? ia.diskBytes : 0L;
                long bb = ib != null ? ib.diskBytes : 0L;
                int cmp = Long.compare(bb, ba);
                return cmp != 0 ? cmp : Long.compare(b.getLastPlayed(), a.getLastPlayed());
            };
            default -> (a, b) -> Long.compare(b.getLastPlayed(), a.getLastPlayed());
        };
    }

    private boolean matchesSearchAndFilter(LevelSummary s, String query) {
        WorldMetadataManager.WorldMeta meta = WorldMetadataManager.getMeta(s.getLevelId());
        if (this.filterMode == FilterMode.PINNED && (meta == null || !meta.pinned)) {
            return false;
        }
        if (this.filterMode == FilterMode.SURVIVAL && (s.isHardcore() || s.getGameMode() != GameType.SURVIVAL)) {
            return false;
        }
        if (this.filterMode == FilterMode.CREATIVE && s.getGameMode() != GameType.CREATIVE) {
            return false;
        }
        if (this.filterMode == FilterMode.HARDCORE && !s.isHardcore()) {
            return false;
        }
        if (query.isEmpty()) {
            return true;
        }
        if (s.getLevelName().toLowerCase(Locale.ROOT).contains(query)) return true;
        if (s.getLevelId().toLowerCase(Locale.ROOT).contains(query)) return true;
        return meta != null && meta.note != null && meta.note.toLowerCase(Locale.ROOT).contains(query);
    }

    private LevelSummary findMostRecentPlayableWorld() {
        LevelSummary best = null;
        for (LevelSummary s : this.loadedWorlds) {
            if (!s.primaryActionActive()) continue;
            if (best == null || s.getLastPlayed() > best.getLastPlayed()) {
                best = s;
            }
        }
        return best;
    }

    private int computeTotalRowsHeight() {
        int h = 0;
        for (BrowserRow row : this.renderedRows) {
            h += (row.isFolderHeader() ? 24 : 50) + 4;
        }
        return Math.max(0, h - 4);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (this.accountSwitcher.mouseClicked(this, event)) {
            return true;
        }

        double mx = event.x();
        double my = event.y();

        if (this.modalMode != ModalMode.NONE) {
            return handleModalClick(event, mx, my);
        }

        for (int i = this.clickableRegions.size() - 1; i >= 0; i--) {
            ButtonRect btn = this.clickableRegions.get(i);
            if (btn.contains(mx, my)) {
                if (handleButtonClick(btn.id())) {
                    playClick();
                    return true;
                }
            }
        }

        PanelBounds pb = computePanelBounds();
        int listTop = getListTopY(pb);
        int listBottom = pb.y + pb.h - 40;
        if (mx >= pb.x + 12 && mx <= pb.x + pb.w - 12 && my >= listTop && my <= listBottom) {
            BrowserRow hit = findRowAtY(my, listTop);
            if (hit != null) {
                if (hit.isFolderHeader()) {
                    WorldMetadataManager.toggleFolderCollapsed(hit.folder().id);
                    playClick();
                    return true;
                } else {
                    LevelSummary summary = hit.summary();
                    String id = summary.getLevelId();
                    long now = System.currentTimeMillis();
                    boolean isDouble = id.equals(this.lastClickedLevelId) && (now - this.lastClickMs <= 350L);
                    this.selectedWorld = summary;
                    this.lastClickedLevelId = id;
                    this.lastClickMs = now;
                    this.dragLevelId = id;
                    this.dragStartY = my;
                    this.draggingActive = false;
                    if (isDouble && summary.primaryActionActive()) {
                        playWorld(summary);
                    }
                    return true;
                }
            }
        }

        if (this.searchBox != null) {
            this.searchBox.setFocused(this.searchBox.isMouseOver(mx, my));
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dx, double dy) {
        if (this.modalMode == ModalMode.NONE && this.dragLevelId != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (Math.abs(event.y() - this.dragStartY) > 6.0) {
                this.draggingActive = true;
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.draggingActive && this.dragLevelId != null) {
            PanelBounds pb = computePanelBounds();
            int listTop = getListTopY(pb);
            BrowserRow target = findRowAtY(event.y(), listTop);
            if (target != null && target.isFolderHeader()) {
                WorldMetadataManager.setWorldFolder(this.dragLevelId, target.folder().id);
                showToast("Moved world to '" + target.folder().name + "'");
                playClick();
            }
        }
        this.draggingActive = false;
        this.dragLevelId = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.modalMode == ModalMode.NONE) {
            this.scrollOffset = Math.clamp(this.scrollOffset - verticalAmount * 28.0, 0.0, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (this.modalMode != ModalMode.NONE) {
            if (key == InputConstants.KEY_ESCAPE) {
                closeModal();
                return true;
            }
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                saveModal();
                return true;
            }
            return super.keyPressed(event);
        }
        if (key == InputConstants.KEY_F5) {
            reloadWorlds();
            playClick();
            return true;
        }
        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
                && (this.searchBox == null || !this.searchBox.isFocused())
                && this.selectedWorld != null
                && this.selectedWorld.primaryActionActive()) {
            playWorld(this.selectedWorld);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        return super.charTyped(event);
    }

    private boolean handleButtonClick(String id) {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (id.equals("btn_vanilla")) {
            openVanillaSingleplayer(this.lastScreen);
            return true;
        }
        if (id.equals("btn_refresh")) {
            reloadWorlds();
            return true;
        }
        if (id.equals("btn_add_folder")) {
            openFolderModal(ModalMode.CREATE_FOLDER, "", "");
            return true;
        }
        if (id.equals("btn_quick_test")) {
            launchQuickTestWorld(client);
            return true;
        }
        if (id.equals("btn_sort")) {
            this.sortMode = this.sortMode.next();
            return true;
        }
        if (id.equals("btn_quick_continue")) {
            LevelSummary recent = findMostRecentPlayableWorld();
            if (recent != null) playWorld(recent);
            return true;
        }
        if (id.startsWith("filter_")) {
            this.filterMode = FilterMode.valueOf(id.substring("filter_".length()));
            this.scrollOffset = 0.0;
            return true;
        }
        if (id.startsWith("f_ren_")) {
            String fid = id.substring("f_ren_".length());
            var folder = WorldMetadataManager.getFolder(fid);
            if (folder != null) {
                openFolderModal(ModalMode.RENAME_FOLDER, fid, folder.name);
            }
            return true;
        }
        if (id.startsWith("f_del_")) {
            WorldMetadataManager.deleteFolder(id.substring("f_del_".length()));
            return true;
        }
        if (id.startsWith("w_pin_")) {
            WorldMetadataManager.togglePinned(id.substring("w_pin_".length()));
            return true;
        }
        if (id.startsWith("w_seed_")) {
            String lvlId = id.substring("w_seed_".length());
            LevelSummary target = findSummaryById(lvlId);
            if (target != null) {
                var inspect = WorldMetadataManager.getCachedInspect(lvlId, target.getLastPlayed());
                if (inspect != null && inspect.hasSeed) {
                    client.keyboardHandler.setClipboard(inspect.seedText);
                    showToast("Copied seed: " + inspect.seedText);
                } else {
                    showToast("Seed not available yet");
                }
            }
            return true;
        }
        if (id.startsWith("w_open_")) {
            String lvlId = id.substring("w_open_".length());
            PlatformCompat.openPath(client.getLevelSource().getLevelPath(lvlId));
            return true;
        }
        if (id.startsWith("w_backup_")) {
            String lvlId = id.substring("w_backup_".length());
            backupWorld(client, lvlId);
            return true;
        }
        if (id.startsWith("w_details_")) {
            String lvlId = id.substring("w_details_".length());
            LevelSummary target = findSummaryById(lvlId);
            if (target != null) {
                this.selectedWorld = target;
                openDetailsModal(target);
            }
            return true;
        }
        if (id.equals("dock_play") && this.selectedWorld != null && this.selectedWorld.primaryActionActive()) {
            playWorld(this.selectedWorld);
            return true;
        }
        if (id.equals("dock_create")) {
            CreateWorldScreen.openFresh(client, () -> client.gui.setScreen(this));
            return true;
        }
        if (id.equals("dock_edit") && this.selectedWorld != null && this.selectedWorld.canEdit()) {
            openEditWorld(client, this.selectedWorld);
            return true;
        }
        if (id.equals("dock_recreate") && this.selectedWorld != null && this.selectedWorld.canRecreate()) {
            recreateWorld(client, this.selectedWorld);
            return true;
        }
        if (id.equals("dock_delete") && this.selectedWorld != null && this.selectedWorld.canDelete()) {
            LevelSummary toDelete = this.selectedWorld;
            client.gui.setScreen(new ConfirmScreen(confirmed -> {
                if (confirmed) {
                    try (var access = client.getLevelSource().validateAndCreateAccess(toDelete.getLevelId())) {
                        access.deleteLevel();
                        WorldMetadataManager.removeWorldMeta(toDelete.getLevelId());
                        if (this.selectedWorld != null && this.selectedWorld.getLevelId().equals(toDelete.getLevelId())) {
                            this.selectedWorld = null;
                        }
                    } catch (Exception e) {
                        showToast("Delete failed: " + e.getMessage());
                    }
                    reloadWorlds();
                }
                client.gui.setScreen(this);
            }, Component.translatable("selectWorld.deleteQuestion"),
                    Component.translatable("selectWorld.deleteWarning", toDelete.getLevelName()),
                    Component.translatable("selectWorld.deleteButton"),
                    Component.translatable("gui.cancel")));
            return true;
        }
        if (id.equals("dock_back")) {
            onClose();
            return true;
        }
        return false;
    }

    private void launchQuickTestWorld(Minecraft client) {
        try {
            String folder = FileUtil.findAvailableName(client.getLevelSource().getBaseDir(), "Quick Test", "");
            LevelSettings settings = new LevelSettings(
                    "Quick Test",
                    GameType.CREATIVE,
                    new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                    true,
                    WorldDataConfiguration.DEFAULT
            );
            client.createWorldOpenFlows().createFreshLevel(
                    folder,
                    settings,
                    WorldOptions.testWorldWithRandomSeed(),
                    WorldPresets::createTestWorldDimensions,
                    this
            );
        } catch (Exception e) {
            showToast("Quick Test failed: " + e.getMessage());
        }
    }

    private void playWorld(LevelSummary summary) {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        client.createWorldOpenFlows().openWorld(summary.getLevelId(), () -> client.gui.setScreen(this));
    }

    private void openEditWorld(Minecraft client, LevelSummary summary) {
        try {
            LevelStorageSource.LevelStorageAccess access = client.getLevelSource().validateAndCreateAccess(summary.getLevelId());
            client.gui.setScreen(EditWorldScreen.create(client, access, edited -> {
                access.safeClose();
                if (edited) {
                    WorldMetadataManager.invalidateInspect(summary.getLevelId());
                    reloadWorlds();
                }
                client.gui.setScreen(this);
            }));
        } catch (Exception e) {
            showToast("Cannot edit world: " + e.getMessage());
        }
    }

    private void recreateWorld(Minecraft client, LevelSummary summary) {
        try (LevelStorageSource.LevelStorageAccess access = client.getLevelSource().validateAndCreateAccess(summary.getLevelId())) {
            Pair<LevelSettings, WorldCreationContext> pair = client.createWorldOpenFlows().recreateWorldData(access);
            LevelSettings settings = pair.getFirst();
            WorldCreationContext ctx = pair.getSecond();
            Path tempDatapacks = CreateWorldScreen.createTempDataPackDirFromExistingWorld(
                    access.getLevelPath(net.minecraft.world.level.storage.LevelResource.DATAPACK_DIR), client);
            ctx.validate();
            client.gui.setScreen(CreateWorldScreen.createFromExisting(client, () -> client.gui.setScreen(this), settings, ctx, tempDatapacks));
        } catch (Exception e) {
            showToast("Recreate failed: " + e.getMessage());
        }
    }

    private void backupWorld(Minecraft client, String levelId) {
        try {
            LevelStorageSource.LevelStorageAccess access = client.getLevelSource().validateAndCreateAccess(levelId);
            showToast("Backing up '" + levelId + "'...");
            EditWorldScreen.makeBackupAndShowToast(access).whenComplete((ok, err) -> {
                access.safeClose();
                client.execute(() -> showToast(Boolean.TRUE.equals(ok) ? "Backup saved for " + levelId : "Backup failed"));
            });
        } catch (Exception e) {
            showToast("Backup failed: " + e.getMessage());
        }
    }

    private boolean handleModalClick(MouseButtonEvent event, double mx, double my) {
        for (int i = this.clickableRegions.size() - 1; i >= 0; i--) {
            ButtonRect btn = this.clickableRegions.get(i);
            if (btn.contains(mx, my)) {
                String id = btn.id();
                if (id.equals("modal_cancel")) {
                    closeModal();
                    playClick();
                    return true;
                }
                if (id.equals("modal_save")) {
                    saveModal();
                    playClick();
                    return true;
                }
                if (id.equals("modal_folder_none")) {
                    this.modalSelectedFolderId = "";
                    playClick();
                    return true;
                }
                if (id.startsWith("modal_folder_")) {
                    this.modalSelectedFolderId = id.substring("modal_folder_".length());
                    playClick();
                    return true;
                }
            }
        }
        if (this.modalInput != null && this.modalInput.isMouseOver(mx, my)) {
            this.modalInput.setFocused(true);
            this.setFocused(this.modalInput);
            return this.modalInput.mouseClicked(event, false);
        }
        return true;
    }

    private void openFolderModal(ModalMode mode, String folderId, String initialName) {
        this.modalMode = mode;
        this.modalTargetFolderId = folderId;
        initModalWidget();
        if (this.modalInput != null) {
            this.modalInput.setValue(initialName != null ? initialName : "");
            this.modalInput.setFocused(true);
            this.setFocused(this.modalInput);
        }
    }

    private void openDetailsModal(LevelSummary summary) {
        this.modalMode = ModalMode.WORLD_DETAILS;
        this.modalWorldLevelId = summary.getLevelId();
        this.modalWorldName = summary.getLevelName();
        var meta = WorldMetadataManager.getOrCreateMeta(this.modalWorldLevelId);
        this.modalSelectedFolderId = meta.folderId != null ? meta.folderId : "";
        initModalWidget();
        if (this.modalInput != null) {
            this.modalInput.setValue(meta.note != null ? meta.note : "");
            this.modalInput.setFocused(true);
            this.setFocused(this.modalInput);
        }
    }

    private void closeModal() {
        this.modalMode = ModalMode.NONE;
        if (this.modalInput != null) {
            removeWidget(this.modalInput);
            this.modalInput = null;
        }
    }

    private void saveModal() {
        String val = this.modalInput != null ? this.modalInput.getValue().trim() : "";
        if (this.modalMode == ModalMode.CREATE_FOLDER && !val.isEmpty()) {
            int accent = StarClient.getInstance().getClientSettings().getMenuAccentColor();
            WorldMetadataManager.createFolder(val, accent);
        } else if (this.modalMode == ModalMode.RENAME_FOLDER && !val.isEmpty()) {
            WorldMetadataManager.renameFolder(this.modalTargetFolderId, val);
        } else if (this.modalMode == ModalMode.WORLD_DETAILS && !this.modalWorldLevelId.isBlank()) {
            WorldMetadataManager.setWorldNote(this.modalWorldLevelId, val);
            WorldMetadataManager.setWorldFolder(this.modalWorldLevelId, this.modalSelectedFolderId);
        }
        closeModal();
    }

    private LevelSummary findSummaryById(String levelId) {
        for (LevelSummary s : this.loadedWorlds) {
            if (s.getLevelId().equals(levelId)) {
                return s;
            }
        }
        return null;
    }

    private int getListTopY(PanelBounds pb) {
        int top = pb.y + 38 + 26;
        if (findMostRecentPlayableWorld() != null) {
            top += 30;
        }
        return top;
    }

    private BrowserRow findRowAtY(double mouseY, int listTop) {
        int ry = (int) Math.round(listTop - this.scrollOffset);
        for (BrowserRow row : this.renderedRows) {
            int rh = row.isFolderHeader() ? 24 : 50;
            if (mouseY >= ry && mouseY <= ry + rh) {
                return row;
            }
            ry += rh + 4;
        }
        return null;
    }

    private static String formatModeShort(LevelSummary summary) {
        if (summary.isHardcore()) return "Hardcore";
        return switch (summary.getGameMode()) {
            case SURVIVAL -> "Survival";
            case CREATIVE -> "Creative";
            case ADVENTURE -> "Adventure";
            case SPECTATOR -> "Spectator";
        };
    }

    private static boolean isHoverRegion(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void showToast(String msg) {
        this.statusToast = msg != null ? msg : "";
        this.statusToastUntilMs = System.currentTimeMillis() + 2600L;
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private record PanelBounds(int x, int y, int w, int h) {}

    private static final class FaviconEntry {
        final FaviconTexture texture;
        boolean checkedDisk;
        boolean hasImage;

        FaviconEntry(FaviconTexture texture) {
            this.texture = texture;
        }
    }
}

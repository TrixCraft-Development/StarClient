package net.starclient.gui;

import net.starclient.util.GuiCompat;
import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationGameRulesScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.mixin.CreateWorldScreenInvoker;
import net.starclient.module.WorldMetadataManager;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Star Client's custom glassmorphic Create New World screen backed by vanilla's
 * CreateWorldScreen + WorldCreationUiState for full datapack/experiment/mod compatibility.
 */
public class StarCreateWorldScreen extends Screen {

    private enum Tab {
        GAME("Game"),
        WORLD("World"),
        MORE("More");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private record ButtonRect(String id, int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private static final WeakHashMap<CreateWorldScreen, StarCreateWorldScreen> WRAPPER_CACHE = new WeakHashMap<>();
    private static volatile boolean bypassRedirectOnce = false;

    private final CreateWorldScreen vanilla;
    private final WorldCreationUiState uiState;

    private Tab activeTab = Tab.GAME;
    private EditBox nameBox;
    private EditBox noteBox;
    private EditBox seedBox;

    private String pendingFolderId = "";
    private String pendingNote = "";
    private String statusToast = "";
    private long statusToastUntilMs = 0L;

    private final List<ButtonRect> clickableRegions = new ArrayList<>();

    private StarCreateWorldScreen(CreateWorldScreen vanilla) {
        super(Component.literal("Create New World"));
        this.vanilla = vanilla;
        this.uiState = vanilla.getUiState();
    }

    public static StarCreateWorldScreen wrapOrResume(CreateWorldScreen vanilla) {
        return WRAPPER_CACHE.computeIfAbsent(vanilla, StarCreateWorldScreen::new);
    }

    public static boolean consumeBypassRedirectOnce() {
        boolean v = bypassRedirectOnce;
        bypassRedirectOnce = false;
        return v;
    }

    @Override
    protected void init() {
        super.init();
        WorldMetadataManager.ensureLoaded();

        PanelBounds pb = computePanelBounds();
        int cw = pb.w - 32;

        this.nameBox = new EditBox(this.font, pb.x + 18, pb.y + 124, cw - 8, 12, Component.literal(""));
        this.nameBox.setMaxLength(64);
        this.nameBox.setBordered(false);
        this.nameBox.setTextColor(0xFFF8FAFC);
        this.nameBox.setHint(Component.literal("World name..."));
        this.nameBox.setValue(this.uiState.getName() != null ? this.uiState.getName() : "New World");
        this.nameBox.setResponder(this.uiState::setName);

        this.noteBox = new EditBox(this.font, pb.x + 18, pb.y + 258, cw - 8, 12, Component.literal(""));
        this.noteBox.setMaxLength(96);
        this.noteBox.setBordered(false);
        this.noteBox.setTextColor(0xFFF8FAFC);
        this.noteBox.setHint(Component.literal("Optional Star Client note..."));
        this.noteBox.setValue(this.pendingNote);
        this.noteBox.setResponder(v -> this.pendingNote = v != null ? v : "");

        this.seedBox = new EditBox(this.font, pb.x + 18, pb.y + 132, cw - 140, 12, Component.literal(""));
        this.seedBox.setMaxLength(64);
        this.seedBox.setBordered(false);
        this.seedBox.setTextColor(0xFFF8FAFC);
        this.seedBox.setHint(Component.literal("Leave blank for random seed..."));
        this.seedBox.setValue(this.uiState.getSeed() != null ? this.uiState.getSeed() : "");
        this.seedBox.setResponder(this.uiState::setSeed);

        rebuildTabWidgets();
    }

    private void rebuildTabWidgets() {
        clearWidgets();
        if (this.activeTab == Tab.GAME) {
            addWidget(this.nameBox);
            addWidget(this.noteBox);
            this.nameBox.setFocused(true);
            setFocused(this.nameBox);
        } else if (this.activeTab == Tab.WORLD) {
            addWidget(this.seedBox);
            this.seedBox.setFocused(true);
            setFocused(this.seedBox);
        }
    }

    @Override
    public void onClose() {
        this.vanilla.popScreen();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private PanelBounds computePanelBounds() {
        int pw = Math.min(620, this.width - 32);
        int ph = Math.min(390, Math.max(300, this.height - 40));
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;
        return new PanelBounds(px, py, pw, ph);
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
        graphics.fill(0, 0, this.width, this.height, 0x99040814);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bg = 0xF0000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        PanelBounds pb = computePanelBounds();
        this.clickableRegions.clear();

        // Glass Frame
        GuiRenderUtils.drawDropShadow(graphics, pb.x, pb.y, pb.w, pb.h, 10, 10, 150);
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, pb.h, 10, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, pb.x, pb.y, pb.w, pb.h, 10, border);

        // Header + Tabs + Vanilla View switch
        int headerH = 34;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, headerH, 10, surface);
        graphics.fill(pb.x, pb.y + headerH - 1, pb.x + pb.w, pb.y + headerH, border);
        GuiRenderUtils.drawText(graphics, this.font, "✦ Create New World", pb.x + 14, pb.y + 12, accent, true);

        int tx = pb.x + 150;
        for (Tab t : Tab.values()) {
            boolean act = this.activeTab == t;
            drawChipButton(graphics, "tab_" + t.name(), t.label, tx, pb.y + 8, 58, 18,
                    act ? accentDark : bgDark, act ? accent : surfaceHover, act ? accent : border,
                    act ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            tx += 64;
        }
        drawChipButton(graphics, "btn_vanilla", "Vanilla View", pb.x + pb.w - 90, pb.y + 8, 78, 18,
                bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);

        int contentX = pb.x + 16;
        int contentW = pb.w - 32;
        int contentY = pb.y + 44;

        if (this.activeTab == Tab.GAME) {
            renderGameTab(graphics, contentX, contentY, contentW, accent, accentDark, bgDark, surface, surfaceHover, border, mouseX, mouseY, delta);
        } else if (this.activeTab == Tab.WORLD) {
            renderWorldTab(graphics, contentX, contentY, contentW, accent, accentDark, bgDark, surface, surfaceHover, border, mouseX, mouseY, delta);
        } else {
            renderMoreTab(graphics, contentX, contentY, contentW, accent, accentDark, bgDark, surface, surfaceHover, border, mouseX, mouseY);
        }

        // Footer Action Dock
        int footerH = 36;
        int fy = pb.y + pb.h - footerH;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, fy, pb.w, footerH, 10, surface);
        graphics.fill(pb.x, fy, pb.x + pb.w, fy + 1, border);

        String targetInfo = "Folder: " + this.uiState.getTargetFolder();
        GuiRenderUtils.drawText(graphics, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, targetInfo, pb.w - 240),
                pb.x + 16, fy + 14, 0xFF94A3B8, false);

        drawChipButton(graphics, "btn_cancel", "Cancel", pb.x + pb.w - 196, fy + 8, 72, 20, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        drawChipButton(graphics, "btn_create", "Create New World", pb.x + pb.w - 118, fy + 8, 104, 20, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);

        if (!this.statusToast.isEmpty() && System.currentTimeMillis() < this.statusToastUntilMs) {
            int tw = this.font.width(this.statusToast) + 18;
            int toastX = (this.width - tw) / 2;
            int toastY = pb.y - 24;
            GuiRenderUtils.fillRoundedRect(graphics, toastX, toastY, tw, 18, 5, 0xEE0F172A);
            GuiRenderUtils.drawRoundedOutline(graphics, toastX, toastY, tw, 18, 5, accent);
            GuiRenderUtils.drawCenteredText(graphics, this.font, this.statusToast, toastX + tw / 2, toastY + 5, 0xFFF8FAFC);
        }
    }

    private void renderGameTab(
            GuiGraphicsExtractor graphics, int x, int y, int w,
            int accent, int accentDark, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY, float delta
    ) {
        // Quick-Start Preset Cards
        GuiRenderUtils.drawText(graphics, this.font, "Quick-Start Templates", x, y, 0xFF94A3B8, false);
        int py = y + 12;
        int cardGap = 6;
        int cardW = (w - cardGap * 3) / 4;
        String[] presetIds = {"preset_survival", "preset_hardcore", "preset_flat", "preset_peaceful_day"};
        String[] presetTitles = {"⚔ Standard Survival", "☠ Hardcore", "🧱 Redstone Flat", "☀ Creative Day"};
        String[] presetSubs = {"Normal • Structures", "Hard • Locked", "Superflat • Peaceful", "No Day/Weather Cycle"};

        for (int i = 0; i < 4; i++) {
            int cx = x + i * (cardW + cardGap);
            boolean hov = mouseX >= cx && mouseX <= cx + cardW && mouseY >= py && mouseY <= py + 32;
            GuiRenderUtils.fillRoundedRect(graphics, cx, py, cardW, 32, 5, hov ? surfaceHover : surface);
            GuiRenderUtils.drawRoundedOutline(graphics, cx, py, cardW, 32, 5, hov ? accent : border);
            GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncateWithEllipsis(this.font, presetTitles[i], cardW - 10),
                    cx + 6, py + 6, 0xFFF8FAFC, true);
            GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncateWithEllipsis(this.font, presetSubs[i], cardW - 10),
                    cx + 6, py + 19, 0xFF94A3B8, false);
            this.clickableRegions.add(new ButtonRect(presetIds[i], cx, py, cardW, 32));
        }

        // World Name Box
        int ny = py + 42;
        GuiRenderUtils.drawText(graphics, this.font, "World Name", x, ny, 0xFFCBD5E1, false);
        GuiRenderUtils.fillRoundedRect(graphics, x, ny + 11, w, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, x, ny + 11, w, 20, 4, this.nameBox.isFocused() ? accent : border);
        this.nameBox.setX(x + 6);
        this.nameBox.setY(ny + 17);
        this.nameBox.setWidth(w - 12);
        GuiCompat.extractWidget(this.nameBox, graphics, mouseX, mouseY, delta);

        // Game Mode & Difficulty Row
        int gy = ny + 40;
        GuiRenderUtils.drawText(graphics, this.font, "Game Mode", x, gy, 0xFFCBD5E1, false);
        int gbx = x;
        var curMode = this.uiState.getGameMode();
        WorldCreationUiState.SelectedGameMode[] modes = {
                WorldCreationUiState.SelectedGameMode.SURVIVAL,
                WorldCreationUiState.SelectedGameMode.HARDCORE,
                WorldCreationUiState.SelectedGameMode.CREATIVE
        };
        for (var m : modes) {
            boolean sel = curMode == m;
            drawChipButton(graphics, "mode_" + m.name(), m.displayName.getString(), gbx, gy + 11, 74, 18,
                    sel ? accentDark : bgDark, sel ? accent : surfaceHover, sel ? accent : border,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            gbx += 78;
        }

        int dx = x + w / 2 + 6;
        GuiRenderUtils.drawText(graphics, this.font, "Difficulty & Commands", dx, gy, 0xFFCBD5E1, false);
        Difficulty curDiff = this.uiState.getDifficulty();
        int dbx = dx;
        for (Difficulty d : Difficulty.values()) {
            boolean sel = curDiff == d;
            String shortName = switch (d) {
                case PEACEFUL -> "Pcf";
                case EASY -> "Easy";
                case NORMAL -> "Norm";
                case HARD -> "Hard";
            };
            drawChipButton(graphics, "diff_" + d.name(), shortName, dbx, gy + 11, 38, 18,
                    sel ? accentDark : bgDark, sel ? accent : surfaceHover, sel ? accent : border,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            dbx += 41;
        }
        boolean cmds = this.uiState.isAllowCommands();
        drawChipButton(graphics, "toggle_cmds", cmds ? "Cmds: ON" : "Cmds: OFF", dbx + 4, gy + 11, 68, 18,
                cmds ? 0x3334D399 : bgDark, surfaceHover, cmds ? 0xFF34D399 : border, cmds ? 0xFF34D399 : 0xFF94A3B8, mouseX, mouseY);

        // Star Organization: Folder Chips + Note
        int oy = gy + 38;
        GuiRenderUtils.drawText(graphics, this.font, "Folder & Custom Note (Star Client)", x, oy, 0xFFCBD5E1, false);
        int fx = x;
        int fChipY = oy + 11;
        boolean noneSel = this.pendingFolderId.isEmpty();
        drawChipButton(graphics, "folder_none", "Ungrouped", fx, fChipY, 64, 18,
                noneSel ? accentDark : bgDark, noneSel ? accent : surfaceHover, noneSel ? accent : border,
                noneSel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
        fx += 68;
        for (var f : WorldMetadataManager.getFolders()) {
            int fw = Math.min(82, this.font.width(f.name) + 14);
            if (fx + fw > x + w) break;
            boolean sel = f.id.equals(this.pendingFolderId);
            drawChipButton(graphics, "folder_" + f.id, GuiRenderUtils.truncateWithEllipsis(this.font, f.name, fw - 10),
                    fx, fChipY, fw, 18,
                    sel ? accentDark : bgDark, sel ? accent : surfaceHover, sel ? accent : border,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            fx += fw + 4;
        }

        int notey = fChipY + 24;
        GuiRenderUtils.fillRoundedRect(graphics, x, notey, w, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, x, notey, w, 20, 4, this.noteBox.isFocused() ? accent : border);
        this.noteBox.setX(x + 6);
        this.noteBox.setY(notey + 6);
        this.noteBox.setWidth(w - 12);
        GuiCompat.extractWidget(this.noteBox, graphics, mouseX, mouseY, delta);
    }

    private void renderWorldTab(
            GuiGraphicsExtractor graphics, int x, int y, int w,
            int accent, int accentDark, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY, float delta
    ) {
        // World Type + Customize
        GuiRenderUtils.drawText(graphics, this.font, "World Type", x, y, 0xFFCBD5E1, false);
        var worldType = this.uiState.getWorldType();
        String typeLabel = "World Type: " + (worldType != null ? worldType.describePreset().getString() : "Default");
        PresetEditor editor = this.uiState.getPresetEditor();
        int typeW = editor != null ? (w - 92) : w;
        drawChipButton(graphics, "world_cycle_type", typeLabel, x, y + 12, typeW, 20, bgDark, surfaceHover, border, 0xFFF8FAFC, mouseX, mouseY);
        if (editor != null) {
            drawChipButton(graphics, "world_customize", "Customize", x + w - 86, y + 12, 86, 20,
                    accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);
        }

        // Structures & Bonus Chest Toggles
        int ty = y + 40;
        boolean structs = this.uiState.isGenerateStructures();
        boolean bonus = this.uiState.isBonusChest();
        int half = (w - 8) / 2;
        drawChipButton(graphics, "toggle_structures", "Generate Structures: " + (structs ? "ON" : "OFF"),
                x, ty, half, 20, structs ? 0x2634D399 : bgDark, surfaceHover, structs ? 0xFF34D399 : border,
                structs ? 0xFF34D399 : 0xFF94A3B8, mouseX, mouseY);
        drawChipButton(graphics, "toggle_bonus", "Bonus Chest: " + (bonus ? "ON" : "OFF"),
                x + half + 8, ty, half, 20, bonus ? 0x2634D399 : bgDark, surfaceHover, bonus ? 0xFF34D399 : border,
                bonus ? 0xFF34D399 : 0xFF94A3B8, mouseX, mouseY);

        // Seed Input + Random + Save Bookmark
        int sy = ty + 30;
        GuiRenderUtils.drawText(graphics, this.font, "World Seed", x, sy, 0xFFCBD5E1, false);
        int boxW = w - 134;
        GuiRenderUtils.fillRoundedRect(graphics, x, sy + 12, boxW, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, x, sy + 12, boxW, 20, 4, this.seedBox.isFocused() ? accent : border);
        this.seedBox.setX(x + 6);
        this.seedBox.setY(sy + 18);
        this.seedBox.setWidth(boxW - 12);
        GuiCompat.extractWidget(this.seedBox, graphics, mouseX, mouseY, delta);

        drawChipButton(graphics, "seed_random", "🎲 Random", x + boxW + 6, sy + 12, 62, 20, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        drawChipButton(graphics, "seed_bookmark", "★ Save", x + boxW + 72, sy + 12, 62, 20, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);

        // Saved Seed Bookmarks
        int bmy = sy + 42;
        GuiRenderUtils.drawText(graphics, this.font, "Saved Seed Bookmarks", x, bmy, 0xFF94A3B8, false);
        List<WorldMetadataManager.SeedBookmark> bookmarks = WorldMetadataManager.getSeedBookmarks();
        int listY = bmy + 12;
        if (bookmarks.isEmpty()) {
            GuiRenderUtils.fillRoundedRect(graphics, x, listY, w, 46, 5, surface);
            GuiRenderUtils.drawCenteredText(graphics, this.font, "No saved seeds yet — click '★ Save' above to bookmark a seed.",
                    x + w / 2, listY + 19, 0xFF64748B);
        } else {
            int shown = 0;
            for (var bm : bookmarks) {
                if (shown >= 3) break;
                int ry = listY + shown * 24;
                drawChipButton(graphics, "bm_use_" + bm.id,
                        GuiRenderUtils.truncateWithEllipsis(this.font, "★ " + bm.name + "  (" + bm.seed + ")", w - 36),
                        x, ry, w - 26, 20, surface, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
                drawChipButton(graphics, "bm_del_" + bm.id, "✕", x + w - 22, ry, 22, 20,
                        bgDark, 0x44EF4444, border, 0xFFFCA5A5, mouseX, mouseY);
                shown++;
            }
        }
    }

    private void renderMoreTab(
            GuiGraphicsExtractor graphics, int x, int y, int w,
            int accent, int accentDark, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        GuiRenderUtils.drawText(graphics, this.font, "Vanilla Sub-Screens & Datapack Management", x, y, 0xFF94A3B8, false);
        int bw = w;
        drawChipButton(graphics, "more_gamerules", "⚙ Game Rules  —  Configure keepInventory, day/weather cycle, mobGriefing...",
                x, y + 18, bw, 32, surface, surfaceHover, border, 0xFFF8FAFC, mouseX, mouseY);
        drawChipButton(graphics, "more_datapacks", "📦 Data Packs  —  Add or toggle custom worldgen & server datapacks",
                x, y + 58, bw, 32, surface, surfaceHover, border, 0xFFF8FAFC, mouseX, mouseY);
        drawChipButton(graphics, "more_experiments", "🧪 Experiments  —  Toggle upcoming vanilla feature flags",
                x, y + 98, bw, 32, surface, surfaceHover, border, 0xFFF8FAFC, mouseX, mouseY);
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

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        for (int i = this.clickableRegions.size() - 1; i >= 0; i--) {
            ButtonRect btn = this.clickableRegions.get(i);
            if (btn.contains(mx, my)) {
                if (handleButtonClick(btn.id())) {
                    playClick();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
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
    public boolean charTyped(@NonNull CharacterEvent event) {
        return super.charTyped(event);
    }

    private boolean handleButtonClick(String id) {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (id.equals("btn_vanilla")) {
            bypassRedirectOnce = true;
            client.gui.setScreen(this.vanilla);
            return true;
        }
        if (id.equals("btn_cancel")) {
            onClose();
            return true;
        }
        if (id.equals("btn_create")) {
            String targetFolder = this.uiState.getTargetFolder();
            if (targetFolder != null && !targetFolder.isBlank()) {
                if (!this.pendingFolderId.isEmpty()) {
                    WorldMetadataManager.setWorldFolder(targetFolder, this.pendingFolderId);
                }
                if (!this.pendingNote.isBlank()) {
                    WorldMetadataManager.setWorldNote(targetFolder, this.pendingNote);
                }
            }
            ((CreateWorldScreenInvoker) this.vanilla).starclient$invokeOnCreate();
            return true;
        }
        if (id.startsWith("tab_")) {
            this.activeTab = Tab.valueOf(id.substring("tab_".length()));
            rebuildTabWidgets();
            return true;
        }
        if (id.startsWith("preset_")) {
            applyPreset(id);
            return true;
        }
        if (id.startsWith("mode_")) {
            this.uiState.setGameMode(WorldCreationUiState.SelectedGameMode.valueOf(id.substring("mode_".length())));
            return true;
        }
        if (id.startsWith("diff_")) {
            this.uiState.setDifficulty(Difficulty.valueOf(id.substring("diff_".length())));
            return true;
        }
        if (id.equals("toggle_cmds")) {
            this.uiState.setAllowCommands(!this.uiState.isAllowCommands());
            return true;
        }
        if (id.equals("folder_none")) {
            this.pendingFolderId = "";
            return true;
        }
        if (id.startsWith("folder_")) {
            this.pendingFolderId = id.substring("folder_".length());
            return true;
        }
        if (id.equals("world_cycle_type")) {
            var presets = this.uiState.getNormalPresetList();
            if (!presets.isEmpty()) {
                int idx = presets.indexOf(this.uiState.getWorldType());
                this.uiState.setWorldType(presets.get((idx + 1) % presets.size()));
            }
            return true;
        }
        if (id.equals("world_customize")) {
            PresetEditor editor = this.uiState.getPresetEditor();
            if (editor != null) {
                client.gui.setScreen(editor.createEditScreen(this.vanilla, this.uiState.getSettings()));
            }
            return true;
        }
        if (id.equals("toggle_structures")) {
            this.uiState.setGenerateStructures(!this.uiState.isGenerateStructures());
            return true;
        }
        if (id.equals("toggle_bonus")) {
            this.uiState.setBonusChest(!this.uiState.isBonusChest());
            return true;
        }
        if (id.equals("seed_random")) {
            String s = Long.toString(WorldOptions.randomSeed());
            this.uiState.setSeed(s);
            if (this.seedBox != null) this.seedBox.setValue(s);
            showToast("Generated random seed: " + s);
            return true;
        }
        if (id.equals("seed_bookmark")) {
            String curSeed = this.uiState.getSeed() != null ? this.uiState.getSeed().trim() : "";
            if (curSeed.isEmpty()) {
                curSeed = Long.toString(WorldOptions.randomSeed());
                this.uiState.setSeed(curSeed);
                if (this.seedBox != null) this.seedBox.setValue(curSeed);
            }
            WorldMetadataManager.addSeedBookmark(this.uiState.getName(), curSeed, this.pendingNote);
            showToast("Bookmarked seed: " + curSeed);
            return true;
        }
        if (id.startsWith("bm_use_")) {
            String bmId = id.substring("bm_use_".length());
            for (var bm : WorldMetadataManager.getSeedBookmarks()) {
                if (bm.id.equals(bmId)) {
                    this.uiState.setSeed(bm.seed);
                    if (this.seedBox != null) this.seedBox.setValue(bm.seed);
                    showToast("Applied seed: " + bm.seed);
                    break;
                }
            }
            return true;
        }
        if (id.startsWith("bm_del_")) {
            WorldMetadataManager.removeSeedBookmark(id.substring("bm_del_".length()));
            return true;
        }
        if (id.equals("more_gamerules")) {
            client.gui.setScreen(new WorldCreationGameRulesScreen(
                    this.uiState.getGameRules().copy(this.uiState.getSettings().dataConfiguration().enabledFeatures()),
                    opt -> {
                        opt.ifPresent(this.uiState::setGameRules);
                        client.gui.setScreen(this);
                    }));
            return true;
        }
        if (id.equals("more_datapacks")) {
            ((CreateWorldScreenInvoker) this.vanilla).starclient$invokeOpenDataPackSelectionScreen(
                    this.uiState.getSettings().dataConfiguration());
            return true;
        }
        if (id.equals("more_experiments")) {
            ((CreateWorldScreenInvoker) this.vanilla).starclient$invokeOpenExperimentsScreen(
                    this.uiState.getSettings().dataConfiguration());
            return true;
        }
        return false;
    }

    private void applyPreset(String presetId) {
        switch (presetId) {
            case "preset_survival" -> {
                this.uiState.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                this.uiState.setDifficulty(Difficulty.NORMAL);
                this.uiState.setAllowCommands(false);
                this.uiState.setGenerateStructures(true);
                selectPresetType(WorldPresets.NORMAL);
                showToast("Preset: Standard Survival");
            }
            case "preset_hardcore" -> {
                this.uiState.setGameMode(WorldCreationUiState.SelectedGameMode.HARDCORE);
                this.uiState.setDifficulty(Difficulty.HARD);
                this.uiState.setAllowCommands(false);
                this.uiState.setGenerateStructures(true);
                selectPresetType(WorldPresets.NORMAL);
                showToast("Preset: Hardcore");
            }
            case "preset_flat" -> {
                this.uiState.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                this.uiState.setDifficulty(Difficulty.PEACEFUL);
                this.uiState.setAllowCommands(true);
                this.uiState.setGenerateStructures(false);
                selectPresetType(WorldPresets.FLAT);
                showToast("Preset: Redstone Flat");
            }
            case "preset_peaceful_day" -> {
                this.uiState.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                this.uiState.setDifficulty(Difficulty.PEACEFUL);
                this.uiState.setAllowCommands(true);
                selectPresetType(WorldPresets.NORMAL);
                GameRules rules = this.uiState.getGameRules();
                rules.set(GameRules.ADVANCE_TIME, false, null);
                rules.set(GameRules.ADVANCE_WEATHER, false, null);
                showToast("Preset: Creative Peaceful (Always Day)");
            }
            default -> {}
        }
    }

    private void selectPresetType(ResourceKey<WorldPreset> key) {
        for (var entry : this.uiState.getNormalPresetList()) {
            if (entry.preset().is(key)) {
                this.uiState.setWorldType(entry);
                return;
            }
        }
    }

    private void showToast(String msg) {
        this.statusToast = msg != null ? msg : "";
        this.statusToastUntilMs = System.currentTimeMillis() + 2600L;
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private record PanelBounds(int x, int y, int w, int h) {}
}

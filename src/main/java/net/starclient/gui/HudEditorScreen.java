package net.starclient.gui;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.Module;
import net.starclient.module.ModuleManager;
import net.starclient.module.VanillaHudState;
import org.jspecify.annotations.NonNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class HudEditorScreen extends Screen {
    private static final int SNAP_THRESHOLD = 6;
    private static final int TOOLBAR_HEIGHT = 34;
    private static final int TOOLBAR_Y = 10;
    private static final int BTN_HEIGHT = 20;
    private static final int MAX_UNDO = 40;

    private static final int THEME_BTN_W = 58;
    private static final int STYLE_BTN_W = 100;
    private static final int SNAP_BTN_W = 60;
    private static final int UNDO_BTN_W = 28;
    private static final int REDO_BTN_W = 28;
    private static final int RESET_BTN_W = 62;
    private static final int DONE_BTN_W = 48;
    private static final int TOOLBAR_WIDTH = 94 + THEME_BTN_W + STYLE_BTN_W + SNAP_BTN_W + UNDO_BTN_W + REDO_BTN_W + RESET_BTN_W + DONE_BTN_W + 46;

    private final Screen parent;
    private String draggingHudId;
    private int dragStartMouseX;
    private int dragStartMouseY;
    private final Map<String, int[]> dragStartPositions = new HashMap<>();
    private final Map<String, int[]> dragStartSizes = new HashMap<>();
    private boolean dragMoved;
    private boolean snappedCenterX;
    private boolean snappedCenterY;
    private Integer activeSnapGuideX;
    private Integer activeSnapGuideY;

    // Multi-select & Marquee
    private final Set<String> selectedIds = new LinkedHashSet<>();
    private boolean marqueeActive;
    private int marqueeStartX, marqueeStartY, marqueeCurX, marqueeCurY;

    // Undo / Redo
    private final Deque<JsonObject> undoStack = new ArrayDeque<>();
    private final Deque<JsonObject> redoStack = new ArrayDeque<>();

    // Right-click context menu
    private String contextHudId;
    private int contextX, contextY;
    private List<ContextAction> contextActions = List.of();

    private String lastClickedId;
    private long lastClickTime;

    private record ContextAction(String label, Runnable run) {}

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD Layout Editor"));
        this.parent = parent;
    }

    private void pushUndo() {
        HudLayout layout = StarClient.getInstance().getHudLayout();
        undoStack.push(layout.captureSnapshot());
        while (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }

    private void performUndo() {
        if (undoStack.isEmpty()) return;
        HudLayout layout = StarClient.getInstance().getHudLayout();
        redoStack.push(layout.captureSnapshot());
        layout.restoreSnapshot(undoStack.pop());
        StarClient.getInstance().getConfigManager().saveConfig();
    }

    private void performRedo() {
        if (redoStack.isEmpty()) return;
        HudLayout layout = StarClient.getInstance().getHudLayout();
        undoStack.push(layout.captureSnapshot());
        layout.restoreSnapshot(redoStack.pop());
        StarClient.getInstance().getConfigManager().saveConfig();
    }

    private int[] toolbarButtonXs(int barX) {
        int doneX = barX + TOOLBAR_WIDTH - DONE_BTN_W - 7;
        int resetX = doneX - RESET_BTN_W - 4;
        int redoX = resetX - REDO_BTN_W - 4;
        int undoX = redoX - UNDO_BTN_W - 3;
        int snapX = undoX - SNAP_BTN_W - 4;
        int styleX = snapX - STYLE_BTN_W - 4;
        int themeX = styleX - THEME_BTN_W - 4;
        return new int[]{themeX, styleX, snapX, undoX, redoX, resetX, doneX};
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
        //? if >=26.4 {
        /*
        super.extractRenderState(extractor);
        */
        //?} else {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        //?}
        StarClient mod = StarClient.getInstance();
        ClientSettings cs = mod.getClientSettings();
        HudLayout layout = mod.getHudLayout();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bg = 0xF4000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int surface = cs.getMenuSurfaceColor();
        int border = cs.getMenuBorderColor();

        // Subtle snapping crosshair lines
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        extractor.fill(centerX, 0, centerX + 1, this.height, snappedCenterX ? accent : 0x2264748B);
        extractor.fill(0, centerY, this.width, centerY + 1, snappedCenterY ? accent : 0x2264748B);

        // Active magnetic widget-to-widget / edge alignment guide lines
        if (this.draggingHudId != null && layout.isSnapGuides()) {
            int guideColor = 0xCC22D3EE;
            if (activeSnapGuideX != null) {
                extractor.fill(activeSnapGuideX, 0, activeSnapGuideX + 1, this.height, guideColor);
            }
            if (activeSnapGuideY != null) {
                extractor.fill(0, activeSnapGuideY, this.width, activeSnapGuideY + 1, guideColor);
            }
        }

        // Render live HUD elements
        HudOverlay.render(extractor);

        Minecraft client = Minecraft.getInstance();
        boolean inWorld = client.player != null && client.level != null;

        // Render Scoreboard in HUD Editor (live or preview)
        Module scoreboardMod = mod.getModuleManager().getModuleByName("Scoreboard");
        if (scoreboardMod != null && scoreboardMod.isEnabled()) {
            Objective obj = inWorld
                    ? client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR)
                    : null;
            if (obj != null) {
                ScoreboardRenderer.render(extractor, obj, scoreboardMod);
            } else {
                ScoreboardRenderer.renderPreview(extractor, scoreboardMod);
            }
        }

        // Render Boss Bar preview
        Module bossBarMod = mod.getModuleManager().getModuleByName("Boss Bar");
        if (bossBarMod != null && bossBarMod.isEnabled()) {
            BossBarRenderer.renderPreview(extractor, bossBarMod);
        }

        // Render Inventory HUD preview when player is null
        Module invMod = mod.getModuleManager().getModuleByName("Inventory HUD");
        if (invMod != null && invMod.isEnabled() && isHudElementVisible(HudLayout.INVENTORY) && client.player == null) {
            InventoryHudRenderer.renderPreview(extractor, invMod);
        }

        // Previews when editing from Main Menu
        if (!inWorld) {
            renderMainMenuModulePreviews(extractor, mod, client, layout);
        }

        // Extra standalone previews
        Module deathRecapMod = mod.getModuleManager().getModuleByName("Death Recap");
        if (deathRecapMod != null && deathRecapMod.isEnabled() && isHudElementVisible(HudLayout.DEATH_RECAP)) {
            int drX = layout.effectiveX(HudLayout.DEATH_RECAP, this.width, HudLayout.DEATH_RECAP_WIDTH);
            int drY = layout.effectiveY(HudLayout.DEATH_RECAP, this.height);
            boolean sc = layout.beginScale(extractor, drX, drY, HudLayout.DEATH_RECAP);
            DeathRecapRenderer.renderPreview(extractor, drX, drY);
            layout.endScale(extractor, sc);
        }
        Module teamHealthMod = mod.getModuleManager().getModuleByName("Team Health");
        if (teamHealthMod != null && teamHealthMod.isEnabled() && isHudElementVisible(HudLayout.TEAM_HEALTH)) {
            int thX = layout.effectiveX(HudLayout.TEAM_HEALTH, this.width, HudLayout.TEAM_HEALTH_WIDTH);
            int thY = layout.effectiveY(HudLayout.TEAM_HEALTH, this.height);
            boolean sc = layout.beginScale(extractor, thX, thY, HudLayout.TEAM_HEALTH);
            TeamHealthRenderer.renderPreview(extractor, teamHealthMod, thX, thY);
            layout.endScale(extractor, sc);
        }
        Module bwTimersMod = mod.getModuleManager().getModuleByName("Bedwars Timers");
        if (bwTimersMod != null && bwTimersMod.isEnabled() && isHudElementVisible(HudLayout.BEDWARS_TIMERS)) {
            int bwW = BedwarsTimersRenderer.getWidth(bwTimersMod);
            int bwX = layout.effectiveX(HudLayout.BEDWARS_TIMERS, this.width, bwW);
            int bwY = layout.effectiveY(HudLayout.BEDWARS_TIMERS, this.height);
            boolean sc = layout.beginScale(extractor, bwX, bwY, HudLayout.BEDWARS_TIMERS);
            BedwarsTimersRenderer.renderPreview(extractor, bwTimersMod, bwX, bwY);
            layout.endScale(extractor, sc);
        }
        Module lootFeedMod = mod.getModuleManager().getModuleByName("Loot Feed");
        if (lootFeedMod != null && lootFeedMod.isEnabled() && isHudElementVisible(HudLayout.LOOT_FEED)) {
            int lfW = LootFeedRenderer.getWidth(this.font, lootFeedMod);
            int lfX = layout.effectiveX(HudLayout.LOOT_FEED, this.width, lfW);
            int lfY = layout.effectiveY(HudLayout.LOOT_FEED, this.height);
            boolean sc = layout.beginScale(extractor, lfX, lfY, HudLayout.LOOT_FEED);
            LootFeedRenderer.renderPreview(extractor, lootFeedMod, lfX, lfY);
            layout.endScale(extractor, sc);
        }
        Module mediaHudMod = mod.getModuleManager().getModuleByName("Now Playing");
        if (mediaHudMod != null && mediaHudMod.isEnabled() && isHudElementVisible(HudLayout.MEDIA_HUD)) {
            int mhW = MediaHudRenderer.getWidth(mediaHudMod);
            int mhX = layout.effectiveX(HudLayout.MEDIA_HUD, this.width, mhW);
            int mhY = layout.effectiveY(HudLayout.MEDIA_HUD, this.height);
            boolean sc = layout.beginScale(extractor, mhX, mhY, HudLayout.MEDIA_HUD);
            MediaHudRenderer.renderPreview(extractor, mediaHudMod, mhX, mhY);
            layout.endScale(extractor, sc);
        }
        Module bottleneckMod = mod.getModuleManager().getModuleByName("Bottleneck HUD");
        if (bottleneckMod != null && bottleneckMod.isEnabled() && isHudElementVisible(HudLayout.BOTTLENECK_HUD)) {
            int bhW = BottleneckHudRenderer.getWidth(bottleneckMod);
            int bhX = layout.effectiveX(HudLayout.BOTTLENECK_HUD, this.width, bhW);
            int bhY = layout.effectiveY(HudLayout.BOTTLENECK_HUD, this.height);
            boolean sc = layout.beginScale(extractor, bhX, bhY, HudLayout.BOTTLENECK_HUD);
            BottleneckHudRenderer.renderPreview(extractor, bottleneckMod, bhX, bhY);
            layout.endScale(extractor, sc);
        }

        // Render bounding outlines, previews, and pill badges for all active elements
        List<Module> activeMods = getActiveModules();
        List<HudLayout.Rect> rects = HudLayout.computeRects(this.font, activeMods, this.width, this.height, layout);

        for (HudLayout.Rect r : rects) {
            if (!isHudElementVisible(r.id())) continue;

            int rw = r.x2() - r.x1();
            int rh = r.y2() - r.y1();
            boolean isVanilla = HudLayout.isVanillaHudId(r.id());

            // Preview cards for non-world Star Client widgets & Vanilla HUD mockups
            if (isVanilla) {
                drawVanillaHudPreview(extractor, r, accent);
            } else if (!inWorld && needsGenericCardPreview(r.id())) {
                HudCardStyle.drawCard(extractor, r.x1(), r.y1(), rw, rh, 0xCC0F172A, accent, false);
                extractor.text(this.font, previewTextFor(r.id()), r.x1() + 6, r.y1() + (rh - this.font.lineHeight) / 2 + 1, 0xFFF8FAFC);
            }

            boolean hovered = r.contains(mouseX, mouseY) && contextHudId == null;
            boolean selected = selectedIds.contains(r.id());
            boolean dragging = selected && this.draggingHudId != null;
            boolean locked = layout.isLocked(r.id());

            if (dragging || selected || hovered) {
                int fillTint = GuiRenderUtils.withAlpha(locked ? 0xFFF59E0B : accent, dragging ? 48 : (selected ? 32 : 20));
                GuiRenderUtils.fillRoundedRect(extractor, r.x1(), r.y1(), rw, rh, 4, fillTint);
            }

            int borderColor = locked
                    ? 0xCCF59E0B
                    : (dragging || selected ? accent : (hovered ? accent : GuiRenderUtils.withAlpha(isVanilla ? 0xFF34D399 : accent, 115)));
            GuiRenderUtils.drawRoundedOutline(extractor, r.x1(), r.y1(), rw, rh, 4, borderColor);

            String displayName = moduleDisplayNameFor(r.id());
            float scale = layout.getScale(r.id());
            boolean showScale = Math.abs(scale - 1.0f) >= 0.01f || hovered || selected || dragging;
            String lockPrefix = locked ? "🔒 " : (isVanilla ? "◈ " : "✥ ");
            String scaleSuffix = showScale ? String.format(Locale.US, " [%.2fx]", scale) : "";
            String badgeText = lockPrefix + displayName + scaleSuffix;
            int badgeW = this.font.width(badgeText) + 10;
            int badgeH = 13;
            int badgeX = Math.clamp(r.x1(), 4, Math.max(4, this.width - badgeW - 4));
            int badgeY = (r.y1() >= badgeH + 4) ? (r.y1() - badgeH - 3) : (r.y2() + 3);
            badgeY = Math.clamp(badgeY, 2, Math.max(2, this.height - badgeH - 2));

            if (hovered || selected || dragging || locked) {
                int badgeBg = (dragging || selected) ? accentDark : bg;
                int badgeBorder = locked ? 0xFFF59E0B : ((dragging || selected || hovered) ? accent : border);
                int badgeTextCol = (dragging || selected || hovered) ? 0xFFFFFFFF : 0xFFCBD5E1;
                GuiRenderUtils.fillRoundedRect(extractor, badgeX, badgeY, badgeW, badgeH, 3, badgeBg);
                GuiRenderUtils.drawRoundedOutline(extractor, badgeX, badgeY, badgeW, badgeH, 3, badgeBorder);
                extractor.text(this.font, badgeText, badgeX + 5, badgeY + 2, badgeTextCol);
            }
        }

        // Marquee selection box
        if (marqueeActive) {
            int mx1 = Math.min(marqueeStartX, marqueeCurX);
            int my1 = Math.min(marqueeStartY, marqueeCurY);
            int mx2 = Math.max(marqueeStartX, marqueeCurX);
            int my2 = Math.max(marqueeStartY, marqueeCurY);
            GuiRenderUtils.fillRoundedRect(extractor, mx1, my1, mx2 - mx1, my2 - my1, 2, GuiRenderUtils.withAlpha(accent, 40));
            GuiRenderUtils.drawRoundedOutline(extractor, mx1, my1, mx2 - mx1, my2 - my1, 2, accent);
        }

        // Floating Top Island Toolbar
        int barX = Math.max(4, (this.width - TOOLBAR_WIDTH) / 2);
        int barY = TOOLBAR_Y;
        GuiRenderUtils.drawDropShadow(extractor, barX, barY, TOOLBAR_WIDTH, TOOLBAR_HEIGHT, 8, 6, 120);
        GuiRenderUtils.fillRoundedRect(extractor, barX, barY, TOOLBAR_WIDTH, TOOLBAR_HEIGHT, 8, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, barX, barY, TOOLBAR_WIDTH, TOOLBAR_HEIGHT, 8, border);

        int iconBadgeX = barX + 7;
        int iconBadgeY = barY + (TOOLBAR_HEIGHT - 20) / 2;
        GuiRenderUtils.fillRoundedRect(extractor, iconBadgeX, iconBadgeY, 20, 20, 5, accentDark);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✥", iconBadgeX + 10, iconBadgeY + 5, 0xFFFFFFFF);
        extractor.text(this.font, "HUD Editor", iconBadgeX + 27, barY + 12, 0xFFF8FAFC);

        int btnY = barY + (TOOLBAR_HEIGHT - BTN_HEIGHT) / 2;
        int[] bx = toolbarButtonXs(barX);

        // Theme Studio button
        drawToolbarBtn(extractor, bx[0], btnY, THEME_BTN_W, "🎨 Theme", false,
                hovered(bx[0], btnY, THEME_BTN_W, mouseX, mouseY), accent, accentDark, surface, border);

        // Style Preset button
        String styleLabel = "Style: " + cs.getHudStylePreset();
        drawToolbarBtn(extractor, bx[1], btnY, STYLE_BTN_W, styleLabel, false,
                hovered(bx[1], btnY, STYLE_BTN_W, mouseX, mouseY), accent, accentDark, surface, border);

        // Snap toggle
        drawToolbarBtn(extractor, bx[2], btnY, SNAP_BTN_W, layout.isSnapGuides() ? "Snap: ON" : "Snap: OFF",
                layout.isSnapGuides(), hovered(bx[2], btnY, SNAP_BTN_W, mouseX, mouseY), accent, accentDark, surface, border);

        // Undo / Redo
        drawToolbarBtn(extractor, bx[3], btnY, UNDO_BTN_W, "↶", false,
                !undoStack.isEmpty() && hovered(bx[3], btnY, UNDO_BTN_W, mouseX, mouseY), accent, accentDark, surface, border,
                undoStack.isEmpty() ? 0xFF475569 : 0xFFF8FAFC);
        drawToolbarBtn(extractor, bx[4], btnY, REDO_BTN_W, "↷", false,
                !redoStack.isEmpty() && hovered(bx[4], btnY, REDO_BTN_W, mouseX, mouseY), accent, accentDark, surface, border,
                redoStack.isEmpty() ? 0xFF475569 : 0xFFF8FAFC);

        // Reset All
        boolean resetHover = hovered(bx[5], btnY, RESET_BTN_W, mouseX, mouseY);
        GuiRenderUtils.fillRoundedRect(extractor, bx[5], btnY, RESET_BTN_W, BTN_HEIGHT, 5, resetHover ? 0x33F87171 : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, bx[5], btnY, RESET_BTN_W, BTN_HEIGHT, 5, resetHover ? 0xFFF87171 : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Reset All", bx[5] + RESET_BTN_W / 2, btnY + 6,
                resetHover ? 0xFFF87171 : 0xFF94A3B8);

        // Done
        boolean doneHover = hovered(bx[6], btnY, DONE_BTN_W, mouseX, mouseY);
        GuiRenderUtils.fillRoundedRect(extractor, bx[6], btnY, DONE_BTN_W, BTN_HEIGHT, 5, doneHover ? accentDark : accent);
        GuiRenderUtils.drawRoundedOutline(extractor, bx[6], btnY, DONE_BTN_W, BTN_HEIGHT, 5, doneHover ? 0xFFFFFFFF : accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Done", bx[6] + DONE_BTN_W / 2, btnY + 6, 0xFFFFFFFF);

        // Right-click Context Menu
        if (contextHudId != null && !contextActions.isEmpty()) {
            int menuW = 166;
            int itemH = 18;
            int headerH = 16;
            int menuH = headerH + contextActions.size() * itemH + 6;
            int mx = Math.clamp(contextX, 4, Math.max(4, this.width - menuW - 4));
            int my = Math.clamp(contextY, 4, Math.max(4, this.height - menuH - 4));
            GuiRenderUtils.drawDropShadow(extractor, mx, my, menuW, menuH, 6, 6, 150);
            GuiRenderUtils.fillRoundedRect(extractor, mx, my, menuW, menuH, 6, bg);
            GuiRenderUtils.drawRoundedOutline(extractor, mx, my, menuW, menuH, 6, accent);
            extractor.text(this.font, GuiRenderUtils.truncate(this.font, moduleDisplayNameFor(contextHudId), menuW - 12),
                    mx + 7, my + 5, accent);
            for (int i = 0; i < contextActions.size(); i++) {
                int iy = my + headerH + 2 + i * itemH;
                boolean itemHover = mouseX >= mx + 3 && mouseX <= mx + menuW - 3 && mouseY >= iy && mouseY < iy + itemH;
                if (itemHover) {
                    GuiRenderUtils.fillRoundedRect(extractor, mx + 3, iy, menuW - 6, itemH, 3, accentDark);
                }
                extractor.text(this.font, contextActions.get(i).label(), mx + 8, iy + 5, itemHover ? 0xFFFFFFFF : 0xFFE2E8F0);
            }
        }

        // Bottom Instruction Pill
        String selInfo = selectedIds.size() > 1 ? (" • " + selectedIds.size() + " selected") : "";
        String tipText = "Drag/Marquee • Shift+Click multi-select • Arrows nudge • Scroll scale • Right-click menu • Ctrl+Z Undo" + selInfo;
        int tipW = Math.min(this.width - 16, this.font.width(tipText) + 20);
        int tipH = 18;
        int tipX = (this.width - tipW) / 2;
        int tipY = this.height - tipH - 8;
        GuiRenderUtils.drawDropShadow(extractor, tipX, tipY, tipW, tipH, 5, 3, 90);
        GuiRenderUtils.fillRoundedRect(extractor, tipX, tipY, tipW, tipH, 5, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, tipX, tipY, tipW, tipH, 5, border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, GuiRenderUtils.truncate(this.font, tipText, tipW - 12),
                tipX + tipW / 2, tipY + 5, 0xFF94A3B8);
    }

    private void drawVanillaHudPreview(GuiGraphicsExtractor extractor, HudLayout.Rect r, int accent) {
        int rw = r.x2() - r.x1();
        int rh = r.y2() - r.y1();
        int bg = 0x990F172A;
        GuiRenderUtils.fillRoundedRect(extractor, r.x1(), r.y1(), rw, rh, 4, bg);
        switch (r.id()) {
            case HudLayout.VANILLA_ACTION_BAR ->
                    GuiRenderUtils.drawCenteredText(extractor, this.font, "Action Bar Message", r.x1() + rw / 2, r.y1() + 3, 0xFF34D399);
            case HudLayout.VANILLA_TITLE -> {
                GuiRenderUtils.drawCenteredText(extractor, this.font, "TITLE TEXT", r.x1() + rw / 2, r.y1() + 7, 0xFFFFFFFF);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "Subtitle preview", r.x1() + rw / 2, r.y1() + 20, 0xFFCBD5E1);
            }
            case HudLayout.VANILLA_HELD_ITEM ->
                    GuiRenderUtils.drawCenteredText(extractor, this.font, "Diamond Sword", r.x1() + rw / 2, r.y1() + 3, 0xFF38BDF8);
            case HudLayout.VANILLA_EFFECTS ->
                    GuiRenderUtils.drawCenteredText(extractor, this.font, "✦ Effects", r.x1() + rw / 2, r.y1() + (rh - 8) / 2, 0xFFA78BFA);
            case HudLayout.VANILLA_HOTBAR_CLUSTER -> {
                GuiRenderUtils.drawCenteredText(extractor, this.font, "♥ Health   🍗 Hunger", r.x1() + rw / 2, r.y1() + 4, 0xFFF8FAFC);
                extractor.fill(r.x1() + 8, r.y1() + 20, r.x2() - 8, r.y1() + 25, 0xAA22C55E);
                GuiRenderUtils.fillRoundedRect(extractor, r.x1() + 6, r.y1() + 29, rw - 12, 18, 3, 0xBB1E293B);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "Hotbar (1–9)", r.x1() + rw / 2, r.y1() + 34, 0xFFE2E8F0);
            }
            case HudLayout.VANILLA_HOTBAR ->
                    GuiRenderUtils.drawCenteredText(extractor, this.font, "Hotbar (1–9)", r.x1() + rw / 2, r.y1() + (rh - 8) / 2, 0xFFE2E8F0);
            case HudLayout.VANILLA_HEALTH_BAR ->
                    GuiRenderUtils.drawCenteredText(extractor, this.font, "♥ Health/Armor", r.x1() + rw / 2, r.y1() + 6, 0xFFF87171);
            case HudLayout.VANILLA_FOOD_BAR ->
                    GuiRenderUtils.drawCenteredText(extractor, this.font, "🍗 Food/Air", r.x1() + rw / 2, r.y1() + 6, 0xFFFBBF24);
            case HudLayout.VANILLA_XP_BAR -> {
                extractor.fill(r.x1() + 4, r.y1() + 4, r.x2() - 4, r.y2() - 4, 0xCC22C55E);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "30", r.x1() + rw / 2, r.y1() + 2, 0xFF86EFAC);
            }
            case HudLayout.VANILLA_CHAT -> {
                extractor.text(this.font, "[Chat] Preview line 1", r.x1() + 6, r.y2() - 34, 0xFFE2E8F0);
                extractor.text(this.font, "[Chat] Preview line 2", r.x1() + 6, r.y2() - 22, 0xFFCBD5E1);
                extractor.text(this.font, "Drag or resize in Vanilla HUD", r.x1() + 6, r.y2() - 11, accent);
            }
            default -> {}
        }
    }

    private void renderMainMenuModulePreviews(GuiGraphicsExtractor extractor, StarClient mod, Minecraft client, HudLayout layout) {
        Module minimapMod = mod.getModuleManager().getModuleByName("Minimap");
        if (minimapMod != null && minimapMod.isEnabled()) {
            int mapW = MinimapRenderer.getWidth(minimapMod);
            int mapX = layout.effectiveX(HudLayout.MINIMAP, this.width, mapW);
            int mapY = layout.effectiveY(HudLayout.MINIMAP, this.height);
            boolean sc = layout.beginScale(extractor, mapX, mapY, HudLayout.MINIMAP);
            MinimapRenderer.renderPreview(extractor, minimapMod);
            layout.endScale(extractor, sc);
        }
        Module itemCounterMod = mod.getModuleManager().getModuleByName("Item Counter");
        if (itemCounterMod != null && itemCounterMod.isEnabled()) {
            int icW = ItemCounterRenderer.getWidth(this.font, client, itemCounterMod);
            int icX = layout.effectiveX(HudLayout.ITEM_COUNTER, this.width, icW);
            int icY = layout.effectiveY(HudLayout.ITEM_COUNTER, this.height);
            boolean sc = layout.beginScale(extractor, icX, icY, HudLayout.ITEM_COUNTER);
            ItemCounterRenderer.renderPreview(extractor, itemCounterMod);
            layout.endScale(extractor, sc);
        }
        Module blockInfoMod = mod.getModuleManager().getModuleByName("Block Info");
        if (blockInfoMod != null && blockInfoMod.isEnabled()) {
            int biW = BlockInfoRenderer.getWidth(this.font, client, blockInfoMod);
            int biX = layout.effectiveX(HudLayout.BLOCK_INFO, this.width, biW);
            int biY = layout.effectiveY(HudLayout.BLOCK_INFO, this.height);
            boolean sc = layout.beginScale(extractor, biX, biY, HudLayout.BLOCK_INFO);
            BlockInfoRenderer.renderPreview(extractor, blockInfoMod);
            layout.endScale(extractor, sc);
        }
        Module pinnedNotesMod = mod.getModuleManager().getModuleByName("Pinned Notes");
        if (pinnedNotesMod != null && pinnedNotesMod.isEnabled()) {
            int pnW = PinnedNotesRenderer.getWidth(this.font, client, pinnedNotesMod);
            int pnX = layout.effectiveX(HudLayout.PINNED_NOTES, this.width, pnW);
            int pnY = layout.effectiveY(HudLayout.PINNED_NOTES, this.height);
            boolean sc = layout.beginScale(extractor, pnX, pnY, HudLayout.PINNED_NOTES);
            PinnedNotesRenderer.renderPreview(extractor, pinnedNotesMod);
            layout.endScale(extractor, sc);
        }
        Module stopwatchMod = mod.getModuleManager().getModuleByName("Stopwatch & Timer");
        if (stopwatchMod != null && stopwatchMod.isEnabled()) {
            int swW = StopwatchRenderer.getWidth(this.font, stopwatchMod);
            int swX = layout.effectiveX(HudLayout.STOPWATCH, this.width, swW);
            int swY = layout.effectiveY(HudLayout.STOPWATCH, this.height);
            boolean sc = layout.beginScale(extractor, swX, swY, HudLayout.STOPWATCH);
            StopwatchRenderer.renderPreview(extractor, stopwatchMod);
            layout.endScale(extractor, sc);
        }
        Module soundRadarMod = mod.getModuleManager().getModuleByName("Sound Radar");
        if (soundRadarMod != null && soundRadarMod.isEnabled()) {
            int srX = layout.effectiveX(HudLayout.SOUND_RADAR, this.width, SoundRadarRenderer.RADAR_SIZE);
            int srY = layout.effectiveY(HudLayout.SOUND_RADAR, this.height);
            boolean sc = layout.beginScale(extractor, srX, srY, HudLayout.SOUND_RADAR);
            SoundRadarRenderer.renderPreview(extractor, soundRadarMod);
            layout.endScale(extractor, sc);
        }
        Module bwUpgradesMod = mod.getModuleManager().getModuleByName("Bedwars Upgrades");
        if (bwUpgradesMod != null && bwUpgradesMod.isEnabled() && isHudElementVisible(HudLayout.BEDWARS_UPGRADES)) {
            int bwuW = BedwarsUpgradesRenderer.getWidth(this.font, bwUpgradesMod);
            int bwuX = layout.effectiveX(HudLayout.BEDWARS_UPGRADES, this.width, bwuW);
            int bwuY = layout.effectiveY(HudLayout.BEDWARS_UPGRADES, this.height);
            boolean sc = layout.beginScale(extractor, bwuX, bwuY, HudLayout.BEDWARS_UPGRADES);
            BedwarsUpgradesRenderer.renderPreview(extractor, bwUpgradesMod, bwuX, bwuY);
            layout.endScale(extractor, sc);
        }
    }

    private void drawToolbarBtn(GuiGraphicsExtractor extractor, int x, int y, int w, String label,
                                boolean active, boolean hover, int accent, int accentDark, int surface, int border) {
        int txt = active ? 0xFFFFFFFF : (hover ? 0xFFFFFFFF : 0xFFCBD5E1);
        drawToolbarBtn(extractor, x, y, w, label, active, hover, accent, accentDark, surface, border, txt);
    }

    private void drawToolbarBtn(GuiGraphicsExtractor extractor, int x, int y, int w, String label,
                                boolean active, boolean hover, int accent, int accentDark, int surface, int border, int txtCol) {
        int bgCol = active ? (hover ? accent : accentDark) : (hover ? 0x3338BDF8 : surface);
        int borderCol = active ? accent : (hover ? accent : border);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, BTN_HEIGHT, 5, bgCol);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, BTN_HEIGHT, 5, borderCol);
        GuiRenderUtils.drawCenteredText(extractor, this.font, GuiRenderUtils.truncate(this.font, label, w - 6),
                x + w / 2, y + 6, txtCol);
    }

    private void openContextMenu(String hudId, int mouseX, int mouseY) {
        HudLayout layout = StarClient.getInstance().getHudLayout();
        ModuleManager mm = StarClient.getInstance().getModuleManager();
        String modName = moduleNameForHudElement(hudId);
        Module module = mm.getModuleByName(modName);
        boolean locked = layout.isLocked(hudId);

        List<ContextAction> actions = new ArrayList<>();
        if (module != null) {
            actions.add(new ContextAction("⚙ Configure Module", () -> {
                ClickGuiScreen gui = new ClickGuiScreen(this);
                gui.openModuleDrawer(module);
                Minecraft.getInstance().gui.setScreen(gui);
            }));
        }
        actions.add(new ContextAction("↺ Reset Position & Scale", () -> {
            pushUndo();
            layout.resetElement(hudId);
            StarClient.getInstance().getConfigManager().saveConfig();
        }));
        actions.add(new ContextAction(locked ? "🔓 Unlock Widget" : "🔒 Lock Widget", () -> {
            pushUndo();
            layout.toggleLocked(hudId);
            StarClient.getInstance().getConfigManager().saveConfig();
        }));
        if (!HudLayout.isVanillaHudId(hudId)) {
            HudLayout.WidgetStyleOverride curOv = layout.getStyleOverride(hudId);
            String radLabel = (curOv == null || curOv.cornerRadius == null) ? "Global" : (curOv.cornerRadius + "px");
            actions.add(new ContextAction("◰ Radius: " + radLabel, () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                if (ov.cornerRadius == null) ov.cornerRadius = 0;
                else if (ov.cornerRadius == 0) ov.cornerRadius = 4;
                else if (ov.cornerRadius == 4) ov.cornerRadius = 8;
                else ov.cornerRadius = null;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            boolean chromaOn = curOv != null && Boolean.TRUE.equals(curOv.chromaBorder);
            actions.add(new ContextAction(chromaOn ? "🌈 Chroma Border: ON" : "🌈 Chroma Border: Auto", () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                ov.chromaBorder = chromaOn ? null : Boolean.TRUE;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            boolean shadowOverrideOff = curOv != null && Boolean.FALSE.equals(curOv.dropShadow);
            actions.add(new ContextAction(shadowOverrideOff ? "◩ Shadow: OFF" : "◩ Shadow: Auto/ON", () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                ov.dropShadow = shadowOverrideOff ? null : Boolean.FALSE;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            if (curOv != null && !curOv.isEmpty()) {
                actions.add(new ContextAction("↺ Reset Widget Style", () -> {
                    pushUndo();
                    layout.clearStyleOverride(hudId);
                    StarClient.getInstance().getConfigManager().saveConfig();
                }));
            }
            boolean hF3 = curOv != null && Boolean.TRUE.equals(curOv.hideInF3);
            actions.add(new ContextAction(hF3 ? "F3 Hide: ON" : "F3 Hide: Global", () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                ov.hideInF3 = hF3 ? null : Boolean.TRUE;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            boolean hTab = curOv != null && Boolean.TRUE.equals(curOv.hideInTab);
            actions.add(new ContextAction(hTab ? "Tab Hide: ON" : "Tab Hide: Global", () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                ov.hideInTab = hTab ? null : Boolean.TRUE;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            boolean hChat = curOv != null && Boolean.TRUE.equals(curOv.hideInChat);
            actions.add(new ContextAction(hChat ? "Chat Hide: ON" : "Chat Hide: Global", () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                ov.hideInChat = hChat ? null : Boolean.TRUE;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            boolean comb = curOv != null && Boolean.TRUE.equals(curOv.combatOnly);
            actions.add(new ContextAction(comb ? "⚔ Combat Only: ON" : "⚔ Combat Only: OFF", () -> {
                pushUndo();
                HudLayout.WidgetStyleOverride ov = layout.getOrCreateStyleOverride(hudId);
                ov.combatOnly = comb ? null : Boolean.TRUE;
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
        }
        HudLayout.HudGroup existingGroup = layout.getGroupForWidget(hudId);
        if (existingGroup != null) {
            actions.add(new ContextAction(existingGroup.mergeBackground ? "◫ Merge Group BG: ON" : "◫ Merge Group BG: OFF", () -> {
                pushUndo();
                layout.toggleGroupMergeBackground(existingGroup.id);
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            actions.add(new ContextAction("⊟ Ungroup", () -> {
                pushUndo();
                layout.dissolveGroup(existingGroup.id);
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
        }
        int customTextIdx = net.starclient.module.CustomTextHudManager.indexForHudId(hudId);
        if (customTextIdx >= 0) {
            actions.add(0, new ContextAction("✎ Edit Card Template", () ->
                    Minecraft.getInstance().gui.setScreen(new CustomTextHudScreen(this, customTextIdx))));
        }
        if (selectedIds.size() >= 2) {
            actions.add(new ContextAction("⊞ Group Selected (" + selectedIds.size() + ")", () -> {
                pushUndo();
                layout.createGroup(new ArrayList<>(selectedIds), true);
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
            actions.add(new ContextAction("⫿ Align Stack Vertical", () -> {
                pushUndo();
                List<HudLayout.Rect> allRects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
                List<HudLayout.Rect> sel = new ArrayList<>();
                for (HudLayout.Rect rr : allRects) {
                    if (selectedIds.contains(rr.id())) sel.add(rr);
                }
                sel.sort(java.util.Comparator.comparingInt(HudLayout.Rect::y1));
                if (!sel.isEmpty()) {
                    int baseX = sel.getFirst().x1();
                    int curY = sel.getFirst().y1();
                    for (HudLayout.Rect rr : sel) {
                        layout.setPosition(rr.id(), baseX, curY);
                        curY += (rr.y2() - rr.y1()) + 4;
                    }
                    StarClient.getInstance().getConfigManager().saveConfig();
                }
            }));
            actions.add(new ContextAction("⫿ Align Stack Horizontal", () -> {
                pushUndo();
                List<HudLayout.Rect> allRects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
                List<HudLayout.Rect> sel = new ArrayList<>();
                for (HudLayout.Rect rr : allRects) {
                    if (selectedIds.contains(rr.id())) sel.add(rr);
                }
                sel.sort(java.util.Comparator.comparingInt(HudLayout.Rect::x1));
                if (!sel.isEmpty()) {
                    int baseY = sel.getFirst().y1();
                    int curX = sel.getFirst().x1();
                    for (HudLayout.Rect rr : sel) {
                        layout.setPosition(rr.id(), curX, baseY);
                        curX += (rr.x2() - rr.x1()) + 4;
                    }
                    StarClient.getInstance().getConfigManager().saveConfig();
                }
            }));
        }
        actions.add(new ContextAction("✎ Custom Text HUDs", () ->
                Minecraft.getInstance().gui.setScreen(new CustomTextHudScreen(this))));
        if (HudLayout.VANILLA_HOTBAR_CLUSTER.equals(hudId)
                || HudLayout.VANILLA_HOTBAR.equals(hudId)
                || HudLayout.VANILLA_HEALTH_BAR.equals(hudId)
                || HudLayout.VANILLA_FOOD_BAR.equals(hudId)
                || HudLayout.VANILLA_XP_BAR.equals(hudId)) {
            boolean detached = VanillaHudState.isDetachHotbarBars();
            actions.add(new ContextAction(detached ? "⊕ Attach Hotbar Cluster" : "⊖ Detach Individual Bars", () -> {
                pushUndo();
                VanillaHudState.setDetachHotbarBars(!detached);
                selectedIds.clear();
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
        }
        if (HudLayout.VANILLA_HELD_ITEM.equals(hudId)) {
            actions.add(new ContextAction("👁 Hide Held Item Name", () -> {
                VanillaHudState.setHideHeldItemName(true);
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
        } else if (HudLayout.VANILLA_EFFECTS.equals(hudId)) {
            actions.add(new ContextAction("👁 Hide Status Icons", () -> {
                VanillaHudState.setHideVanillaEffects(true);
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
        } else if (module != null && !HudLayout.isVanillaHudId(hudId)) {
            actions.add(new ContextAction("👁 Disable Module", () -> {
                module.setEnabled(false);
                selectedIds.remove(hudId);
                StarClient.getInstance().getConfigManager().saveConfig();
            }));
        }

        this.contextHudId = hudId;
        this.contextX = mouseX;
        this.contextY = mouseY;
        this.contextActions = actions;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        StarClient star = StarClient.getInstance();
        HudLayout layout = star.getHudLayout();
        ClientSettings cs = star.getClientSettings();

        // Handle active context menu clicks
        if (contextHudId != null && !contextActions.isEmpty()) {
            int menuW = 166;
            int itemH = 18;
            int headerH = 16;
            int menuH = headerH + contextActions.size() * itemH + 6;
            int mx = Math.clamp(contextX, 4, Math.max(4, this.width - menuW - 4));
            int my = Math.clamp(contextY, 4, Math.max(4, this.height - menuH - 4));
            if (mouseX >= mx && mouseX <= mx + menuW && mouseY >= my && mouseY <= my + menuH) {
                for (int i = 0; i < contextActions.size(); i++) {
                    int iy = my + headerH + 2 + i * itemH;
                    if (mouseY >= iy && mouseY < iy + itemH) {
                        Runnable run = contextActions.get(i).run();
                        contextHudId = null;
                        contextActions = List.of();
                        run.run();
                        return true;
                    }
                }
                return true;
            }
            contextHudId = null;
            contextActions = List.of();
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                return true;
            }
        }

        // Toolbar Buttons
        int barX = Math.max(4, (this.width - TOOLBAR_WIDTH) / 2);
        int btnY = TOOLBAR_Y + (TOOLBAR_HEIGHT - BTN_HEIGHT) / 2;
        int[] bx = toolbarButtonXs(barX);
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (hovered(bx[0], btnY, THEME_BTN_W, mouseX, mouseY)) {
                Minecraft.getInstance().gui.setScreen(new ThemeStudioScreen(this));
                return true;
            }
            if (hovered(bx[1], btnY, STYLE_BTN_W, mouseX, mouseY)) {
                cs.cycleHudStylePreset();
                star.getConfigManager().saveConfig();
                return true;
            }
            if (hovered(bx[2], btnY, SNAP_BTN_W, mouseX, mouseY)) {
                layout.setSnapGuides(!layout.isSnapGuides());
                star.getConfigManager().saveConfig();
                return true;
            }
            if (hovered(bx[3], btnY, UNDO_BTN_W, mouseX, mouseY)) {
                performUndo();
                return true;
            }
            if (hovered(bx[4], btnY, REDO_BTN_W, mouseX, mouseY)) {
                performRedo();
                return true;
            }
            if (hovered(bx[5], btnY, RESET_BTN_W, mouseX, mouseY)) {
                pushUndo();
                layout.reset();
                selectedIds.clear();
                star.getConfigManager().saveConfig();
                return true;
            }
            if (hovered(bx[6], btnY, DONE_BTN_W, mouseX, mouseY)) {
                Minecraft.getInstance().gui.setScreen(parent);
                return true;
            }
        }

        // Elements interaction (reverse order so top-most widget wins)
        List<HudLayout.Rect> rects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
        boolean shift = (event.modifiers() & InputConstants.MOD_SHIFT) != 0;

        for (int i = rects.size() - 1; i >= 0; i--) {
            HudLayout.Rect r = rects.get(i);
            if (!isHudElementVisible(r.id())) continue;
            if (r.contains(mouseX, mouseY)) {
                if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                    if (!selectedIds.contains(r.id())) {
                        selectedIds.clear();
                        selectedIds.add(r.id());
                        HudLayout.HudGroup grp = layout.getGroupForWidget(r.id());
                        if (grp != null) {
                            selectedIds.addAll(grp.memberIds);
                        }
                    }
                    openContextMenu(r.id(), (int) mouseX, (int) mouseY);
                    return true;
                }

                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    long now = System.currentTimeMillis();
                    if (!shift && r.id().equals(lastClickedId) && (now - lastClickTime) < 280 && !layout.isLocked(r.id())) {
                        pushUndo();
                        layout.resetElement(r.id());
                        star.getConfigManager().saveConfig();
                        this.lastClickedId = null;
                        this.draggingHudId = null;
                        return true;
                    }
                    this.lastClickedId = r.id();
                    this.lastClickTime = now;

                    if (shift) {
                        if (selectedIds.contains(r.id())) {
                            selectedIds.remove(r.id());
                        } else {
                            selectedIds.add(r.id());
                        }
                        return true;
                    }

                    if (!selectedIds.contains(r.id())) {
                        selectedIds.clear();
                        selectedIds.add(r.id());
                        HudLayout.HudGroup grp = layout.getGroupForWidget(r.id());
                        if (grp != null) {
                            selectedIds.addAll(grp.memberIds);
                        }
                    }

                    if (layout.isLocked(r.id())) {
                        return true;
                    }

                    this.draggingHudId = r.id();
                    this.dragStartMouseX = (int) mouseX;
                    this.dragStartMouseY = (int) mouseY;
                    this.dragMoved = false;
                    this.dragStartPositions.clear();
                    this.dragStartSizes.clear();
                    for (HudLayout.Rect other : rects) {
                        if (selectedIds.contains(other.id()) && !layout.isLocked(other.id())) {
                            dragStartPositions.put(other.id(), new int[]{other.x1(), other.y1()});
                            dragStartSizes.put(other.id(), new int[]{other.x2() - other.x1(), other.y2() - other.y1()});
                        }
                    }
                    return true;
                }
            }
        }

        // Empty canvas left-click -> start marquee selection
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (!shift) {
                selectedIds.clear();
            }
            this.marqueeActive = true;
            this.marqueeStartX = (int) mouseX;
            this.marqueeStartY = (int) mouseY;
            this.marqueeCurX = (int) mouseX;
            this.marqueeCurY = (int) mouseY;
            return true;
        }

        return super.mouseClicked(event, action);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (Math.abs(verticalAmount) > 0.001) {
            HudLayout layout = StarClient.getInstance().getHudLayout();
            List<HudLayout.Rect> rects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
            for (int i = rects.size() - 1; i >= 0; i--) {
                HudLayout.Rect r = rects.get(i);
                if (!isHudElementVisible(r.id())) continue;
                if (r.contains(mouseX, mouseY)) {
                    if (layout.isLocked(r.id())) return true;
                    pushUndo();
                    float delta = verticalAmount > 0 ? 0.05f : -0.05f;
                    Set<String> targets = selectedIds.contains(r.id()) ? selectedIds : Set.of(r.id());
                    for (HudLayout.Rect tr : rects) {
                        if (!targets.contains(tr.id()) || layout.isLocked(tr.id())) continue;
                        if (layout.isAuto(tr.id())) {
                            layout.setAnchoredPosition(tr.id(), tr.x1(), tr.y1(), tr.x2() - tr.x1(), tr.y2() - tr.y1(), this.width, this.height);
                        }
                        layout.setScale(tr.id(), layout.getScale(tr.id()) + delta);
                    }
                    StarClient.getInstance().getConfigManager().saveConfig();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        if (this.marqueeActive) {
            this.marqueeCurX = (int) event.x();
            this.marqueeCurY = (int) event.y();
            return true;
        }
        if (this.draggingHudId != null) {
            HudLayout layout = StarClient.getInstance().getHudLayout();
            int[] primaryStart = dragStartPositions.get(this.draggingHudId);
            int[] primarySize = dragStartSizes.get(this.draggingHudId);
            if (primaryStart == null || primarySize == null) return true;

            if (!dragMoved) {
                pushUndo();
                dragMoved = true;
            }

            int rawDx = (int) event.x() - this.dragStartMouseX;
            int rawDy = (int) event.y() - this.dragStartMouseY;
            int newX = primaryStart[0] + rawDx;
            int newY = primaryStart[1] + rawDy;
            int pW = primarySize[0];
            int pH = primarySize[1];

            this.snappedCenterX = false;
            this.snappedCenterY = false;
            this.activeSnapGuideX = null;
            this.activeSnapGuideY = null;

            if (layout.isSnapGuides()) {
                int centerTargetX = (this.width - pW) / 2;
                int centerTargetY = (this.height - pH) / 2;
                int bestDx = SNAP_THRESHOLD + 1;
                Integer snapXVal = null, guideXVal = null;
                boolean centerXHit = false;

                if (Math.abs(newX - centerTargetX) <= SNAP_THRESHOLD) {
                    bestDx = Math.abs(newX - centerTargetX);
                    snapXVal = centerTargetX;
                    centerXHit = true;
                }
                if (Math.abs(newX - 8) < bestDx) {
                    bestDx = Math.abs(newX - 8);
                    snapXVal = 8;
                    guideXVal = 8;
                    centerXHit = false;
                }
                int rightMarginX = this.width - 8 - pW;
                if (Math.abs(newX - rightMarginX) < bestDx) {
                    bestDx = Math.abs(newX - rightMarginX);
                    snapXVal = rightMarginX;
                    guideXVal = this.width - 8;
                    centerXHit = false;
                }

                int bestDy = SNAP_THRESHOLD + 1;
                Integer snapYVal = null, guideYVal = null;
                boolean centerYHit = false;

                if (Math.abs(newY - centerTargetY) <= SNAP_THRESHOLD) {
                    bestDy = Math.abs(newY - centerTargetY);
                    snapYVal = centerTargetY;
                    centerYHit = true;
                }
                if (Math.abs(newY - 8) < bestDy) {
                    bestDy = Math.abs(newY - 8);
                    snapYVal = 8;
                    guideYVal = 8;
                    centerYHit = false;
                }
                int bottomMarginY = this.height - 8 - pH;
                if (Math.abs(newY - bottomMarginY) < bestDy) {
                    bestDy = Math.abs(newY - bottomMarginY);
                    snapYVal = bottomMarginY;
                    guideYVal = this.height - 8;
                    centerYHit = false;
                }

                List<HudLayout.Rect> rects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
                for (HudLayout.Rect other : rects) {
                    if (dragStartPositions.containsKey(other.id()) || !isHudElementVisible(other.id())) continue;
                    int otherCx = (other.x1() + other.x2()) / 2;
                    int otherCy = (other.y1() + other.y2()) / 2;
                    int[][] xCands = {
                            {other.x1(), other.x1()},
                            {other.x2() - pW, other.x2()},
                            {other.x2() + 4, other.x2()},
                            {other.x1() - pW - 4, other.x1()},
                            {otherCx - pW / 2, otherCx}
                    };
                    for (int[] c : xCands) {
                        int d = Math.abs(newX - c[0]);
                        if (d < bestDx && d <= SNAP_THRESHOLD) {
                            bestDx = d;
                            snapXVal = c[0];
                            guideXVal = c[1];
                            centerXHit = false;
                        }
                    }
                    int[][] yCands = {
                            {other.y1(), other.y1()},
                            {other.y2() - pH, other.y2()},
                            {other.y2() + 4, other.y2()},
                            {other.y1() - pH - 4, other.y1()},
                            {otherCy - pH / 2, otherCy}
                    };
                    for (int[] c : yCands) {
                        int d = Math.abs(newY - c[0]);
                        if (d < bestDy && d <= SNAP_THRESHOLD) {
                            bestDy = d;
                            snapYVal = c[0];
                            guideYVal = c[1];
                            centerYHit = false;
                        }
                    }
                }

                if (snapXVal != null) {
                    newX = snapXVal;
                    this.snappedCenterX = centerXHit;
                    this.activeSnapGuideX = guideXVal;
                }
                if (snapYVal != null) {
                    newY = snapYVal;
                    this.snappedCenterY = centerYHit;
                    this.activeSnapGuideY = guideYVal;
                }
            }

            int deltaX = newX - primaryStart[0];
            int deltaY = newY - primaryStart[1];

            for (Map.Entry<String, int[]> entry : dragStartPositions.entrySet()) {
                String id = entry.getKey();
                int[] sp = entry.getValue();
                int[] sz = dragStartSizes.getOrDefault(id, new int[]{40, 18});
                int tx = Math.clamp(sp[0] + deltaX, 0, Math.max(0, this.width - 16));
                int ty = Math.clamp(sp[1] + deltaY, 0, Math.max(0, this.height - 12));
                if (HudLayout.BOSS_BAR.equals(id)) {
                    int targetCenter = tx + sz[0] / 2;
                    layout.setPosition(id, targetCenter - HudLayout.BASE_BOSS_BAR_WIDTH / 2, ty);
                } else {
                    layout.setAnchoredPosition(id, tx, ty, sz[0], sz[1], this.width, this.height);
                }
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.marqueeActive) {
            int mx1 = Math.min(marqueeStartX, marqueeCurX);
            int my1 = Math.min(marqueeStartY, marqueeCurY);
            int mx2 = Math.max(marqueeStartX, marqueeCurX);
            int my2 = Math.max(marqueeStartY, marqueeCurY);
            if (mx2 - mx1 > 4 || my2 - my1 > 4) {
                HudLayout layout = StarClient.getInstance().getHudLayout();
                List<HudLayout.Rect> rects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
                for (HudLayout.Rect r : rects) {
                    if (!isHudElementVisible(r.id())) continue;
                    boolean overlaps = r.x1() <= mx2 && r.x2() >= mx1 && r.y1() <= my2 && r.y2() >= my1;
                    if (overlaps) {
                        selectedIds.add(r.id());
                    }
                }
            }
            this.marqueeActive = false;
            return true;
        }
        if (this.draggingHudId != null) {
            this.draggingHudId = null;
            this.snappedCenterX = false;
            this.snappedCenterY = false;
            this.activeSnapGuideX = null;
            this.activeSnapGuideY = null;
            this.dragStartPositions.clear();
            this.dragStartSizes.clear();
            if (dragMoved) {
                StarClient.getInstance().getConfigManager().saveConfig();
                dragMoved = false;
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        boolean ctrl = event.hasControlDown() || (event.modifiers() & InputConstants.MOD_CONTROL) != 0;
        boolean shift = (event.modifiers() & InputConstants.MOD_SHIFT) != 0;

        if (key == InputConstants.KEY_ESCAPE) {
            if (contextHudId != null) {
                contextHudId = null;
                contextActions = List.of();
                return true;
            }
            Minecraft.getInstance().gui.setScreen(parent);
            return true;
        }
        if (ctrl && key == InputConstants.KEY_Z) {
            if (shift) {
                performRedo();
            } else {
                performUndo();
            }
            return true;
        }
        if (ctrl && key == InputConstants.KEY_Y) {
            performRedo();
            return true;
        }

        int dx = 0, dy = 0;
        int step = ctrl ? 10 : (shift ? 5 : 1);
        if (key == InputConstants.KEY_LEFT) dx = -step;
        else if (key == InputConstants.KEY_RIGHT) dx = step;
        else if (key == InputConstants.KEY_UP) dy = -step;
        else if (key == InputConstants.KEY_DOWN) dy = step;

        if ((dx != 0 || dy != 0) && !selectedIds.isEmpty()) {
            HudLayout layout = StarClient.getInstance().getHudLayout();
            List<HudLayout.Rect> rects = HudLayout.computeRects(this.font, getActiveModules(), this.width, this.height, layout);
            boolean anyMoved = false;
            for (HudLayout.Rect r : rects) {
                if (!selectedIds.contains(r.id()) || layout.isLocked(r.id())) continue;
                if (!anyMoved) {
                    pushUndo();
                    anyMoved = true;
                }
                int w = r.x2() - r.x1();
                int h = r.y2() - r.y1();
                int nx = Math.clamp(r.x1() + dx, 0, Math.max(0, this.width - 16));
                int ny = Math.clamp(r.y1() + dy, 0, Math.max(0, this.height - 12));
                if (HudLayout.BOSS_BAR.equals(r.id())) {
                    layout.setPosition(r.id(), (nx + w / 2) - HudLayout.BASE_BOSS_BAR_WIDTH / 2, ny);
                } else {
                    layout.setAnchoredPosition(r.id(), nx, ny, w, h, this.width, this.height);
                }
            }
            if (anyMoved) {
                StarClient.getInstance().getConfigManager().saveConfig();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private List<Module> getActiveModules() {
        return StarClient.getInstance().getModuleManager().getModules().stream()
                .filter(Module::isEnabled)
                .collect(Collectors.toList());
    }

    private static boolean needsGenericCardPreview(String id) {
        return !id.equals(HudLayout.SCOREBOARD)
                && !id.equals(HudLayout.BOSS_BAR)
                && !id.equals(HudLayout.INVENTORY)
                && !id.equals(HudLayout.MINIMAP)
                && !id.equals(HudLayout.ITEM_COUNTER)
                && !id.equals(HudLayout.BLOCK_INFO)
                && !id.equals(HudLayout.PINNED_NOTES)
                && !id.equals(HudLayout.STOPWATCH)
                && !id.equals(HudLayout.SOUND_RADAR)
                && !id.equals(HudLayout.DEATH_RECAP)
                && !id.equals(HudLayout.TEAM_HEALTH)
                && !id.equals(HudLayout.BEDWARS_TIMERS)
                && !id.equals(HudLayout.BEDWARS_UPGRADES)
                && !id.equals(HudLayout.LOOT_FEED)
                && !id.equals(HudLayout.MEDIA_HUD)
                && !id.equals(HudLayout.BOTTLENECK_HUD);
    }

    private static boolean isHudElementVisible(String id) {
        if (HudLayout.isVanillaHudId(id)) {
            return VanillaHudState.isEnabled();
        }
        ModuleManager moduleManager = StarClient.getInstance().getModuleManager();
        int customIdx = net.starclient.module.CustomTextHudManager.indexForHudId(id);
        if (customIdx >= 0) {
            Module ctMod = moduleManager.getModuleByName("Custom Text HUD");
            net.starclient.module.CustomTextHudManager.TextCard card = net.starclient.module.CustomTextHudManager.getCard(customIdx);
            return ctMod != null && ctMod.isEnabled() && card != null && card.enabled;
        }
        Module module = moduleManager.getModuleByName(moduleNameForHudElement(id));
        if (module == null || !module.isEnabled()) return false;
        if (id.equals(HudLayout.INVENTORY)) {
            net.starclient.setting.Setting<?> s = module.getSetting("Show HUD Widget");
            return s == null || !Boolean.FALSE.equals(s.getValue());
        }
        return true;
    }

    public static String moduleNameForHudElement(String id) {
        if (HudLayout.isVanillaHudId(id)) {
            return "Vanilla HUD";
        }
        return switch (id) {
            case HudLayout.FPS -> "FPS Display";
            case HudLayout.PING -> "Ping Display";
            case HudLayout.COORDINATES -> "Coordinates";
            case HudLayout.ARRAYLIST -> "Active Modules";
            case HudLayout.KEYSTROKES -> "Keystrokes";
            case HudLayout.ARMOR -> "Armor HUD";
            case HudLayout.CPS -> "CPS Display";
            case HudLayout.REACH -> "Reach Display";
            case HudLayout.SPEED -> "Speedometer";
            case HudLayout.COMBO -> "Combo Counter";
            case HudLayout.CLOCK -> "Clock Display";
            case HudLayout.COMPASS -> "Compass Display";
            case HudLayout.SERVER_INFO -> "Server Info";
            case HudLayout.MEMORY -> "Memory Display";
            case HudLayout.MINIMAP -> "Minimap";
            case HudLayout.WORLD_INFO -> "World Info";
            case HudLayout.ITEM_COUNTER -> "Item Counter";
            case HudLayout.BLOCK_INFO -> "Block Info";
            case HudLayout.PINNED_NOTES -> "Pinned Notes";
            case HudLayout.STOPWATCH -> "Stopwatch & Timer";
            case HudLayout.SOUND_RADAR -> "Sound Radar";
            case HudLayout.POTIONS -> "Potion Effects";
            case HudLayout.TARGET_HUD -> "Target HUD";
            case HudLayout.SCOREBOARD -> "Scoreboard";
            case HudLayout.BOSS_BAR -> "Boss Bar";
            case HudLayout.INVENTORY -> "Inventory HUD";
            case HudLayout.DEATH_RECAP -> "Death Recap";
            case HudLayout.TEAM_HEALTH -> "Team Health";
            case HudLayout.BEDWARS_TIMERS -> "Bedwars Timers";
            case HudLayout.BEDWARS_UPGRADES -> "Bedwars Upgrades";
            case HudLayout.LOOT_FEED -> "Loot Feed";
            case HudLayout.MEDIA_HUD -> "Now Playing";
            case HudLayout.BOTTLENECK_HUD -> "Bottleneck HUD";
            case HudLayout.CUSTOM_TEXT_1, HudLayout.CUSTOM_TEXT_2, HudLayout.CUSTOM_TEXT_3,
                 HudLayout.CUSTOM_TEXT_4, HudLayout.CUSTOM_TEXT_5, HudLayout.CUSTOM_TEXT_6 -> "Custom Text HUD";
            default -> "";
        };
    }

    private static String moduleDisplayNameFor(String id) {
        return switch (id) {
            case HudLayout.VANILLA_ACTION_BAR -> "Action Bar";
            case HudLayout.VANILLA_TITLE -> "Title & Subtitle";
            case HudLayout.VANILLA_HELD_ITEM -> "Held Item Name";
            case HudLayout.VANILLA_EFFECTS -> "Status Icons";
            case HudLayout.VANILLA_HOTBAR_CLUSTER -> "Hotbar & Status";
            case HudLayout.VANILLA_HOTBAR -> "Hotbar";
            case HudLayout.VANILLA_HEALTH_BAR -> "Health & Armor";
            case HudLayout.VANILLA_FOOD_BAR -> "Food & Air";
            case HudLayout.VANILLA_XP_BAR -> "XP Bar";
            case HudLayout.VANILLA_CHAT -> "Chat Box";
            case HudLayout.CUSTOM_TEXT_1 -> "Custom Text 1";
            case HudLayout.CUSTOM_TEXT_2 -> "Custom Text 2";
            case HudLayout.CUSTOM_TEXT_3 -> "Custom Text 3";
            case HudLayout.CUSTOM_TEXT_4 -> "Custom Text 4";
            case HudLayout.CUSTOM_TEXT_5 -> "Custom Text 5";
            case HudLayout.CUSTOM_TEXT_6 -> "Custom Text 6";
            default -> {
                String name = moduleNameForHudElement(id);
                yield name.isEmpty() ? id : name;
            }
        };
    }

    private static String previewTextFor(String id) {
        return switch (id) {
            case HudLayout.FPS -> "FPS: 144";
            case HudLayout.PING -> "Ping: 24ms";
            case HudLayout.COORDINATES -> "XYZ: 120, 64, -85";
            case HudLayout.ARRAYLIST -> "Active Modules";
            case HudLayout.KEYSTROKES -> "WASD";
            case HudLayout.ARMOR -> "Armor HUD";
            case HudLayout.CPS -> "CPS: 12 | 8";
            case HudLayout.REACH -> "Reach: 2.84 b";
            case HudLayout.SPEED -> "Speed: 5.61 m/s";
            case HudLayout.COMBO -> "Combo: 4 hits";
            case HudLayout.CLOCK -> "🕒 15:45:00";
            case HudLayout.COMPASS -> "🧭 N • 0°";
            case HudLayout.SERVER_INFO -> "Server: mc.hypixel.net";
            case HudLayout.MEMORY -> "RAM: 42%";
            case HudLayout.WORLD_INFO -> "Biome: Plains • Day 42";
            case HudLayout.BLOCK_INFO -> "Grass Block • ✔ Harvestable";
            case HudLayout.PINNED_NOTES -> "📌 Pinned Notes";
            case HudLayout.STOPWATCH -> "⏱ 00:00.0";
            case HudLayout.SOUND_RADAR -> "🔊 Sound Radar";
            case HudLayout.POTIONS -> "Speed II (01:30)";
            case HudLayout.TARGET_HUD -> "Target HUD";
            case HudLayout.SCOREBOARD -> "Scoreboard";
            case HudLayout.BOSS_BAR -> "Boss Bar";
            case HudLayout.INVENTORY -> "Inventory HUD";
            case HudLayout.DEATH_RECAP -> "💀 Death Recap";
            case HudLayout.TEAM_HEALTH -> "👥 Team Health";
            case HudLayout.BEDWARS_TIMERS -> "💎 Bedwars Timers";
            case HudLayout.BEDWARS_UPGRADES -> "⚔ Bedwars Upgrades";
            case HudLayout.LOOT_FEED -> "🎒 Loot Feed";
            case HudLayout.MEDIA_HUD -> "♪ Now Playing";
            case HudLayout.BOTTLENECK_HUD -> "⚡ GPU · 1% 118 · 85% Res";
            case HudLayout.CUSTOM_TEXT_1, HudLayout.CUSTOM_TEXT_2, HudLayout.CUSTOM_TEXT_3,
                 HudLayout.CUSTOM_TEXT_4, HudLayout.CUSTOM_TEXT_5, HudLayout.CUSTOM_TEXT_6 -> {
                int idx = net.starclient.module.CustomTextHudManager.indexForHudId(id);
                String[] lines = net.starclient.module.CustomTextHudManager.getResolvedLines(idx, Minecraft.getInstance());
                yield lines.length > 0 ? lines[0] : ("Custom Text " + (idx + 1));
            }
            default -> id;
        };
    }

    private static boolean hovered(int x, int y, int w, double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + HudEditorScreen.BTN_HEIGHT;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

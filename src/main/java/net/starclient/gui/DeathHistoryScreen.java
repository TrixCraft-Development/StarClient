package net.starclient.gui;

import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.DeathHistoryManager;
import net.starclient.module.WaypointsState;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Locale;

/**
 * Glassmorphic Death History & Dropped-Loot Log modal ("Death History" PLAYER module):
 * Shows a chronological death timeline on the left and a full visual snapshot of dropped
 * armor, offhand, and inventory items on the right, with 1-click Waypoint & Copy Coords.
 */
public class DeathHistoryScreen extends Screen {

    private static final int ENTRY_H = 38;

    private final Screen parent;
    private boolean currentWorldOnly = true;
    private int selectedIdx = 0;
    private double leftScroll = 0.0;
    private double lootScroll = 0.0;

    private List<DeathHistoryManager.DeathEntry> entries = List.of();

    // Cached geometry
    private int panelX, panelY, panelW, panelH;
    private int leftX, leftW, rightX, rightW, bodyTop, bodyBottom;
    private int filterBtnX, filterBtnY, filterBtnW;
    private int closeBtnX, closeBtnY;
    private int wpBtnX, wpBtnY, wpBtnW;
    private int copyBtnX, copyBtnY, copyBtnW;
    private int delBtnX, delBtnY, delBtnW;

    private String statusMsg = "";
    private long statusUntilMs = 0L;

    public DeathHistoryScreen(Screen parent) {
        super(Component.literal("Death History & Loot Log"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        refreshEntries();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void refreshEntries() {
        Minecraft mc = Minecraft.getInstance();
        this.entries = DeathHistoryManager.getEntries(mc, this.currentWorldOnly);
        if (this.entries.isEmpty()) {
            this.selectedIdx = -1;
        } else {
            this.selectedIdx = Math.clamp(this.selectedIdx, 0, this.entries.size() - 1);
        }
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float a = graphics.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
    //?}
        Minecraft mc = Minecraft.getInstance();
        graphics.fill(0, 0, this.width, this.height, 0x88060A14);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs != null ? cs.getMenuAccentColor() : 0xFF38BDF8;
        int bg = cs != null ? (0xF2000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF)) : 0xF20F172A;
        int bgDark = cs != null ? cs.getMenuBackgroundDarkColor() : 0xFF0A101E;
        int surface = cs != null ? cs.getMenuSurfaceColor() : 0xFF162032;
        int surfaceHov = cs != null ? cs.getMenuSurfaceHoverColor() : 0xFF1E293B;
        int border = cs != null ? cs.getMenuBorderColor() : 0xFF334155;

        this.panelW = Math.min(550, this.width - 28);
        this.panelH = Math.min(350, this.height - 28);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;

        GuiRenderUtils.drawDropShadow(graphics, panelX, panelY, panelW, panelH, 8, 8, 150);
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, panelW, panelH, 8, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, panelX, panelY, panelW, panelH, 8, border);

        // Header
        int headerH = 28;
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, panelW, headerH, 8, surface);
        graphics.fill(panelX, panelY + headerH - 1, panelX + panelW, panelY + headerH, border);
        GuiRenderUtils.drawText(graphics, this.font, "💀 Death History & Loot Log", panelX + 10, panelY + 10, 0xFFF87171, true);

        // Close button
        this.closeBtnX = panelX + panelW - 22;
        this.closeBtnY = panelY + 6;
        boolean closeHov = hovered(mouseX, mouseY, closeBtnX, closeBtnY, 16, 16);
        GuiRenderUtils.fillRoundedRect(graphics, closeBtnX, closeBtnY, 16, 16, 4, closeHov ? 0x66EF4444 : bgDark);
        GuiRenderUtils.drawCenteredText(graphics, this.font, "✕", closeBtnX + 8, closeBtnY + 4, closeHov ? 0xFFFCA5A5 : 0xFF94A3B8);

        // Filter toggle: This World / All Worlds
        String filterLbl = this.currentWorldOnly ? "Scope: This World" : "Scope: All Worlds";
        this.filterBtnW = this.font.width(filterLbl) + 12;
        this.filterBtnX = closeBtnX - filterBtnW - 6;
        this.filterBtnY = panelY + 6;
        boolean fHov = hovered(mouseX, mouseY, filterBtnX, filterBtnY, filterBtnW, 16);
        GuiRenderUtils.fillRoundedRect(graphics, filterBtnX, filterBtnY, filterBtnW, 16, 4, fHov ? surfaceHov : bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, filterBtnX, filterBtnY, filterBtnW, 16, 4, fHov ? accent : border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, filterLbl, filterBtnX + filterBtnW / 2, filterBtnY + 4, 0xFFE2E8F0);

        this.bodyTop = panelY + headerH + 8;
        this.bodyBottom = panelY + panelH - 18;
        int bodyH = Math.max(80, bodyBottom - bodyTop);
        int innerW = panelW - 20;
        this.leftX = panelX + 10;
        this.leftW = (int) (innerW * 0.40);
        this.rightX = this.leftX + this.leftW + 8;
        this.rightW = panelX + panelW - 10 - this.rightX;

        GuiRenderUtils.fillRoundedRect(graphics, leftX, bodyTop, leftW, bodyH, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, leftX, bodyTop, leftW, bodyH, 6, border);

        GuiRenderUtils.fillRoundedRect(graphics, rightX, bodyTop, rightW, bodyH, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, rightX, bodyTop, rightW, bodyH, 6, border);

        if (this.entries.isEmpty()) {
            GuiRenderUtils.drawCenteredText(graphics, this.font, "No deaths recorded yet!",
                    panelX + panelW / 2, bodyTop + bodyH / 2 - 8, accent);
            GuiRenderUtils.drawCenteredText(graphics, this.font, "Future deaths will log coordinates, cause, XP, and dropped gear here.",
                    panelX + panelW / 2, bodyTop + bodyH / 2 + 6, 0xFF94A3B8);
        } else {
            renderTimeline(graphics, mouseX, mouseY, bodyH, accent, surface, surfaceHov);
            renderDetails(graphics, mc, mouseX, mouseY, bodyH, accent, surface, surfaceHov, border);
        }

        // Bottom status/hint bar
        boolean hasStatus = !statusMsg.isEmpty() && System.currentTimeMillis() < statusUntilMs;
        String bottom = hasStatus ? statusMsg : "Select a death to inspect dropped armor & items • Hover loot items for enchants";
        GuiRenderUtils.drawCenteredText(graphics, this.font,
                GuiRenderUtils.truncate(this.font, bottom, panelW - 20),
                panelX + panelW / 2, panelY + panelH - 12, hasStatus ? 0xFF34D399 : 0xFF64748B);
    }

    private void renderTimeline(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int bodyH,
                                int accent, int surface, int surfaceHov) {
        int innerH = bodyH - 8;
        int totalH = Math.max(0, this.entries.size() * (ENTRY_H + 4) - 4);
        int maxScroll = Math.max(0, totalH - innerH);
        this.leftScroll = Math.clamp(this.leftScroll, 0.0, maxScroll);

        graphics.enableScissor(leftX + 3, bodyTop + 3, leftX + leftW - 3, bodyBottom - 3);
        int ry = (int) Math.round(bodyTop + 5 - this.leftScroll);
        int rx = leftX + 5;
        int rw = leftW - (maxScroll > 0 ? 14 : 10);

        for (int i = 0; i < this.entries.size(); i++) {
            DeathHistoryManager.DeathEntry e = this.entries.get(i);
            if (ry + ENTRY_H >= bodyTop && ry <= bodyBottom) {
                boolean sel = (i == this.selectedIdx);
                boolean hov = mouseY >= bodyTop + 3 && mouseY <= bodyBottom - 3
                        && hovered(mouseX, mouseY, rx, ry, rw, ENTRY_H);
                GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, ENTRY_H, 4,
                        sel ? 0x3AEF4444 : (hov ? surfaceHov : surface));
                GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, ENTRY_H, 4,
                        sel ? 0xFFEF4444 : (hov ? 0x88EF4444 : 0x22FFFFFF));
                // Left red accent bar
                GuiRenderUtils.fillRoundedRect(graphics, rx + 2, ry + 4, 2, ENTRY_H - 8, 1, sel ? 0xFFEF4444 : 0x99F87171);

                String dimTag = "[" + WaypointsState.formatDimensionShort(e.dimension()) + "]";
                int dw = this.font.width(dimTag);
                String causeClip = GuiRenderUtils.truncate(this.font, e.cause(), rw - dw - 14);
                graphics.text(this.font, causeClip, rx + 8, ry + 5, sel ? 0xFFFFFFFF : 0xFFE2E8F0, false);
                graphics.text(this.font, dimTag, rx + rw - dw - 5, ry + 5, 0xFFFCA5A5, false);

                String coords = e.x() + ", " + e.y() + ", " + e.z() + " • " + e.xpLevels() + " lvls";
                graphics.text(this.font, GuiRenderUtils.truncate(this.font, coords, rw - 14), rx + 8, ry + 16, 0xFF94A3B8, false);

                String meta = e.formattedTime() + "  •  " + e.totalItemCount() + " items";
                graphics.text(this.font, GuiRenderUtils.truncate(this.font, meta, rw - 14), rx + 8, ry + 27, 0xFF64748B, false);
            }
            ry += ENTRY_H + 4;
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int sbX = leftX + leftW - 5;
            int thumbH = Math.max(16, (int) ((double) innerH * innerH / Math.max(1, totalH)));
            int thumbY = bodyTop + 4 + (int) ((innerH - thumbH) * (this.leftScroll / maxScroll));
            GuiRenderUtils.fillRoundedRect(graphics, sbX, bodyTop + 4, 2, innerH, 1, 0x22FFFFFF);
            GuiRenderUtils.fillRoundedRect(graphics, sbX, thumbY, 2, thumbH, 1, accent);
        }
    }

    private void renderDetails(GuiGraphicsExtractor graphics, Minecraft mc, int mouseX, int mouseY, int bodyH,
                               int accent, int surface, int surfaceHov, int border) {
        if (this.selectedIdx < 0 || this.selectedIdx >= this.entries.size()) return;
        DeathHistoryManager.DeathEntry e = this.entries.get(this.selectedIdx);

        int pad = 8;
        int x = rightX + pad;
        int w = rightW - pad * 2;
        int y = bodyTop + 7;

        // Title & Time
        String cause = GuiRenderUtils.truncate(this.font, e.cause(), w - 70);
        graphics.text(this.font, cause, x, y, 0xFFF8FAFC, true);
        String ts = e.formattedTime();
        graphics.text(this.font, ts, x + w - this.font.width(ts), y, 0xFF94A3B8, false);
        y += 13;

        // Coordinates + Distance + XP
        String dimShort = WaypointsState.formatDimensionShort(e.dimension());
        String distStr = "";
        if (mc.player != null && mc.level != null && e.dimension().equals(WaypointsState.getCurrentDimension(mc))) {
            int d = (int) Math.round(Math.hypot(e.x() - mc.player.getX(), e.z() - mc.player.getZ()));
            distStr = " (" + d + "m away)";
        }
        String info = String.format(Locale.US, "XYZ: %d, %d, %d [%s]%s • %d XP lvls",
                e.x(), e.y(), e.z(), dimShort, distStr, e.xpLevels());
        graphics.text(this.font, GuiRenderUtils.truncate(this.font, info, w), x, y, 0xFFCBD5E1, false);
        y += 14;

        // Action Buttons Row: [📌 Pin Waypoint] [📋 Copy Coords] [🗑 Delete]
        int btnH = 18;
        String wpTxt = "📌 Pin Waypoint";
        String cpTxt = "📋 Copy Coords";
        String delTxt = "🗑";
        this.wpBtnW = this.font.width(wpTxt) + 12;
        this.copyBtnW = this.font.width(cpTxt) + 12;
        this.delBtnW = 20;
        this.wpBtnX = x;
        this.wpBtnY = y;
        this.copyBtnX = wpBtnX + wpBtnW + 5;
        this.copyBtnY = y;
        this.delBtnX = x + w - delBtnW;
        this.delBtnY = y;

        drawActionBtn(graphics, wpBtnX, wpBtnY, wpBtnW, btnH, wpTxt, mouseX, mouseY, surface, surfaceHov, accent, accent);
        drawActionBtn(graphics, copyBtnX, copyBtnY, copyBtnW, btnH, cpTxt, mouseX, mouseY, surface, surfaceHov, border, 0xFFE2E8F0);
        drawActionBtn(graphics, delBtnX, delBtnY, delBtnW, btnH, delTxt, mouseX, mouseY, 0x33EF4444, 0x66EF4444, 0xAAEF4444, 0xFFFCA5A5);
        y += btnH + 8;

        graphics.fill(x, y, x + w, y + 1, border);
        y += 6;

        // Equipped Armor + Offhand Strip
        graphics.text(this.font, "Armor & Offhand:", x, y, 0xFF94A3B8, false);
        y += 11;

        DeathHistoryManager.LootItem hoveredLoot = null;
        int slotSize = 20;
        String[] slotHints = {"H", "C", "L", "B"};
        for (int i = 0; i < 4; i++) {
            int sx = x + i * (slotSize + 4);
            DeathHistoryManager.LootItem li = (e.armor() != null && i < e.armor().size()) ? e.armor().get(i) : null;
            boolean hov = renderLootSlot(graphics, sx, y, slotSize, li, slotHints[i], mouseX, mouseY, surface, accent);
            if (hov && li != null) hoveredLoot = li;
        }
        int offX = x + 4 * (slotSize + 4) + 10;
        boolean offHov = renderLootSlot(graphics, offX, y, slotSize, e.offhand(), "O", mouseX, mouseY, surface, accent);
        if (offHov && e.offhand() != null) hoveredLoot = e.offhand();
        y += slotSize + 8;

        // Inventory Items Grid
        int invCount = e.items() != null ? e.items().size() : 0;
        graphics.text(this.font, "Carried Inventory (" + invCount + " stacks):", x, y, 0xFF94A3B8, false);
        y += 11;

        int gridTop = y;
        int gridBottom = bodyBottom - 6;
        int gridH = Math.max(24, gridBottom - gridTop);
        int cols = Math.max(1, (w - 4) / (slotSize + 3));
        int rows = (invCount + cols - 1) / cols;
        int totalGridH = rows * (slotSize + 3);
        int maxLootScroll = Math.max(0, totalGridH - gridH);
        this.lootScroll = Math.clamp(this.lootScroll, 0.0, maxLootScroll);

        graphics.enableScissor(rightX + 4, gridTop, rightX + rightW - 4, gridBottom);
        if (invCount == 0) {
            GuiRenderUtils.drawCenteredText(graphics, this.font, "No carried items recorded",
                    rightX + rightW / 2, gridTop + gridH / 2 - 4, 0xFF64748B);
        } else {
            for (int i = 0; i < invCount; i++) {
                int col = i % cols;
                int row = i / cols;
                int sx = x + col * (slotSize + 3);
                int sy = (int) Math.round(gridTop + row * (slotSize + 3) - this.lootScroll);
                if (sy + slotSize < gridTop || sy > gridBottom) continue;
                DeathHistoryManager.LootItem li = e.items().get(i);
                boolean inGrid = mouseY >= gridTop && mouseY <= gridBottom;
                boolean hov = renderLootSlot(graphics, sx, sy, slotSize, li, "", inGrid ? mouseX : -1, inGrid ? mouseY : -1, surface, accent);
                if (hov) hoveredLoot = li;
            }
        }
        graphics.disableScissor();

        // Hovered Loot Item Tooltip
        if (hoveredLoot != null) {
            graphics.nextStratum();
            String l1 = hoveredLoot.displayName() + (hoveredLoot.count() > 1 ? (" ×" + hoveredLoot.count()) : "");
            String l2 = hoveredLoot.enchantSummary();
            int tw = Math.max(this.font.width(l1), l2.isEmpty() ? 0 : this.font.width(l2)) + 12;
            int th = l2.isEmpty() ? 16 : 27;
            int tx = Math.clamp(mouseX + 10, 6, Math.max(6, this.width - tw - 6));
            int ty = Math.clamp(mouseY - th - 4, 6, Math.max(6, this.height - th - 6));
            GuiRenderUtils.fillRoundedRect(graphics, tx, ty, tw, th, 4, 0xF20B1120);
            GuiRenderUtils.drawRoundedOutline(graphics, tx, ty, tw, th, 4, accent);
            graphics.text(this.font, l1, tx + 6, ty + 4, 0xFFF8FAFC, true);
            if (!l2.isEmpty()) {
                graphics.text(this.font, l2, tx + 6, ty + 15, 0xFFC4B5FD, false);
            }
        }
    }

    private boolean renderLootSlot(GuiGraphicsExtractor graphics, int sx, int sy, int size,
                                   DeathHistoryManager.LootItem li, String emptyHint,
                                   int mouseX, int mouseY, int surface, int accent) {
        boolean hov = hovered(mouseX, mouseY, sx, sy, size, size);
        GuiRenderUtils.fillRoundedRect(graphics, sx, sy, size, size, 3, surface);
        boolean enchanted = li != null && li.enchantSummary() != null && !li.enchantSummary().isEmpty();
        int outline = hov ? accent : (enchanted ? 0x88A78BFA : 0x26FFFFFF);
        GuiRenderUtils.drawRoundedOutline(graphics, sx, sy, size, size, 3, outline);
        if (li != null) {
            ItemStack stack = DeathHistoryManager.resolveIcon(li.itemId());
            stack.setCount(Math.max(1, li.count()));
            graphics.item(stack, sx + 2, sy + 2);
            if (li.count() > 1) {
                String c = String.valueOf(li.count());
                graphics.text(this.font, c, sx + size - this.font.width(c) - 1, sy + size - 9, 0xFFFFFFFF, true);
            }
        } else if (!emptyHint.isEmpty()) {
            GuiRenderUtils.drawCenteredText(graphics, this.font, emptyHint, sx + size / 2, sy + 6, 0x4464748B);
        }
        return hov;
    }

    private void drawActionBtn(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String txt,
                               int mouseX, int mouseY, int bg, int hovBg, int border, int txtCol) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, h);
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, h, 4, hov ? hovBg : bg);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, h, 4, border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, txt, x + w / 2, y + 5, txtCol);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        Minecraft mc = Minecraft.getInstance();

        if (hovered(mx, my, closeBtnX, closeBtnY, 16, 16)) {
            playClick();
            this.onClose();
            return true;
        }
        if (hovered(mx, my, filterBtnX, filterBtnY, filterBtnW, 16)) {
            playClick();
            this.currentWorldOnly = !this.currentWorldOnly;
            this.leftScroll = 0.0;
            this.lootScroll = 0.0;
            refreshEntries();
            return true;
        }

        // Timeline click
        if (hovered(mx, my, leftX, bodyTop, leftW, bodyBottom - bodyTop)) {
            int ry = (int) Math.round(bodyTop + 5 - this.leftScroll);
            int rx = leftX + 5;
            int rw = leftW - 10;
            for (int i = 0; i < this.entries.size(); i++) {
                if (hovered(mx, my, rx, ry, rw, ENTRY_H)) {
                    playClick();
                    this.selectedIdx = i;
                    this.lootScroll = 0.0;
                    return true;
                }
                ry += ENTRY_H + 4;
            }
        }

        // Action buttons for selected death
        if (this.selectedIdx >= 0 && this.selectedIdx < this.entries.size()) {
            DeathHistoryManager.DeathEntry e = this.entries.get(this.selectedIdx);
            if (hovered(mx, my, wpBtnX, wpBtnY, wpBtnW, 18)) {
                playClick();
                WaypointsState.addWaypoint("Death (" + e.formattedTime() + ")", e.x(), e.y(), e.z(),
                        e.dimension(), e.worldKey(), 0xFFEF4444);
                setStatus("✓ Pinned red Death Waypoint at " + e.x() + ", " + e.y() + ", " + e.z());
                ToastNotificationManager.pushToast("death_wp", "Death Waypoint Saved",
                        e.x() + ", " + e.y() + ", " + e.z(), "DEATH LOG", 0xFFEF4444);
                return true;
            }
            if (hovered(mx, my, copyBtnX, copyBtnY, copyBtnW, 18)) {
                playClick();
                String coords = e.x() + " " + e.y() + " " + e.z();
                mc.keyboardHandler.setClipboard(coords);
                setStatus("✓ Copied coordinates: " + coords);
                return true;
            }
            if (hovered(mx, my, delBtnX, delBtnY, delBtnW, 18)) {
                playClick();
                DeathHistoryManager.deleteEntry(e.id());
                refreshEntries();
                setStatus("🗑 Deleted death entry");
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (hovered(mouseX, mouseY, leftX, bodyTop, leftW, bodyBottom - bodyTop)) {
            this.leftScroll -= verticalAmount * 22.0;
            return true;
        }
        if (hovered(mouseX, mouseY, rightX, bodyTop, rightW, bodyBottom - bodyTop)) {
            this.lootScroll -= verticalAmount * 22.0;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    private void setStatus(String msg) {
        this.statusMsg = msg;
        this.statusUntilMs = System.currentTimeMillis() + 3000L;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean hovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}

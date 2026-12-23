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
import net.starclient.module.CustomTextHudManager;
import net.starclient.module.Module;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.util.Locale;

/**
 * Interactive editor for Star Client's 6 Custom Variable Text HUD cards.
 * Supports multi-line templates ({@code \n}), {@code &} color codes, clickable token chips,
 * live rendered preview, and a direct single-card Move Mode.
 */
public class CustomTextHudScreen extends Screen {
    private static final int SNAP_THRESHOLD = 6;

    private final Screen parent;
    private int selectedCard = 0;
    private boolean editorFocused = true;
    private String statusMsg = "";
    private long statusAtMs = 0L;

    // Direct single-card Move Mode state
    private boolean moveMode = false;
    private boolean draggingCard = false;
    private int dragStartMouseX, dragStartMouseY;
    private int dragStartCardX, dragStartCardY;
    private boolean snappedX = false;
    private boolean snappedY = false;

    public CustomTextHudScreen(Screen parent) {
        this(parent, 0);
    }

    public CustomTextHudScreen(Screen parent, int initialCard) {
        super(Component.literal("Custom Text HUD Editor"));
        this.parent = parent;
        this.selectedCard = Math.clamp(initialCard, 0, CustomTextHudManager.CARD_COUNT - 1);
    }

    private void flashStatus(String msg) {
        this.statusMsg = msg;
        this.statusAtMs = System.currentTimeMillis();
    }

    private static void ensureModuleEnabled() {
        Module mod = CustomTextHudManager.getModule();
        if (mod != null && !mod.isEnabled()) {
            mod.setEnabled(true);
        }
    }

    private int[] bounds() {
        int pw = Math.min(680, this.width - 36);
        int ph = Math.min(410, this.height - 32);
        return new int[]{(this.width - pw) / 2, (this.height - ph) / 2, pw, ph};
    }

    private int[] activeCardRect() {
        Minecraft mc = Minecraft.getInstance();
        HudLayout layout = StarClient.getInstance().getHudLayout();
        String hudId = CustomTextHudManager.HUD_IDS[selectedCard];
        int[] sz = CustomTextHudRenderer.measureCard(this.font, selectedCard, mc);
        float scale = layout.getScale(hudId);
        int x = layout.effectiveX(hudId, this.width, sz[0]);
        int y = layout.effectiveY(hudId, this.height);
        int w = Math.max(16, Math.round(sz[0] * scale));
        int h = Math.max(12, Math.round(sz[1] * scale));
        return new int[]{x, y, w, h, sz[0], sz[1]};
    }

    private void enterMoveMode() {
        CustomTextHudManager.TextCard card = CustomTextHudManager.getCard(selectedCard);
        if (card != null && !card.enabled) {
            card.enabled = true;
        }
        ensureModuleEnabled();
        CustomTextHudManager.save();
        this.moveMode = true;
        this.draggingCard = false;
        this.editorFocused = false;
        this.snappedX = false;
        this.snappedY = false;
    }

    private void exitMoveMode(boolean save) {
        this.moveMode = false;
        this.draggingCard = false;
        this.snappedX = false;
        this.snappedY = false;
        if (save && StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
            flashStatus("Saved position for Card " + (selectedCard + 1) + ".");
        }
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
        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bgMain = cs.getMenuBackgroundColor();
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        if (this.moveMode) {
            renderMoveMode(extractor, mouseX, mouseY, accent, accentDark, bgDark, surface, surfaceHover, border);
            return;
        }

        extractor.fill(0, 0, this.width, this.height, 0xA8020617);

        int[] b = bounds();
        int sx = b[0], sy = b[1], pw = b[2], ph = b[3];
        GuiRenderUtils.drawDropShadow(extractor, sx, sy, pw, ph, 10, 8, 125);
        GuiRenderUtils.fillRoundedRect(extractor, sx, sy, pw, ph, 10, bgMain);
        GuiRenderUtils.drawRoundedOutline(extractor, sx, sy, pw, ph, 10, border);

        // Header
        GuiRenderUtils.fillRoundedRect(extractor, sx, sy, pw, 42, 10, bgDark);
        extractor.fill(sx, sy + 41, sx + pw, sy + 42, border);

        int btnY = sy + 10;
        boolean backHov = isHovered(mouseX, mouseY, sx + 10, btnY, 54, 22);
        GuiRenderUtils.fillRoundedRect(extractor, sx + 10, btnY, 54, 22, 5, backHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, sx + 10, btnY, 54, 22, 5, backHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", sx + 37, btnY + 7, 0xFFF8FAFC);

        GuiRenderUtils.drawText(extractor, this.font, "✎ Custom Text HUD Editor", sx + 74, sy + 11, 0xFFF8FAFC, true);
        GuiRenderUtils.drawText(extractor, this.font, "Up to 6 draggable cards with live variables & & color codes",
                sx + 74, sy + 24, 0xFF94A3B8);

        int saveX = sx + pw - 74;
        boolean saveHov = isHovered(mouseX, mouseY, saveX, btnY, 64, 22);
        GuiRenderUtils.fillRoundedRect(extractor, saveX, btnY, 64, 22, 5, saveHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, saveX, btnY, 64, 22, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "💾 Save", saveX + 32, btnY + 7, 0xFFFFFFFF);

        int innerX = sx + 12;
        int innerW = pw - 24;

        // Card Selector Tabs (1..6)
        int tabY = sy + 50;
        int tabGap = 5;
        int tabW = (innerW - tabGap * (CustomTextHudManager.CARD_COUNT - 1)) / CustomTextHudManager.CARD_COUNT;
        for (int i = 0; i < CustomTextHudManager.CARD_COUNT; i++) {
            CustomTextHudManager.TextCard c = CustomTextHudManager.getCard(i);
            int tx = innerX + i * (tabW + tabGap);
            boolean sel = i == selectedCard;
            boolean hov = isHovered(mouseX, mouseY, tx, tabY, tabW, 22);
            GuiRenderUtils.fillRoundedRect(extractor, tx, tabY, tabW, 22, 5,
                    sel ? GuiRenderUtils.withAlpha(accent, 48) : (hov ? surfaceHover : surface));
            GuiRenderUtils.drawRoundedOutline(extractor, tx, tabY, tabW, 22, 5, sel ? accent : border);
            String label = (c != null && c.enabled ? "● " : "○ ") + "Card " + (i + 1);
            GuiRenderUtils.drawCenteredText(extractor, this.font, label, tx + tabW / 2, tabY + 7,
                    sel ? 0xFFFFFFFF : (c != null && c.enabled ? 0xFF34D399 : 0xFF94A3B8));
        }

        CustomTextHudManager.TextCard card = CustomTextHudManager.getCard(selectedCard);
        if (card == null) return;

        // Toggles row (+ direct Move Card button!)
        int optY = tabY + 30;
        drawToggle(extractor, innerX, optY, 108, "Card Enabled", card.enabled, accent, accentDark, bgDark, border);
        drawToggle(extractor, innerX + 114, optY, 134, "Transparent BG", card.transparentBg, accent, accentDark, bgDark, border);

        int moveBtnW = 92;
        int moveBtnX = innerX + 254;
        boolean moveHov = isHovered(mouseX, mouseY, moveBtnX, optY, moveBtnW, 20);
        GuiRenderUtils.fillRoundedRect(extractor, moveBtnX, optY, moveBtnW, 20, 5, moveHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, moveBtnX, optY, moveBtnW, 20, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✥ Move Card", moveBtnX + moveBtnW / 2, optY + 6, 0xFFFFFFFF);

        boolean rstHov = isHovered(mouseX, mouseY, innerX + innerW - 88, optY, 88, 20);
        GuiRenderUtils.fillRoundedRect(extractor, innerX + innerW - 88, optY, 88, 20, 5, rstHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, innerX + innerW - 88, optY, 88, 20, 5, rstHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "↺ Clear Text", innerX + innerW - 44, optY + 6, 0xFFCBD5E1);

        // Template editor box
        int edY = optY + 28;
        int edH = 92;
        GuiRenderUtils.drawText(extractor, this.font, "TEMPLATE (Enter = new line • use & codes for colors)", innerX, edY - 2, accent, true);
        int boxY = edY + 10;
        GuiRenderUtils.fillRoundedRect(extractor, innerX, boxY, innerW, edH, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, innerX, boxY, innerW, edH, 6, editorFocused ? accent : border);

        String[] rawLines = (card.template == null ? "" : card.template).split("\\n", -1);
        int ly = boxY + 8;
        for (int i = 0; i < rawLines.length && ly + 10 < boxY + edH; i++) {
            String line = rawLines[i];
            if (i == rawLines.length - 1 && editorFocused && (System.currentTimeMillis() / 500) % 2 == 0) {
                line += "|";
            }
            GuiRenderUtils.drawText(extractor, this.font,
                    GuiRenderUtils.truncate(this.font, line, innerW - 16), innerX + 8, ly, 0xFFF8FAFC);
            ly += 12;
        }

        // Token chips
        int tokY = boxY + edH + 10;
        GuiRenderUtils.drawText(extractor, this.font, "CLICK TO INSERT VARIABLE:", innerX, tokY, 0xFF94A3B8, true);
        int cx = innerX;
        int cy = tokY + 12;
        for (String token : CustomTextHudManager.TOKEN_LIST) {
            int tw = GuiRenderUtils.textWidth(this.font, token) + 10;
            if (cx + tw > innerX + innerW) {
                cx = innerX;
                cy += 20;
            }
            boolean hov = isHovered(mouseX, mouseY, cx, cy, tw, 16);
            GuiRenderUtils.fillRoundedRect(extractor, cx, cy, tw, 16, 4, hov ? surfaceHover : surface);
            GuiRenderUtils.drawRoundedOutline(extractor, cx, cy, tw, 16, 4, hov ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, token, cx + tw / 2, cy + 4, hov ? accent : 0xFFE2E8F0);
            cx += tw + 4;
        }

        // Live preview card
        int prevY = cy + 28;
        GuiRenderUtils.drawText(extractor, this.font, "LIVE PREVIEW:", innerX, prevY, accent, true);
        Minecraft mc = Minecraft.getInstance();
        String[] prevLines = CustomTextHudManager.getResolvedLines(selectedCard, mc);
        int[] sz = CustomTextHudRenderer.measureCard(this.font, selectedCard, mc);
        int px = innerX;
        int py = prevY + 13;
        if (!card.transparentBg) {
            HudCardStyle.drawCard(extractor, null, px, py, sz[0], sz[1], card.bgColor, accent, false);
        }
        int ply = py + 5;
        for (String line : prevLines) {
            GuiRenderUtils.drawText(extractor, this.font, line, px + 6, ply, card.textColor, cs.isHudTextShadow());
            ply += 10;
        }

        // Footer
        extractor.fill(sx + 10, sy + ph - 22, sx + pw - 10, sy + ph - 21, border);
        boolean showStatus = !statusMsg.isEmpty() && (System.currentTimeMillis() - statusAtMs) < 3500L;
        String defaultHint = CustomTextHudManager.isModuleEnabled()
                ? "Click 'Move Card' to drag this card directly, or open the HUD Editor for all widgets."
                : "Tip: Enable 'Custom Text HUD' module (or click 'Move Card') to show cards on screen.";
        GuiRenderUtils.drawText(extractor, this.font,
                showStatus ? statusMsg : defaultHint,
                sx + 12, sy + ph - 15, showStatus ? 0xFF34D399 : 0xFF94A3B8);
    }

    private void renderMoveMode(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
                                int accent, int accentDark, int bgDark, int surface, int surfaceHover, int border) {
        Minecraft mc = Minecraft.getInstance();
        HudLayout layout = StarClient.getInstance().getHudLayout();
        String hudId = CustomTextHudManager.HUD_IDS[selectedCard];

        // Light scrim so the live game world stays clearly visible behind this card
        extractor.fill(0, 0, this.width, this.height, 0x44020617);

        // Center snap guidelines
        int midX = this.width / 2;
        int midY = this.height / 2;
        extractor.fill(midX, 0, midX + 1, this.height, snappedX ? GuiRenderUtils.withAlpha(accent, 190) : 0x26FFFFFF);
        extractor.fill(0, midY, this.width, midY + 1, snappedY ? GuiRenderUtils.withAlpha(accent, 190) : 0x26FFFFFF);

        // Render this single card live
        CustomTextHudRenderer.renderCard(extractor, mc, layout, selectedCard, this.width, this.height, true);

        int[] r = activeCardRect();
        int x = r[0], y = r[1], w = r[2], h = r[3];
        float scale = layout.getScale(hudId);
        boolean hov = isHovered(mouseX, mouseY, x, y, w, h);

        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 4,
                GuiRenderUtils.withAlpha(accent, draggingCard ? 46 : (hov ? 28 : 16)));
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 4, accent);

        String badge = String.format(Locale.US, "✥ Card %d  (%d, %d)  [%.2fx]", selectedCard + 1, x, y, scale);
        int badgeW = this.font.width(badge) + 12;
        int badgeH = 14;
        int badgeX = Math.clamp(x, 4, Math.max(4, this.width - badgeW - 4));
        int badgeY = (y >= badgeH + 6) ? (y - badgeH - 4) : (y + h + 4);
        GuiRenderUtils.fillRoundedRect(extractor, badgeX, badgeY, badgeW, badgeH, 4, accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, badgeX, badgeY, badgeW, badgeH, 4, accent);
        GuiRenderUtils.drawText(extractor, this.font, badge, badgeX + 6, badgeY + 3, 0xFFFFFFFF);

        // Top control bar
        int barW = 368;
        int barH = 34;
        int barX = (this.width - barW) / 2;
        int barY = 12;
        GuiRenderUtils.drawDropShadow(extractor, barX, barY, barW, barH, 8, 5, 110);
        GuiRenderUtils.fillRoundedRect(extractor, barX, barY, barW, barH, 8, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, barX, barY, barW, barH, 8, border);

        GuiRenderUtils.drawText(extractor, this.font,
                "Drag Card " + (selectedCard + 1) + " • Scroll=Scale • Arrows=Nudge",
                barX + 10, barY + 13, 0xFFE2E8F0);

        int doneX = barX + barW - 58;
        int resetX = doneX - 62;
        boolean rstHov = isHovered(mouseX, mouseY, resetX, barY + 7, 56, 20);
        GuiRenderUtils.fillRoundedRect(extractor, resetX, barY + 7, 56, 20, 4, rstHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, resetX, barY + 7, 56, 20, 4, rstHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "↺ Reset", resetX + 28, barY + 13, 0xFFE2E8F0);

        boolean doneHov = isHovered(mouseX, mouseY, doneX, barY + 7, 50, 20);
        GuiRenderUtils.fillRoundedRect(extractor, doneX, barY + 7, 50, 20, 4, doneHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, doneX, barY + 7, 50, 20, 4, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✓ Done", doneX + 25, barY + 13, 0xFFFFFFFF);
    }

    private void drawToggle(GuiGraphicsExtractor extractor, int x, int y, int w, String label, boolean on,
                            int accent, int accentDark, int bgDark, int border) {
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, 20, 5, on ? accentDark : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, 20, 5, on ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, label + (on ? ": ON" : ": OFF"),
                x + w / 2, y + 6, on ? 0xFFFFFFFF : 0xFF94A3B8);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        double mx = event.x(), my = event.y();
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, action);
        }

        if (this.moveMode) {
            int barW = 368;
            int barX = (this.width - barW) / 2;
            int barY = 12;
            int doneX = barX + barW - 58;
            int resetX = doneX - 62;
            if (isHovered(mx, my, doneX, barY + 7, 50, 20)) {
                playClick();
                exitMoveMode(true);
                return true;
            }
            if (isHovered(mx, my, resetX, barY + 7, 56, 20)) {
                playClick();
                StarClient.getInstance().getHudLayout().resetElement(CustomTextHudManager.HUD_IDS[selectedCard]);
                return true;
            }
            int[] r = activeCardRect();
            if (isHovered(mx, my, r[0], r[1], r[2], r[3])) {
                this.draggingCard = true;
                this.dragStartMouseX = (int) mx;
                this.dragStartMouseY = (int) my;
                this.dragStartCardX = r[0];
                this.dragStartCardY = r[1];
                return true;
            }
            return true;
        }

        int[] b = bounds();
        int sx = b[0], sy = b[1], pw = b[2];
        int btnY = sy + 10;

        if (isHovered(mx, my, sx + 10, btnY, 54, 22)) {
            playClick();
            onClose();
            return true;
        }
        if (isHovered(mx, my, sx + pw - 74, btnY, 64, 22)) {
            playClick();
            CustomTextHudManager.save();
            if (StarClient.getInstance().getConfigManager() != null) {
                StarClient.getInstance().getConfigManager().saveConfig();
            }
            flashStatus("Saved custom HUD cards.");
            return true;
        }

        int innerX = sx + 12, innerW = pw - 24;
        int tabY = sy + 50, tabGap = 5;
        int tabW = (innerW - tabGap * (CustomTextHudManager.CARD_COUNT - 1)) / CustomTextHudManager.CARD_COUNT;
        for (int i = 0; i < CustomTextHudManager.CARD_COUNT; i++) {
            int tx = innerX + i * (tabW + tabGap);
            if (isHovered(mx, my, tx, tabY, tabW, 22)) {
                playClick();
                selectedCard = i;
                CustomTextHudManager.invalidateCache();
                return true;
            }
        }

        CustomTextHudManager.TextCard card = CustomTextHudManager.getCard(selectedCard);
        if (card == null) return true;

        int optY = tabY + 30;
        if (isHovered(mx, my, innerX, optY, 108, 20)) {
            playClick();
            card.enabled = !card.enabled;
            if (card.enabled) {
                ensureModuleEnabled();
            }
            CustomTextHudManager.save();
            return true;
        }
        if (isHovered(mx, my, innerX + 114, optY, 134, 20)) {
            playClick();
            card.transparentBg = !card.transparentBg;
            CustomTextHudManager.save();
            return true;
        }
        if (isHovered(mx, my, innerX + 254, optY, 92, 20)) {
            playClick();
            enterMoveMode();
            return true;
        }
        if (isHovered(mx, my, innerX + innerW - 88, optY, 88, 20)) {
            playClick();
            card.template = "";
            CustomTextHudManager.invalidateCache();
            return true;
        }

        int boxY = optY + 38;
        int edH = 92;
        if (isHovered(mx, my, innerX, boxY, innerW, edH)) {
            editorFocused = true;
            return true;
        }

        // Token chips
        int tokY = boxY + edH + 10;
        int cx = innerX, cy = tokY + 12;
        for (String token : CustomTextHudManager.TOKEN_LIST) {
            int tw = GuiRenderUtils.textWidth(this.font, token) + 10;
            if (cx + tw > innerX + innerW) {
                cx = innerX;
                cy += 20;
            }
            if (isHovered(mx, my, cx, cy, tw, 16)) {
                playClick();
                card.template = (card.template == null ? "" : card.template) + token;
                CustomTextHudManager.invalidateCache();
                editorFocused = true;
                return true;
            }
            cx += tw + 4;
        }

        editorFocused = false;
        return super.mouseClicked(event, action);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        if (this.moveMode && this.draggingCard) {
            int[] r = activeCardRect();
            int w = r[2], h = r[3];
            int nx = dragStartCardX + ((int) event.x() - dragStartMouseX);
            int ny = dragStartCardY + ((int) event.y() - dragStartMouseY);
            int midX = this.width / 2;
            int midY = this.height / 2;
            snappedX = false;
            snappedY = false;
            if (Math.abs((nx + w / 2) - midX) <= SNAP_THRESHOLD) {
                nx = midX - w / 2;
                snappedX = true;
            }
            if (Math.abs((ny + h / 2) - midY) <= SNAP_THRESHOLD) {
                ny = midY - h / 2;
                snappedY = true;
            }
            nx = Math.clamp(nx, 0, Math.max(0, this.width - w));
            ny = Math.clamp(ny, 0, Math.max(0, this.height - h));
            StarClient.getInstance().getHudLayout().setPosition(CustomTextHudManager.HUD_IDS[selectedCard], nx, ny);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.moveMode && this.draggingCard) {
            this.draggingCard = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.moveMode && Math.abs(scrollY) > 0.001) {
            HudLayout layout = StarClient.getInstance().getHudLayout();
            String hudId = CustomTextHudManager.HUD_IDS[selectedCard];
            float next = Math.clamp(layout.getScale(hudId) + (scrollY > 0 ? 0.05f : -0.05f),
                    HudLayout.MIN_SCALE, HudLayout.MAX_SCALE);
            layout.setScale(hudId, next);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (this.moveMode) {
            if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                exitMoveMode(true);
                return true;
            }
            int step = event.hasShiftDown() ? 5 : 1;
            int dx = 0, dy = 0;
            if (key == InputConstants.KEY_LEFT) dx = -step;
            else if (key == InputConstants.KEY_RIGHT) dx = step;
            else if (key == InputConstants.KEY_UP) dy = -step;
            else if (key == InputConstants.KEY_DOWN) dy = step;
            if (dx != 0 || dy != 0) {
                int[] r = activeCardRect();
                int nx = Math.clamp(r[0] + dx, 0, Math.max(0, this.width - r[2]));
                int ny = Math.clamp(r[1] + dy, 0, Math.max(0, this.height - r[3]));
                StarClient.getInstance().getHudLayout().setPosition(CustomTextHudManager.HUD_IDS[selectedCard], nx, ny);
                return true;
            }
            return true;
        }

        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        CustomTextHudManager.TextCard card = CustomTextHudManager.getCard(selectedCard);
        if (editorFocused && card != null) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                card.template = (card.template == null ? "" : card.template) + "\n";
                CustomTextHudManager.invalidateCache();
                return true;
            }
            if (key == InputConstants.KEY_BACKSPACE && card.template != null && !card.template.isEmpty()) {
                card.template = card.template.substring(0, card.template.length() - 1);
                CustomTextHudManager.invalidateCache();
                return true;
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        if (this.moveMode) {
            return true;
        }
        CustomTextHudManager.TextCard card = CustomTextHudManager.getCard(selectedCard);
        if (editorFocused && card != null) {
            String cur = card.template == null ? "" : card.template;
            if (cur.length() < 400) {
                card.template = cur + event.codepointAsString();
                CustomTextHudManager.invalidateCache();
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        CustomTextHudManager.save();
        if (StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
        }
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

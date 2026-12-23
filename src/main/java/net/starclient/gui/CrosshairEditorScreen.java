package net.starclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.CrosshairPreset;
import net.starclient.module.CustomCrosshairState;
import net.starclient.module.Module;
import net.starclient.setting.ModeSetting;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

/**
 * Interactive 15x15 pixel crosshair painter (PolyCrosshair-style).
 * Supports symmetry mirroring, 6 built-in presets, live preview swatches,
 * and STAR-XHAIR: clipboard share-code copy/import.
 */
public class CrosshairEditorScreen extends Screen {
    private static final String[] SYMMETRY_MODES = {"None", "X", "Y", "Quad"};
    private static final String[] PREVIEW_BGS = {"Dark", "Light", "Sky"};

    private final Screen parent;
    private int[] grid;
    private int symmetryIndex = 3; // Quad by default for easy crosshair drawing
    private int previewBgIndex = 0;
    private boolean dragging = false;
    private boolean paintValue = true;
    private String statusMsg = "";
    private long statusAtMs = 0L;

    public CrosshairEditorScreen(Screen parent) {
        super(Component.literal("Crosshair Painter"));
        this.parent = parent;
        this.grid = CustomCrosshairState.getCustomGridCopy();
    }

    private void flashStatus(String msg) {
        this.statusMsg = msg;
        this.statusAtMs = System.currentTimeMillis();
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private int[] bounds() {
        int pw = Math.min(540, this.width - 36);
        int ph = Math.min(340, this.height - 32);
        return new int[]{(this.width - pw) / 2, (this.height - ph) / 2, pw, ph};
    }

    private int[] canvasRect(int sx, int sy) {
        int cell = 14;
        int size = CrosshairPreset.GRID_SIZE * cell;
        return new int[]{sx + 18, sy + 58, size, size, cell};
    }

    private void applyPaint(int x, int y, boolean on) {
        int sz = CrosshairPreset.GRID_SIZE;
        if (x < 0 || x >= sz || y < 0 || y >= sz) return;
        CrosshairPreset.setPixel(this.grid, x, y, on);
        int mx = sz - 1 - x;
        int my = sz - 1 - y;
        String sym = SYMMETRY_MODES[symmetryIndex];
        if ("X".equals(sym) || "Quad".equals(sym)) {
            CrosshairPreset.setPixel(this.grid, mx, y, on);
        }
        if ("Y".equals(sym) || "Quad".equals(sym)) {
            CrosshairPreset.setPixel(this.grid, x, my, on);
        }
        if ("Quad".equals(sym)) {
            CrosshairPreset.setPixel(this.grid, mx, my, on);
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

        GuiRenderUtils.drawText(extractor, this.font, "✚ Crosshair Painter", sx + 74, sy + 11, 0xFFF8FAFC, true);
        GuiRenderUtils.drawText(extractor, this.font, "Left-click paint • Right-click erase • 15×15 Pixel Grid",
                sx + 74, sy + 24, 0xFF94A3B8);

        int saveX = sx + pw - 96;
        boolean saveHov = isHovered(mouseX, mouseY, saveX, btnY, 86, 22);
        GuiRenderUtils.fillRoundedRect(extractor, saveX, btnY, 86, 22, 5, saveHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, saveX, btnY, 86, 22, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "💾 Save & Use", saveX + 43, btnY + 7, 0xFFFFFFFF);

        // 15x15 Canvas
        int[] c = canvasRect(sx, sy);
        int cx0 = c[0], cy0 = c[1], cw = c[2], ch = c[3], cell = c[4];
        GuiRenderUtils.fillRoundedRect(extractor, cx0 - 3, cy0 - 3, cw + 6, ch + 6, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, cx0 - 3, cy0 - 3, cw + 6, ch + 6, 6, border);

        for (int y = 0; y < CrosshairPreset.GRID_SIZE; y++) {
            for (int x = 0; x < CrosshairPreset.GRID_SIZE; x++) {
                int px = cx0 + x * cell;
                int py = cy0 + y * cell;
                boolean set = CrosshairPreset.isPixelSet(this.grid, x, y);
                boolean isCenter = x == CrosshairPreset.CENTER || y == CrosshairPreset.CENTER;
                int bgCell = ((x + y) & 1) == 0 ? 0xFF0F172A : 0xFF172133;
                if (isCenter) {
                    bgCell = ((x + y) & 1) == 0 ? 0xFF162338 : 0xFF1E2D45;
                }
                extractor.fill(px, py, px + cell - 1, py + cell - 1, set ? (0xFF000000 | accent) : bgCell);
                if (isHovered(mouseX, mouseY, px, py, cell, cell)) {
                    GuiRenderUtils.drawRoundedOutline(extractor, px, py, cell - 1, cell - 1, 1, 0x99FFFFFF);
                }
            }
        }

        // Right-hand controls panel
        int rx = cx0 + cw + 18;
        int rw = sx + pw - rx - 16;
        int ry = cy0;

        // Live preview card
        GuiRenderUtils.drawText(extractor, this.font, "Live Preview", rx, ry, 0xFFE2E8F0);
        int prevY = ry + 13;
        int prevH = 74;
        int prevBg = switch (previewBgIndex) {
            case 1 -> 0xFFE2E8F0;
            case 2 -> 0xFF60A5FA;
            default -> 0xFF0B1120;
        };
        GuiRenderUtils.fillRoundedRect(extractor, rx, prevY, rw, prevH, 6, prevBg);
        GuiRenderUtils.drawRoundedOutline(extractor, rx, prevY, rw, prevH, 6, border);

        // Draw crosshair centered at 2x scale inside preview box
        int pCenterX = rx + rw / 2;
        int pCenterY = prevY + prevH / 2;
        int pScale = 2;
        int drawColor = 0xFF000000 | accent;
        for (int y = 0; y < CrosshairPreset.GRID_SIZE; y++) {
            for (int x = 0; x < CrosshairPreset.GRID_SIZE; x++) {
                if (!CrosshairPreset.isPixelSet(this.grid, x, y)) continue;
                int ox = pCenterX + (x - CrosshairPreset.CENTER) * pScale;
                int oy = pCenterY + (y - CrosshairPreset.CENTER) * pScale;
                extractor.fill(ox - 1, oy - 1, ox + pScale + 1, oy + pScale + 1, 0xAA000000);
            }
        }
        for (int y = 0; y < CrosshairPreset.GRID_SIZE; y++) {
            for (int x = 0; x < CrosshairPreset.GRID_SIZE; x++) {
                if (!CrosshairPreset.isPixelSet(this.grid, x, y)) continue;
                int ox = pCenterX + (x - CrosshairPreset.CENTER) * pScale;
                int oy = pCenterY + (y - CrosshairPreset.CENTER) * pScale;
                extractor.fill(ox, oy, ox + pScale, oy + pScale, drawColor);
            }
        }

        // Swatch selector buttons (Dark / Light / Sky)
        int swY = prevY + prevH + 6;
        int swGap = 5;
        int swW = (rw - swGap * 2) / 3;
        for (int i = 0; i < PREVIEW_BGS.length; i++) {
            int bx = rx + i * (swW + swGap);
            boolean active = i == previewBgIndex;
            boolean hov = isHovered(mouseX, mouseY, bx, swY, swW, 18);
            GuiRenderUtils.fillRoundedRect(extractor, bx, swY, swW, 18, 4, active ? accentDark : (hov ? surfaceHover : surface));
            GuiRenderUtils.drawRoundedOutline(extractor, bx, swY, swW, 18, 4, active ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, PREVIEW_BGS[i], bx + swW / 2, swY + 5, active ? 0xFFFFFFFF : 0xFFCBD5E1);
        }

        // Built-in Presets (2 rows x 3 cols)
        int preLabelY = swY + 26;
        GuiRenderUtils.drawText(extractor, this.font, "Presets", rx, preLabelY, 0xFFE2E8F0);
        int preY = preLabelY + 13;
        int cols = 3;
        int preW = (rw - swGap * (cols - 1)) / cols;
        for (int i = 0; i < CrosshairPreset.PRESET_NAMES.size(); i++) {
            String name = CrosshairPreset.PRESET_NAMES.get(i);
            int col = i % cols;
            int row = i / cols;
            int bx = rx + col * (preW + swGap);
            int by = preY + row * 23;
            boolean hov = isHovered(mouseX, mouseY, bx, by, preW, 19);
            GuiRenderUtils.fillRoundedRect(extractor, bx, by, preW, 19, 4, hov ? surfaceHover : surface);
            GuiRenderUtils.drawRoundedOutline(extractor, bx, by, preW, 19, 4, hov ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, name, bx + preW / 2, by + 6, 0xFFE2E8F0);
        }

        // Tools row 1: Symmetry, Clear, Invert
        int toolY1 = preY + 54;
        int tW = (rw - swGap * 2) / 3;
        drawBtn(extractor, mouseX, mouseY, rx, toolY1, tW, 20, "Sym: " + SYMMETRY_MODES[symmetryIndex], true, accent, accentDark, surface, surfaceHover, border);
        drawBtn(extractor, mouseX, mouseY, rx + tW + swGap, toolY1, tW, 20, "Clear", false, accent, accentDark, surface, surfaceHover, border);
        drawBtn(extractor, mouseX, mouseY, rx + (tW + swGap) * 2, toolY1, tW, 20, "Invert", false, accent, accentDark, surface, surfaceHover, border);

        // Tools row 2: Copy Code, Import Code
        int toolY2 = toolY1 + 26;
        int halfW = (rw - swGap) / 2;
        drawBtn(extractor, mouseX, mouseY, rx, toolY2, halfW, 20, "Copy Code", false, accent, accentDark, surface, surfaceHover, border);
        drawBtn(extractor, mouseX, mouseY, rx + halfW + swGap, toolY2, halfW, 20, "Import Code", false, accent, accentDark, surface, surfaceHover, border);

        // Status flash bar
        if (!statusMsg.isEmpty() && System.currentTimeMillis() - statusAtMs < 2600L) {
            GuiRenderUtils.drawCenteredText(extractor, this.font, statusMsg, sx + pw / 2, sy + ph - 22, 0xFF4ADE80);
        }
    }

    private void drawBtn(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label,
                         boolean active, int accent, int accentDark, int surface, int surfaceHover, int border) {
        boolean hov = isHovered(mx, my, x, y, w, h);
        GuiRenderUtils.fillRoundedRect(g, x, y, w, h, 4, active ? accentDark : (hov ? surfaceHover : surface));
        GuiRenderUtils.drawRoundedOutline(g, x, y, w, h, 4, active || hov ? accent : border);
        GuiRenderUtils.drawCenteredText(g, this.font, label, x + w / 2, y + 6, active ? 0xFFFFFFFF : 0xFFE2E8F0);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        int[] b = bounds();
        int sx = b[0], sy = b[1], pw = b[2];
        int btnY = sy + 10;

        // Back
        if (isHovered(mouseX, mouseY, sx + 10, btnY, 54, 22)) {
            playClick();
            this.onClose();
            return true;
        }

        // Save & Use
        int saveX = sx + pw - 96;
        if (isHovered(mouseX, mouseY, saveX, btnY, 86, 22)) {
            playClick();
            CustomCrosshairState.setCustomGrid(this.grid);
            Module mod = CustomCrosshairState.getModule();
            if (mod != null && mod.getSetting("Shape") instanceof ModeSetting ms) {
                ms.setValue("Pixel Grid");
            }
            if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
                StarClient.getInstance().getConfigManager().saveConfig();
            }
            flashStatus("Saved & switched Shape to Pixel Grid!");
            return true;
        }

        // Canvas click
        int[] c = canvasRect(sx, sy);
        int cx0 = c[0], cy0 = c[1], cw = c[2], ch = c[3], cell = c[4];
        if (isHovered(mouseX, mouseY, cx0, cy0, cw, ch)) {
            int gx = (int) ((mouseX - cx0) / cell);
            int gy = (int) ((mouseY - cy0) / cell);
            this.paintValue = button != 1;
            this.dragging = true;
            applyPaint(gx, gy, this.paintValue);
            return true;
        }

        int rx = cx0 + cw + 18;
        int rw = sx + pw - rx - 16;
        int prevY = cy0 + 13;
        int prevH = 74;
        int swY = prevY + prevH + 6;
        int swGap = 5;
        int swW = (rw - swGap * 2) / 3;

        // Preview background swatches
        for (int i = 0; i < PREVIEW_BGS.length; i++) {
            int bx = rx + i * (swW + swGap);
            if (isHovered(mouseX, mouseY, bx, swY, swW, 18)) {
                playClick();
                this.previewBgIndex = i;
                return true;
            }
        }

        // Presets
        int preY = swY + 26 + 13;
        int cols = 3;
        int preW = (rw - swGap * (cols - 1)) / cols;
        for (int i = 0; i < CrosshairPreset.PRESET_NAMES.size(); i++) {
            String name = CrosshairPreset.PRESET_NAMES.get(i);
            int col = i % cols;
            int row = i / cols;
            int bx = rx + col * (preW + swGap);
            int by = preY + row * 23;
            if (isHovered(mouseX, mouseY, bx, by, preW, 19)) {
                playClick();
                this.grid = CrosshairPreset.getPresetRows(name);
                flashStatus("Loaded preset: " + name);
                return true;
            }
        }

        // Tools row 1
        int toolY1 = preY + 54;
        int tW = (rw - swGap * 2) / 3;
        if (isHovered(mouseX, mouseY, rx, toolY1, tW, 20)) {
            playClick();
            this.symmetryIndex = (this.symmetryIndex + 1) % SYMMETRY_MODES.length;
            return true;
        }
        if (isHovered(mouseX, mouseY, rx + tW + swGap, toolY1, tW, 20)) {
            playClick();
            this.grid = CrosshairPreset.emptyGrid();
            flashStatus("Cleared canvas");
            return true;
        }
        if (isHovered(mouseX, mouseY, rx + (tW + swGap) * 2, toolY1, tW, 20)) {
            playClick();
            CrosshairPreset.invertRows(this.grid);
            flashStatus("Inverted pixels");
            return true;
        }

        // Tools row 2
        int toolY2 = toolY1 + 26;
        int halfW = (rw - swGap) / 2;
        if (isHovered(mouseX, mouseY, rx, toolY2, halfW, 20)) {
            playClick();
            String code = CrosshairPreset.encode(this.grid);
            Minecraft.getInstance().keyboardHandler.setClipboard(code);
            flashStatus("Copied STAR-XHAIR code to clipboard!");
            return true;
        }
        if (isHovered(mouseX, mouseY, rx + halfW + swGap, toolY2, halfW, 20)) {
            playClick();
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            int[] decoded = CrosshairPreset.decode(clip);
            if (decoded != null) {
                this.grid = decoded;
                flashStatus("Imported STAR-XHAIR code!");
            } else {
                flashStatus("Clipboard does not contain a valid STAR-XHAIR: code");
            }
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        if (this.dragging) {
            int[] b = bounds();
            int[] c = canvasRect(b[0], b[1]);
            int cx0 = c[0], cy0 = c[1], cw = c[2], ch = c[3], cell = c[4];
            if (isHovered(event.x(), event.y(), cx0, cy0, cw, ch)) {
                int gx = (int) ((event.x() - cx0) / cell);
                int gy = (int) ((event.y() - cy0) / cell);
                applyPaint(gx, gy, this.paintValue);
                return true;
            }
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        this.dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}

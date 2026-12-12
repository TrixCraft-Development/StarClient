package net.starclient.gui;

import net.starclient.util.SoundCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.SignTemplatesManager;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Compact glassmorphic Copy / Paste / Save / Templates / Clear toolbar attached cleanly
 * inside Minecraft's Sign Editor screen (below the Color Formatting Bar when both are on).
 */
public class SignToolsWidget extends AbstractWidget {

    public static final int BAR_WIDTH = 266;
    public static final int BAR_HEIGHT = 22;
    private static final int DROP_ROW_H = 22;

    private final Supplier<String[]> linesGetter;
    private final Consumer<String[]> linesApplier;
    private final Runnable restoreFocus;

    private boolean dropdownOpen = false;
    private String feedback = "";
    private long feedbackUntilMs = 0L;

    public SignToolsWidget(int x, int y,
                           Supplier<String[]> linesGetter,
                           Consumer<String[]> linesApplier,
                           Runnable restoreFocus) {
        super(x, y, BAR_WIDTH, BAR_HEIGHT, Component.literal("Sign Templates"));
        this.linesGetter = linesGetter;
        this.linesApplier = linesApplier;
        this.restoreFocus = restoreFocus;
    }

    private int dropdownHeight() {
        if (!dropdownOpen) return 0;
        int count = Math.min(6, SignTemplatesManager.getTemplates().size());
        return Math.max(26, count * (DROP_ROW_H + 2) + 8);
    }

    @Override
    //? if >=26.4 {
    /*
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
    */
    //?} else {
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    //?}
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        StarClient sc = StarClient.getInstance();
        ClientSettings cs = sc != null ? sc.getClientSettings() : null;

        int accent = cs != null ? cs.getMenuAccentColor() : 0xFF38BDF8;
        int bg = cs != null ? (0xEE000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF)) : 0xEE0F172A;
        int bgDark = cs != null ? cs.getMenuBackgroundDarkColor() : 0xFF0A101E;
        int surface = cs != null ? cs.getMenuSurfaceColor() : 0xFF162032;
        int surfaceHov = cs != null ? cs.getMenuSurfaceHoverColor() : 0xFF1E293B;
        int border = cs != null ? cs.getMenuBorderColor() : 0xFF334155;

        int x = this.getX();
        int y = this.getY();

        // Update dynamic height so clicks inside dropdown are routed cleanly to this widget
        int dropH = dropdownHeight();
        this.height = BAR_HEIGHT + (dropH > 0 ? (dropH + 3) : 0);

        GuiRenderUtils.drawDropShadow(graphics, x, y, BAR_WIDTH, BAR_HEIGHT, 5, 3, 100);
        GuiRenderUtils.fillRoundedRect(graphics, x, y, BAR_WIDTH, BAR_HEIGHT, 5, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, BAR_WIDTH, BAR_HEIGHT, 5, border);

        int bx = x + 4;
        int by = y + 3;
        int bh = 16;

        // 1. Copy
        drawChip(graphics, font, bx, by, 44, bh, "📋 Copy", false, true, mouseX, mouseY, surface, surfaceHov, border, accent);
        bx += 47;

        // 2. Paste
        boolean hasClip = SignTemplatesManager.hasClipboard();
        drawChip(graphics, font, bx, by, 48, bh, "📥 Paste", false, hasClip, mouseX, mouseY, surface, surfaceHov, border, accent);
        bx += 51;

        // 3. Save Template
        drawChip(graphics, font, bx, by, 46, bh, "★ Save", false, true, mouseX, mouseY, surface, surfaceHov, border, accent);
        bx += 49;

        // 4. Templates Dropdown Toggle
        String tplLabel = dropdownOpen ? "📑 Templates ▴" : "📑 Templates ▾";
        drawChip(graphics, font, bx, by, 72, bh, tplLabel, dropdownOpen, true, mouseX, mouseY, surface, surfaceHov, border, accent);
        bx += 75;

        // 5. Clear Sign
        drawChip(graphics, font, bx, by, 36, bh, "Clear", false, true, mouseX, mouseY, 0x33EF4444, 0x66EF4444, 0x88EF4444, 0xFFFCA5A5);

        // Feedback toast badge to the right of the bar
        if (!feedback.isEmpty() && System.currentTimeMillis() < feedbackUntilMs) {
            int fw = font.width(feedback) + 10;
            int fx = x + BAR_WIDTH + 6;
            GuiRenderUtils.fillRoundedRect(graphics, fx, by, fw, bh, 4, 0xEE0F172A);
            GuiRenderUtils.drawRoundedOutline(graphics, fx, by, fw, bh, 4, 0xAA34D399);
            graphics.text(font, feedback, fx + 5, by + 4, 0xFF6EE7B7, false);
        }

        // Templates Dropdown Panel
        if (dropdownOpen) {
            graphics.nextStratum();
            int dy = y + BAR_HEIGHT + 3;
            List<SignTemplatesManager.SignTemplate> list = SignTemplatesManager.getTemplates();
            GuiRenderUtils.drawDropShadow(graphics, x, dy, BAR_WIDTH, dropH, 6, 4, 130);
            GuiRenderUtils.fillRoundedRect(graphics, x, dy, BAR_WIDTH, dropH, 6, bg);
            GuiRenderUtils.drawRoundedOutline(graphics, x, dy, BAR_WIDTH, dropH, 6, accent);

            if (list.isEmpty()) {
                GuiRenderUtils.drawCenteredText(graphics, font, "No saved templates — click ★ Save",
                        x + BAR_WIDTH / 2, dy + 9, 0xFF64748B);
            } else {
                int ry = dy + 4;
                int shown = Math.min(6, list.size());
                for (int i = 0; i < shown; i++) {
                    SignTemplatesManager.SignTemplate tpl = list.get(i);
                    int rx = x + 5;
                    int rw = BAR_WIDTH - 10;
                    int delX = rx + rw - 16;
                    boolean delHov = hovered(mouseX, mouseY, delX, ry + 3, 14, 14);
                    boolean rowHov = !delHov && hovered(mouseX, mouseY, rx, ry, rw - 18, DROP_ROW_H - 2);

                    GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, DROP_ROW_H - 2, 4, rowHov ? surfaceHov : bgDark);
                    if (rowHov) {
                        GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, DROP_ROW_H - 2, 4, GuiRenderUtils.withAlpha(accent, 140));
                    }

                    String preview = String.join(" / ", tpl.lines()).replaceAll("\\s+", " ").trim();
                    graphics.text(font, GuiRenderUtils.truncate(font, tpl.name(), 86), rx + 5, ry + 6, accent, true);
                    graphics.text(font, GuiRenderUtils.truncate(font, preview, rw - 115), rx + 94, ry + 6, 0xFF94A3B8, false);

                    GuiRenderUtils.fillRoundedRect(graphics, delX, ry + 3, 14, 14, 3, delHov ? 0x66EF4444 : 0x22FFFFFF);
                    GuiRenderUtils.drawCenteredText(graphics, font, "✕", delX + 7, ry + 6, delHov ? 0xFFFCA5A5 : 0xFF94A3B8);

                    ry += DROP_ROW_H + 2;
                }
            }
        }
    }

    private static void drawChip(GuiGraphicsExtractor graphics, Font font, int x, int y, int w, int h,
                                 String label, boolean active, boolean enabled,
                                 int mouseX, int mouseY, int bg, int hovBg, int border, int accent) {
        boolean hov = enabled && hovered(mouseX, mouseY, x, y, w, h);
        int fill = !enabled ? 0x550A101E : (active ? GuiRenderUtils.withAlpha(accent, 65) : (hov ? hovBg : bg));
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, h, 4, fill);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, h, 4, (active || hov) ? accent : border);
        int txtCol = !enabled ? 0xFF475569 : ((active || hov) ? 0xFFFFFFFF : 0xFFE2E8F0);
        GuiRenderUtils.drawCenteredText(graphics, font, label, x + w / 2, y + 4, txtCol);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!this.visible) return false;
        double mx = event.x();
        double my = event.y();
        int x = this.getX();
        int y = this.getY();
        int by = y + 3;
        int bh = 16;

        // Top toolbar chips
        if (my >= y && my <= y + BAR_HEIGHT) {
            int bx = x + 4;
            if (hovered(mx, my, bx, by, 44, bh)) {
                playClick();
                SignTemplatesManager.setClipboardLines(this.linesGetter.get(),
                        SignTemplatesManager.getBool("Sync OS Clipboard", true));
                setFeedback("✓ Copied!");
                this.restoreFocus.run();
                return true;
            }
            bx += 47;
            if (hovered(mx, my, bx, by, 48, bh)) {
                String[] clip = SignTemplatesManager.getClipboardLines();
                if (clip != null) {
                    playClick();
                    this.linesApplier.accept(clip);
                    setFeedback("✓ Pasted!");
                }
                this.restoreFocus.run();
                return true;
            }
            bx += 51;
            if (hovered(mx, my, bx, by, 46, bh)) {
                playClick();
                SignTemplatesManager.SignTemplate saved = SignTemplatesManager.saveTemplate(this.linesGetter.get());
                setFeedback("★ Saved \"" + saved.name() + "\"");
                this.restoreFocus.run();
                return true;
            }
            bx += 49;
            if (hovered(mx, my, bx, by, 72, bh)) {
                playClick();
                this.dropdownOpen = !this.dropdownOpen;
                this.restoreFocus.run();
                return true;
            }
            bx += 75;
            if (hovered(mx, my, bx, by, 36, bh)) {
                playClick();
                this.linesApplier.accept(new String[]{"", "", "", ""});
                setFeedback("Cleared");
                this.restoreFocus.run();
                return true;
            }
            return true;
        }

        // Dropdown rows
        if (dropdownOpen) {
            int dy = y + BAR_HEIGHT + 3;
            int dropH = dropdownHeight();
            if (hovered(mx, my, x, dy, BAR_WIDTH, dropH)) {
                List<SignTemplatesManager.SignTemplate> list = SignTemplatesManager.getTemplates();
                int ry = dy + 4;
                int shown = Math.min(6, list.size());
                for (int i = 0; i < shown; i++) {
                    SignTemplatesManager.SignTemplate tpl = list.get(i);
                    int rx = x + 5;
                    int rw = BAR_WIDTH - 10;
                    int delX = rx + rw - 16;
                    if (hovered(mx, my, delX, ry + 3, 14, 14)) {
                        playClick();
                        SignTemplatesManager.deleteTemplate(tpl.id());
                        this.restoreFocus.run();
                        return true;
                    }
                    if (hovered(mx, my, rx, ry, rw - 18, DROP_ROW_H - 2)) {
                        playClick();
                        this.linesApplier.accept(tpl.lines());
                        this.dropdownOpen = false;
                        setFeedback("✓ Applied \"" + tpl.name() + "\"");
                        this.restoreFocus.run();
                        return true;
                    }
                    ry += DROP_ROW_H + 2;
                }
                return true;
            }
        }
        return false;
    }

    private void setFeedback(String msg) {
        this.feedback = msg;
        this.feedbackUntilMs = System.currentTimeMillis() + 2200L;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean hovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
    }
}

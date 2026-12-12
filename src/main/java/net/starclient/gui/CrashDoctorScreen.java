package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.starclient.ClientSettings;
import net.starclient.CrashDoctor;
import net.starclient.CrashGuardManager;
import net.starclient.StarClient;
import net.starclient.module.Module;
import net.starclient.module.ModuleManager;
import net.starclient.util.PlatformCompat;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * In-Game Crash Doctor UI: displays plain-English diagnoses for prevented crashes and logs,
 * crash history, copy/open utilities, and safe one-click module recovery.
 */
public class CrashDoctorScreen extends Screen {
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);

    private final Screen parent;
    private final List<CrashDoctor.Diagnosis> items = new ArrayList<>();
    private int selectedIdx = 0;
    private double bodyScroll = 0.0;
    private boolean showRawExcerpt = false;
    private String feedbackMsg = "";
    private long feedbackExpireMs = 0L;

    public CrashDoctorScreen(Screen parent, CrashDoctor.Diagnosis initialDiagnosis) {
        super(Component.literal("Crash Doctor"));
        this.parent = parent;
        reloadItems(initialDiagnosis);
    }

    private void reloadItems(CrashDoctor.Diagnosis preferred) {
        this.items.clear();
        List<CrashDoctor.Diagnosis> history = CrashDoctor.getHistory();
        if (preferred != null && !history.contains(preferred)) {
            this.items.add(preferred);
        }
        this.items.addAll(history);
        if (this.items.isEmpty()) {
            CrashDoctor.Diagnosis scan = CrashDoctor.scanLatestLog();
            if (scan != null) {
                this.items.add(scan);
            }
        }
        if (preferred != null) {
            int idx = this.items.indexOf(preferred);
            this.selectedIdx = Math.max(0, idx);
        } else {
            this.selectedIdx = 0;
        }
        this.bodyScroll = 0.0;
    }

    private CrashDoctor.Diagnosis current() {
        if (this.items.isEmpty()) return null;
        int idx = Math.clamp(this.selectedIdx, 0, this.items.size() - 1);
        return this.items.get(idx);
    }

    private int panelW() {
        return Math.clamp(this.width - 36, 480, 740);
    }

    private int panelH() {
        return Math.clamp(this.height - 32, 300, 460);
    }

    private void setFeedback(String msg) {
        this.feedbackMsg = msg;
        this.feedbackExpireMs = System.currentTimeMillis() + 3000L;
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

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int bg = 0xF4000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        int pw = panelW();
        int ph = panelH();
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;

        GuiRenderUtils.drawDropShadow(extractor, px, py, pw, ph, 10, 6, 130);
        GuiRenderUtils.fillRoundedRect(extractor, px, py, pw, ph, 10, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, px, py, pw, ph, 10, border);

        // Header
        int headerH = 40;
        GuiRenderUtils.fillRoundedRect(extractor, px, py, pw, headerH, 10, bgDark);
        extractor.fill(px + 1, py + headerH, px + pw - 1, py + headerH + 1, border);
        GuiRenderUtils.drawText(extractor, this.font, "🩺 Crash Doctor", px + 14, py + 10, accent, true);
        String sub = "Prevented Crashes: " + CrashGuardManager.getPreventedCount() + " • Plain-English Log & Mixin Analyzer";
        GuiRenderUtils.drawText(extractor, this.font, sub, px + 14, py + 23, 0xFF94A3B8, false);

        // Scan latest.log button & Close button
        int closeW = 54;
        int closeX = px + pw - closeW - 10;
        int btnY = py + 9;
        int btnH = 22;
        boolean closeHov = isHovered(mouseX, mouseY, closeX, btnY, closeW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, closeX, btnY, closeW, btnH, 5, closeHov ? 0x44EF4444 : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, closeX, btnY, closeW, btnH, 5, closeHov ? 0xFFF87171 : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Close", closeX + closeW / 2, btnY + 7, closeHov ? 0xFFFCA5A5 : 0xFFE2E8F0);

        int scanW = 98;
        int scanX = closeX - scanW - 6;
        boolean scanHov = isHovered(mouseX, mouseY, scanX, btnY, scanW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, scanX, btnY, scanW, btnH, 5, scanHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, scanX, btnY, scanW, btnH, 5, scanHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "🔍 Scan latest.log", scanX + scanW / 2, btnY + 7, scanHov ? accent : 0xFFE2E8F0);

        // Left History Column
        int sideW = 166;
        int contentY = py + headerH + 8;
        int contentH = ph - headerH - 18;
        int sideX = px + 10;
        GuiRenderUtils.fillRoundedRect(extractor, sideX, contentY, sideW, contentH, 7, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, sideX, contentY, sideW, contentH, 7, border);
        GuiRenderUtils.drawText(extractor, this.font, "DIAGNOSIS HISTORY", sideX + 8, contentY + 8, 0xFF64748B, false);

        int rowY = contentY + 22;
        int rowH = 30;
        for (int i = 0; i < this.items.size() && rowY + rowH <= contentY + contentH - 6; i++) {
            CrashDoctor.Diagnosis d = this.items.get(i);
            boolean sel = (i == this.selectedIdx);
            boolean hov = isHovered(mouseX, mouseY, sideX + 5, rowY, sideW - 10, rowH);
            int rowBg = sel ? GuiRenderUtils.withAlpha(accent, 42) : (hov ? surfaceHover : surface);
            GuiRenderUtils.fillRoundedRect(extractor, sideX + 5, rowY, sideW - 10, rowH, 5, rowBg);
            GuiRenderUtils.drawRoundedOutline(extractor, sideX + 5, rowY, sideW - 10, rowH, 5, sel ? accent : border);
            int sevCol = severityColor(d.severity());
            GuiRenderUtils.fillRoundedRect(extractor, sideX + 9, rowY + 7, 5, 5, 2, sevCol);
            String t = GuiRenderUtils.truncate(this.font, d.title(), sideW - 28);
            GuiRenderUtils.drawText(extractor, this.font, t, sideX + 18, rowY + 5, sel ? 0xFFFFFFFF : 0xFFE2E8F0, false);
            String timeStr = d.timestampMs() > 0 ? TIME_FMT.format(new Date(d.timestampMs())) : "";
            GuiRenderUtils.drawText(extractor, this.font, d.severity() + " • " + timeStr, sideX + 18, rowY + 17, 0xFF64748B, false);
            rowY += rowH + 4;
        }

        // Main Diagnosis Pane
        int mainX = sideX + sideW + 10;
        int mainW = pw - sideW - 30;
        int actionBarH = 32;
        int mainBodyH = contentH - actionBarH - 8;

        GuiRenderUtils.fillRoundedRect(extractor, mainX, contentY, mainW, mainBodyH, 7, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, mainX, contentY, mainW, mainBodyH, 7, border);

        CrashDoctor.Diagnosis cur = current();
        if (cur == null) {
            GuiRenderUtils.drawCenteredText(extractor, this.font, "No crashes recorded yet. Click 'Scan latest.log' to inspect.",
                    mainX + mainW / 2, contentY + mainBodyH / 2 - 4, 0xFF94A3B8);
        } else {
            extractor.enableScissor(mainX + 4, contentY + 4, mainX + mainW - 4, contentY + mainBodyH - 4);
            int curY = (int) Math.round(contentY + 10 - this.bodyScroll);
            int innerX = mainX + 12;
            int innerW = mainW - 24;

            // Severity Pill + Title
            int sevCol = severityColor(cur.severity());
            String sevLabel = cur.severity();
            int sevW = this.font.width(sevLabel) + 10;
            GuiRenderUtils.fillRoundedRect(extractor, innerX, curY, sevW, 14, 4, GuiRenderUtils.withAlpha(sevCol, 45));
            GuiRenderUtils.drawRoundedOutline(extractor, innerX, curY, sevW, 14, 4, sevCol);
            GuiRenderUtils.drawCenteredText(extractor, this.font, sevLabel, innerX + sevW / 2, curY + 3, sevCol);

            if (cur.suspectedSource() != null && !cur.suspectedSource().isBlank()) {
                String srcLabel = "Source: " + cur.suspectedSource();
                int srcW = Math.min(innerW - sevW - 8, this.font.width(srcLabel) + 10);
                GuiRenderUtils.fillRoundedRect(extractor, innerX + sevW + 6, curY, srcW, 14, 4, surface);
                GuiRenderUtils.drawCenteredText(extractor, this.font,
                        GuiRenderUtils.truncate(this.font, srcLabel, srcW - 6),
                        innerX + sevW + 6 + srcW / 2, curY + 3, 0xFFE2E8F0);
            }
            curY += 20;

            GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, cur.title(), innerW),
                    innerX, curY, 0xFFFFFFFF, true);
            curY += 15;

            for (FormattedCharSequence line : this.font.split(Component.literal(cur.summary()), innerW)) {
                extractor.text(this.font, line, innerX, curY, 0xFFCBD5E1, false);
                curY += 11;
            }
            curY += 8;

            // Recommended Fix Steps
            GuiRenderUtils.drawText(extractor, this.font, "RECOMMENDED FIXES", innerX, curY, accent, false);
            curY += 13;
            int stepNum = 1;
            for (String step : cur.fixSteps()) {
                List<FormattedCharSequence> wrapped = this.font.split(Component.literal(stepNum + ". " + step), innerW - 12);
                int boxH = Math.max(18, wrapped.size() * 11 + 8);
                GuiRenderUtils.fillRoundedRect(extractor, innerX, curY, innerW, boxH, 5, surface);
                int sy = curY + 4;
                for (FormattedCharSequence line : wrapped) {
                    extractor.text(this.font, line, innerX + 7, sy, 0xFFF1F5F9, false);
                    sy += 11;
                }
                curY += boxH + 4;
                stepNum++;
            }

            // Raw Excerpt toggle & box
            if (cur.rawExcerpt() != null && !cur.rawExcerpt().isBlank()) {
                curY += 4;
                String toggleLabel = this.showRawExcerpt ? "▾ Hide Raw Stack Trace" : "▸ Show Raw Stack Trace";
                GuiRenderUtils.drawText(extractor, this.font, toggleLabel, innerX, curY, 0xFF94A3B8, false);
                curY += 13;
                if (this.showRawExcerpt) {
                    String[] rawLines = cur.rawExcerpt().split("\\r?\\n");
                    int boxH = rawLines.length * 10 + 10;
                    GuiRenderUtils.fillRoundedRect(extractor, innerX, curY, innerW, boxH, 5, 0xCC060911);
                    int ry = curY + 5;
                    for (String raw : rawLines) {
                        GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, raw, innerW - 10),
                                innerX + 5, ry, 0xFFFCA5A5, false);
                        ry += 10;
                    }
                    curY += boxH + 6;
                }
            }
            extractor.disableScissor();
        }

        // Bottom Action Bar
        int barY = contentY + mainBodyH + 8;
        int ax = mainX;
        int ah = actionBarH;

        if (cur != null && cur.suspectedStarModule() != null) {
            Module mod = findStarModule(cur.suspectedStarModule());
            boolean canDisable = mod != null && mod.isEnabled();
            String disLabel = canDisable ? ("Disable " + mod.getName()) : (cur.suspectedStarModule() + " Disabled");
            int disW = Math.min(180, this.font.width(disLabel) + 16);
            boolean disHov = canDisable && isHovered(mouseX, mouseY, ax, barY, disW, ah - 4);
            GuiRenderUtils.fillRoundedRect(extractor, ax, barY, disW, ah - 4, 6,
                    canDisable ? (disHov ? 0x66EF4444 : 0x33EF4444) : surface);
            GuiRenderUtils.drawRoundedOutline(extractor, ax, barY, disW, ah - 4, 6,
                    canDisable ? 0xFFF87171 : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, disLabel, ax + disW / 2, barY + 9,
                    canDisable ? 0xFFFCA5A5 : 0xFF34D399);
            ax += disW + 6;
        }

        int copyW = 104;
        boolean copyHov = cur != null && isHovered(mouseX, mouseY, ax, barY, copyW, ah - 4);
        GuiRenderUtils.fillRoundedRect(extractor, ax, barY, copyW, ah - 4, 6, copyHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, ax, barY, copyW, ah - 4, 6, copyHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "📋 Copy Diagnosis", ax + copyW / 2, barY + 9, copyHov ? accent : 0xFFE2E8F0);
        ax += copyW + 6;

        int openW = 122;
        boolean openHov = isHovered(mouseX, mouseY, ax, barY, openW, ah - 4);
        GuiRenderUtils.fillRoundedRect(extractor, ax, barY, openW, ah - 4, 6, openHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, ax, barY, openW, ah - 4, 6, openHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "📁 Open crash-reports", ax + openW / 2, barY + 9, openHov ? accent : 0xFFE2E8F0);

        if (!this.feedbackMsg.isEmpty() && System.currentTimeMillis() < this.feedbackExpireMs) {
            int fw = this.font.width(this.feedbackMsg);
            GuiRenderUtils.drawText(extractor, this.font, this.feedbackMsg, mainX + mainW - fw - 4, barY + 9, 0xFF34D399, false);
        }
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();

            int pw = panelW();
            int ph = panelH();
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            int headerH = 40;
            int btnY = py + 9;
            int btnH = 22;

            int closeW = 54;
            int closeX = px + pw - closeW - 10;
            if (isHovered(mx, my, closeX, btnY, closeW, btnH)) {
                playClick();
                onClose();
                return true;
            }

            int scanW = 98;
            int scanX = closeX - scanW - 6;
            if (isHovered(mx, my, scanX, btnY, scanW, btnH)) {
                playClick();
                CrashDoctor.Diagnosis scanned = CrashDoctor.scanLatestLog();
                reloadItems(scanned);
                setFeedback("Scanned logs/latest.log");
                return true;
            }

            int sideW = 166;
            int contentY = py + headerH + 8;
            int contentH = ph - headerH - 18;
            int sideX = px + 10;
            int rowY = contentY + 22;
            int rowH = 30;
            for (int i = 0; i < this.items.size() && rowY + rowH <= contentY + contentH - 6; i++) {
                if (isHovered(mx, my, sideX + 5, rowY, sideW - 10, rowH)) {
                    playClick();
                    this.selectedIdx = i;
                    this.bodyScroll = 0.0;
                    return true;
                }
                rowY += rowH + 4;
            }

            int mainX = sideX + sideW + 10;
            int mainW = pw - sideW - 30;
            int actionBarH = 32;
            int mainBodyH = contentH - actionBarH - 8;

            if (isHovered(mx, my, mainX, contentY, mainW, mainBodyH) && current() != null) {
                this.showRawExcerpt = !this.showRawExcerpt;
                playClick();
                return true;
            }

            int barY = contentY + mainBodyH + 8;
            int ax = mainX;
            CrashDoctor.Diagnosis cur = current();
            if (cur != null && cur.suspectedStarModule() != null) {
                Module mod = findStarModule(cur.suspectedStarModule());
                boolean canDisable = mod != null && mod.isEnabled();
                String disLabel = canDisable ? ("Disable " + mod.getName()) : (cur.suspectedStarModule() + " Disabled");
                int disW = Math.min(180, this.font.width(disLabel) + 16);
                if (canDisable && isHovered(mx, my, ax, barY, disW, actionBarH - 4)) {
                    playClick();
                    mod.setEnabled(false);
                    StarClient.getInstance().getConfigManager().saveConfig();
                    ToastNotificationManager.pushToast("crash_doctor:disable", "Module Disabled", mod.getName() + " turned off safely", "FIXED", 0xFF34D399);
                    setFeedback("Disabled " + mod.getName());
                    return true;
                }
                ax += disW + 6;
            }

            int copyW = 104;
            if (cur != null && isHovered(mx, my, ax, barY, copyW, actionBarH - 4)) {
                playClick();
                StringBuilder sb = new StringBuilder();
                sb.append("Crash Doctor Diagnosis: ").append(cur.title()).append('\n');
                sb.append("Severity: ").append(cur.severity()).append(" | Source: ").append(cur.suspectedSource()).append('\n');
                sb.append("Summary: ").append(cur.summary()).append('\n');
                for (int i = 0; i < cur.fixSteps().size(); i++) {
                    sb.append(i + 1).append(". ").append(cur.fixSteps().get(i)).append('\n');
                }
                if (!cur.rawExcerpt().isBlank()) {
                    sb.append("\nExcerpt:\n").append(cur.rawExcerpt());
                }
                Minecraft.getInstance().keyboardHandler.setClipboard(sb.toString().trim());
                setFeedback("Copied diagnosis!");
                return true;
            }
            ax += copyW + 6;

            int openW = 122;
            if (isHovered(mx, my, ax, barY, openW, actionBarH - 4)) {
                playClick();
                File dir = new File(Minecraft.getInstance().gameDirectory, "crash-reports");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                PlatformCompat.openFile(dir);
                setFeedback("Opened crash-reports/");
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        this.bodyScroll = Math.max(0.0, this.bodyScroll - verticalAmount * 22.0);
        return true;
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
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Module findStarModule(String name) {
        StarClient sc = StarClient.getInstance();
        ModuleManager mm = sc != null ? sc.getModuleManager() : null;
        return mm != null ? mm.getModuleByName(name) : null;
    }

    private static int severityColor(String sev) {
        if ("CRITICAL".equalsIgnoreCase(sev)) return 0xFFF87171;
        if ("HIGH".equalsIgnoreCase(sev)) return 0xFFFB923C;
        if ("INFO".equalsIgnoreCase(sev)) return 0xFF34D399;
        return 0xFFFBBF24;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}

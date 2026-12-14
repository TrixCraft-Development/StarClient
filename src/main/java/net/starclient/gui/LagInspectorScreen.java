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
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;
import net.starclient.module.AsyncWorldSaveManager;
import net.starclient.module.ChunkGenThreadManager;
import net.starclient.module.ChunkUploadPacer;
import net.starclient.module.ClientProfiler;
import net.starclient.module.CreateWorldPrewarmer;
import net.starclient.module.DistantHorizonsBridge;
import net.starclient.module.FrameTimeGovernor;
import net.starclient.module.LagInspectorManager;
import net.starclient.module.MicroStutterShield;
import net.starclient.module.PerformanceAdvisor;
import net.starclient.module.PerformanceModCompat;
import net.starclient.module.PerformanceState;
import net.starclient.module.ResolutionScaleState;
import net.starclient.module.SmartFramePacer;
import net.starclient.module.UpscalerCapabilities;
import net.starclient.module.WaypointsState;
import net.starclient.module.WorldLoadTelemetry;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Locale;

/**
 * Glassmorphic Base Lag & Entity Hotspot Inspector dashboard ("Lag Inspector" WORLD module, Hotkey: ;):
 * Breaks down loaded Entities, Block Entities, and Hottest Chunks with proportional bar charts
 * and 1-click 3D hotspot highlighting & Waypoint pinning.
 */
public class LagInspectorScreen extends Screen {

    private static final int ROW_H = 26;

    private final Screen parent;
    private int activeTab = 0; // 0 = Hot Chunks, 1 = Entities, 2 = Block Entities, 3 = Profiler, 4 = Startup
    private double scroll = 0.0;

    // Geometry
    private int panelX, panelY, panelW, panelH;
    private int listTop, listBottom;
    private int rescanX, topChunksBtnX, clearBtnX, closeBtnX, hdrBtnY;
    private int tabY, tabW;
    private final int[] tabX = new int[5];
    private int copyFlagsBtnX, copyFlagsBtnY, copyFlagsBtnW, copyFlagsBtnH;
    private int autoTuneBtnX, autoTuneBtnY, autoTuneBtnW, autoTuneBtnH;

    // Auto-Tune confirmation modal state
    private boolean showAutoTuneModal = false;
    private List<PerformanceAdvisor.Recommendation> autoTuneRecs = List.of();
    private int modalX, modalY, modalW, modalH;
    private int modalApplyX, modalApplyY, modalApplyW, modalApplyH;
    private int modalCancelX, modalCancelY, modalCancelW, modalCancelH;

    private String statusMsg = "";
    private long statusUntilMs = 0L;

    public LagInspectorScreen(Screen parent) {
        this(parent, 0);
    }

    public LagInspectorScreen(Screen parent, int initialTab) {
        super(Component.literal("Lag & Hotspot Inspector"));
        this.parent = parent;
        this.activeTab = Math.clamp(initialTab, 0, 4);
    }

    @Override
    protected void init() {
        super.init();
        LagInspectorManager.scanNow(Minecraft.getInstance());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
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
        if ((mc.level == null || mc.player == null) && this.activeTab != 4) {
            this.onClose();
            return;
        }
        this.copyFlagsBtnW = 0;
        this.autoTuneBtnW = 0;

        graphics.fill(0, 0, this.width, this.height, 0x88060A14);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs != null ? cs.getMenuAccentColor() : 0xFF38BDF8;
        int bg = cs != null ? (0xF2000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF)) : 0xF20F172A;
        int bgDark = cs != null ? cs.getMenuBackgroundDarkColor() : 0xFF0A101E;
        int surface = cs != null ? cs.getMenuSurfaceColor() : 0xFF162032;
        int surfaceHov = cs != null ? cs.getMenuSurfaceHoverColor() : 0xFF1E293B;
        int border = cs != null ? cs.getMenuBorderColor() : 0xFF334155;

        this.panelW = Math.min(590, this.width - 24);
        this.panelH = Math.min(372, this.height - 24);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;

        LagInspectorManager.ScanSnapshot snap = LagInspectorManager.getLatest();

        GuiRenderUtils.drawDropShadow(graphics, panelX, panelY, panelW, panelH, 8, 8, 150);
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, panelW, panelH, 8, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, panelX, panelY, panelW, panelH, 8, border);

        // Header Bar
        int headerH = 28;
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, panelW, headerH, 8, surface);
        graphics.fill(panelX, panelY + headerH - 1, panelX + panelW, panelY + headerH, border);
        GuiRenderUtils.drawText(graphics, this.font, "🔥 Lag & Entity Hotspot Inspector", panelX + 10, panelY + 10, accent, true);

        this.hdrBtnY = panelY + 6;
        this.closeBtnX = panelX + panelW - 22;
        this.clearBtnX = closeBtnX - 58;
        this.topChunksBtnX = clearBtnX - 84;
        this.rescanX = topChunksBtnX - 56;

        drawHdrBtn(graphics, rescanX, hdrBtnY, 52, "↻ Scan", false, mouseX, mouseY, bgDark, surfaceHov, border, accent);
        boolean topActive = LagInspectorManager.getHighlightMode() == LagInspectorManager.HighlightMode.TOP_CHUNKS;
        drawHdrBtn(graphics, topChunksBtnX, hdrBtnY, 80, "👁 Top Chunks", topActive, mouseX, mouseY, bgDark, surfaceHov, border, accent);
        boolean hasHl = LagInspectorManager.getHighlightMode() != LagInspectorManager.HighlightMode.NONE;
        drawHdrBtn(graphics, clearBtnX, hdrBtnY, 54, "Clear 3D", false, mouseX, mouseY,
                hasHl ? 0x33EF4444 : bgDark, hasHl ? 0x66EF4444 : surfaceHov, hasHl ? 0xAAEF4444 : border,
                hasHl ? 0xFFFCA5A5 : 0xFF64748B);
        drawHdrBtn(graphics, closeBtnX, hdrBtnY, 16, "✕", false, mouseX, mouseY, bgDark, 0x66EF4444, border, 0xFFFCA5A5);

        // KPI Summary Row
        int kpiY = panelY + headerH + 8;
        int kpiH = 30;
        int kpiGap = 6;
        int kpiW = (panelW - 20 - kpiGap * 3) / 4;
        int fps = mc.getFps();
        int fpsCol = fps >= 60 ? 0xFF34D399 : (fps >= 30 ? 0xFFFBBF24 : 0xFFF87171);
        drawKpiCard(graphics, panelX + 10, kpiY, kpiW, kpiH, "Current FPS", String.valueOf(fps), fpsCol, bgDark, border);
        drawKpiCard(graphics, panelX + 10 + (kpiW + kpiGap), kpiY, kpiW, kpiH, "Entities",
                String.valueOf(snap.totalEntities()), snap.totalEntities() > 150 ? 0xFFF87171 : 0xFF38BDF8, bgDark, border);
        drawKpiCard(graphics, panelX + 10 + (kpiW + kpiGap) * 2, kpiY, kpiW, kpiH, "Block Entities",
                String.valueOf(snap.totalBlockEntities()), snap.totalBlockEntities() > 250 ? 0xFFFBBF24 : 0xFFA78BFA, bgDark, border);
        drawKpiCard(graphics, panelX + 10 + (kpiW + kpiGap) * 3, kpiY, kpiW, kpiH, "Scanned Chunks",
                String.valueOf(snap.scannedChunks()), 0xFFE2E8F0, bgDark, border);

        // Tabs Row
        this.tabY = kpiY + kpiH + 8;
        int tabH = 20;
        int tabGap = 5;
        this.tabW = (panelW - 20 - tabGap * 4) / 5;
        String[] tabLabels = {
                "🔥 Chunks (" + snap.hotChunks().size() + ")",
                "🐄 Entities (" + snap.entityStats().size() + ")",
                "📦 Blocks (" + snap.blockEntityStats().size() + ")",
                "⚡ Profiler",
                "⏱ Startup"
        };
        for (int i = 0; i < 5; i++) {
            this.tabX[i] = panelX + 10 + i * (this.tabW + tabGap);
            boolean active = (i == this.activeTab);
            boolean hov = !showAutoTuneModal && hovered(mouseX, mouseY, tabX[i], tabY, tabW, tabH);
            GuiRenderUtils.fillRoundedRect(graphics, tabX[i], tabY, tabW, tabH, 5,
                    active ? GuiRenderUtils.withAlpha(accent, 55) : (hov ? surfaceHov : bgDark));
            GuiRenderUtils.drawRoundedOutline(graphics, tabX[i], tabY, tabW, tabH, 5, active ? accent : border);
            GuiRenderUtils.drawCenteredText(graphics, this.font,
                    GuiRenderUtils.truncate(this.font, tabLabels[i], tabW - 6),
                    tabX[i] + tabW / 2, tabY + 6,
                    active ? 0xFFFFFFFF : 0xFFCBD5E1);
        }

        // Scrollable Results Area
        this.listTop = tabY + tabH + 8;
        this.listBottom = panelY + panelH - 18;
        int listH = Math.max(60, listBottom - listTop);
        GuiRenderUtils.fillRoundedRect(graphics, panelX + 10, listTop, panelW - 20, listH, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, panelX + 10, listTop, panelW - 20, listH, 6, border);

        if (this.activeTab == 0) {
            renderHotChunksList(graphics, mc, snap.hotChunks(), mouseX, mouseY, listH, accent, surface, surfaceHov);
        } else if (this.activeTab == 1) {
            renderTypeStatsList(graphics, snap.entityStats(), true, mouseX, mouseY, listH, accent, surface, surfaceHov);
        } else if (this.activeTab == 2) {
            renderTypeStatsList(graphics, snap.blockEntityStats(), false, mouseX, mouseY, listH, accent, surface, surfaceHov);
        } else if (this.activeTab == 3) {
            renderClientProfilerTab(graphics, mc, listH, mouseX, mouseY, accent, surface, border);
        } else {
            renderStartupTab(graphics, listH, accent, surface, border);
        }

        // Footer
        boolean hasStatus = !statusMsg.isEmpty() && System.currentTimeMillis() < statusUntilMs;
        String footer = hasStatus ? statusMsg
                : "Click any chunk or type to highlight it in 3D  •  📍 Pin hotspot chunk as Waypoint  •  ESC: Close";
        GuiRenderUtils.drawCenteredText(graphics, this.font,
                GuiRenderUtils.truncate(this.font, footer, panelW - 20),
                panelX + panelW / 2, panelY + panelH - 12, hasStatus ? 0xFF34D399 : 0xFF64748B);

        if (showAutoTuneModal) {
            renderAutoTuneModal(graphics, mouseX, mouseY, accent, bg, surface, surfaceHov, border);
        }
    }

    private void renderHotChunksList(GuiGraphicsExtractor graphics, Minecraft mc,
                                     List<LagInspectorManager.ChunkHotspot> chunks,
                                     int mouseX, int mouseY, int listH,
                                     int accent, int surface, int surfaceHov) {
        int innerH = listH - 8;
        int totalH = Math.max(0, chunks.size() * (ROW_H + 3) - 3);
        int maxScroll = Math.max(0, totalH - innerH);
        this.scroll = Math.clamp(this.scroll, 0.0, maxScroll);

        int maxScore = chunks.isEmpty() ? 1 : Math.max(1, chunks.get(0).score());

        graphics.enableScissor(panelX + 13, listTop + 3, panelX + panelW - 13, listBottom - 3);
        if (chunks.isEmpty()) {
            GuiRenderUtils.drawCenteredText(graphics, this.font, "No dense entity or block-entity hotspots found nearby!",
                    panelX + panelW / 2, listTop + listH / 2 - 4, 0xFF34D399);
        } else {
            int ry = (int) Math.round(listTop + 5 - this.scroll);
            int rx = panelX + 15;
            int rw = panelW - 30 - (maxScroll > 0 ? 6 : 0);

            for (int i = 0; i < chunks.size(); i++) {
                LagInspectorManager.ChunkHotspot c = chunks.get(i);
                if (ry + ROW_H >= listTop && ry <= listBottom) {
                    boolean active = LagInspectorManager.getHighlightMode() == LagInspectorManager.HighlightMode.SINGLE_CHUNK
                            && LagInspectorManager.getFocusCx() == c.cx() && LagInspectorManager.getFocusCz() == c.cz();
                    boolean hov = mouseY >= listTop + 3 && mouseY <= listBottom - 3
                            && hovered(mouseX, mouseY, rx, ry, rw, ROW_H);

                    GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, ROW_H, 4,
                            active ? GuiRenderUtils.withAlpha(accent, 42) : (hov ? surfaceHov : surface));

                    // Heat bar background proportional to lag score
                    float ratio = Math.clamp((float) c.score() / maxScore, 0.04f, 1.0f);
                    int heatCol = ratio > 0.7f ? 0xFFEF4444 : (ratio > 0.35f ? 0xFFF59E0B : 0xFF38BDF8);
                    GuiRenderUtils.fillRoundedRect(graphics, rx + 2, ry + ROW_H - 3, Math.round((rw - 4) * ratio), 2, 1, heatCol);

                    if (active || hov) {
                        GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, ROW_H, 4, active ? accent : heatCol);
                    }

                    int pinX = rx + rw - 19;
                    int pinY = ry + 5;
                    boolean pinHov = hovered(mouseX, mouseY, pinX, pinY, 15, 15);
                    GuiRenderUtils.fillRoundedRect(graphics, pinX, pinY, 15, 15, 3, pinHov ? GuiRenderUtils.withAlpha(accent, 75) : 0x440B1120);
                    GuiRenderUtils.drawCenteredText(graphics, this.font, "📍", pinX + 7, pinY + 3, pinHov ? 0xFFFFFFFF : 0xFF94A3B8);

                    int dist = (int) Math.round(Math.hypot(c.centerX() - mc.player.getX(), c.centerZ() - mc.player.getZ()));
                    String left = String.format(Locale.US, "#%d  Chunk [%d, %d]  (X:%d Z:%d • %dm)",
                            i + 1, c.cx(), c.cz(), c.centerX(), c.centerZ(), dist);
                    String right = c.entityCount() + " Ent • " + c.blockEntityCount() + " BE  (" + c.topCause() + ")";

                    graphics.text(this.font, GuiRenderUtils.truncate(this.font, left, rw - 32), rx + 6, ry + 4, 0xFFF8FAFC, false);
                    graphics.text(this.font, GuiRenderUtils.truncate(this.font, right, rw - 32), rx + 6, ry + 14, heatCol, false);
                }
                ry += ROW_H + 3;
            }
        }
        graphics.disableScissor();
        drawScrollbar(graphics, maxScroll, innerH, totalH, accent);
    }

    private void renderTypeStatsList(GuiGraphicsExtractor graphics, List<LagInspectorManager.TypeStat> stats,
                                     boolean isEntity, int mouseX, int mouseY, int listH,
                                     int accent, int surface, int surfaceHov) {
        int innerH = listH - 8;
        int totalH = Math.max(0, stats.size() * (ROW_H + 3) - 3);
        int maxScroll = Math.max(0, totalH - innerH);
        this.scroll = Math.clamp(this.scroll, 0.0, maxScroll);

        int maxCount = stats.isEmpty() ? 1 : Math.max(1, stats.get(0).count());

        graphics.enableScissor(panelX + 13, listTop + 3, panelX + panelW - 13, listBottom - 3);
        if (stats.isEmpty()) {
            GuiRenderUtils.drawCenteredText(graphics, this.font, "None detected within scan range",
                    panelX + panelW / 2, listTop + listH / 2 - 4, 0xFF64748B);
        } else {
            int ry = (int) Math.round(listTop + 5 - this.scroll);
            int rx = panelX + 15;
            int rw = panelW - 30 - (maxScroll > 0 ? 6 : 0);

            LagInspectorManager.HighlightMode targetMode = isEntity
                    ? LagInspectorManager.HighlightMode.ENTITY_TYPE
                    : LagInspectorManager.HighlightMode.BLOCK_ENTITY_TYPE;

            for (LagInspectorManager.TypeStat st : stats) {
                if (ry + ROW_H >= listTop && ry <= listBottom) {
                    boolean active = LagInspectorManager.getHighlightMode() == targetMode
                            && st.typeName().equals(LagInspectorManager.getFocusTypeName());
                    boolean hov = mouseY >= listTop + 3 && mouseY <= listBottom - 3
                            && hovered(mouseX, mouseY, rx, ry, rw, ROW_H);

                    GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, ROW_H, 4,
                            active ? GuiRenderUtils.withAlpha(accent, 42) : (hov ? surfaceHov : surface));

                    float ratio = Math.clamp((float) st.count() / maxCount, 0.04f, 1.0f);
                    int barCol = ratio > 0.65f ? 0xFFF59E0B : accent;
                    GuiRenderUtils.fillRoundedRect(graphics, rx + 2, ry + ROW_H - 3, Math.round((rw - 4) * ratio), 2, 1, barCol);

                    if (active || hov) {
                        GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, ROW_H, 4, active ? accent : barCol);
                    }

                    String countBadge = "×" + st.count();
                    int cw = this.font.width(countBadge);
                    graphics.text(this.font, GuiRenderUtils.truncate(this.font, st.typeName(), rw - cw - 20), rx + 7, ry + 4, 0xFFF8FAFC, true);
                    graphics.text(this.font, countBadge, rx + rw - cw - 7, ry + 4, barCol, true);

                    String hotInfo = String.format(Locale.US, "Heaviest Chunk: [%d, %d] (%d here)  •  Click to highlight in 3D",
                            st.hottestCx(), st.hottestCz(), st.hottestCount());
                    graphics.text(this.font, GuiRenderUtils.truncate(this.font, hotInfo, rw - 14), rx + 7, ry + 14, 0xFF94A3B8, false);
                }
                ry += ROW_H + 3;
            }
        }
        graphics.disableScissor();
        drawScrollbar(graphics, maxScroll, innerH, totalH, accent);
    }

    private void renderClientProfilerTab(GuiGraphicsExtractor graphics, Minecraft mc, int listH,
                                         int mouseX, int mouseY, int accent, int surface, int border) {
        int innerH = listH - 8;
        int totalH = 602;
        int maxScroll = Math.max(0, totalH - innerH);
        this.scroll = Math.clamp(this.scroll, 0.0, maxScroll);
        this.copyFlagsBtnW = 0;
        this.autoTuneBtnW = 0;

        graphics.enableScissor(panelX + 13, listTop + 3, panelX + panelW - 13, listBottom - 3);
        int rx = panelX + 16;
        int rw = panelW - 32 - (maxScroll > 0 ? 6 : 0);
        int ry = (int) Math.round(listTop + 6 - this.scroll);

        // 1. Frame-time, 1% Low FPS & Heap Allocation Cards
        int low1 = (int) Math.round(ClientProfiler.getLow1Fps());
        int avgFps = (int) Math.round(ClientProfiler.getAvgFps());
        double avgMs = ClientProfiler.getAvgFrameMs();
        int lowCol = low1 >= 55 ? 0xFF34D399 : (low1 >= 30 ? 0xFFFBBF24 : 0xFFF87171);

        int cGap = 5;
        int cw = (rw - cGap * 3) / 4;
        int ch = 32;
        drawKpiCard(graphics, rx, ry, cw, ch, "Avg Frame", String.format(Locale.US, "%.1f ms (%d)", avgMs, avgFps), accent, surface, border);
        drawKpiCard(graphics, rx + (cw + cGap), ry, cw, ch, "1% Low FPS", low1 + " FPS", lowCol, surface, border);
        drawKpiCard(graphics, rx + (cw + cGap) * 2, ry, cw, ch, "Heap Usage",
                ClientProfiler.getUsedMb() + "/" + ClientProfiler.getMaxMb() + " MB", 0xFFE2E8F0, surface, border);
        drawKpiCard(graphics, rx + (cw + cGap) * 3, ry, cw, ch, "Alloc Rate",
                String.format(Locale.US, "%.1f MB/s", ClientProfiler.getAllocMbPerSec()),
                ClientProfiler.getAllocMbPerSec() > 180.0 ? 0xFFF87171 : 0xFF34D399, surface, border);
        ry += ch + 6;

        // Status Line (Backend, Preset, RD, Adaptive Scale, Resolution Scale, DH)
        int rd = mc.options != null ? mc.options.renderDistance().get() : 12;
        String envLine = String.format(Locale.US,
                "%s  •  Preset: %s  •  RD: %d ch  •  Res: %s  •  DH: %s",
                UpscalerCapabilities.getBackendName(),
                PerformanceState.getActivePresetName(),
                rd,
                ResolutionScaleState.getStatusSummary(),
                DistantHorizonsBridge.getStatusSummary());
        GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, 16, 4, surface);
        GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncate(this.font, envLine, rw - 10), rx + 6, ry + 4, 0xFFCBD5E1);
        ry += 22;

        // 1b. Frame-Time Intelligence (Engine 4.0) Breakdown
        FrameTimeGovernor.BottleneckType bType = FrameTimeGovernor.getBottleneck();
        int bCol = BottleneckHudRenderer.colorForBottleneck(bType);
        GuiRenderUtils.drawText(graphics, this.font, "FRAME-TIME INTELLIGENCE (ENGINE 4.0)", rx, ry, bCol, true);
        ry += 12;

        double targetFps = Math.clamp(PerformanceState.getTargetFps(), 30.0, 240.0);
        double targetMs = 1000.0 / targetFps;
        double cpuSplit = FrameTimeGovernor.getLastCpuSplitMs();
        double gpuSplit = FrameTimeGovernor.getLastGpuSplitMs();
        double chunkMs = ChunkUploadPacer.getEmaUploadMs();
        if (cpuSplit <= 0.0 && gpuSplit <= 0.0) {
            cpuSplit = ClientProfiler.getEmaCpuTickMs();
            gpuSplit = ClientProfiler.getEmaWorldRenderMs() + ClientProfiler.getEmaPresentWaitMs();
        }
        double denomMs = Math.max(targetMs, cpuSplit + gpuSplit);
        GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, 18, 4, surface);
        int barW = rw - 12;
        int barX = rx + 6;
        int barY = ry + 13;
        GuiRenderUtils.fillRoundedRect(graphics, barX, barY, barW, 3, 1, 0x22FFFFFF);
        int cpuPx = Math.clamp((int) Math.round((cpuSplit / denomMs) * barW), 0, barW);
        int gpuPx = Math.clamp((int) Math.round((gpuSplit / denomMs) * barW), 0, barW - cpuPx);
        int chunkPx = Math.clamp((int) Math.round((chunkMs / denomMs) * barW), 0, cpuPx);
        if (cpuPx > 0) GuiRenderUtils.fillRoundedRect(graphics, barX, barY, cpuPx, 3, 1, 0xFFF59E0B);
        if (gpuPx > 0) GuiRenderUtils.fillRoundedRect(graphics, barX + cpuPx, barY, gpuPx, 3, 1, 0xFF38BDF8);
        if (chunkPx > 0) GuiRenderUtils.fillRoundedRect(graphics, barX, barY, chunkPx, 3, 1, 0xFFFB923C);

        String splitSummary = String.format(Locale.US, "CPU %.1fms  •  World/GPU %.1fms  •  Budget %.1fms",
                cpuSplit, gpuSplit, targetMs);
        GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncate(this.font, splitSummary, rw - 12),
                rx + 6, ry + 3, 0xFFE2E8F0);
        ry += 22;

        int colW = (rw - 6) / 2;
        String govText = bType.getBadgeText() + " • " + FrameTimeGovernor.getActiveActionText();
        drawCounterPill(graphics, rx, ry, colW, "Governor", govText, surface, bCol);
        int shCol = MicroStutterShield.isActive() ? 0xFFA78BFA : 0xFF34D399;
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Stutter Shield",
                MicroStutterShield.getStatusTag(), surface, shCol);
        ry += 22;

        String pacerChunkText = String.format(Locale.US, "%.1f/%.1fms • %d def/s",
                chunkMs, ChunkUploadPacer.getCurrentBudgetMs(), ClientProfiler.getChunksDeferredPerSec());
        int cpCol = ChunkUploadPacer.isPacingActive() ? 0xFFFBBF24 : 0xFF34D399;
        drawCounterPill(graphics, rx, ry, colW, "Chunk Pacer", pacerChunkText, surface, cpCol);
        int fpCol = SmartFramePacer.isActivelyPacing() ? 0xFF38BDF8 : 0xFF94A3B8;
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Frame Pacer",
                SmartFramePacer.getStatusSummary(), surface, fpCol);
        ry += 26;

        // 1c. Smart World & Chunk-Gen Engine (Engine 4.5)
        boolean worldEngOn = PerformanceState.isSmartWorldEngineEnabled();
        GuiRenderUtils.drawText(graphics, this.font, "SMART WORLD & CHUNK-GEN ENGINE (ENGINE 4.5)",
                rx, ry, worldEngOn ? 0xFF34D399 : 0xFF94A3B8, true);
        ry += 12;

        drawCounterPill(graphics, rx, ry, colW, "World Load",
                WorldLoadTelemetry.getProfilerSummary(), surface,
                worldEngOn ? 0xFF34D399 : 0xFF94A3B8);
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Create Cache",
                CreateWorldPrewarmer.getStatusSummary(), surface,
                PerformanceState.isPreWarmCreateWorldEnabled() ? 0xFF38BDF8 : 0xFF94A3B8);
        ry += 22;

        drawCounterPill(graphics, rx, ry, colW, "Chunk Threads",
                ChunkGenThreadManager.getStatusSummary(), surface,
                PerformanceState.isAdaptiveChunkGenThreadsEnabled() ? 0xFFA78BFA : 0xFF94A3B8);
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Async Save",
                AsyncWorldSaveManager.getStatusSummary(), surface,
                (PerformanceState.isAsyncWorldSaveEnabled() || PerformanceModCompat.HAS_FASTQUIT) ? 0xFF34D399 : 0xFF94A3B8);
        ry += 26;

        // 2. Star Client Subsystem Timing Bars (EMA & Peak ms)
        GuiRenderUtils.drawText(graphics, this.font, "STAR CLIENT SUBSYSTEM TIMINGS (EMA / PEAK MS)", rx, ry, accent, true);
        ry += 12;

        double maxBudget = 2.0; // 2.0ms full bar reference
        ry = drawTimingRow(graphics, rx, ry, rw, "HudOverlay Render", ClientProfiler.getEmaHudMs(), ClientProfiler.getPeakHudMs(), maxBudget, surface, accent);
        ry = drawTimingRow(graphics, rx, ry, rw, "ModuleManager Ticks", ClientProfiler.getEmaModuleTickMs(), ClientProfiler.getPeakModuleTickMs(), maxBudget, surface, accent);
        ry = drawTimingRow(graphics, rx, ry, rw, "World Scanners", ClientProfiler.getEmaScannersMs(), ClientProfiler.getPeakScannersMs(), maxBudget, surface, accent);
        ry = drawTimingRow(graphics, rx, ry, rw, "3D Overlays & ESP", ClientProfiler.getEmaOverlays3dMs(), ClientProfiler.getPeakOverlays3dMs(), maxBudget, surface, accent);
        ry = drawTimingRow(graphics, rx, ry, rw, "Cosmetics & Auras", ClientProfiler.getEmaCosmeticsMs(), ClientProfiler.getPeakCosmeticsMs(), maxBudget, surface, accent);
        ry += 6;

        // 3. Performance Engine 3.0/3.5 Live Cull Counters (/sec)
        GuiRenderUtils.drawText(graphics, this.font, "PERFORMANCE ENGINE LIVE CULL COUNTERS (/SEC)", rx, ry, 0xFFFBBF24, true);
        ry += 12;

        drawCounterPill(graphics, rx, ry, colW, "Entities / Player LOD",
                ClientProfiler.getEntitiesCulledPerSec() + "e (" + ClientProfiler.getEntitiesDistPerSec() + "d/"
                        + ClientProfiler.getEntitiesOcclPerSec() + "o/" + ClientProfiler.getEntitiesClusterPerSec() + "c) • "
                        + ClientProfiler.getPlayerLayersCulledPerSec() + "p",
                surface, 0xFF38BDF8);
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Block Entities Culled",
                String.valueOf(ClientProfiler.getBlockEntitiesCulledPerSec()), surface, 0xFFA78BFA);
        ry += 22;

        drawCounterPill(graphics, rx, ry, colW, "Particles Skipped",
                String.valueOf(ClientProfiler.getParticlesCulledPerSec()), surface, 0xFF34D399);
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Sprites / Sounds",
                ClientProfiler.getSpritesSkippedPerSec() + " spr  •  " + ClientProfiler.getSoundsCulledPerSec() + " snd",
                surface, 0xFFFBBF24);
        ry += 22;

        drawCounterPill(graphics, rx, ry, colW, "Render-States (5.0)",
                ClientProfiler.getRenderStatesThrottledPerSec() + " simplified/s",
                surface, 0xFF38BDF8);
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "World Exit Trim",
                PerformanceState.isAutoTrimMemoryEnabled() ? "Auto-Trim On" : "Off",
                surface, PerformanceState.isAutoTrimMemoryEnabled() ? 0xFF34D399 : 0xFF94A3B8);
        ry += 26;

        // 4. GC Pauses, Stutters & Companion Stack Advisor
        GuiRenderUtils.drawText(graphics, this.font, "GC PAUSES, STUTTERS (60S) & COMPANION MOD STACK", rx, ry, 0xFF34D399, true);
        ry += 12;

        String gcVal = PerformanceState.isGcDiagnosticsEnabled()
                ? (ClientProfiler.getGcPausesPerMin() + "/min • max " + ClientProfiler.getWorstGcPauseMs() + "ms")
                : "Diag Off";
        int gcCol = ClientProfiler.getWorstGcPauseMs() > 35 ? 0xFFF87171
                : (ClientProfiler.isLowLatencyGc() ? 0xFF34D399 : 0xFFFBBF24);
        drawCounterPill(graphics, rx, ry, colW, "GC (" + ClientProfiler.getGcName() + ")", gcVal, surface, gcCol);

        int s33 = ClientProfiler.getStutters33Ms60s();
        int s50 = ClientProfiler.getStutters50Ms60s();
        int stCol = s50 > 4 ? 0xFFF87171 : (s33 > 8 ? 0xFFFBBF24 : 0xFF34D399);
        drawCounterPill(graphics, rx + colW + 6, ry, colW, "Stutters (60s)",
                s33 + " (>33ms) • " + s50 + " (>50ms)", surface, stCol);
        ry += 22;

        // Companion Mod Pills rows (2 rows x 5 pills: Sodium, DH, C2ME, ModFix, FastQuit, Lithium, Ferrite, ImmFast, EntCull, Iris)
        String[] modLabels = {
                "Sodium", "DH", "C2ME", "ModFix", "FastQuit",
                "Lithium", "Ferrite", "ImmFast", "EntCull", "Iris"
        };
        boolean[] modStates = {
                PerformanceModCompat.HAS_SODIUM,
                PerformanceModCompat.HAS_DISTANT_HORIZONS,
                PerformanceModCompat.HAS_C2ME,
                PerformanceModCompat.HAS_MODERNFIX,
                PerformanceModCompat.HAS_FASTQUIT,
                PerformanceModCompat.HAS_LITHIUM,
                PerformanceModCompat.HAS_FERRITECORE,
                PerformanceModCompat.HAS_IMMEDIATELYFAST,
                PerformanceModCompat.HAS_ENTITYCULLING,
                PerformanceModCompat.HAS_IRIS
        };
        int pGap = 4;
        int pW = (rw - pGap * 4) / 5;
        for (int i = 0; i < modLabels.length; i++) {
            int colIdx = i % 5;
            int rowIdx = i / 5;
            int px = rx + colIdx * (pW + pGap);
            int py = ry + rowIdx * 19;
            boolean on = modStates[i];
            int pillBg = on ? 0x2234D399 : surface;
            int pillBorder = on ? 0x8834D399 : border;
            GuiRenderUtils.fillRoundedRect(graphics, px, py, pW, 16, 3, pillBg);
            GuiRenderUtils.drawRoundedOutline(graphics, px, py, pW, 16, 3, pillBorder);
            GuiRenderUtils.drawCenteredText(graphics, this.font, (on ? "✓ " : "+ ") + modLabels[i],
                    px + pW / 2, py + 4, on ? 0xFF34D399 : 0xFF64748B);
        }
        ry += 40;

        // ZGC Advisor Row + Auto-Tune & Copy Java 25 ZGC Flags Buttons
        GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, 22, 4, surface);
        String advMsg = ClientProfiler.isLowLatencyGc()
                ? "Low-latency " + ClientProfiler.getGcName() + " active"
                : "Tip: Java 25 Generational ZGC removes stop-the-world GC spikes";
        int tuneW = 78;
        int btnW = 104;
        GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncate(this.font, advMsg, rw - tuneW - btnW - 18),
                rx + 6, ry + 7, ClientProfiler.isLowLatencyGc() ? 0xFF34D399 : 0xFFCBD5E1);

        int bx = rx + rw - btnW - 4;
        int tx = bx - tuneW - 4;
        int by = ry + 3;
        int bh = 16;
        boolean btnVisible = by + bh > listTop + 3 && by < listBottom - 3;

        boolean tuneHov = !showAutoTuneModal && btnVisible && hovered(mouseX, mouseY, tx, by, tuneW, bh);
        GuiRenderUtils.fillRoundedRect(graphics, tx, by, tuneW, bh, 3,
                tuneHov ? 0x9910B981 : 0x4410B981);
        GuiRenderUtils.drawRoundedOutline(graphics, tx, by, tuneW, bh, 3, 0xFF34D399);
        GuiRenderUtils.drawCenteredText(graphics, this.font, "✨ Auto-Tune", tx + tuneW / 2, by + 4, 0xFFFFFFFF);
        if (btnVisible) {
            this.autoTuneBtnX = tx;
            this.autoTuneBtnY = by;
            this.autoTuneBtnW = tuneW;
            this.autoTuneBtnH = bh;
        }

        boolean btnHov = !showAutoTuneModal && btnVisible && hovered(mouseX, mouseY, bx, by, btnW, bh);
        GuiRenderUtils.fillRoundedRect(graphics, bx, by, btnW, bh, 3,
                btnHov ? GuiRenderUtils.withAlpha(accent, 90) : GuiRenderUtils.withAlpha(accent, 45));
        GuiRenderUtils.drawRoundedOutline(graphics, bx, by, btnW, bh, 3, accent);
        GuiRenderUtils.drawCenteredText(graphics, this.font, "Copy ZGC Flags", bx + btnW / 2, by + 4, 0xFFFFFFFF);
        if (btnVisible) {
            this.copyFlagsBtnX = bx;
            this.copyFlagsBtnY = by;
            this.copyFlagsBtnW = btnW;
            this.copyFlagsBtnH = bh;
        }

        graphics.disableScissor();
        drawScrollbar(graphics, maxScroll, innerH, totalH, accent);
    }

    private void renderStartupTab(GuiGraphicsExtractor graphics, int listH, int accent, int surface, int border) {
        StartupOptimizer.StartupReport report = StartupOptimizer.getStartupReport();
        List<StartupOptimizer.PhaseEntry> phases = report.phases();
        int innerH = listH - 8;
        int totalH = 112 + phases.size() * 21;
        int maxScroll = Math.max(0, totalH - innerH);
        this.scroll = Math.clamp(this.scroll, 0.0, maxScroll);

        graphics.enableScissor(panelX + 13, listTop + 3, panelX + panelW - 13, listBottom - 3);
        int rx = panelX + 16;
        int rw = panelW - 32 - (maxScroll > 0 ? 6 : 0);
        int ry = (int) Math.round(listTop + 6 - this.scroll);

        // 1. Boot KPI Row
        int cGap = 5;
        int cw = (rw - cGap * 3) / 4;
        int ch = 32;
        int totalCol = report.totalMs() > 15000 ? 0xFFFBBF24 : 0xFF34D399;
        drawKpiCard(graphics, rx, ry, cw, ch, "Total Boot",
                String.format(Locale.US, "%.0f ms", report.totalMs()), totalCol, surface, border);
        drawKpiCard(graphics, rx + (cw + cGap), ry, cw, ch, "Mod Init",
                String.format(Locale.US, "%.0f ms", report.starInitMs()), accent, surface, border);
        drawKpiCard(graphics, rx + (cw + cGap) * 2, ry, cw, ch, "Resource Reload",
                String.format(Locale.US, "%.0f ms", report.resourceReloadMs()), 0xFF38BDF8, surface, border);
        drawKpiCard(graphics, rx + (cw + cGap) * 3, ry, cw, ch, "SoundEngine",
                String.format(Locale.US, "%.0f ms%s", report.soundMs(), report.soundAsync() ? " ✦" : ""),
                report.soundAsync() ? 0xFF34D399 : 0xFFFBBF24, surface, border);
        ry += ch + 6;

        // 2. Startup Optimizer Feature Pills
        String[] optLabels = {
                "Java 25 AOT: " + report.aotMode(),
                "Compact Hdrs: " + (report.compactHeaders() ? "On" : "Off"),
                "Async DFU: " + (report.asyncDfuSetting() ? "On" : "Off"),
                "Async Sound: " + (report.asyncSoundSetting() ? "On" : "Off")
        };
        boolean[] optGood = {
                "active".equals(report.aotMode()),
                report.compactHeaders(),
                report.asyncDfuSetting(),
                report.asyncSoundSetting()
        };
        int pGap = 4;
        int pW = (rw - pGap * 3) / 4;
        for (int i = 0; i < 4; i++) {
            int px = rx + i * (pW + pGap);
            boolean good = optGood[i];
            GuiRenderUtils.fillRoundedRect(graphics, px, ry, pW, 16, 3, good ? 0x2234D399 : surface);
            GuiRenderUtils.drawRoundedOutline(graphics, px, ry, pW, 16, 3, good ? 0x8834D399 : border);
            GuiRenderUtils.drawCenteredText(graphics, this.font,
                    GuiRenderUtils.truncate(this.font, optLabels[i], pW - 6),
                    px + pW / 2, ry + 4, good ? 0xFF34D399 : 0xFF94A3B8);
        }
        ry += 24;

        // 3. Horizontal Waterfall Chart
        GuiRenderUtils.drawText(graphics, this.font, "STARTUP PHASE WATERFALL (MS & % OF BOOT)", rx, ry, accent, true);
        ry += 13;

        double maxPhaseMs = 1.0;
        String slowestName = "";
        double slowestMs = -1.0;
        for (StartupOptimizer.PhaseEntry p : phases) {
            if (p.ms() > maxPhaseMs) {
                maxPhaseMs = p.ms();
            }
            if (p.ms() > slowestMs) {
                slowestMs = p.ms();
                slowestName = p.name();
            }
        }
        double totalDenom = Math.max(1.0, report.totalMs());

        for (StartupOptimizer.PhaseEntry p : phases) {
            GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, 18, 3, surface);
            boolean isSlowest = p.name().equals(slowestName) && p.ms() > 50.0;
            int barCol = isSlowest ? 0xFFF59E0B : (p.slow() ? 0xFFF87171 : accent);
            float ratio = Math.clamp((float) (p.ms() / maxPhaseMs), 0.02f, 1.0f);
            GuiRenderUtils.fillRoundedRect(graphics, rx + 2, ry + 15, Math.round((rw - 4) * ratio), 2, 1, barCol);

            String label = p.name() + "  [" + p.badge() + "]";
            double pct = (p.ms() / totalDenom) * 100.0;
            String val = String.format(Locale.US, "%.0f ms (%.0f%%)", p.ms(), pct);
            int vw = this.font.width(val);
            GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncate(this.font, label, rw - vw - 16),
                    rx + 6, ry + 4, isSlowest ? 0xFFFDE68A : 0xFFE2E8F0);
            GuiRenderUtils.drawText(graphics, this.font, val, rx + rw - vw - 6, ry + 4, barCol);
            ry += 21;
        }

        graphics.disableScissor();
        drawScrollbar(graphics, maxScroll, innerH, totalH, accent);
    }

    private void renderAutoTuneModal(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                     int accent, int bg, int surface, int surfaceHov, int border) {
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xAA040812);
        this.modalW = Math.min(460, panelW - 36);
        int rowCount = Math.max(1, autoTuneRecs.size());
        this.modalH = Math.min(panelH - 36, 76 + rowCount * 36);
        this.modalX = panelX + (panelW - modalW) / 2;
        this.modalY = panelY + (panelH - modalH) / 2;

        GuiRenderUtils.drawDropShadow(graphics, modalX, modalY, modalW, modalH, 8, 8, 180);
        GuiRenderUtils.fillRoundedRect(graphics, modalX, modalY, modalW, modalH, 8, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, modalX, modalY, modalW, modalH, 8, accent);

        GuiRenderUtils.drawText(graphics, this.font, "✨ Performance Auto-Tune Preview", modalX + 12, modalY + 10, accent, true);
        GuiRenderUtils.drawText(graphics, this.font, "Review recommended changes before applying:", modalX + 12, modalY + 23, 0xFF94A3B8);

        int rx = modalX + 12;
        int rw = modalW - 24;
        int ry = modalY + 36;
        int listMaxY = modalY + modalH - 34;

        boolean hasApplicable = false;
        for (PerformanceAdvisor.Recommendation rec : autoTuneRecs) {
            if (rec.applicable()) hasApplicable = true;
            if (ry + 32 > listMaxY) break;
            GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, 31, 4, surface);
            GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, 31, 4, rec.applicable() ? 0x5534D399 : border);

            String tag = "[" + rec.impactTag() + "]";
            int tagW = this.font.width(tag);
            int tagCol = rec.applicable() ? 0xFF34D399 : 0xFFFBBF24;
            GuiRenderUtils.drawText(graphics, this.font,
                    GuiRenderUtils.truncate(this.font, rec.title(), rw - tagW - 18),
                    rx + 7, ry + 5, 0xFFF8FAFC, true);
            GuiRenderUtils.drawText(graphics, this.font, tag, rx + rw - tagW - 7, ry + 5, tagCol);
            GuiRenderUtils.drawText(graphics, this.font,
                    GuiRenderUtils.truncate(this.font, rec.reason(), rw - 14),
                    rx + 7, ry + 18, 0xFF94A3B8, false);
            ry += 35;
        }

        int btnY = modalY + modalH - 26;
        this.modalCancelW = 72;
        this.modalCancelH = 18;
        this.modalCancelX = modalX + modalW - modalCancelW - 12;
        this.modalCancelY = btnY;
        boolean cancelHov = hovered(mouseX, mouseY, modalCancelX, modalCancelY, modalCancelW, modalCancelH);
        GuiRenderUtils.fillRoundedRect(graphics, modalCancelX, modalCancelY, modalCancelW, modalCancelH, 4, cancelHov ? surfaceHov : surface);
        GuiRenderUtils.drawRoundedOutline(graphics, modalCancelX, modalCancelY, modalCancelW, modalCancelH, 4, border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, "Close", modalCancelX + modalCancelW / 2, modalCancelY + 5, 0xFFCBD5E1);

        this.modalApplyW = 166;
        this.modalApplyH = 18;
        this.modalApplyX = modalCancelX - modalApplyW - 8;
        this.modalApplyY = btnY;
        boolean applyHov = hasApplicable && hovered(mouseX, mouseY, modalApplyX, modalApplyY, modalApplyW, modalApplyH);
        GuiRenderUtils.fillRoundedRect(graphics, modalApplyX, modalApplyY, modalApplyW, modalApplyH, 4,
                hasApplicable ? (applyHov ? 0xCC10B981 : 0x8810B981) : surface);
        GuiRenderUtils.drawRoundedOutline(graphics, modalApplyX, modalApplyY, modalApplyW, modalApplyH, 4,
                hasApplicable ? 0xFF34D399 : border);
        GuiRenderUtils.drawCenteredText(graphics, this.font,
                hasApplicable ? "✓ Apply Recommended Settings" : "Nothing To Apply",
                modalApplyX + modalApplyW / 2, modalApplyY + 5,
                hasApplicable ? 0xFFFFFFFF : 0xFF64748B);
    }

    private int drawTimingRow(GuiGraphicsExtractor graphics, int rx, int ry, int rw, String label,
                              double emaMs, double peakMs, double maxMs, int surface, int accent) {
        GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, 15, 3, surface);
        float ratio = Math.clamp((float) (emaMs / maxMs), 0.02f, 1.0f);
        int barCol = emaMs > 1.2 ? 0xFFEF4444 : (emaMs > 0.5 ? 0xFFF59E0B : accent);
        GuiRenderUtils.fillRoundedRect(graphics, rx + 2, ry + 12, Math.round((rw - 4) * ratio), 2, 1, barCol);

        GuiRenderUtils.drawText(graphics, this.font, label, rx + 6, ry + 3, 0xFFE2E8F0);
        String val = String.format(Locale.US, "%.2f ms (peak %.2f)", emaMs, peakMs);
        int vw = this.font.width(val);
        GuiRenderUtils.drawText(graphics, this.font, val, rx + rw - vw - 6, ry + 3, barCol);
        return ry + 18;
    }

    private void drawCounterPill(GuiGraphicsExtractor graphics, int x, int y, int w,
                                 String label, String value, int surface, int col) {
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, 18, 4, surface);
        GuiRenderUtils.drawText(graphics, this.font, label, x + 6, y + 5, 0xFF94A3B8);
        int vw = this.font.width(value);
        GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncate(this.font, value, w / 2),
                x + w - Math.min(vw, w / 2) - 6, y + 5, col);
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics, int maxScroll, int innerH, int totalH, int accent) {
        if (maxScroll <= 0) return;
        int sbX = panelX + panelW - 15;
        int thumbH = Math.max(16, (int) ((double) innerH * innerH / Math.max(1, totalH)));
        int thumbY = listTop + 4 + (int) ((innerH - thumbH) * (this.scroll / maxScroll));
        GuiRenderUtils.fillRoundedRect(graphics, sbX, listTop + 4, 2, innerH, 1, 0x22FFFFFF);
        GuiRenderUtils.fillRoundedRect(graphics, sbX, thumbY, 2, thumbH, 1, accent);
    }

    private void drawKpiCard(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                             String label, String value, int valCol, int bg, int border) {
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, h, 5, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, h, 5, border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, label, x + w / 2, y + 5, 0xFF94A3B8);
        GuiRenderUtils.drawCenteredText(graphics, this.font, value, x + w / 2, y + 17, valCol);
    }

    private void drawHdrBtn(GuiGraphicsExtractor graphics, int x, int y, int w, String txt, boolean active,
                            int mouseX, int mouseY, int bg, int hovBg, int border, int txtCol) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, 16);
        int fill = active ? GuiRenderUtils.withAlpha(txtCol, 60) : (hov ? hovBg : bg);
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, 16, 4, fill);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, 16, 4, (active || hov) ? txtCol : border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, txt, x + w / 2, y + 4, (active || hov) ? 0xFFFFFFFF : txtCol);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        Minecraft mc = Minecraft.getInstance();

        if (showAutoTuneModal) {
            if (hovered(mx, my, modalApplyX, modalApplyY, modalApplyW, modalApplyH)) {
                int applied = PerformanceAdvisor.applyAll(autoTuneRecs);
                if (applied > 0) {
                    playClick();
                    setStatus("✨ Applied " + applied + " Auto-Tune optimization" + (applied == 1 ? "" : "s"));
                    showAutoTuneModal = false;
                }
                return true;
            }
            if (hovered(mx, my, modalCancelX, modalCancelY, modalCancelW, modalCancelH)
                    || !hovered(mx, my, modalX, modalY, modalW, modalH)) {
                playClick();
                showAutoTuneModal = false;
                return true;
            }
            return true;
        }

        if (hovered(mx, my, closeBtnX, hdrBtnY, 16, 16)) {
            playClick();
            this.onClose();
            return true;
        }
        if (hovered(mx, my, rescanX, hdrBtnY, 52, 16)) {
            playClick();
            LagInspectorManager.scanNow(mc);
            setStatus("↻ Rescanned nearby chunks, entities, and block entities");
            return true;
        }
        if (hovered(mx, my, topChunksBtnX, hdrBtnY, 80, 16)) {
            playClick();
            LagInspectorManager.setHighlightTopChunks();
            this.onClose();
            return true;
        }
        if (hovered(mx, my, clearBtnX, hdrBtnY, 54, 16)) {
            playClick();
            LagInspectorManager.clearHighlight();
            setStatus("Cleared 3D hotspot highlights");
            return true;
        }

        for (int i = 0; i < 5; i++) {
            if (hovered(mx, my, tabX[i], tabY, tabW, 20)) {
                playClick();
                this.activeTab = i;
                this.scroll = 0.0;
                return true;
            }
        }

        if (this.activeTab == 3 && autoTuneBtnW > 0
                && hovered(mx, my, autoTuneBtnX, autoTuneBtnY, autoTuneBtnW, autoTuneBtnH)) {
            playClick();
            this.autoTuneRecs = PerformanceAdvisor.analyze(mc);
            this.showAutoTuneModal = true;
            return true;
        }

        if (this.activeTab == 3 && copyFlagsBtnW > 0
                && hovered(mx, my, copyFlagsBtnX, copyFlagsBtnY, copyFlagsBtnW, copyFlagsBtnH)) {
            playClick();
            String flags = ClientProfiler.getRecommendedZgcFlags();
            mc.keyboardHandler.setClipboard(flags);
            ToastNotificationManager.pushToast("perf:zgc", "Copied Java 25 ZGC Flags", flags, "JVM", 0xFF34D399, 3200L);
            setStatus("Copied ZGC flags: " + flags);
            return true;
        }

        if (this.activeTab < 3 && hovered(mx, my, panelX + 10, listTop, panelW - 20, listBottom - listTop)) {
            LagInspectorManager.ScanSnapshot snap = LagInspectorManager.getLatest();
            int ry = (int) Math.round(listTop + 5 - this.scroll);
            int rx = panelX + 15;
            int rw = panelW - 30;

            if (this.activeTab == 0) {
                for (LagInspectorManager.ChunkHotspot c : snap.hotChunks()) {
                    if (hovered(mx, my, rx, ry, rw, ROW_H)) {
                        playClick();
                        int pinX = rx + rw - 19;
                        int pinY = ry + 5;
                        if (hovered(mx, my, pinX, pinY, 15, 15)) {
                            String wk = WaypointsState.getCurrentWorldKey(mc);
                            String dim = WaypointsState.getCurrentDimension(mc);
                            WaypointsState.addWaypoint("Lag Hotspot [" + c.cx() + "," + c.cz() + "]",
                                    c.centerX(), (int) Math.round(c.focusY()), c.centerZ(), dim, wk, 0xFFF59E0B);
                            setStatus("📍 Saved Waypoint at Chunk [" + c.cx() + ", " + c.cz() + "]");
                            return true;
                        }
                        LagInspectorManager.setHighlightSingleChunk(c.cx(), c.cz());
                        this.onClose();
                        return true;
                    }
                    ry += ROW_H + 3;
                }
            } else if (this.activeTab == 1) {
                for (LagInspectorManager.TypeStat st : snap.entityStats()) {
                    if (hovered(mx, my, rx, ry, rw, ROW_H)) {
                        playClick();
                        LagInspectorManager.setHighlightEntityType(st.typeName());
                        this.onClose();
                        return true;
                    }
                    ry += ROW_H + 3;
                }
            } else {
                for (LagInspectorManager.TypeStat st : snap.blockEntityStats()) {
                    if (hovered(mx, my, rx, ry, rw, ROW_H)) {
                        playClick();
                        LagInspectorManager.setHighlightBlockEntityType(st.typeName());
                        this.onClose();
                        return true;
                    }
                    ry += ROW_H + 3;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (hovered(mouseX, mouseY, panelX + 10, listTop, panelW - 20, listBottom - listTop)) {
            this.scroll -= verticalAmount * 22.0;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (showAutoTuneModal) {
                showAutoTuneModal = false;
                return true;
            }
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

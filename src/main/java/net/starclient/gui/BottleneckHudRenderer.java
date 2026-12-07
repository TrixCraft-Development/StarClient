package net.starclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.starclient.StarClient;
import net.starclient.module.ChunkUploadPacer;
import net.starclient.module.ClientProfiler;
import net.starclient.module.FrameTimeGovernor;
import net.starclient.module.FrameTimeGovernor.BottleneckType;
import net.starclient.module.MicroStutterShield;
import net.starclient.module.Module;
import net.starclient.module.PerformanceState;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.Setting;

import java.util.Locale;

/**
 * Draggable "Bottleneck HUD" widget ("Why am I lagging?" Pill &amp; Card + Sparkline).
 * <p>
 * Displays a color-coded CPU / GPU / OK / SHIELD bottleneck badge, live FPS &amp; 1% low FPS,
 * CPU vs GPU millisecond split, active Frame-Time Governor knob, and a 64-frame sparkline
 * reading directly from {@link ClientProfiler}'s zero-GC ring buffer.
 */
public final class BottleneckHudRenderer {
    public static final int PILL_WIDTH = 176;
    public static final int PILL_HEIGHT = 22;
    public static final int CARD_WIDTH = 204;
    public static final int CARD_HEIGHT_SPARK = 48;
    public static final int CARD_HEIGHT_NO_SPARK = 34;

    private static final float[] SPARKLINE_BUF = new float[64];
    private static final float[] PREVIEW_SPARKLINE = new float[64];

    static {
        for (int i = 0; i < PREVIEW_SPARKLINE.length; i++) {
            double wave = Math.sin(i * 0.25) * 1.1 + Math.cos(i * 0.11) * 0.6;
            PREVIEW_SPARKLINE[i] = (float) (7.2 + wave + ((i == 42 || i == 43) ? 4.8 : 0.0));
        }
    }

    // 10 Hz HUD text cache (active when Smart HUD Caching is enabled)
    private static long lastCacheMs = 0L;
    private static String cachedHeaderText = "0 FPS · 1% 0";
    private static String cachedSplitText = "C:0.0 G:0.0ms";
    private static String cachedActionText = "Nominal";
    private static String cachedBudgetText = "2.5ms";
    private static String cachedPillText = "1%: 0 • Nominal";

    private BottleneckHudRenderer() {
    }

    public static boolean isPillMode(Module module) {
        if (module == null) return false;
        Setting<?> s = module.getSetting("Style");
        return s instanceof ModeSetting ms && "Pill".equalsIgnoreCase(ms.getValue());
    }

    public static int getWidth(Module module) {
        return isPillMode(module) ? PILL_WIDTH : CARD_WIDTH;
    }

    public static int getHeight(Module module) {
        if (isPillMode(module)) {
            return PILL_HEIGHT;
        }
        return getBool(module, "Show Sparkline", true) ? CARD_HEIGHT_SPARK : CARD_HEIGHT_NO_SPARK;
    }

    public static void render(GuiGraphicsExtractor extractor, Minecraft client, Module module, int x, int y) {
        if (module == null || !module.isEnabled() || client == null) return;

        BottleneckType type = FrameTimeGovernor.getBottleneck();
        String badge = type.getBadgeText();
        int badgeCol = colorForBottleneck(type);

        long now = System.currentTimeMillis();
        boolean cache = PerformanceState.isSmartHudCaching();
        if (!cache || (now - lastCacheMs) >= 100L) {
            lastCacheMs = now;
            int fps = client.getFps();
            int low1 = (int) Math.round(ClientProfiler.getLow1Fps());
            double cpuMs = FrameTimeGovernor.getLastCpuSplitMs();
            double gpuMs = FrameTimeGovernor.getLastGpuSplitMs();
            if (cpuMs <= 0.0 && gpuMs <= 0.0) {
                cpuMs = ClientProfiler.getEmaCpuTickMs();
                gpuMs = ClientProfiler.getEmaWorldRenderMs() + ClientProfiler.getEmaPresentWaitMs();
            }
            String action = MicroStutterShield.isActive()
                    ? ("SHIELD · " + MicroStutterShield.getShortReason())
                    : FrameTimeGovernor.getActiveActionText();
            if (action == null || action.isEmpty()) {
                action = "Nominal";
            }
            cachedHeaderText = fps + " FPS · 1% " + low1;
            cachedSplitText = String.format(Locale.US, "C:%.1f G:%.1f", cpuMs, gpuMs);
            cachedActionText = action;
            cachedBudgetText = String.format(Locale.US, "%.1fms", ChunkUploadPacer.getCurrentBudgetMs());
            cachedPillText = "1%: " + low1 + " • " + action;
        }

        int sampleCount = ClientProfiler.copyRecentFrameMs(SPARKLINE_BUF, 64);
        double targetFps = Math.clamp(PerformanceState.getTargetFps(), 30.0, 240.0);
        float targetMs = (float) (1000.0 / targetFps);

        renderInternal(extractor, client.font, module, x, y, badge, badgeCol,
                cachedHeaderText, cachedSplitText, cachedActionText, cachedBudgetText, cachedPillText,
                SPARKLINE_BUF, sampleCount, targetMs);
    }

    public static void renderPreview(GuiGraphicsExtractor extractor, Module module, int x, int y) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null && client.player != null) {
            render(extractor, client, module, x, y);
            return;
        }
        renderInternal(extractor, client.font, module, x, y,
                "GPU", colorForBottleneck(BottleneckType.GPU_BOUND),
                "144 FPS · 1% 118", "C:3.1 G:4.8", "GPU -> 85% Res", "2.8ms", "1%: 118 • GPU -> 85% Res",
                PREVIEW_SPARKLINE, PREVIEW_SPARKLINE.length, 6.94F);
    }

    private static void renderInternal(GuiGraphicsExtractor extractor, Font font, Module module, int x, int y,
                                       String badge, int badgeColor,
                                       String headerText, String splitText, String actionText, String budgetText,
                                       String pillText, float[] sparkData, int sparkCount, float targetMs) {
        boolean pill = isPillMode(module);
        boolean transparent = module.isTransparentBackground();
        boolean showSparkline = getBool(module, "Show Sparkline", true);
        boolean showAction = getBool(module, "Show Governor Action", true);
        boolean showSplit = getBool(module, "Show CPU/GPU Split", true);
        boolean textShadow = StarClient.getInstance().getClientSettings().isHudTextShadow();

        int accent = resolveAccentColor(module);
        int bgColor = (module.getBackgroundColor() & 0x00FFFFFF) | 0xCC000000;
        int borderColor = GuiRenderUtils.withAlpha(badgeColor != 0xFF34D399 ? badgeColor : accent, 125);
        int primaryText = module.getTextColor();

        if (pill) {
            int w = PILL_WIDTH;
            int h = PILL_HEIGHT;
            if (!transparent) {
                GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 5, bgColor);
                GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 5, borderColor);
            }

            int badgeW = Math.max(24, font.width(badge) + 8);
            int badgeX = x + 4;
            int badgeY = y + 4;
            GuiRenderUtils.fillRoundedRect(extractor, badgeX, badgeY, badgeW, h - 8, 3,
                    GuiRenderUtils.withAlpha(badgeColor, 55));
            GuiRenderUtils.drawRoundedOutline(extractor, badgeX, badgeY, badgeW, h - 8, 3,
                    GuiRenderUtils.withAlpha(badgeColor, 185));
            GuiRenderUtils.drawCenteredText(extractor, font, badge, badgeX + badgeW / 2, badgeY + 3, badgeColor, textShadow);

            int textX = badgeX + badgeW + 5;
            int maxW = Math.max(24, (x + w - 5) - textX);
            String body = showAction ? pillText : headerText;
            extractor.text(font, GuiRenderUtils.truncate(font, body, maxW), textX, y + 7, primaryText, textShadow);
            return;
        }

        int w = CARD_WIDTH;
        int h = showSparkline ? CARD_HEIGHT_SPARK : CARD_HEIGHT_NO_SPARK;
        if (!transparent) {
            GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 6, bgColor);
            GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 6, borderColor);
        }

        // Row 1: Badge + FPS/1% Low + CPU/GPU split
        int badgeW = Math.max(26, font.width(badge) + 8);
        int badgeX = x + 6;
        int badgeY = y + 5;
        GuiRenderUtils.fillRoundedRect(extractor, badgeX, badgeY, badgeW, 12, 3,
                GuiRenderUtils.withAlpha(badgeColor, 55));
        GuiRenderUtils.drawRoundedOutline(extractor, badgeX, badgeY, badgeW, 12, 3,
                GuiRenderUtils.withAlpha(badgeColor, 185));
        GuiRenderUtils.drawCenteredText(extractor, font, badge, badgeX + badgeW / 2, badgeY + 2, badgeColor, textShadow);

        int rightEdge = x + w - 6;
        if (showSplit) {
            int splitW = font.width(splitText);
            extractor.text(font, splitText, rightEdge - splitW, y + 7, 0xFF94A3B8, textShadow);
            rightEdge = rightEdge - splitW - 5;
        }

        int fpsX = badgeX + badgeW + 5;
        int fpsMaxW = Math.max(24, rightEdge - fpsX);
        extractor.text(font, GuiRenderUtils.truncate(font, headerText, fpsMaxW), fpsX, y + 7, primaryText, textShadow);

        // Row 2: Active Governor action + chunk upload budget
        int row2Y = y + 20;
        if (showAction) {
            int budW = font.width(budgetText);
            extractor.text(font, budgetText, x + w - 6 - budW, row2Y, 0xFF64748B, textShadow);
            int actMaxW = Math.max(24, w - 16 - budW);
            extractor.text(font, GuiRenderUtils.truncate(font, actionText, actMaxW), x + 6, row2Y, badgeColor, textShadow);
        } else {
            extractor.text(font, "Chunk Budget: " + budgetText, x + 6, row2Y, 0xFF94A3B8, textShadow);
        }

        // Row 3: Live 64-frame frametime sparkline
        if (showSparkline) {
            int gx = x + 6;
            int gy = y + 32;
            int gw = w - 12;
            int gh = 11;
            GuiRenderUtils.fillRoundedRect(extractor, gx, gy, gw, gh, 2, 0x33020617);

            float maxScaleMs = Math.max(targetMs * 1.8F, 24.0F);
            int targetLineY = gy + gh - 1 - Math.clamp(Math.round((targetMs / maxScaleMs) * (gh - 2)), 1, gh - 2);
            extractor.fill(gx + 1, targetLineY, gx + gw - 1, targetLineY + 1, 0x4434D399);

            if (sparkCount > 0) {
                int bars = Math.min(sparkCount, 64);
                float barStep = (float) (gw - 2) / Math.max(1, bars);
                int barW = Math.max(1, (int) Math.floor(barStep) - (barStep >= 3.0F ? 1 : 0));
                for (int i = 0; i < bars; i++) {
                    float ms = sparkData[sparkCount - bars + i];
                    int bh = Math.clamp(Math.round((ms / maxScaleMs) * (gh - 2)), 1, gh - 2);
                    int bx = gx + 1 + Math.round(i * barStep);
                    int by = gy + gh - 1 - bh;
                    int col = ms > targetMs * 1.35F ? 0xFFF87171
                            : (ms > targetMs * 1.05F ? 0xFFFBBF24 : 0xFF34D399);
                    extractor.fill(bx, by, Math.min(gx + gw - 1, bx + barW), gy + gh - 1, col);
                }
            }
        }
    }

    public static int colorForBottleneck(BottleneckType type) {
        return switch (type) {
            case BALANCED -> 0xFF34D399;
            case GPU_BOUND -> 0xFF38BDF8;
            case CPU_BOUND -> 0xFFF59E0B;
            case SHIELDED -> 0xFFA78BFA;
            case STUTTER_GC -> 0xFFF87171;
            case STUTTER_CHUNK -> 0xFFFB923C;
        };
    }

    private static int resolveAccentColor(Module module) {
        if (getBool(module, "Use Client Color", true)) {
            StarClient sc = StarClient.getInstance();
            if (sc != null && sc.getClientSettings() != null) {
                return sc.getClientSettings().getMenuAccentColor();
            }
        }
        return 0xFF38BDF8;
    }

    private static boolean getBool(Module module, String name, boolean fallback) {
        Setting<?> s = module.getSetting(name);
        if (s instanceof BooleanSetting bs) {
            return bs.getValue();
        }
        return fallback;
    }
}

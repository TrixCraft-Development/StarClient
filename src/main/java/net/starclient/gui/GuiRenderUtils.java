package net.starclient.gui;

import net.starclient.util.DynamicTextureCompat;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=26.4 {
/*
import net.minecraft.client.gui.GuiPipeline;
*/
//?} else {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.resources.Identifier;
import net.starclient.StarClient;
import net.starclient.theme.CustomFontManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Modern procedural UI rendering utilities for Star Client's ClickGUI and overlays.
 * Optimized with a precomputed corner-inset LUT, consecutive equal-span scanline merging,
 * a cached 9-slice procedural shadow texture (8 quads vs 150+), and bounded text layout caches.
 */
public final class GuiRenderUtils {
    private static final int MAX_LUT_RADIUS = 24;
    private static final int[][] CORNER_INSETS = new int[MAX_LUT_RADIUS + 1][];

    private static final int MAX_TEXT_CACHE = 512;
    private static final Map<String, String> TRUNCATE_CACHE = new HashMap<>(256);
    private static final Map<String, List<String>> WRAP_CACHE = new HashMap<>(256);
    private static Font lastCachedFont = null;

    private static final int SHADOW_TEX_SIZE = 64;
    private static final Identifier SHADOW_TEX_ID =
            Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "textures/gui/shadow_9slice");
    private static boolean shadowTexAttempted = false;
    private static boolean shadowTexReady = false;

    static {
        for (int r = 0; r <= MAX_LUT_RADIUS; r++) {
            CORNER_INSETS[r] = new int[r];
            for (int i = 0; i < r; i++) {
                double dy = r - i - 0.5;
                double dx = Math.sqrt(Math.max(0.0, (double) r * r - dy * dy));
                CORNER_INSETS[r][i] = Math.max(0, r - (int) Math.round(dx));
            }
        }
    }

    private GuiRenderUtils() {
    }

    public static int textWidth(Font font, String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        Font active = CustomFontManager.resolveFont(font);
        return active.width(text);
    }

    public static void drawText(GuiGraphicsExtractor extractor, Font font, String text, int x, int y, int color) {
        drawText(extractor, font, text, x, y, color, false);
    }

    public static void drawText(GuiGraphicsExtractor extractor, Font font, String text, int x, int y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Font active = CustomFontManager.resolveFont(font);
        extractor.text(active, text, x, y, color, shadow);
    }

    public static void drawCenteredText(GuiGraphicsExtractor extractor, Font font, String text, int centerX, int y, int color) {
        drawCenteredText(extractor, font, text, centerX, y, color, false);
    }

    public static void drawCenteredText(GuiGraphicsExtractor extractor, Font font, String text, int centerX, int y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Font active = CustomFontManager.resolveFont(font);
        int width = active.width(text);
        extractor.text(active, text, centerX - width / 2, y, color, shadow);
    }

    public static String truncate(Font font, String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0) {
            return "";
        }
        Font active = CustomFontManager.resolveFont(font);
        if (active != lastCachedFont) {
            lastCachedFont = active;
            TRUNCATE_CACHE.clear();
            WRAP_CACHE.clear();
        }
        String cacheKey = maxWidth + "\u0000" + text;
        String cached = TRUNCATE_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        String result;
        if (active.width(text) <= maxWidth) {
            result = text;
        } else {
            String ellipsis = "...";
            int ellipsisW = active.width(ellipsis);
            if (ellipsisW >= maxWidth) {
                result = "";
            } else {
                StringBuilder sb = new StringBuilder(text);
                while (sb.length() > 1 && active.width(sb.toString()) + ellipsisW > maxWidth) {
                    sb.setLength(sb.length() - 1);
                }
                result = sb.append(ellipsis).toString();
            }
        }

        if (TRUNCATE_CACHE.size() >= MAX_TEXT_CACHE) {
            TRUNCATE_CACHE.clear();
        }
        TRUNCATE_CACHE.put(cacheKey, result);
        return result;
    }

    public static String truncateWithEllipsis(Font font, String text, int maxWidth) {
        return truncate(font, text, maxWidth);
    }

    public static List<String> wrapLines(Font font, String text, int maxWidth) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        Font active = CustomFontManager.resolveFont(font);
        if (active != lastCachedFont) {
            lastCachedFont = active;
            TRUNCATE_CACHE.clear();
            WRAP_CACHE.clear();
        }
        String cacheKey = maxWidth + "\u0000" + text;
        List<String> cached = WRAP_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        List<String> lines = new ArrayList<>();
        String[] words = text.split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            if (current.isEmpty()) {
                current.append(word);
            } else {
                String candidate = current + " " + word;
                if (active.width(candidate) <= maxWidth) {
                    current.append(" ").append(word);
                } else {
                    lines.add(current.toString());
                    current.setLength(0);
                    current.append(word);
                }
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        List<String> immutable = List.copyOf(lines);
        if (WRAP_CACHE.size() >= MAX_TEXT_CACHE) {
            WRAP_CACHE.clear();
        }
        WRAP_CACHE.put(cacheKey, immutable);
        return immutable;
    }

    public static void fillGradient(GuiGraphicsExtractor extractor, int x1, int y1, int x2, int y2, int colorFrom, int colorTo) {
        extractor.fillGradient(x1, y1, x2, y2, colorFrom, colorTo);
    }

    /**
     * Fills a rounded rectangle without overlapping scanlines so semi-transparent colors
     * blend uniformly with no seams. Merges consecutive corner rows sharing equal inset.
     */
    public static void fillRoundedRect(GuiGraphicsExtractor extractor, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0 || (color >>> 24) == 0) {
            return;
        }
        int r = Math.min(radius, Math.min(width / 2, height / 2));
        if (r <= 0) {
            extractor.fill(x, y, x + width, y + height, color);
            return;
        }

        if (height > 2 * r) {
            extractor.fill(x, y + r, x + width, y + height - r, color);
        }

        int i = 0;
        while (i < r) {
            int dx = cornerInset(r, i);
            int span = 1;
            while (i + span < r && cornerInset(r, i + span) == dx) {
                span++;
            }
            int left = x + dx;
            int right = x + width - dx;
            if (right > left) {
                // Top rounded strip
                extractor.fill(left, y + i, right, y + i + span, color);
                // Bottom mirrored strip (guard against overlapping the center/top when height == 2*r)
                int botStart = Math.max(y + r, y + height - i - span);
                int botEnd = y + height - i;
                if (botEnd > botStart) {
                    extractor.fill(left, botStart, right, botEnd, color);
                }
            }
            i += span;
        }
    }

    /**
     * Draws a 1px crisp rounded outline matching {@link #fillRoundedRect}, merging straight spans.
     */
    public static void drawRoundedOutline(GuiGraphicsExtractor extractor, int x, int y, int width, int height, int radius, int color) {
        if (width <= 1 || height <= 1 || (color >>> 24) == 0) {
            return;
        }
        int r = Math.min(radius, Math.min(width / 2, height / 2));
        if (r <= 0) {
            extractor.fill(x, y, x + width, y + 1, color);
            extractor.fill(x, y + height - 1, x + width, y + height, color);
            extractor.fill(x, y + 1, x + 1, y + height - 1, color);
            extractor.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
            return;
        }

        int topStart = x + cornerInset(r, 0);
        int topEnd = x + width - cornerInset(r, 0);
        if (topEnd > topStart) {
            extractor.fill(topStart, y, topEnd, y + 1, color);
            extractor.fill(topStart, y + height - 1, topEnd, y + height, color);
        }

        if (height > 2 * r) {
            extractor.fill(x, y + r, x + 1, y + height - r, color);
            extractor.fill(x + width - 1, y + r, x + width, y + height - r, color);
        }

        int i = 1;
        while (i < r) {
            int dx = cornerInset(r, i);
            int prevDx = cornerInset(r, i - 1);
            int spanX = Math.max(1, prevDx - dx);
            int runY = 1;
            if (spanX == 1) {
                while (i + runY < r && cornerInset(r, i + runY) == dx && cornerInset(r, i + runY - 1) - dx <= 1) {
                    runY++;
                }
            }

            int topY = y + i;
            int botEnd = y + height - i;
            int botStart = botEnd - runY;

            extractor.fill(x + dx, topY, x + dx + spanX, topY + runY, color);
            extractor.fill(x + width - dx - spanX, topY, x + width - dx, topY + runY, color);

            if (botStart >= topY + runY) {
                extractor.fill(x + dx, botStart, x + dx + spanX, botEnd, color);
                extractor.fill(x + width - dx - spanX, botStart, x + width - dx, botEnd, color);
            }
            i += runY;
        }
    }

    /**
     * Draws a soft outer drop shadow around a rounded rectangle using a cached 8-quad
     * 9-slice procedural shadow texture instead of 150+ layered outline scanlines.
     */
    public static void drawDropShadow(GuiGraphicsExtractor extractor, int x, int y, int width, int height, int radius, int layers, int maxAlpha) {
        if (width <= 0 || height <= 0 || layers <= 0 || maxAlpha <= 0) {
            return;
        }
        int pad = Math.max(1, layers);
        int tuck = Math.max(1, pad / 2);
        if (ensureShadowTexture() && width > tuck * 2 && height > tuck * 2) {
            int cDest = pad + tuck;
            int midW = width - tuck * 2;
            int midH = height - tuck * 2;
            int tintColor = Math.clamp(maxAlpha, 0, 255) << 24;

            //? if >=26.4 {
            /*
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x - pad, y - pad, 0.0F, 0.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x + width - tuck, y - pad, 40.0F, 0.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x - pad, y + height - tuck, 0.0F, 40.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x + width - tuck, y + height - tuck, 40.0F, 40.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);

            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x + tuck, y - pad, 24.0F, 0.0F, midW, cDest, 16, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x + tuck, y + height - tuck, 24.0F, 40.0F, midW, cDest, 16, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x - pad, y + tuck, 0.0F, 24.0F, cDest, midH, 24, 16, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(GuiPipeline.TEXTURED, SHADOW_TEX_ID, x + width - tuck, y + tuck, 40.0F, 24.0F, cDest, midH, 24, 16, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            */
            //?} else {
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x - pad, y - pad, 0.0F, 0.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x + width - tuck, y - pad, 40.0F, 0.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x - pad, y + height - tuck, 0.0F, 40.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x + width - tuck, y + height - tuck, 40.0F, 40.0F, cDest, cDest, 24, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);

            // Edges (16px straight strips stretched between corners; interior tuck region is alpha=0)
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x + tuck, y - pad, 24.0F, 0.0F, midW, cDest, 16, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x + tuck, y + height - tuck, 24.0F, 40.0F, midW, cDest, 16, 24, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x - pad, y + tuck, 0.0F, 24.0F, cDest, midH, 24, 16, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_TEX_ID, x + width - tuck, y + tuck, 40.0F, 24.0F, cDest, midH, 24, 16, SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, tintColor);
            //?}
            return;
        }

        // Fallback if texture manager unavailable
        for (int i = layers; i >= 1; i--) {
            float t = 1.0F - (float) i / (layers + 1);
            int alpha = Math.clamp(Math.round(maxAlpha * t * t), 0, 255);
            if (alpha <= 0) continue;
            int color = alpha << 24;
            drawRoundedOutline(extractor, x - i, y - i, width + i * 2, height + i * 2, radius + i, color);
        }
    }

    private static boolean ensureShadowTexture() {
        if (shadowTexReady) return true;
        if (shadowTexAttempted) return false;
        shadowTexAttempted = true;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getTextureManager() == null) {
                return false;
            }
            NativeImage img = new NativeImage(SHADOW_TEX_SIZE, SHADOW_TEX_SIZE, true);
            // Outer margin = 16px, inner rounded box = [16..48) with corner radius = 8px
            final double halfSize = 16.0;
            final double cornerR = 8.0;
            final double innerHalf = halfSize - cornerR;
            for (int py = 0; py < SHADOW_TEX_SIZE; py++) {
                double ay = Math.abs((py + 0.5) - 32.0);
                double qy = ay - innerHalf;
                for (int px = 0; px < SHADOW_TEX_SIZE; px++) {
                    double ax = Math.abs((px + 0.5) - 32.0);
                    double qx = ax - innerHalf;
                    double dist = Math.hypot(Math.max(qx, 0.0), Math.max(qy, 0.0))
                            + Math.min(Math.max(qx, qy), 0.0) - cornerR;
                    int alpha = 0;
                    if (dist > 0.0 && dist < 16.0) {
                        double t = 1.0 - dist / 16.0;
                        alpha = Math.clamp((int) Math.round(255.0 * t * t), 0, 255);
                    }
                    // Pure white RGB with falloff alpha so any tint color (alpha<<24) multiplies cleanly
                    img.setPixel(px, py, (alpha << 24) | 0x00FFFFFF);
                }
            }
            DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_shadow_9slice", img);
            tex.register(mc.getTextureManager(), SHADOW_TEX_ID);
            shadowTexReady = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Draws a modern animated pill toggle switch.
     *
     * @param progress 0.0F (OFF) to 1.0F (ON)
     */
    public static void drawToggleSwitch(GuiGraphicsExtractor extractor, int x, int y, int width, int height, float progress, int activeColor, int inactiveColor) {
        float clamped = Math.clamp(progress, 0.0F, 1.0F);
        int trackColor = lerpColor(inactiveColor, activeColor, clamped);
        int radius = height / 2;
        fillRoundedRect(extractor, x, y, width, height, radius, trackColor);

        int knobSize = height - 4;
        int minKnobX = x + 2;
        int maxKnobX = x + width - knobSize - 2;
        int knobX = Math.round(minKnobX + (maxKnobX - minKnobX) * clamped);
        int knobY = y + 2;
        int knobColor = lerpColor(0xFFCBD5E1, 0xFFFFFFFF, clamped);
        fillRoundedRect(extractor, knobX, knobY, knobSize, knobSize, knobSize / 2, knobColor);
    }

    public static int withAlpha(int rgb, int alpha) {
        return (Math.clamp(alpha, 0, 255) << 24) | (rgb & 0x00FFFFFF);
    }

    public static int withAlphaFactor(int argb, float factor) {
        int baseAlpha = (argb >>> 24) & 0xFF;
        if (baseAlpha == 0) baseAlpha = 255;
        int newAlpha = Math.clamp(Math.round(baseAlpha * factor), 0, 255);
        return (newAlpha << 24) | (argb & 0x00FFFFFF);
    }

    public static int lerpColor(int colorA, int colorB, float t) {
        float clamped = Math.clamp(t, 0.0F, 1.0F);
        int aA = (colorA >>> 24) & 0xFF;
        int rA = (colorA >>> 16) & 0xFF;
        int gA = (colorA >>> 8) & 0xFF;
        int bA = colorA & 0xFF;

        int aB = (colorB >>> 24) & 0xFF;
        int rB = (colorB >>> 16) & 0xFF;
        int gB = (colorB >>> 8) & 0xFF;
        int bB = colorB & 0xFF;

        int a = Math.round(aA + (aB - aA) * clamped);
        int r = Math.round(rA + (rB - rA) * clamped);
        int g = Math.round(gA + (gB - gA) * clamped);
        int b = Math.round(bA + (bB - bA) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int cornerInset(int radius, int rowFromEdge) {
        if (radius <= MAX_LUT_RADIUS && rowFromEdge >= 0 && rowFromEdge < radius) {
            return CORNER_INSETS[radius][rowFromEdge];
        }
        double dy = radius - rowFromEdge - 0.5;
        double dx = Math.sqrt(Math.max(0.0, (double) radius * radius - dy * dy));
        return Math.max(0, radius - (int) Math.round(dx));
    }
}

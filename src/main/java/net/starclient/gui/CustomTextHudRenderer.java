package net.starclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.starclient.StarClient;
import net.starclient.module.CustomTextHudManager;

/**
 * Renders enabled multi-card Custom Variable Text HUD widgets ({@code custom_text_1}..{@code custom_text_6}).
 */
public final class CustomTextHudRenderer {
    private static final int PAD_X = 6;
    private static final int PAD_Y = 5;
    private static final int LINE_STEP = 10;

    private CustomTextHudRenderer() {
    }

    public static int[] measureCard(Font font, int index, Minecraft mc) {
        String[] lines = CustomTextHudManager.getResolvedLines(index, mc);
        int maxW = 60;
        for (String line : lines) {
            int w = GuiRenderUtils.textWidth(font, line);
            if (w > maxW) maxW = w;
        }
        int h = Math.max(18, PAD_Y * 2 + Math.max(1, lines.length) * LINE_STEP - 2);
        return new int[]{maxW + PAD_X * 2, h};
    }

    public static void renderCard(GuiGraphicsExtractor extractor, Minecraft mc, HudLayout layout,
                                  int index, int screenW, int screenH, boolean ignoreVisibility) {
        CustomTextHudManager.TextCard card = CustomTextHudManager.getCard(index);
        if (card == null || (!ignoreVisibility && !card.enabled)) {
            return;
        }
        String hudId = CustomTextHudManager.HUD_IDS[index];
        if (!ignoreVisibility && !layout.shouldShowWidget(hudId, mc)) {
            return;
        }
        int accent = StarClient.getInstance().getClientSettings().getMenuAccentColor();
        boolean shadow = StarClient.getInstance().getClientSettings().isHudTextShadow();
        String[] lines = CustomTextHudManager.getResolvedLines(index, mc);
        int[] sz = measureCard(mc.font, index, mc);
        int x = layout.effectiveX(hudId, screenW, sz[0]);
        int y = layout.effectiveY(hudId, screenH);
        boolean sc = layout.beginScale(extractor, x, y, hudId);
        if (!card.transparentBg) {
            HudCardStyle.drawCard(extractor, hudId, x, y, sz[0], sz[1], card.bgColor, accent, false);
        }
        int ly = y + PAD_Y;
        for (String line : lines) {
            GuiRenderUtils.drawText(extractor, mc.font, line, x + PAD_X, ly, card.textColor, shadow);
            ly += LINE_STEP;
        }
        layout.endScale(extractor, sc);
    }

    public static void render(GuiGraphicsExtractor extractor, Minecraft mc, HudLayout layout, int screenW, int screenH) {
        if (!CustomTextHudManager.isModuleEnabled()) {
            return;
        }
        for (int i = 0; i < CustomTextHudManager.CARD_COUNT; i++) {
            renderCard(extractor, mc, layout, i, screenW, screenH, false);
        }
    }
}

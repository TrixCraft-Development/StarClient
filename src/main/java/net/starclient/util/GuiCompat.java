package net.starclient.util;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

public final class GuiCompat {
    private GuiCompat() {
    }

    public static void extractWidget(
            AbstractWidget widget, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        //? if >=26.4 {
        /*
        widget.extractRenderState(graphics);
        */
        //?} else {
        widget.extractRenderState(graphics, mouseX, mouseY, delta);
        //?}
    }
}

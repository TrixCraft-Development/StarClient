package net.starclient.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.starclient.StarClient;
import net.starclient.gui.GuiRenderUtils;
import net.starclient.gui.StarCreateWorldScreen;
import net.starclient.gui.StarEditWorldScreen;
import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a 1-click "✦ Star View" toggle pill on vanilla CreateWorldScreen and EditWorldScreen
 * when Custom Singleplayer Browser is enabled and the user temporarily switched to Vanilla View.
 */
@Mixin({CreateWorldScreen.class, EditWorldScreen.class})
public abstract class SingleplayerVanillaSwitchMixin extends Screen {

    protected SingleplayerVanillaSwitchMixin(Component title) {
        super(title);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$renderStarViewSwitch(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
    */
    //?} else {
    private void starclient$renderStarViewSwitch(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
    //?}
        if (!starclient$isSwitchEnabled()) {
            return;
        }
        int bx = this.width - 80;
        int by = 8;
        int bw = 72;
        int bh = 18;
        boolean hov = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
        var cs = StarClient.getInstance().getClientSettings();
        GuiRenderUtils.fillRoundedRect(graphics, bx, by, bw, bh, 5, hov ? cs.getMenuAccentColor() : cs.getMenuAccentDarkColor());
        GuiRenderUtils.drawRoundedOutline(graphics, bx, by, bw, bh, 5, cs.getMenuAccentColor());
        GuiRenderUtils.drawCenteredText(graphics, this.font, "✦ Star View", bx + bw / 2, by + 5, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean action) {
        if (starclient$isSwitchEnabled() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int bx = this.width - 80;
            int by = 8;
            int bw = 72;
            int bh = 18;
            if (event.x() >= bx && event.x() <= bx + bw && event.y() >= by && event.y() <= by + bh) {
                Object self = this;
                if (self instanceof CreateWorldScreen createScreen) {
                    Minecraft.getInstance().gui.setScreen(StarCreateWorldScreen.wrapOrResume(createScreen));
                    return true;
                }
                if (self instanceof EditWorldScreen editScreen) {
                    Minecraft.getInstance().gui.setScreen(new StarEditWorldScreen(editScreen));
                    return true;
                }
            }
        }
        return super.mouseClicked(event, action);
    }

    @Unique
    private boolean starclient$isSwitchEnabled() {
        StarClient sc = StarClient.getInstance();
        return sc != null && sc.getClientSettings().isCustomSingleplayerBrowser();
    }
}

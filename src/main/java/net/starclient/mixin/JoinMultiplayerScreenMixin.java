package net.starclient.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.starclient.StarClient;
import net.starclient.gui.AccountSwitcherOverlay;
import net.starclient.gui.GuiRenderUtils;
import net.starclient.gui.StarMultiplayerScreen;
import net.starclient.gui.StarSingleplayerScreen;
import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({JoinMultiplayerScreen.class, SelectWorldScreen.class})
public abstract class JoinMultiplayerScreenMixin extends Screen {

    @Unique
    private final AccountSwitcherOverlay starclient$accountSwitcher = new AccountSwitcherOverlay();

    protected JoinMultiplayerScreenMixin(Component title) {
        super(title);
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
        //? if >=26.4 {
        /*
        super.extractRenderState(graphics);
        */
        //?} else {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        //?}
        this.starclient$accountSwitcher.render(graphics, mouseX, mouseY);
        if (starclient$shouldShowStarViewButton()) {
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
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean action) {
        if (this.starclient$accountSwitcher.mouseClicked(this, event)) {
            return true;
        }
        if (starclient$shouldShowStarViewButton() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int bx = this.width - 80;
            int by = 8;
            int bw = 72;
            int bh = 18;
            if (event.x() >= bx && event.x() <= bx + bw && event.y() >= by && event.y() <= by + bh) {
                if (((Object) this) instanceof JoinMultiplayerScreen) {
                    StarMultiplayerScreen.openFromVanilla(this);
                } else {
                    StarSingleplayerScreen.openFromVanilla(this);
                }
                return true;
            }
        }
        return super.mouseClicked(event, action);
    }

    @Unique
    private boolean starclient$shouldShowStarViewButton() {
        StarClient sc = StarClient.getInstance();
        if (sc == null) return false;
        if (((Object) this) instanceof JoinMultiplayerScreen) {
            return sc.getClientSettings().isCustomServerBrowser();
        }
        if (((Object) this) instanceof SelectWorldScreen) {
            return sc.getClientSettings().isCustomSingleplayerBrowser();
        }
        return false;
    }
}

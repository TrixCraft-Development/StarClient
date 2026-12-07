package net.starclient.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.starclient.StarClient;
import net.starclient.gui.StarCreateWorldScreen;
import net.starclient.gui.StarEditWorldScreen;
import net.starclient.gui.StarMultiplayerScreen;
import net.starclient.gui.StarSingleplayerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Intercepts Gui.setScreen(...) at HEAD to swap vanilla Multiplayer and Singleplayer screens
 * with Star Client's custom glassmorphic screens before vanilla widget initialization runs.
 */
@Mixin(Gui.class)
public abstract class GuiSetScreenMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen starclient$redirectCustomBrowsers(Screen screen) {
        StarClient sc = StarClient.getInstance();
        if (sc == null) {
            return screen;
        }
        var cs = sc.getClientSettings();

        if (screen instanceof JoinMultiplayerScreen) {
            Screen lastScreen = ((JoinMultiplayerScreenAccessor) screen).starclient$getLastScreen();
            StarMultiplayerScreen.rememberLastScreen(lastScreen);
            if (cs.isCustomServerBrowser() && !StarMultiplayerScreen.consumeBypassRedirectOnce()) {
                return new StarMultiplayerScreen(lastScreen);
            }
        } else if (screen instanceof SelectWorldScreen) {
            Screen lastScreen = ((SelectWorldScreenAccessor) screen).starclient$getLastScreen();
            StarSingleplayerScreen.rememberLastScreen(lastScreen);
            if (cs.isCustomSingleplayerBrowser() && !StarSingleplayerScreen.consumeBypassRedirectOnce()) {
                return new StarSingleplayerScreen(lastScreen);
            }
        } else if (screen instanceof CreateWorldScreen createScreen) {
            if (cs.isCustomSingleplayerBrowser() && !StarCreateWorldScreen.consumeBypassRedirectOnce()) {
                return StarCreateWorldScreen.wrapOrResume(createScreen);
            }
        } else if (screen instanceof EditWorldScreen editScreen) {
            if (cs.isCustomSingleplayerBrowser() && !StarEditWorldScreen.consumeBypassRedirectOnce()) {
                return new StarEditWorldScreen(editScreen);
            }
        }
        return screen;
    }
}

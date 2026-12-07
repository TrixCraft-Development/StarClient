package net.starclient.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes SelectWorldScreen.lastScreen so GuiSetScreenMixin can construct StarSingleplayerScreen
 * without initializing SelectWorldScreen first.
 */
@Mixin(SelectWorldScreen.class)
public interface SelectWorldScreenAccessor {
    @Accessor("lastScreen")
    Screen starclient$getLastScreen();
}

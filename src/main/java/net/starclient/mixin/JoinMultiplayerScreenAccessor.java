package net.starclient.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes JoinMultiplayerScreen.lastScreen so GuiSetScreenMixin can construct StarMultiplayerScreen
 * without initializing JoinMultiplayerScreen first.
 */
@Mixin(JoinMultiplayerScreen.class)
public interface JoinMultiplayerScreenAccessor {
    @Accessor("lastScreen")
    Screen starclient$getLastScreen();
}

package net.starclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.starclient.module.CreateWorldPrewarmer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Starts low-priority background pre-warming of default datapacks &amp; worldgen registries
 * when the player opens the Singleplayer world list so clicking "Create New World" is nearly instant.
 */
@Mixin(SelectWorldScreen.class)
public abstract class SelectWorldScreenMixin {

    @Inject(method = "init", at = @At("TAIL"))
    private void starclient$prewarmCreateWorldCache(CallbackInfo ci) {
        CreateWorldPrewarmer.startPrewarmIfNeeded(Minecraft.getInstance());
    }
}

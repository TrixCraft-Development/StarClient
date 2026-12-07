package net.starclient.mixin;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes EditWorldScreen fields and rename helper for StarEditWorldScreen.
 */
@Mixin(EditWorldScreen.class)
public interface EditWorldScreenAccessor {
    @Accessor("levelAccess")
    LevelStorageSource.LevelStorageAccess starclient$getLevelAccess();

    @Accessor("callback")
    BooleanConsumer starclient$getCallback();

    @Invoker("onRename")
    void starclient$invokeOnRename(String newName);
}

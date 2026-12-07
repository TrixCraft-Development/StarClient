package net.starclient.mixin;

import net.minecraft.world.level.storage.LevelStorageSource;
import net.starclient.module.AsyncWorldSaveManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ensures re-opening, editing, or deleting a world waits cleanly if an async background save
 * from Star Client is still flushing chunks for that world's {@code levelId}.
 */
@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceMixin {

    @Inject(method = "validateAndCreateAccess", at = @At("HEAD"))
    private void starclient$waitBeforeValidateAccess(
            String levelId, CallbackInfoReturnable<LevelStorageSource.LevelStorageAccess> cir) {
        AsyncWorldSaveManager.waitForWorldSave(levelId);
    }

    @Inject(method = "createAccess", at = @At("HEAD"))
    private void starclient$waitBeforeCreateAccess(
            String levelId, CallbackInfoReturnable<LevelStorageSource.LevelStorageAccess> cir) {
        AsyncWorldSaveManager.waitForWorldSave(levelId);
    }
}

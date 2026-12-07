package net.starclient.mixin;

import net.minecraft.util.Util;
import net.starclient.module.ChunkGenThreadManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Util.class)
public abstract class UtilMixin {

    @Inject(method = "getMaxThreads", at = @At("HEAD"), cancellable = true)
    private static void starclient$reserveRenderThreadsOnHighCoreCpus(CallbackInfoReturnable<Integer> cir) {
        int custom = ChunkGenThreadManager.computeStandaloneMaxThreads();
        if (custom > 0) {
            cir.setReturnValue(custom);
        }
    }
}

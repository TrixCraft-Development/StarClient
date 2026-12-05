package net.starclient.mixin;

import net.minecraft.client.server.IntegratedServer;
import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {

    @Redirect(
            method = "tickServer",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I", ordinal = 0)
    )
    private int starclient$debounceIntegratedViewDistance(int minAllowed, int clientRenderDistance) {
        return Math.max(minAllowed, SeamlessRenderDistanceState.getServerSyncDistance(clientRenderDistance));
    }
}

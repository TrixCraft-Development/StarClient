package net.starclient.mixin;

import net.minecraft.client.Options;
import net.minecraft.server.level.ClientInformation;
import net.starclient.module.SeamlessRenderDistanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
public abstract class OptionsMixin {

    @Inject(method = "buildPlayerInformation", at = @At("RETURN"), cancellable = true)
    private void starclient$debounceMultiplayerViewDistance(CallbackInfoReturnable<ClientInformation> cir) {
        ClientInformation info = cir.getReturnValue();
        if (info == null) {
            return;
        }
        int syncDistance = SeamlessRenderDistanceState.getServerSyncDistance(info.viewDistance());
        if (syncDistance != info.viewDistance()) {
            cir.setReturnValue(new ClientInformation(
                    info.language(),
                    syncDistance,
                    info.chatVisibility(),
                    info.chatColors(),
                    info.modelCustomisation(),
                    info.mainHand(),
                    info.textFilteringEnabled(),
                    info.allowsListing(),
                    info.particleStatus()));
        }
    }
}

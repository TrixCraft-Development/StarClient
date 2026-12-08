package net.starclient.mixin;

//? if >=26.3 {
/*
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
*/
//?}
import net.minecraft.client.Options;
import net.minecraft.server.level.ClientInformation;
import net.starclient.module.SeamlessRenderDistanceState;
import net.starclient.module.WorldEngineState;
//? if >=26.3 {
/*
import org.spongepowered.asm.mixin.Final;
*/
//?}
import org.spongepowered.asm.mixin.Mixin;
//? if >=26.3 {
/*
import org.spongepowered.asm.mixin.Shadow;
*/
//?}
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//? if >=26.3 {
/*
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*/
//?}
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
public abstract class OptionsMixin {

    //? if >=26.3 {
    /*
    @Shadow
    @Final
    public KeyMapping[] keyMappings;

    @Shadow
    public abstract void save();

    @Inject(method = "load", at = @At("RETURN"))
    private void starclient$sanitizeInvalidKeyMappings(CallbackInfo ci) {
        if (this.keyMappings == null) {
            return;
        }
        boolean fixed = false;
        for (KeyMapping km : this.keyMappings) {
            if (km == null) {
                continue;
            }
            String saved = km.saveString();
            if (saved == null || saved.isEmpty()) {
                continue;
            }
            int val = InputConstants.getKey(saved).getValue();
            if (val < 0 || val >= 512) {
                km.setKey(InputConstants.UNKNOWN);
                fixed = true;
            }
        }
        if (fixed) {
            KeyMapping.resetMapping();
            try {
                this.save();
            } catch (Throwable ignored) {
            }
        }
    }
    */
    //?}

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

    @Inject(method = "getEffectiveRenderDistance", at = @At("RETURN"), cancellable = true)
    private void starclient$applyJoinRampInEffectiveRd(CallbackInfoReturnable<Integer> cir) {
        int vanilla = cir.getReturnValue();
        int ramped = WorldEngineState.applyRampInToEffectiveRd(vanilla);
        if (ramped != vanilla) {
            cir.setReturnValue(ramped);
        }
    }
}

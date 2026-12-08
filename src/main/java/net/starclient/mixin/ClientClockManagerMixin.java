package net.starclient.mixin;

import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
//? if >=26.3 {
/*
import net.minecraft.world.clock.WorldClocks;
*/
//?}
import net.starclient.module.TimeChangerState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientClockManager.class)
public abstract class ClientClockManagerMixin {

    //? if >=26.3 {
    /*
    @Inject(
            method = "getInstance(Lnet/minecraft/core/Holder;)Lnet/minecraft/client/ClientClockManager$ClientClockInstance;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void starclient$timeChanger(
            Holder<WorldClock> definition,
            CallbackInfoReturnable<ClientClockManager.ClientClockInstance> cir) {
        if (!TimeChangerState.isActive() || definition == null || !definition.is(WorldClocks.OVERWORLD)) {
            return;
        }
        ClientClockManager.ClientClockInstance real = cir.getReturnValue();
        if (real == null) {
            return;
        }
        cir.setReturnValue(new ClientClockManager.ClientClockInstance() {
            @Override
            public long totalTicks() {
                return TimeChangerState.computeModifiedTicks(real.totalTicks());
            }

            @Override
            public float partialTick() {
                return real.partialTick();
            }

            @Override
            public float rate() {
                return real.rate();
            }

            @Override
            public boolean isPaused() {
                return real.isPaused();
            }
        });
    }
    */
    //?} else {
    @Inject(method = "getTotalTicks", at = @At("RETURN"), cancellable = true)
    private void starclient$timeChanger(Holder<WorldClock> definition, CallbackInfoReturnable<Long> cir) {
        TimeChangerState.modify(definition, cir);
    }
    //?}
}
package net.starclient.mixin;

import net.starclient.util.SoundCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.starclient.module.ChunkUploadPacer;
import net.starclient.module.CombatStatsTracker;
import net.starclient.module.DurabilityGuardState;
import net.starclient.module.OldAnimationsState;
import net.starclient.module.StorageFinderManager;
import net.starclient.stats.ClientStatsManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {

    @Inject(method = "startDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z", at = @At("HEAD"), cancellable = true)
    private void guardStartDestroyBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player != null && DurabilityGuardState.shouldPreventMining(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z", at = @At("HEAD"), cancellable = true)
    private void guardContinueDestroyBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && DurabilityGuardState.shouldPreventMining(client.player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void recordAttackStats(Player player, Entity entity, CallbackInfo ci) {
        if (DurabilityGuardState.shouldPreventAttack(player)) {
            ci.cancel();
            return;
        }
        CombatStatsTracker.onAttack(player, entity);
        if (OldAnimationsState.isOldHitSounds()) {
            Minecraft.getInstance().getSoundManager().play(
                    SoundCompat.forUI(SoundEvents.PLAYER_HURT, 1.0F)
            );
        }
    }

    @Inject(method = "useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;", at = @At("HEAD"), cancellable = true)
    private void starclient$guardUseItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (DurabilityGuardState.shouldPreventItemUse(player, hand)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    @Inject(method = "useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;", at = @At("HEAD"), cancellable = true)
    private void starclient$guardUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (DurabilityGuardState.shouldPreventUseOnBlock(player, hand, hit)) {
            cir.setReturnValue(InteractionResult.PASS);
            return;
        }
        if (player != null && hit != null) {
            StorageFinderManager.onUseBlock(player.level(), hit.getBlockPos());
            ChunkUploadPacer.markPlayerBlockEdit();
        }
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void onBlockDestroyed(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() != null && cir.getReturnValue()) {
            ClientStatsManager.getInstance().onBlockMined();
            StorageFinderManager.onBlockDestroyed(pos);
            ChunkUploadPacer.markPlayerBlockEdit();
        }
    }
}

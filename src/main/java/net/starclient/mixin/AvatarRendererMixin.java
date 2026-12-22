package net.starclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerSkin;
import net.starclient.StarClient;
import net.starclient.cosmetics.CapeCosmetic;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.cosmetics.StarCosmeticLayer;
import net.starclient.module.ClientProfiler;
import net.starclient.module.NametagsPlusState;
import net.starclient.module.PerformanceState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void starclient$addCosmeticsLayer(EntityRendererProvider.Context context, boolean slimSteve, CallbackInfo ci) {
        ((LivingEntityRendererAccessor) this).callAddLayer(
                new StarCosmeticLayer((AvatarRenderer<?>) (Object) this, context.getEquipmentAssets()));
    }

    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("HEAD"), cancellable = true)
    private void showOwnNametag(Avatar entity, double distanceToCameraSq, CallbackInfoReturnable<Boolean> cir) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && entity == client.player) {
            cir.setReturnValue(NametagsPlusState.shouldShowOwnNametag());
        }
    }

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL")
    )
    private void applyCosmeticCape(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        if (PerformanceState.shouldApplyPlayerCosmeticLod(state)) {
            state.showCape = false;
            state.showHat = false;
            state.showJacket = false;
            state.showLeftSleeve = false;
            state.showRightSleeve = false;
            state.showLeftPants = false;
            state.showRightPants = false;
            state.showExtraEars = false;
            state.arrowCount = 0;
            state.stingerCount = 0;
            ClientProfiler.incPlayerLayersCulled();
        }
        StarClient mod = StarClient.getInstance();
        if (mod == null) return;
        CosmeticManager cosmetics = mod.getCosmeticManager();
        if (cosmetics == null) return;

        boolean isLocal = (entity == Minecraft.getInstance().player);
        CapeCosmetic cape;
        if (isLocal) {
            cape = cosmetics.getEquippedCapeCosmetic();
        } else {
            CosmeticManager.RemoteLoadout remote = cosmetics.getRemoteLoadout(entity.getUUID(), entity.getName().getString());
            cape = remote != null ? cosmetics.buildCapeCosmetic(remote.capeId()) : null;
        }
        if (cape != null) {
            PlayerSkin skin = state.skin;
            ClientAsset.ResourceTexture capeAsset = new ClientAsset.ResourceTexture(cape.assetId(), cape.textureId());
            state.skin = new PlayerSkin(
                    skin.body(),
                    capeAsset,
                    capeAsset,
                    skin.model(),
                    skin.secure()
            );
            state.showCape = false;
        }

        // Apply Cape Wave Physics (Restricted strictly to local Rank.PREMIUM or higher)
        if (isLocal && cape != null && cosmetics.hasWavePhysicsPermission()) {
            float speed = cosmetics.getCapeWaveSpeed();
            float amp = cosmetics.getCapeWaveAmplitude();
            state.capeFlap *= amp;
            state.capeLean *= amp;
            state.capeLean2 *= amp;

            if (cosmetics.isCapeWindSway()) {
                float time = (entity.tickCount + partialTicks) * 0.12f * speed;
                float sway = (float) Math.sin(time) * 4.5f * (amp * 0.6f);
                state.capeFlap += sway;
            }
        }
    }
}

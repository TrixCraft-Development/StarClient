package net.starclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.storage.LevelResource;
import net.starclient.StarClient;
import net.starclient.config.ProfileManager;
import net.starclient.gui.BaseAlertRenderer;
import net.starclient.gui.BedwarsUpgradesRenderer;
import net.starclient.gui.FireballAlertRenderer;
import net.starclient.gui.TacticalPingRenderer;
import net.starclient.module.ChatPlusState;
import net.starclient.module.CustomCrosshairState;
import net.starclient.module.ServerSessionTracker;
import net.starclient.stats.ClientStatsManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void onLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        StarClient sc = StarClient.getInstance();
        if (sc != null) {
            sc.ensureConfigLoaded();
        }
        ServerSessionTracker.onSessionJoined(client.getCurrentServer());
        ProfileManager pm = sc != null ? sc.getProfileManager() : null;
        if (client.isLocalServer()) {
            ClientStatsManager.getInstance().onWorldJoined();
            if (pm != null && client.getSingleplayerServer() != null) {
                IntegratedServer sp = client.getSingleplayerServer();
                String levelName = sp.getWorldData().getLevelName();
                String folderName = null;
                try {
                    var rootPath = sp.getWorldPath(LevelResource.ROOT).normalize();
                    if (rootPath.getFileName() != null) {
                        folderName = rootPath.getFileName().toString();
                    }
                } catch (Exception ignored) {
                }
                pm.onWorldJoined(levelName, folderName);
            }
        } else {
            ClientStatsManager.getInstance().onServerJoined();
            if (pm != null && client.getCurrentServer() != null) {
                ServerData sd = client.getCurrentServer();
                pm.onServerJoined(sd.ip, sd.name);
            }
        }
        ChatPlusState.onSessionJoined(client);
        BaseAlertRenderer.clear();
        FireballAlertRenderer.clear();
        TacticalPingRenderer.clear();
        BedwarsUpgradesRenderer.reset();
    }

    @Inject(method = "handleSetTime", at = @At("HEAD"))
    private void onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        ServerSessionTracker.onTimePacket(packet.gameTime());
    }

    @Inject(method = "sendChat", at = @At("HEAD"))
    private void onSendChat(String content, CallbackInfo ci) {
        ClientStatsManager.getInstance().onChatSent();
    }

    @Inject(method = "handlePlayerCombatKill", at = @At("HEAD"))
    private void onPlayerCombatKill(ClientboundPlayerCombatKillPacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && packet.playerId() == client.player.getId()) {
            ClientStatsManager.getInstance().onPlayerDeath();
        }
    }

    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void onDamageEvent(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        int myId = client.player.getId();
        // Indirect/ranged hit caused by us (bow, crossbow, thrown trident, snowball, egg, wind charge, etc.)
        if (packet.entityId() != myId && packet.sourceCauseId() == myId && packet.sourceDirectId() != myId) {
            boolean isCrit = false;
            int directId = packet.sourceDirectId();
            if (directId >= 0) {
                Entity direct = client.level.getEntity(directId);
                if (direct instanceof AbstractArrow arrow && arrow.isCritArrow()) {
                    isCrit = true;
                }
            }
            CustomCrosshairState.onRangedHit(isCrit);
        }
    }

    @Inject(method = "handleGameEvent", at = @At("HEAD"))
    private void onGameEvent(ClientboundGameEventPacket packet, CallbackInfo ci) {
        if (packet.getEvent() == ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND) {
            CustomCrosshairState.onRangedHit(false);
        }
    }
}

package net.starclient.mixin;

import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.starclient.module.ServerSessionTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records inbound clientbound packet timestamps for server freeze detection.
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void starclient$onInboundPacket(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (packet != null && packet.type().flow() == PacketFlow.CLIENTBOUND) {
            ServerSessionTracker.onInboundPacket();
        }
    }
}

package com.phantom.client.mixin;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.PacketEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bridges outbound packets into Phantom's event bus. */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void phantom$onSend(Packet<?> packet, CallbackInfo ci) {
        if (packet == null || PacketEvent.isBypass() || Minecraft.getInstance().player == null) return;
        PacketEvent event = new PacketEvent(packet, PacketEvent.Direction.SENT);
        PhantomClient.EVENTS.post(event);
        if (event.isCancelled()) ci.cancel();
    }
}

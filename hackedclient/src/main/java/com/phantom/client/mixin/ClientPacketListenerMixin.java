package com.phantom.client.mixin;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.MotionEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Allows Velocity / AntiKnockback to modify or cancel server-sent motion. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleSetEntityMotion", at = @At("HEAD"), cancellable = true)
    private void phantom$onMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        Entity self = mc.player;
        if (self == null || packet.getId() != self.getId()) return;
        Vec3 motion = new Vec3(packet.getXa(), packet.getYa(), packet.getZa());
        MotionEvent event = new MotionEvent(motion);
        PhantomClient.EVENTS.post(event);
        if (event.isCancelled()) {
            ci.cancel();
        } else if (event.horizontalFactor() != 1.0 || event.verticalFactor() != 1.0) {
            Vec3 modified = new Vec3(event.motion().x * event.horizontalFactor(),
                    event.motion().y * event.verticalFactor(),
                    event.motion().z * event.horizontalFactor());
            self.lerpMotion(modified.x, modified.y, modified.z);
            ci.cancel();
        }
    }
}

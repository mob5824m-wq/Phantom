package com.phantom.client.mixin;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.AttackEvent;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emits an AttackEvent so combat modules can react to all attacks. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void phantom$onAttack(Player player, Entity target, CallbackInfo ci) {
        if (player == null || target == null) return;
        AttackEvent event = new AttackEvent(target);
        PhantomClient.EVENTS.post(event);
        if (event.isCancelled()) ci.cancel();
    }
}

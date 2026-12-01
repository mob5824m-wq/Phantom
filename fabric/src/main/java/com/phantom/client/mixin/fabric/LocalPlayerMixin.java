package com.phantom.client.mixin.fabric;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.MovementInputUpdateEvent;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Inject(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void phantom$movementInput(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        PhantomClient.EVENTS.post(new MovementInputUpdateEvent(player, player.input));
    }
}

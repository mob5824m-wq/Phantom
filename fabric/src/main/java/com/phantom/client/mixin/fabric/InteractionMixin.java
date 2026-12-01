package com.phantom.client.mixin.fabric;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.InteractionInputEvent;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class InteractionMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void phantom$attack(CallbackInfoReturnable<Boolean> ci) {
        if (phantom$cancelInteraction(true)) ci.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void phantom$continueAttack(boolean attacking, CallbackInfo ci) {
        if (attacking && phantom$cancelInteraction(true)) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void phantom$use(CallbackInfo ci) {
        if (phantom$cancelInteraction(false)) ci.cancel();
    }

    private static boolean phantom$cancelInteraction(boolean attack) {
        InteractionInputEvent event = new InteractionInputEvent(attack);
        PhantomClient.EVENTS.post(event);
        return event.isCancelled();
    }
}

package com.phantom.client.mixin.fabric;

import com.phantom.client.FabricClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.x variant: {@code GameRenderer.render()} takes no arguments. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "render()V", at = @At("HEAD"), require = 0)
    private void phantom$render(CallbackInfo ci) {
        FabricClient.HOOKS.onFrame(Minecraft.getInstance().getDeltaTracker());
    }
}

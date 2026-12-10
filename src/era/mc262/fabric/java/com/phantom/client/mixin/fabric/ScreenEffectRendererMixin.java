package com.phantom.client.mixin.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.ScreenOverlayEvent;
import com.phantom.client.event.events.ScreenOverlayEvent.OverlayType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.2 variant: overlay hooks with require = 0 for cross-snapshot safety. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
    @Inject(method = "renderTex", at = @At("HEAD"), cancellable = true, require = 0)
    private static void phantom$block(TextureAtlasSprite sprite, PoseStack pose, CallbackInfo ci) {
        if (phantom$hidden(OverlayType.BLOCK)) ci.cancel();
    }

    @Inject(method = "renderWater", at = @At("HEAD"), cancellable = true, require = 0)
    private static void phantom$water(Minecraft minecraft, PoseStack pose, CallbackInfo ci) {
        if (phantom$hidden(OverlayType.WATER)) ci.cancel();
    }

    @Inject(method = "renderFire", at = @At("HEAD"), cancellable = true, require = 0)
    private static void phantom$fire(Minecraft minecraft, PoseStack pose, CallbackInfo ci) {
        if (phantom$hidden(OverlayType.FIRE)) ci.cancel();
    }

    private static boolean phantom$hidden(OverlayType type) {
        ScreenOverlayEvent event = new ScreenOverlayEvent(type);
        PhantomClient.EVENTS.post(event);
        return event.isCancelled();
    }
}

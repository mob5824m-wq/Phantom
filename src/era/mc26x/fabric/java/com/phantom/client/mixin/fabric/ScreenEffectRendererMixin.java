package com.phantom.client.mixin.fabric;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.ScreenOverlayEvent;
import com.phantom.client.event.events.ScreenOverlayEvent.OverlayType;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.x variant: {@code ScreenEffectRenderer} submits overlays from {@link PlayerRenderState}. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
    @Inject(method = "submit", at = @At("HEAD"), require = 0)
    private void phantom$submit(float partialTicks, SubmitNodeCollector collector,
                                PlayerRenderState playerState, CameraRenderState cameraState,
                                boolean hideGui, CallbackInfo ci) {
        if (playerState == null) return;
        if (playerState.blockOverlay != null && phantom$hidden(OverlayType.BLOCK)) {
            playerState.blockOverlay = null;
        }
        if (playerState.waterOverlay != null && phantom$hidden(OverlayType.WATER)) {
            playerState.waterOverlay = null;
        }
        if (playerState.isOnFire && phantom$hidden(OverlayType.FIRE)) {
            playerState.isOnFire = false;
        }
    }

    private static boolean phantom$hidden(OverlayType type) {
        ScreenOverlayEvent event = new ScreenOverlayEvent(type);
        PhantomClient.EVENTS.post(event);
        return event.isCancelled();
    }
}

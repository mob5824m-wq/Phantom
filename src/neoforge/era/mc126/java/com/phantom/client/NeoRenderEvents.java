package com.phantom.client;

import com.phantom.client.PhantomClient.ClientHooks;

import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.util.TriState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import org.joml.Matrix4f;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import com.phantom.client.event.events.ScreenOverlayEvent;

import static com.phantom.client.PhantomClient.EVENTS;

/**
 * NeoForge render-event bridges for Minecraft 1.21.6-1.21.8. NeoForge 21.6+ replaced the
 * {@code Stage} enum with per-stage event classes and stopped carrying a projection matrix, so
 * the level hook subscribes to {@link RenderLevelStageEvent.AfterLevel} and re-derives the
 * projection from the game renderer like the vanilla level pipeline does.
 */
public final class NeoRenderEvents {
    private final ClientHooks hooks;

    public NeoRenderEvents(ClientHooks hooks) { this.hooks = hooks; }

    @SubscribeEvent public void onLevel(RenderLevelStageEvent.AfterLevel event) {
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Matrix4f projection = Minecraft.getInstance().gameRenderer.getProjectionMatrix(partialTick);
        EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(),
                event.getModelViewMatrix(), projection, event.getPartialTick(),
                event.getCamera(), "AFTER_LEVEL"));
    }

    @SubscribeEvent public void onNameTag(RenderNameTagEvent.CanRender event) {
        NameTagEvent name = new NameTagEvent(event.getEntity(), event.getOriginalContent());
        name.setContent(event.getContent());
        name.setVisibility(switch (event.canRender()) {
            case TRUE -> NameTagEvent.Visibility.SHOW;
            case FALSE -> NameTagEvent.Visibility.HIDE;
            case DEFAULT -> NameTagEvent.Visibility.DEFAULT;
        });
        EVENTS.post(name);
        event.setContent(name.getContent());
        event.setCanRender(switch (name.visibility()) {
            case SHOW -> TriState.TRUE;
            case HIDE -> TriState.FALSE;
            case DEFAULT -> TriState.DEFAULT;
        });
    }

    // ── GUI/overlay bridges (era code: the event payload types vary per NeoForge line) ──

    @SubscribeEvent public void onGui(RenderGuiEvent.Post event) {
        hooks.onRenderGui(event.getGuiGraphics(), event.getPartialTick());
    }

    @SubscribeEvent public void onOverlay(RenderBlockScreenEffectEvent event) {
        ScreenOverlayEvent overlay = new ScreenOverlayEvent(switch (event.getOverlayType()) {
            case BLOCK -> ScreenOverlayEvent.OverlayType.BLOCK;
            case FIRE -> ScreenOverlayEvent.OverlayType.FIRE;
            case WATER -> ScreenOverlayEvent.OverlayType.WATER;
        });
        EVENTS.post(overlay);
        if (overlay.isCancelled()) event.setCanceled(true);
    }
}

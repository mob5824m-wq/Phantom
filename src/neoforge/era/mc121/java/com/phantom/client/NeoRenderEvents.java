package com.phantom.client;

import com.phantom.client.PhantomClient.ClientHooks;

import com.phantom.client.event.events.LivingRenderEvent;
import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import com.phantom.client.event.events.ScreenOverlayEvent;

import static com.phantom.client.PhantomClient.EVENTS;

/**
 * NeoForge render-event bridges for Minecraft 1.21-1.21.1. The loader's render events change
 * shape between NeoForge lines, so this class has one era per build and the rest of the
 * bridge stays in {@link NeoForgeClient}.
 */
public final class NeoRenderEvents {
    private final ClientHooks hooks;

    public NeoRenderEvents(ClientHooks hooks) { this.hooks = hooks; }

    @SubscribeEvent public void onLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(),
                    event.getModelViewMatrix(), event.getProjectionMatrix(), event.getPartialTick(),
                    event.getCamera(), event.getStage().toString()));
        }
    }

    @SubscribeEvent public void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        LivingRenderEvent render = new LivingRenderEvent(event.getEntity());
        EVENTS.post(render);
        if (render.isCancelled()) event.setCanceled(true);
    }

    @SubscribeEvent public void onNameTag(RenderNameTagEvent event) {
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

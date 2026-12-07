package com.phantom.client;

import com.phantom.client.event.events.LivingRenderEvent;
import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;

import static com.phantom.client.PhantomClient.EVENTS;

/**
 * NeoForge render-event bridges for Minecraft 1.21-1.21.1. The loader's render events change
 * shape between NeoForge lines, so this class has one era per build and the rest of the
 * bridge stays in {@link NeoForgeClient}.
 */
public final class NeoRenderEvents {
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
}

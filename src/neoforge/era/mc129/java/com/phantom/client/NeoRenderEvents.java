package com.phantom.client;

import com.phantom.client.event.events.LivingRenderEvent;
import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.util.TriState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import org.joml.Matrix4f;

import static com.phantom.client.PhantomClient.EVENTS;

/**
 * NeoForge render-event bridges for Minecraft 1.21.9-1.21.11. Shape mirrors the NeoForge 21.6-8
 * era ({@link RenderLevelStageEvent.AfterLevel} + {@link RenderNameTagEvent.CanRender}); the
 * assumptions here get their first compile once those versions build past the NeoForm stage.
 */
public final class NeoRenderEvents {
    @SubscribeEvent public void onLevel(RenderLevelStageEvent.AfterLevel event) {
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Matrix4f projection = Minecraft.getInstance().gameRenderer.getProjectionMatrix(partialTick);
        EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(),
                event.getModelViewMatrix(), projection, event.getPartialTick(),
                event.getCamera(), "AFTER_LEVEL"));
    }

    @SubscribeEvent public void onLiving(RenderLivingEvent.Pre<?, ?, ?> event) {
        LivingRenderEvent render = new LivingRenderEvent(event.getEntity());
        EVENTS.post(render);
        if (render.isCancelled()) event.setCanceled(true);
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
}

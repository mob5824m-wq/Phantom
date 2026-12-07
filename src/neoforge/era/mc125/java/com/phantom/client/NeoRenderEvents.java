package com.phantom.client;

import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.minecraft.util.TriState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;

import static com.phantom.client.PhantomClient.EVENTS;

/**
 * NeoForge render-event bridges for Minecraft 1.21.5. Same split-event shape as NeoForge 21.3,
 * but {@code TriState} moved to Minecraft's own {@code net.minecraft.util} package. NeoForge 21.5
 * events carry render states without entities, so the living-render hook stays a 1.21-1.21.1
 * capability.
 */
public final class NeoRenderEvents {
    @SubscribeEvent public void onLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(),
                    event.getModelViewMatrix(), event.getProjectionMatrix(), event.getPartialTick(),
                    event.getCamera(), event.getStage().toString()));
        }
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

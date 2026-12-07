package com.phantom.client;

import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.util.TriState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import org.joml.Matrix4f;

import static com.phantom.client.PhantomClient.EVENTS;

/**
 * NeoForge render-event bridges for Minecraft 1.21.9-1.21.10. NeoForge 21.9 moved camera and
 * delta-tracker access off {@code RenderLevelStageEvent.AfterLevel}, so those come from the client.
 */
public final class NeoRenderEvents {
    @SubscribeEvent public void onLevel(RenderLevelStageEvent.AfterLevel event) {
        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Matrix4f projection = mc.gameRenderer.getProjectionMatrix(partialTick);
        EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(),
                event.getModelViewMatrix(), projection, mc.getDeltaTracker(),
                mc.gameRenderer.getMainCamera(), "AFTER_LEVEL"));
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

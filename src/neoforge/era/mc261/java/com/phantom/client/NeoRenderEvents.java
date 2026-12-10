package com.phantom.client;

import com.phantom.client.PhantomClient.ClientHooks;
import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.event.events.Render3DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
 * NeoForge render-event bridges for Minecraft 26.1-26.3. Mirrors the 21.6-8 shapes where they
 * carried over and adapts the reworked ones: the GUI event hands over a {@code
 * GuiGraphicsExtractor} (wrapped into the era {@code GuiGraphics} shim) and the block
 * screen-effect overlay event was renamed to its extract-render-state name.
 */
public final class NeoRenderEvents {
    private final ClientHooks hooks;

    public NeoRenderEvents(ClientHooks hooks) { this.hooks = hooks; }

    @SubscribeEvent public void onLevel(RenderLevelStageEvent.AfterLevel event) {
        Minecraft mc = Minecraft.getInstance();
        Matrix4f modelView = new Matrix4f(event.getModelViewMatrix());
        Matrix4f projection = new Matrix4f(event.getLevelRenderState().cameraRenderState.projectionMatrix);
        EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(),
                modelView, projection, mc.getDeltaTracker(),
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

    // ── GUI/overlay bridges (era code: 26.x hands over a GuiGraphicsExtractor and renamed the
    // block-screen-effect event) ──

    @SubscribeEvent public void onGui(RenderGuiEvent.Post event) {
        hooks.onRenderGui(GuiGraphics.wrap(event.getGuiGraphics()), event.getPartialTick());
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

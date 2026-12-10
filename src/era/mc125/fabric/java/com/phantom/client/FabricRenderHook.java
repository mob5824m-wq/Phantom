package com.phantom.client;

import com.phantom.client.event.events.Render3DEvent;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/**
 * Wires the era-appropriate Fabric world-render events to the shared client hooks. This variant
 * matches Minecraft 1.21-1.21.8, where {@code WorldRenderEvents} still exists.
 */
final class FabricRenderHook {
    private FabricRenderHook() {}

    static void register(PhantomClient.ClientHooks hooks) {
        HudRenderCallback.EVENT.register(hooks::onRenderGui);
        WorldRenderEvents.END.register(context -> hooks.onRenderLevel(new Render3DEvent(
                context.worldRenderer(), context.matrixStack(), context.positionMatrix(),
                context.projectionMatrix(), context.tickCounter(), context.camera(), "AFTER_LEVEL")));
    }
}

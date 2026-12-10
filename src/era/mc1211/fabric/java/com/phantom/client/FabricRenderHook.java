package com.phantom.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/**
 * Fabric 1.21.9+ removed the {@code WorldRenderEvents} API in its render-pipeline rework and no
 * replacement shipped yet, so the world-render (Render3D) hooks stay unwired on these versions —
 * the 3D visual modules (Hitbox, Esp, Tracers, ...) are NeoForge-only there until a dedicated
 * pass adds a LevelRenderer mixin.
 */
final class FabricRenderHook {
    private FabricRenderHook() {}

    static void register(PhantomClient.ClientHooks hooks) {
        HudRenderCallback.EVENT.register(hooks::onRenderGui);
    }
}

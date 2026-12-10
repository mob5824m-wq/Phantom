package com.phantom.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/**
 * Wires the era-appropriate Fabric HUD and world-render events to the shared client hooks.
 * Minecraft 26.x replaced {@code HudRenderCallback} with {@link HudElementRegistry} (passing a
 * {@code GuiGraphicsExtractor} wrapped into the era {@link GuiGraphics} shim). Fabric 1.21.9+
 * removed {@code WorldRenderEvents}, so Render3D hooks stay unwired on Fabric for this era.
 */
final class FabricRenderHook {
    private FabricRenderHook() {}

    static void register(PhantomClient.ClientHooks hooks) {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(PhantomClient.MOD_ID, "hud"),
                (graphics, deltaTracker) -> hooks.onRenderGui(GuiGraphics.wrap(graphics), deltaTracker));
    }
}

package com.phantom.client;

import com.phantom.client.config.ConfigManager;
import com.phantom.client.event.events.Render3DEvent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class FabricClient implements ClientModInitializer {
    public static final PhantomClient.ClientHooks HOOKS = new PhantomClient.ClientHooks();

    @Override
    public void onInitializeClient() {
        PhantomClient.initialize(new ConfigManager(FabricLoader.getInstance().getGameDir(), "phantom-fabric"));
        ClientTickEvents.START_CLIENT_TICK.register(client -> HOOKS.onClientTick());
        ClientTickEvents.END_CLIENT_TICK.register(client -> HOOKS.onClientTickPost());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HOOKS.onLogout());
        HudRenderCallback.EVENT.register(HOOKS::onRenderGui);
        WorldRenderEvents.END.register(context -> HOOKS.onRenderLevel(new Render3DEvent(
                context.worldRenderer(), context.matrixStack(), context.positionMatrix(),
                context.projectionMatrix(), context.tickCounter(), context.camera(), "AFTER_LEVEL")));
    }
}

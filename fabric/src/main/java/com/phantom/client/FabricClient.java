package com.phantom.client;

import com.phantom.client.config.ConfigManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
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
        // The world-render events changed shape per Minecraft version; FabricRenderHook has one
        // era per build (src/era/<era>/fabric/java).
        FabricRenderHook.register(HOOKS);
    }
}

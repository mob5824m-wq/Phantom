package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;

/** Replaces the local player's name in nameplates and, optionally, in chat. */
public final class NameProtect extends Module {
    private final ModeSetting replacement = mode("Replacement", "Phantom",
            new String[]{"Phantom", "Player", "Redacted", "Hidden"},
            "Text shown in place of the local player's name.");
    private final BooleanSetting chat = bool("Protect Chat", true,
            "Also replace the name in received chat messages.");

    public NameProtect() {
        super("NameProtect", "Hides the local player's name.", Category.PLAYER);
        listen(RenderNameTagEvent.class, this::onNameTag);
        listen(ClientChatReceivedEvent.class, this::onChat);
    }

    private void onNameTag(RenderNameTagEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        if ("Hidden".equals(replacement.getValue())) {
            event.setCanRender(TriState.FALSE);
            return;
        }
        event.setContent(Component.literal(replacement.getValue()));
    }

    private void onChat(ClientChatReceivedEvent event) {
        if (!chat.getValue() || !Mc.inGame()) return;
        String name = Mc.player().getGameProfile().getName();
        String text = event.getMessage().getString();
        if (!text.contains(name)) return;
        String value = "Hidden".equals(replacement.getValue()) ? "" : replacement.getValue();
        event.setMessage(Component.literal(text.replace(name, value)));
    }
}

package com.phantom.client.module.modules.player;

import com.phantom.client.event.events.ChatDisplayEvent;
import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.chat.Component;

/** Replaces the local player's name in nameplates and, optionally, in chat. */
public final class NameProtect extends Module {
    private final ModeSetting replacement = mode("Replacement", "Phantom",
            new String[]{"Phantom", "Player", "Redacted", "Hidden"},
            "Text shown in place of the local player's name.");
    private final BooleanSetting chat = bool("Protect Chat", true,
            "Also replace the name in received chat messages.");

    public NameProtect() {
        super("NameProtect", "Hides the local player's name.", Category.PLAYER);
        listen(NameTagEvent.class, this::onNameTag);
        listen(ChatDisplayEvent.class, this::onChat);
    }

    private void onNameTag(NameTagEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        if ("Hidden".equals(replacement.getValue())) {
            event.setVisibility(NameTagEvent.Visibility.HIDE);
            return;
        }
        event.setContent(Component.literal(replacement.getValue()));
    }

    private void onChat(ChatDisplayEvent event) {
        if (!chat.getValue() || !Mc.inGame()) return;
        String name = Mc.player().getGameProfile().getName();
        String text = event.getMessage().getString();
        if (!text.contains(name)) return;
        String value = "Hidden".equals(replacement.getValue()) ? "" : replacement.getValue();
        event.setMessage(Component.literal(text.replace(name, value)));
    }
}

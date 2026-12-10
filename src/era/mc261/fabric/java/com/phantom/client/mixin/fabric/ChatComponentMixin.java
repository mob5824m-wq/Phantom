package com.phantom.client.mixin.fabric;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.ChatDisplayEvent;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 26.x variant: {@code ChatComponent.addMessage} gained a {@code GuiMessageSource} parameter. */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, require = 0)
    private Component phantom$displayMessage(Component message) {
        ChatDisplayEvent event = new ChatDisplayEvent(message);
        PhantomClient.EVENTS.post(event);
        return event.getMessage();
    }
}

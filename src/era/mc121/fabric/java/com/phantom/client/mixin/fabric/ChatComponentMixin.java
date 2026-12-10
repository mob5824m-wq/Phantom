package com.phantom.client.mixin.fabric;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.ChatDisplayEvent;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
    // Change only the rendered component; leave the message signature and tag intact.
    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true)
    private Component phantom$displayMessage(Component message) {
        ChatDisplayEvent event = new ChatDisplayEvent(message);
        PhantomClient.EVENTS.post(event);
        return event.getMessage();
    }
}

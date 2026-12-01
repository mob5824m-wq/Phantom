package com.phantom.client.event.events;

import net.minecraft.network.chat.Component;

public final class ChatDisplayEvent {
    private Component message;
    public ChatDisplayEvent(Component message) { this.message = message; }
    public Component getMessage() { return message; }
    public void setMessage(Component message) { this.message = message; }
}

package com.phantom.client.event.events;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

public final class NameTagEvent {
    public enum Visibility { DEFAULT, SHOW, HIDE }

    private final Entity entity;
    private final Component original;
    private Component content;
    private Visibility visibility = Visibility.DEFAULT;

    public NameTagEvent(Entity entity, Component content) {
        this.entity = entity;
        this.original = content;
        this.content = content;
    }

    public Entity getEntity() { return entity; }
    public Component getOriginalContent() { return original; }
    public Component getContent() { return content; }
    public void setContent(Component content) { this.content = content; }
    public Visibility visibility() { return visibility; }
    public void setVisibility(Visibility visibility) { this.visibility = visibility; }
}

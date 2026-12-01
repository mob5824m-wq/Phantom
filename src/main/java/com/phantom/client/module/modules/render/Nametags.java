package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.NameTagEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

/** Rewrites the vanilla name tag text with distance, health and custom colour. */
public final class Nametags extends Module {
    private final BooleanSetting players = bool("Players", true, "Modify player name tags");
    private final BooleanSetting mobs = bool("Mobs", true, "Modify mob name tags");
    private final BooleanSetting distance = bool("Distance", true, "Append distance in blocks");
    private final BooleanSetting health = bool("Health", true, "Append health for living entities");
    private final BooleanSetting hideInvisible = bool("Hide Invisible", false, "Suppress name tags of invisible entities");
    private final NumberSetting maxDistance = number("Max Distance", 96.0, 10.0, 256.0, 1.0, "Hide tags beyond this distance");
    private final ColorSetting color = color("Tag Color", 0xFFF2F2F2, "Name tag text colour");
    private final ColorSetting hostileColor = color("Hostile Color", 0xFFFF8080, "Hostile mob name colour");

    public Nametags() {
        super("Nametags", "Customises entity name tags", Category.RENDER);
        listen(NameTagEvent.class, this::onNameTag);
    }

    private void onNameTag(NameTagEvent event) {
        if (event == null) return;
        Entity entity = event.getEntity();
        if (entity == null || Mc.player() == null) {
            event.setVisibility(NameTagEvent.Visibility.DEFAULT);
            return;
        }
        boolean isPlayer = entity instanceof Player;
        if ((isPlayer && !players.getValue()) || (!isPlayer && !mobs.getValue())) {
            event.setVisibility(NameTagEvent.Visibility.DEFAULT);
            return;
        }
        double dist = Mc.player().distanceTo(entity);
        if (dist > maxDistance.getValue()) {
            event.setVisibility(NameTagEvent.Visibility.HIDE);
            return;
        }
        if (hideInvisible.getValue() && entity.isInvisibleTo(Mc.player())) {
            event.setVisibility(NameTagEvent.Visibility.HIDE);
            return;
        }

        String name = event.getOriginalContent() != null ? event.getOriginalContent().getString() : entity.getName().getString();
        StringBuilder text = new StringBuilder(name);
        if (distance.getValue()) text.append(" \u00a77[").append((int) dist).append("m]");
        if (health.getValue() && entity instanceof LivingEntity living && living.isAlive()) {
            text.append(" \u00a77").append(Math.max(0, (int) living.getHealth())).append("HP");
        }
        int rgb = !isPlayer && entity instanceof Monster ? hostileColor.getValue() : color.getValue();
        event.setContent(Component.literal(text.toString()).withStyle(Style.EMPTY.withColor(rgb)));
        event.setVisibility(NameTagEvent.Visibility.SHOW);
    }
}

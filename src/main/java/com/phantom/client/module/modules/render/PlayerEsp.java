package com.phantom.client.module.modules.render;

import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.util.Mc;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Player-only ESP; reuses the projection and validity logic from {@link Esp}. */
public final class PlayerEsp extends Esp {
    private final BooleanSetting showSelfPlayer = bool("Include Self", false, "Also outline your own player model");
    private final BooleanSetting sprintingOnly = bool("Sprinting Only", false, "Only outline sprinting players");
    private final ColorSetting outline = color("Outline", 0xFF50D8FF, "Player outline colour");

    public PlayerEsp() {
        super("Player ESP", "Highlights other players through walls");
        // Drop the inherited toggles/colours that the player-only accept() ignores,
        // so the GUI never shows controls that do nothing.
        removeSetting("Players");
        removeSetting("Mobs");
        removeSetting("Items");
        removeSetting("Self");
        removeSetting("Player Color");
        removeSetting("Mob Color");
        removeSetting("Item Color");
    }

    @Override
    protected boolean accept(Entity entity) {
        if (!(entity instanceof Player player) || !Esp.shouldRender(entity)) return false;
        if (player == Mc.player() && !showSelfPlayer.getValue()) return false;
        return !sprintingOnly.getValue() || player.isSprinting();
    }

    @Override
    protected int colorFor(Entity entity) { return outline.getValue(); }
}

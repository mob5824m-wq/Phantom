package com.phantom.client.module.modules.render;

import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;

/** Highlights hostile/passive mobs with configurable filtering. */
public final class MobEsp extends Esp {
    private final BooleanSetting hostile = bool("Hostile", true, "Include hostile monsters");
    private final BooleanSetting passive = bool("Passive", true, "Include animals and other passive mobs");
    private final ColorSetting mobOutline = color("Mob Outline", 0xFFFF7A5C, "Mob outline colour");
    private final ColorSetting animalOutline = color("Passive Outline", 0xFF79E38B, "Passive mob outline colour");

    public MobEsp() {
        super("Mob ESP", "Outlines nearby mobs through walls");
        // Drop the inherited toggles/colours that the mob-only accept() ignores.
        removeSetting("Players");
        removeSetting("Mobs");
        removeSetting("Items");
        removeSetting("Self");
        removeSetting("Player Color");
        removeSetting("Item Color");
    }

    @Override
    protected boolean accept(Entity entity) {
        if (!(entity instanceof Mob) || !Esp.shouldRender(entity)) return false;
        if (entity instanceof Monster) return hostile.getValue();
        if (entity instanceof Animal) return passive.getValue();
        return hostile.getValue() || passive.getValue();
    }

    @Override
    protected int colorFor(Entity entity) {
        return entity instanceof Monster ? mobOutline.getValue() : animalOutline.getValue();
    }
}

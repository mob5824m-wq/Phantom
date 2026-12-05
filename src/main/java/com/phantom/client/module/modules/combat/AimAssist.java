package com.phantom.client.module.modules.combat;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Targeting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

/** Smoothly rotates the view towards the closest valid entity. */
public final class AimAssist extends Module {
    private final NumberSetting range;
    private final NumberSetting fov;
    private final NumberSetting speed;
    private final BooleanSetting players;
    private final BooleanSetting mobs;
    private final BooleanSetting animals;
    private final BooleanSetting throughWalls;
    private final ModeSetting activation;

    public AimAssist() {
        super("AimAssist", "Smoothly aims at nearby entities", Category.COMBAT);
        range = number("Range", 4.5, 1.0, 8.0, 0.1, "Aim distance in blocks");
        fov = number("FOV", 90.0, 20.0, 360.0, 5.0, "Maximum angle from the crosshair");
        speed = number("Speed", 12.0, 1.0, 90.0, 1.0, "Degrees to rotate per tick");
        players = bool("Players", true, "Aim at players");
        mobs = bool("Mobs", true, "Aim at hostile and neutral mobs");
        animals = bool("Animals", false, "Aim at passive animals");
        throughWalls = bool("ThroughWalls", false, "Ignore line of sight checks");
        activation = mode("Activation", "Hold", new String[]{"Hold", "Always"}, "Aim while attacking or always");
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        ClientLevel level = Mc.level();
        if (player == null || level == null) return;
        if ("Hold".equals(activation.getValue()) && !Mc.mc().options.keyAttack.isDown()) return;

        Entity target = findTarget(player, level);
        if (target == null) return;
        float[] rotations = Mc.rotationsTo(target);
        Mc.smoothRotate(rotations[0], rotations[1], speed.getValue().floatValue());
    }

    private Entity findTarget(LocalPlayer player, ClientLevel level) {
        // Shared combat targeting: true-distance check, FOV cone and optional line of sight.
        return Targeting.findTarget(player, level, range.getValue(), fov.getValue().floatValue(),
                players.getValue(), mobs.getValue(), animals.getValue(), throughWalls.getValue(), null);
    }
}

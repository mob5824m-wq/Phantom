package com.phantom.client.module.modules.combat;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;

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
        double radius = range.getValue();
        AABB area = new AABB(player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);
        List<Entity> candidates = level.getEntities(player, area, this::isValidType);
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        float limit = fov.getValue().floatValue() / 2.0F;
        for (Entity entity : candidates) {
            float angle = Math.abs(Mc.angleDelta(player.getYRot(), Mc.rotationsTo(entity)[0]));
            if (limit < 180.0F && angle > limit) continue;
            if (!throughWalls.getValue() && !player.hasLineOfSight(entity)) continue;
            double distance = Mc.distanceTo(entity);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }

    private boolean isValidType(Entity entity) {
        if (entity == null || entity == Mc.player() || !entity.isAlive()) return false;
        if (!(entity instanceof LivingEntity living) || living.isDeadOrDying()) return false;
        if (entity instanceof Player) return players.getValue();
        if (entity instanceof Animal) return animals.getValue();
        if (entity instanceof Monster || entity instanceof Mob) return mobs.getValue();
        return false;
    }
}

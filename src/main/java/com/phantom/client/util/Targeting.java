package com.phantom.client.util;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Shared entity-targeting used by combat modules such as KillAura and AimAssist. */
public final class Targeting {
    private Targeting() {}

    /** Returns the priority score for a candidate; the lowest score wins. */
    public interface Scorer {
        double score(Entity entity, double distance, float angle);
    }

    /** Type filter shared by combat modules. */
    public static boolean isValidType(Entity entity, boolean players, boolean mobs, boolean animals) {
        if (entity == null || entity == Mc.player() || !entity.isAlive()) return false;
        if (!(entity instanceof LivingEntity living) || living.isDeadOrDying()) return false;
        if (entity instanceof Player) return players;
        if (entity instanceof Animal) return animals;
        if (entity instanceof Monster || entity instanceof Mob) return mobs;
        return false;
    }

    /** Filter for ray scans: a living entity that can still be attacked. */
    public static boolean isLivingTarget(Entity entity) {
        return entity instanceof LivingEntity living && living.isAlive() && !living.isDeadOrDying();
    }

    /**
     * Closest entity whose hitbox intersects the crosshair ray within {@code reach}.
     * {@code Entity.pick} only clips blocks in 1.21.1, so the ray/AABB intersection is
     * done here; {@code throughWalls} skips the line-of-sight test.
     */
    public static Entity crosshairTarget(LocalPlayer player, double reach, boolean throughWalls,
                                         Predicate<Entity> filter) {
        if (player == null || Mc.level() == null) return null;
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(reach));
        AABB area = new AABB(eye.x - reach, eye.y - reach, eye.z - reach,
                eye.x + reach, eye.y + reach, eye.z + reach);
        Entity best = null;
        double bestDistance = reach;
        for (Entity entity : Mc.level().getEntities(player, area, filter)) {
            Optional<Vec3> hit = entity.getBoundingBox().clip(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.distanceTo(hit.get());
            if (distance >= bestDistance) continue;
            if (!throughWalls && !player.hasLineOfSight(entity)) continue;
            bestDistance = distance;
            best = entity;
        }
        return best;
    }

    /**
     * Finds the best entity around {@code player}.
     *
     * <p>Candidates are collected from a broadphase cube of half-extent {@code range} but are
     * then rejected when their true distance exceeds {@code range}, so corner entities cannot
     * slip through. {@code fov} is a cone in degrees (360 disables the angle check) and
     * {@code throughWalls} skips the line-of-sight test. {@code scorer} may be null for plain
     * nearest-target selection.</p>
     */
    public static Entity findTarget(LocalPlayer player, ClientLevel level, double range, float fov,
                                    boolean players, boolean mobs, boolean animals, boolean throughWalls,
                                    Scorer scorer) {
        if (player == null || level == null || player.isDeadOrDying() || player.isSpectator()) return null;
        AABB area = new AABB(player.getX() - range, player.getY() - range, player.getZ() - range,
                player.getX() + range, player.getY() + range, player.getZ() + range);
        List<Entity> candidates = level.getEntities(player, area, e -> isValidType(e, players, mobs, animals));
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        float limit = fov / 2.0F;
        for (Entity entity : candidates) {
            float angle = Math.abs(Mc.angleDelta(player.getYRot(), Mc.rotationsTo(entity)[0]));
            if (limit < 180.0F && angle > limit) continue;
            if (!throughWalls && !player.hasLineOfSight(entity)) continue;
            double distance = Mc.distanceTo(entity);
            if (distance > range) continue;
            double score = scorer != null ? scorer.score(entity, distance, angle) : distance;
            if (score < bestScore) {
                bestScore = score;
                best = entity;
            }
        }
        return best;
    }
}

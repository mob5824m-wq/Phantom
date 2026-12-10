package com.phantom.client.module.modules.combat;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Attacks nearby end crystals and optionally places new ones beside a target. */
public final class CrystalAura extends Module {
    private final NumberSetting range;
    private final NumberSetting attacksPerSecond;
    private final NumberSetting placeDelay;
    private final NumberSetting minDamage;
    private final ModeSetting mode;
    private final TickTimer attackTimer = new TickTimer();
    private final TickTimer placeTimer = new TickTimer();

    public CrystalAura() {
        super("CrystalAura", "Attacks and places end crystals", Category.COMBAT);
        range = number("Range", 6.0, 2.0, 8.0, 0.1, "Maximum crystal and target distance");
        attacksPerSecond = number("APS", 8.0, 1.0, 20.0, 1.0, "Crystal attacks per second");
        placeDelay = number("PlaceDelay", 500.0, 100.0, 2000.0, 50.0, "Milliseconds between placements");
        minDamage = number("MinDamage", 2.0, 0.0, 20.0, 0.5, "Minimum target health required to place");
        mode = mode("Mode", "Both", new String[]{"Attack", "Place", "Both"}, "Attack, place, or both");
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null || Mc.gameMode() == null) return;

        boolean canAttack = mode.getValue().equals("Attack") || mode.getValue().equals("Both");
        boolean canPlace = mode.getValue().equals("Place") || mode.getValue().equals("Both");
        Entity crystal = canAttack ? findCrystal(player, range.getValue()) : null;
        if (crystal != null) {
            float[] rotations = Mc.rotationsTo(crystal);
            Mc.smoothRotate(rotations[0], rotations[1], 45.0F);
            if (!attackTimer.tryUse((long) (1000.0 / Math.max(1.0, attacksPerSecond.getValue())))) return;
            AttackEvent event = new AttackEvent(crystal);
            PhantomClient.EVENTS.post(event);
            if (event.isCancelled()) return;
            Criticals.beforeAttack();
            Mc.gameMode().attack(player, crystal);
            Mc.swingHand(player, InteractionHand.MAIN_HAND);
            return;
        }

        if (!canPlace) return;
        if (!placeTimer.tryUse(placeDelay.getValue().longValue())) return;
        placeCrystal(player, range.getValue());
    }

    private Entity findCrystal(LocalPlayer player, double radius) {
        AABB area = new AABB(player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : Mc.level().getEntities(player, area, e -> e instanceof EndCrystal && e.isAlive())) {
            if (!player.hasLineOfSight(entity)) continue;
            double distance = Mc.distanceTo(entity);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }

    private void placeCrystal(LocalPlayer player, double radius) {
        Entity target = null;
        double bestDistance = Double.MAX_VALUE;
        AABB area = new AABB(player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);
        for (Entity entity : Mc.level().getEntities(player, area, e ->
                e instanceof Player other && other.isAlive() && !other.isDeadOrDying())) {
            double distance = Mc.distanceTo(entity);
            if (distance < bestDistance) {
                bestDistance = distance;
                target = entity;
            }
        }
        if (target == null) return;
        if (target instanceof LivingEntity living
                && living.getHealth() < minDamage.getValue().floatValue()) return;

        BlockPos feet = target.blockPosition();
        BlockPos support = feet.below();
        BlockState supportState = Mc.level().getBlockState(support);
        BlockState feetState = Mc.level().getBlockState(feet);
        if (supportState.isAir() || !feetState.canBeReplaced() || !player.hasLineOfSight(target)) return;

        int slot = Mc.findSlot(Items.END_CRYSTAL);
        if (slot < 0 || slot > 8) return;
        if (Mc.selectedSlot(player) != slot) Mc.swapSlot(slot);
        if (Mc.heldItem().getItem() != Items.END_CRYSTAL) return;

        Vec3 aim = new Vec3(feet.getX() + 0.5, feet.getY() + 1.0, feet.getZ() + 0.5);
        float[] rotations = Mc.rotations(player.getEyePosition(1.0F), aim);
        Mc.smoothRotate(rotations[0], rotations[1], 45.0F);

        Vec3 hitLocation = new Vec3(support.getX() + 0.5, support.getY() + 1.0, support.getZ() + 0.5);
        BlockHitResult hit = new BlockHitResult(hitLocation, Direction.UP, support, false);
        Mc.gameMode().useItemOn(player, InteractionHand.MAIN_HAND, hit);
    }
}

package com.phantom.client.module.modules.combat;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Focuses blocking players with an axe and combines attacks with offhand use. */
public final class ShieldBreaker extends Module {
    private final NumberSetting range;
    private final NumberSetting attacksPerSecond;
    private final BooleanSetting axeOnly;
    private final TickTimer attackTimer = new TickTimer();
    private final TickTimer useTimer = new TickTimer();

    public ShieldBreaker() {
        super("ShieldBreaker", "Breaks shields by attacking blocking players", Category.COMBAT);
        range = number("Range", 4.0, 2.0, 6.0, 0.1, "Maximum distance to a blocking player");
        attacksPerSecond = number("APS", 8.0, 1.0, 20.0, 1.0, "Attacks per second");
        axeOnly = bool("AxeOnly", true, "Only attack while holding an axe");
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null || Mc.gameMode() == null) return;
        Entity target = findBlockingPlayer(player, range.getValue());
        if (target == null) return;

        int axeSlot = findAxe(player);
        if (axeSlot < 0 && axeOnly.getValue()) return;
        if (axeSlot >= 0 && player.getInventory().selected != axeSlot) Mc.swapSlot(axeSlot);

        float[] rotations = Mc.rotationsTo(target);
        Mc.smoothRotate(rotations[0], rotations[1], 45.0F);

        if (attackTimer.tryUse((long) (1000.0 / Math.max(1.0, attacksPerSecond.getValue())))
                && player.getAttackStrengthScale(1.0F) >= 1.0F) {
            AttackEvent event = new AttackEvent(target);
            PhantomClient.EVENTS.post(event);
            if (!event.isCancelled()) {
                Criticals.beforeAttack();
                Mc.gameMode().attack(player, target);
                player.swing(InteractionHand.MAIN_HAND);
            }
        }
        // Using the offhand item resets the target's shield state after the axe hit.
        if (useTimer.tryUse(500L)) Mc.gameMode().useItem(player, InteractionHand.OFF_HAND);
    }

    private Entity findBlockingPlayer(LocalPlayer player, double radius) {
        AABB area = new AABB(player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : Mc.level().getEntities(player, area, e ->
                e instanceof Player other && other.isBlocking() && other.isAlive() && !other.isDeadOrDying())) {
            if (!player.hasLineOfSight(entity)) continue;
            double distance = Mc.distanceTo(entity);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }

    private static int findAxe(LocalPlayer player) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof AxeItem) return i;
        }
        return -1;
    }
}

package com.phantom.client.module.modules.combat;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Targeting;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

/** Attacks whatever is currently underneath the crosshair. */
public final class TriggerBot extends Module {
    private final NumberSetting range;
    private final NumberSetting delay;
    private final BooleanSetting players;
    private final BooleanSetting mobs;
    private final BooleanSetting throughWalls;
    private final BooleanSetting swing;
    private final TickTimer timer = new TickTimer();

    public TriggerBot() {
        super("TriggerBot", "Attacks the entity under your crosshair", Category.COMBAT);
        range = number("Range", 4.5, 2.0, 6.0, 0.1, "Maximum attack reach");
        delay = number("Delay", 100.0, 0.0, 1000.0, 10.0, "Delay between attacks in milliseconds");
        players = bool("Players", true, "Attack players");
        mobs = bool("Mobs", true, "Attack hostile mobs");
        throughWalls = bool("ThroughWalls", false, "Ignore line of sight checks");
        swing = bool("Swing", true, "Swing the main hand");
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null || Mc.gameMode() == null) return;
        if (!timer.elapsed(delay.getValue().longValue())) return;

        // Entity.pick(...) only clips blocks in 1.21.1, so a ray/AABB intersection
        // is used here to find the entity under the crosshair instead.
        Entity target = crosshairTarget(player, range.getValue());
        if (target == null || player.getAttackStrengthScale(1.0F) < 1.0F) return;

        AttackEvent event = new AttackEvent(target);
        PhantomClient.EVENTS.post(event);
        if (event.isCancelled()) return;

        timer.reset();
        Criticals.beforeAttack();
        Mc.gameMode().attack(player, target);
        if (swing.getValue()) Mc.swingHand(player, InteractionHand.MAIN_HAND);
    }

    private Entity crosshairTarget(LocalPlayer player, double reach) {
        // Entity.pick(...) only clips blocks in 1.21.1, so Targeting does the
        // ray/AABB intersection to find the entity under the crosshair instead.
        return Targeting.crosshairTarget(player, reach, throughWalls.getValue(), this::isValidType);
    }

    private boolean isValidType(Entity entity) {
        if (entity == null || !entity.isAlive()) return false;
        if (!(entity instanceof LivingEntity living) || living.isDeadOrDying()) return false;
        if (entity instanceof Player) return players.getValue();
        if (entity instanceof Monster) return mobs.getValue();
        return false;
    }
}

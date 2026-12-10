package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.InteractionInputEvent;
import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Targeting;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/** Clicks at a configurable rate, replacing the vanilla click when active. */
public final class AutoClicker extends Module {
    private final NumberSetting cps;
    private final NumberSetting range;
    private final ModeSetting button;
    private final ModeSetting activation;
    private final TickTimer timer = new TickTimer();
    private final Deque<Long> clicks = new ArrayDeque<>();
    private int totalClicks;

    public AutoClicker() {
        super("AutoClicker", "Automatically clicks at a chosen CPS", Category.COMBAT);
        cps = number("CPS", 10.0, 1.0, 20.0, 1.0, "Clicks per second");
        range = number("Range", 4.5, 2.0, 6.0, 0.1, "Reach used to find entities to attack");
        button = mode("Button", "Left", new String[]{"Left", "Right"}, "Which mouse button to automate");
        activation = mode("Activation", "Hold", new String[]{"Hold", "Always"}, "When the clicker is active");
        listen(InteractionInputEvent.class, this::onInteractionKey);
    }

    private void onInteractionKey(InteractionInputEvent event) {
        if (!active() || !Mc.inGame()) return;
        boolean left = "Left".equals(button.getValue());
        if ((left && event.isAttack()) || (!left && event.isUseItem())) {
            event.setCancelled(true);
        }
    }

    /** True when the clicker owns the input: enabled and, in Hold mode, the key is down. */
    private boolean active() {
        if (!isEnabled()) return false;
        if (!"Hold".equals(activation.getValue())) return true;
        boolean left = "Left".equals(button.getValue());
        return left ? Mc.mc().options.keyAttack.isDown() : Mc.mc().options.keyUse.isDown();
    }

    /** Clicks recorded within the last second, for CPS displays. */
    public synchronized int getCps() {
        long cutoff = System.currentTimeMillis() - 1000L;
        while (!clicks.isEmpty() && clicks.peekFirst() < cutoff) clicks.pollFirst();
        return clicks.size();
    }

    public synchronized int getTotalClicks() { return totalClicks; }

    private synchronized void registerClick() {
        long now = System.currentTimeMillis();
        totalClicks++;
        clicks.addLast(now);
        while (!clicks.isEmpty() && clicks.peekFirst() < now - 5000L) clicks.pollFirst();
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null || Mc.gameMode() == null) return;
        if (!active()) return;
        if (!timer.tryUse((long) (1000.0 / Math.max(1.0, cps.getValue())))) return;

        boolean left = "Left".equals(button.getValue());
        if (left) {
            Entity target = Targeting.crosshairTarget(player, range.getValue(), false, Targeting::isLivingTarget);
            if (target != null) {
                AttackEvent event = new AttackEvent(target);
                PhantomClient.EVENTS.post(event);
                if (!event.isCancelled()) {
                    Criticals.beforeAttack();
                    Mc.gameMode().attack(player, target);
                }
            }
            Mc.swingHand(player, InteractionHand.MAIN_HAND);
        } else {
            Mc.gameMode().useItem(player, InteractionHand.MAIN_HAND);
        }
        registerClick();
    }
}

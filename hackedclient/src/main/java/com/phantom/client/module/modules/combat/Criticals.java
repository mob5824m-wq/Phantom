package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import java.util.Random;

/** Sends a brief off-ground state around attacks so the vanilla crit check passes. */
public final class Criticals extends Module {
    private static Criticals instance;

    private final ModeSetting mode;
    private final NumberSetting chance;
    private final Random random = new Random();
    private long lastPacket;

    public Criticals() {
        super("Criticals", "Attempts critical hits on every attack", Category.COMBAT);
        mode = mode("Mode", "Packet", new String[]{"Packet", "None"}, "Critical hit method");
        chance = number("Chance", 100.0, 0.0, 100.0, 1.0, "Chance of attempting a critical hit");
        instance = this;
        listen(AttackEvent.class, event -> beforeAttack());
    }

    /**
     * Called by module-driven attacks just before the attack packet is sent.
     * A short guard prevents duplicate packet pairs when the attack event is
     * also observed through the mixin hook.
     */
    public static void beforeAttack() {
        Criticals self = instance;
        if (self == null || !self.isEnabled() || !Mc.inGame()) return;
        if (!"Packet".equals(self.mode.getValue())) return;
        long now = System.currentTimeMillis();
        if (now - self.lastPacket < 50L) return;
        double chanceValue = self.chance.getValue();
        if (chanceValue < 100.0 && self.random.nextDouble() * 100.0 >= chanceValue) return;
        self.lastPacket = now;
        Mc.send(new ServerboundMovePlayerPacket.StatusOnly(false));
        Mc.send(new ServerboundMovePlayerPacket.StatusOnly(true));
    }
}

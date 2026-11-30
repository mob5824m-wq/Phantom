package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionHand;

/** Performs subtle, periodic rotation, swing and input actions to stay active. */
public final class AntiAFK extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 3000, 500, 30000,
            "Milliseconds between actions.");
    private final BooleanSetting swing = bool("Swing", true, "Swing the main hand occasionally.");
    private final BooleanSetting walk = bool("Walk", true, "Send a tiny movement input pulse.");

    private final TickTimer timer = new TickTimer();
    private int step;

    public AntiAFK() {
        super("AntiAFK", "Prevents being kicked for idling.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || !timer.tryUse(delay.getValue().longValue())) return;
        LocalPlayer player = Mc.player();
        step = (step + 1) % 4;
        float offset = step % 2 == 0 ? 3.0F : -3.0F;
        Mc.smoothRotate(player.getYRot() + offset, player.getXRot() + (step < 2 ? 1.0F : -1.0F), 4.0F);
        if (swing.getValue() && step % 2 == 0) player.swing(InteractionHand.MAIN_HAND);
        if (walk.getValue()) {
            float impulse = step % 2 == 0 ? 0.02F : -0.02F;
            Mc.send(new ServerboundPlayerInputPacket(0.0F, impulse, false, false));
            Mc.send(new ServerboundPlayerInputPacket(0.0F, 0.0F, false, false));
        }
    }

    @Override
    protected void onDisable() {
        step = 0;
    }
}

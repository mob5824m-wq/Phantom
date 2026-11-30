package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.TickRateManager;

/**
 * 1.21.1 has no public setter on {@code DeltaTracker.Timer}, but
 * {@code ClientLevel.tickRateManager().setTickRate()} is a verified public API and
 * feeds {@code Minecraft.getTickTargetMillis}. This changes client prediction only;
 * server ticking state packets can override it and the server is never modified.
 */
public class Timer extends Module {
    private final NumberSetting ticksPerSecond = number("TPS", 20.0, 1.0, 60.0, 1.0,
            "Client-side tick rate used for prediction.");

    private ClientLevel trackedLevel;
    private float originalRate = 20.0F;
    private boolean applied;

    public Timer() {
        super("Timer", "Changes the client prediction tick rate.", Category.MOVEMENT);
    }

    @Override
    protected void onEnable() {
        apply();
    }

    @Override
    public void onTick() {
        if (!applied) apply();
        else if (Mc.level() != trackedLevel) {
            restore();
            apply();
        }
    }

    private void apply() {
        if (!Mc.inGame()) return;
        ClientLevel level = Mc.level();
        TickRateManager manager = level.tickRateManager();
        if (!manager.runsNormally()) return;
        trackedLevel = level;
        originalRate = manager.tickrate();
        manager.setTickRate(ticksPerSecond.getValue().floatValue());
        applied = true;
    }

    private void restore() {
        if (!applied || trackedLevel == null) return;
        TickRateManager manager = trackedLevel.tickRateManager();
        if (manager.runsNormally()) manager.setTickRate(originalRate);
        applied = false;
        trackedLevel = null;
    }

    @Override
    protected void onDisable() {
        restore();
    }
}

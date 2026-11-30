package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.MotionEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;

/** Modifies the knockback velocity sent by the server. */
public final class Velocity extends Module {
    private final ModeSetting mode;
    private final NumberSetting horizontal;
    private final NumberSetting vertical;

    public Velocity() {
        super("Velocity", "Reduces or cancels knockback", Category.COMBAT);
        mode = mode("Mode", "Reduce", new String[]{"Cancel", "Reduce", "Custom"}, "Velocity handling mode");
        horizontal = number("Horizontal", 60.0, 0.0, 100.0, 1.0, "Horizontal knockback percentage");
        vertical = number("Vertical", 60.0, 0.0, 100.0, 1.0, "Vertical knockback percentage");
        listen(MotionEvent.class, this::onMotion);
    }

    private void onMotion(MotionEvent event) {
        if (!Mc.inGame() || event == null) return;
        switch (mode.getValue()) {
            case "Cancel" -> event.setCancelled(true);
            case "Custom" -> {
                event.setHorizontalFactor(horizontal.getValue() / 100.0);
                event.setVerticalFactor(vertical.getValue() / 100.0);
            }
            default -> {
                event.setHorizontalFactor(0.5);
                event.setVerticalFactor(0.5);
            }
        }
    }
}

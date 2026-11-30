package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.event.events.MotionEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;

/** Reduces knockback only while fighting or shielding, so movement stays natural. */
public final class AntiKnockback extends Module {
    private final NumberSetting factor;
    private final NumberSetting window;
    private final BooleanSetting onlyWhileFighting;
    private long lastAttack;

    public AntiKnockback() {
        super("AntiKnockback", "Reduces knockback during combat", Category.COMBAT);
        factor = number("Factor", 40.0, 0.0, 100.0, 1.0, "Percentage of knockback kept");
        window = number("Window", 800.0, 100.0, 5000.0, 50.0, "Milliseconds after an attack that count as fighting");
        onlyWhileFighting = bool("OnlyWhileFighting", true, "Only react when attacking or blocking");
        listen(AttackEvent.class, event -> lastAttack = System.currentTimeMillis());
        listen(MotionEvent.class, this::onMotion);
    }

    private void onMotion(MotionEvent event) {
        if (!Mc.inGame() || event == null) return;
        if (onlyWhileFighting.getValue()) {
            boolean attacking = System.currentTimeMillis() - lastAttack <= window.getValue().longValue();
            boolean blocking = Mc.player() != null && Mc.player().isBlocking();
            if (!attacking && !blocking) return;
        }
        double keep = factor.getValue() / 100.0;
        event.setHorizontalFactor(keep);
        event.setVerticalFactor(keep);
    }
}

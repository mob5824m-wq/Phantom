package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;

/**
 * Vanilla multiplies impulses by 0.2 <em>after</em> this event while an item is
 * in use, so restoring 5x here yields normal movement without touching server packets.
 */
public final class NoSlow extends Module {
    private final BooleanSetting includeSneak = bool("Include Sneak", false,
            "Also ignore the sneak speed reduction.");

    public NoSlow() {
        super("NoSlow", "Maintains movement speed while using items or shielding.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput, 50);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        PlayerInput input = event.getInput();
        if (input == null) return;
        if (player.isUsingItem() || player.isBlocking()) {
            input.setForwardImpulse(clamp(input.forwardImpulse() * 5.0F));
            input.setLeftImpulse(clamp(input.leftImpulse() * 5.0F));
        }
        if (includeSneak.getValue() && input.shiftKeyDown() && !player.getAbilities().flying) {
            input.setForwardImpulse(clamp(input.forwardImpulse() * 2.5F));
            input.setLeftImpulse(clamp(input.leftImpulse() * 2.5F));
        }
    }

    private static float clamp(float value) {
        return Math.max(-1.0F, Math.min(1.0F, value));
    }
}

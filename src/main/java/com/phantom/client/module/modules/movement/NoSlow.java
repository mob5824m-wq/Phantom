package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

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
        Input input = event.getInput();
        if (player.isUsingItem() || player.isBlocking()) {
            input.forwardImpulse = clamp(input.forwardImpulse * 5.0F);
            input.leftImpulse = clamp(input.leftImpulse * 5.0F);
        }
        if (includeSneak.getValue() && input.shiftKeyDown && !player.getAbilities().flying) {
            input.forwardImpulse = clamp(input.forwardImpulse * 2.5F);
            input.leftImpulse = clamp(input.leftImpulse * 2.5F);
        }
    }

    private static float clamp(float value) {
        return Math.max(-1.0F, Math.min(1.0F, value));
    }
}

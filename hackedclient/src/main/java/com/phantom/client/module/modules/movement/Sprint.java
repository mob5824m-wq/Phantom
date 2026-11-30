package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** Continuously marks the local player as sprinting while movement keys are held. */
public final class Sprint extends Module {
    private final BooleanSetting requireForward = bool("Require Forward", true,
            "Only sprint when the forward key is held.");

    public Sprint() {
        super("Sprint", "Forces sprinting whenever the player is moving.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        Input input = event.getInput();
        boolean moving = input.hasForwardImpulse() || Math.abs(input.leftImpulse) > 1.0E-5F;
        boolean eligible = requireForward.getValue() ? input.hasForwardImpulse() : moving;
        if (eligible) player.setSprinting(true);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        Input input = player.input;
        if (input != null && (input.hasForwardImpulse() || Math.abs(input.leftImpulse) > 1.0E-5F)) {
            player.setSprinting(true);
        }
    }
}

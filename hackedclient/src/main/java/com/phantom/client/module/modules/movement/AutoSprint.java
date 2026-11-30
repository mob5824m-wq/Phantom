package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** Starts sprinting from a single forward tap, either as a toggle or while held. */
public final class AutoSprint extends Module {
    private final ModeSetting mode = mode("Mode", "Toggle", new String[]{"Toggle", "Hold"},
            "Toggle: one forward tap flips sprint. Hold: sprint while forward is held.");
    private boolean lastForward;

    public AutoSprint() {
        super("AutoSprint", "Sprints after a single forward impulse.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        Input input = event.getInput();
        boolean forward = input.forwardImpulse > 0.8F;
        if ("Hold".equals(mode.getValue())) {
            if (forward) player.setSprinting(true);
        } else if (forward && !lastForward) {
            player.setSprinting(!player.isSprinting());
        }
        lastForward = forward;
    }

    @Override
    protected void onDisable() {
        lastForward = false;
    }
}

package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;

/** Prevents attacking or item use from interrupting sprint. */
public final class KeepSprint extends Module {
    private final BooleanSetting keepOnUse = bool("Keep On Use", true,
            "Keep sprinting while eating, blocking or using an item.");

    private boolean wasSprinting;

    public KeepSprint() {
        super("KeepSprint", "Keeps sprinting while attacking or using items.", Category.MOVEMENT);
        listen(AttackEvent.class, event -> {
            if (!wasSprinting || !Mc.inGame()) return;
            LocalPlayer player = Mc.player();
            player.setSprinting(true);
            Mc.sendGroundState(true);
        });
        listen(MovementInputUpdateEvent.class, this::onMovementInput, 40);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!keepOnUse.getValue() || !Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        if (!player.isUsingItem() && !player.isBlocking()) return;
        PlayerInput input = event.getInput();
        if (input == null) return;
        input.setForwardImpulse(Math.max(-1.0F, Math.min(1.0F, input.forwardImpulse() * 5.0F)));
        input.setLeftImpulse(Math.max(-1.0F, Math.min(1.0F, input.leftImpulse() * 5.0F)));
        if (wasSprinting) player.setSprinting(true);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (player.isSprinting()) wasSprinting = true;
        else {
            PlayerInput input = Mc.inputOf(player);
            if (input == null || (!input.hasForwardImpulse()
                    && Math.abs(input.leftImpulse()) < 1.0E-5F)) wasSprinting = false;
        }
    }

    @Override
    protected void onDisable() {
        wasSprinting = false;
    }
}

package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 1.21.1 exposes step height as the {@code STEP_HEIGHT} attribute rather than
 * {@code setStepHeight}. A transient modifier is used; the auto-jump fallback
 * helps when the server resets attributes.
 */
public final class Step extends Module {
    private static final ResourceLocation MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath("phantom", "step_height");

    private final NumberSetting height = number("Height", 1.0, 0.0, 2.0, 0.1,
            "Extra step height in blocks.");
    private final BooleanSetting autoJump = bool("Auto Jump", true,
            "Jump when horizontally blocked if the attribute is rejected.");

    private double appliedHeight = -1.0;
    private LocalPlayer appliedPlayer;

    public Step() {
        super("Step", "Steps up single-block obstacles.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!autoJump.getValue() || !Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        PlayerInput input = event.getInput();
        if (input == null) return;
        if (player.horizontalCollision && player.onGround()
                && (input.hasForwardImpulse() || Math.abs(input.leftImpulse()) > 1.0E-5F)) {
            input.setJumping(true);
        }
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (appliedPlayer != player) {
            appliedPlayer = player;
            appliedHeight = -1.0;
        }
        if (height.getValue() == appliedHeight) return;
        AttributeInstance attribute = player.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute == null) return;
        attribute.removeModifier(MODIFIER_ID);
        if (height.getValue() > 0.0) {
            attribute.addTransientModifier(new AttributeModifier(MODIFIER_ID, height.getValue(),
                    AttributeModifier.Operation.ADD_VALUE));
        }
        appliedHeight = height.getValue();
    }

    @Override
    protected void onDisable() {
        appliedHeight = -1.0;
        appliedPlayer = null;
        if (!Mc.inGame()) return;
        AttributeInstance attribute = Mc.player().getAttribute(Attributes.STEP_HEIGHT);
        if (attribute != null) attribute.removeModifier(MODIFIER_ID);
    }
}

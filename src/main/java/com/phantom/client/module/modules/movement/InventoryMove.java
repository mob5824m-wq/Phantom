package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import org.lwjgl.glfw.GLFW;

/** Walks while an inventory/container screen is open by reading GLFW keys directly. */
public final class InventoryMove extends Module {
    private final KeybindSetting forward = keybindSetting("Forward", GLFW.GLFW_KEY_W, "Movement key.");
    private final KeybindSetting back = keybindSetting("Back", GLFW.GLFW_KEY_S, "Movement key.");
    private final KeybindSetting left = keybindSetting("Left", GLFW.GLFW_KEY_A, "Movement key.");
    private final KeybindSetting right = keybindSetting("Right", GLFW.GLFW_KEY_D, "Movement key.");
    private final KeybindSetting jump = keybindSetting("Jump", GLFW.GLFW_KEY_SPACE, "Movement key.");
    private final KeybindSetting sneak = keybindSetting("Sneak", GLFW.GLFW_KEY_LEFT_SHIFT, "Movement key.");

    public InventoryMove() {
        super("InventoryMove", "Allows movement while the inventory is open.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!containerOpen() || !Mc.inGame() || event.getEntity() != Mc.player()) return;
        Input input = event.getInput();
        input.forwardImpulse = axis(forward.getValue(), back.getValue());
        input.leftImpulse = axis(left.getValue(), right.getValue());
        input.jumping = down(jump.getValue());
        input.shiftKeyDown = down(sneak.getValue());
    }

    /** Last input packet values, so the packet is only sent when something changes. */
    private float lastForward = Float.NaN;
    private float lastStrafe = Float.NaN;
    private boolean lastJump;
    private boolean lastSneak;

    @Override
    public void onTick() {
        if (!containerOpen() || !Mc.inGame()) {
            lastForward = Float.NaN; // reset so the first packet after reopening is sent
            return;
        }
        float forwardImpulse = axis(forward.getValue(), back.getValue());
        float leftImpulse = axis(left.getValue(), right.getValue());
        boolean jumping = down(jump.getValue());
        boolean sneaking = down(sneak.getValue());
        // Vanilla only broadcasts this packet on change; spamming it every tick is noise.
        if (forwardImpulse == lastForward && leftImpulse == lastStrafe
                && jumping == lastJump && sneaking == lastSneak) return;
        Mc.send(new ServerboundPlayerInputPacket(forwardImpulse, leftImpulse, jumping, sneaking));
        lastForward = forwardImpulse;
        lastStrafe = leftImpulse;
        lastJump = jumping;
        lastSneak = sneaking;
    }

    @Override
    protected void onDisable() {
        Mc.send(new ServerboundPlayerInputPacket(0.0F, 0.0F, false, false));
        lastForward = Float.NaN;
        lastStrafe = Float.NaN;
        lastJump = false;
        lastSneak = false;
    }

    private static boolean containerOpen() {
        return Mc.mc().screen instanceof AbstractContainerScreen<?>;
    }

    private static float axis(int positiveKey, int negativeKey) {
        float value = down(positiveKey) ? 1.0F : 0.0F;
        if (down(negativeKey)) value -= 1.0F;
        return value;
    }

    private static boolean down(int key) {
        long window = Mc.mc().getWindow().getWindow();
        return key >= 0 && window != 0L && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }
}

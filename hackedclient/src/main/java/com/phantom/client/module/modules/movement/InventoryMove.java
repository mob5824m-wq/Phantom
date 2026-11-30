package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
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

    @Override
    public void onTick() {
        if (!containerOpen() || !Mc.inGame()) return;
        Mc.send(new ServerboundPlayerInputPacket(axis(forward.getValue(), back.getValue()),
                axis(left.getValue(), right.getValue()), down(jump.getValue()), down(sneak.getValue())));
    }

    @Override
    protected void onDisable() {
        Mc.send(new ServerboundPlayerInputPacket(0.0F, 0.0F, false, false));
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

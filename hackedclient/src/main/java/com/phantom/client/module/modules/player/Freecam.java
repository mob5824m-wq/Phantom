package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Detaches the renderer via {@code Minecraft.setCameraEntity} using a client-side
 * marker entity. Player physics and input are frozen while the camera moves freely.
 */
public final class Freecam extends Module {
    private final NumberSetting speed = number("Speed", 0.5, 0.05, 5.0, 0.05,
            "Camera movement speed in blocks per tick.");
    private final KeybindSetting forward = keybindSetting("Forward", GLFW.GLFW_KEY_W, "Camera key.");
    private final KeybindSetting back = keybindSetting("Back", GLFW.GLFW_KEY_S, "Camera key.");
    private final KeybindSetting left = keybindSetting("Left", GLFW.GLFW_KEY_A, "Camera key.");
    private final KeybindSetting right = keybindSetting("Right", GLFW.GLFW_KEY_D, "Camera key.");
    private final KeybindSetting up = keybindSetting("Up", GLFW.GLFW_KEY_SPACE, "Camera key.");
    private final KeybindSetting down = keybindSetting("Down", GLFW.GLFW_KEY_LEFT_SHIFT, "Camera key.");

    private Entity originalCamera;
    private Entity camera;
    private boolean originalNoPhysics;
    private boolean active;
    /** The player frozen when the camera detached; replaced on respawn/rejoin. */
    private LocalPlayer trackedPlayer;

    public Freecam() {
        super("Freecam", "Moves the camera independently from the player.", Category.PLAYER);
        listen(MovementInputUpdateEvent.class, event -> {
            if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
            Input input = event.getInput();
            input.forwardImpulse = 0.0F;
            input.leftImpulse = 0.0F;
            input.jumping = false;
            input.shiftKeyDown = false;
        }, -100);
    }

    @Override
    protected void onEnable() {
        if (!Mc.inGame() || active) return;
        LocalPlayer player = Mc.player();
        originalCamera = Mc.mc().getCameraEntity();
        originalNoPhysics = player.noPhysics;
        trackedPlayer = player;

        Entity marker = EntityType.MARKER.create(Mc.level());
        if (marker == null) return;
        Vec3 eye = player.getEyePosition();
        marker.setPos(eye.x, eye.y, eye.z);
        marker.setYRot(player.getYRot());
        marker.setXRot(player.getXRot());
        camera = marker;

        Mc.mc().setCameraEntity(marker);
        player.noPhysics = true;
        player.setDeltaMovement(Vec3.ZERO);
        active = true;
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        // A respawn or rejoin leaves the marker attached to the old player.
        if (active && trackedPlayer != player) restore();
        if (!active) onEnable();
        if (camera == null) return;
        player = Mc.player();
        player.setDeltaMovement(Vec3.ZERO);
        camera.setYRot(player.getYRot());
        camera.setXRot(player.getXRot());

        float forwardAxis = axis(forward.getValue(), back.getValue());
        float sideAxis = axis(left.getValue(), right.getValue());
        float verticalAxis = axis(up.getValue(), down.getValue());
        if (forwardAxis == 0.0F && sideAxis == 0.0F && verticalAxis == 0.0F) return;

        Vec3 facing = player.getForward();
        facing = new Vec3(facing.x, 0.0, facing.z).normalize();
        Vec3 right = new Vec3(facing.z, 0.0, -facing.x);
        double amount = speed.getValue();
        Vec3 offset = facing.scale(forwardAxis * amount)
                .add(right.scale(sideAxis * amount))
                .add(new Vec3(0.0, verticalAxis * amount, 0.0));
        Vec3 position = camera.position();
        camera.setPos(position.x + offset.x, position.y + offset.y, position.z + offset.z);
    }

    @Override
    protected void onDisable() { restore(); }

    private void restore() {
        if (!active) return;
        Entity target = originalCamera;
        // Restoring to a player that was replaced by a respawn would freeze the new camera.
        if (trackedPlayer != null && Mc.player() != null && trackedPlayer != Mc.player()) target = Mc.player();
        if (camera != null && Mc.inGame()) Mc.mc().setCameraEntity(target);
        if (trackedPlayer != null) {
            trackedPlayer.noPhysics = originalNoPhysics;
            trackedPlayer.setDeltaMovement(Vec3.ZERO);
        }
        camera = null;
        originalCamera = null;
        trackedPlayer = null;
        active = false;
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

package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;

/**
 * Uses the verified 1.21.1 abilities flight path. A vanilla server will reject
 * flight unless the player already has permission; this remains a clean client prediction.
 */
public final class Flight extends Module {
    private final NumberSetting speed = number("Speed", 0.12, 0.01, 0.5, 0.01,
            "Creative-style flying speed.");
    private final NumberSetting verticalSpeed = number("Vertical Speed", 0.35, 0.05, 1.5, 0.05,
            "Rise/descent speed in Motion mode.");
    private final ModeSetting mode = mode("Vertical", "Creative", new String[]{"Creative", "Motion"},
            "Creative uses vanilla jump/sneak; Motion applies direct vertical velocity.");
    private final BooleanSetting sendPacket = bool("Notify Server", true,
            "Send an abilities update packet when toggling flight.");

    private boolean oldMayFly;
    private boolean oldFlying;
    private float oldSpeed;
    private boolean flightApplied;
    /** The player whose abilities were changed; a respawn replaces the player object. */
    private LocalPlayer appliedPlayer;

    public Flight() {
        super("Flight", "Allows free movement through the air.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    @Override
    protected void onEnable() {
        if (!Mc.inGame()) return;
        if (flightApplied) return;
        LocalPlayer player = Mc.player();
        Abilities abilities = player.getAbilities();
        oldMayFly = abilities.mayfly;
        oldFlying = abilities.flying;
        oldSpeed = abilities.getFlyingSpeed();
        abilities.mayfly = true;
        abilities.flying = true;
        abilities.setFlyingSpeed(speed.getValue().floatValue());
        player.onUpdateAbilities();
        if (sendPacket.getValue()) Mc.send(new ServerboundPlayerAbilitiesPacket(abilities));
        appliedPlayer = player;
        flightApplied = true;
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!"Motion".equals(mode.getValue())) return;
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        PlayerInput input = event.getInput();
        if (input == null) return;
        // Vanilla flight would add its own vertical impulse; handle it ourselves.
        input.setJumping(false);
        input.setShiftKeyDown(false);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        // Abilities belong to the old player object after a respawn/world change.
        if (flightApplied && appliedPlayer != player) restore();
        if (!flightApplied) onEnable();
        player = Mc.player();
        Abilities abilities = player.getAbilities();
        abilities.setFlyingSpeed(speed.getValue().floatValue());
        if (!"Motion".equals(mode.getValue())) return;
        boolean jump = Mc.mc().options.keyJump.isDown();
        boolean sneak = Mc.mc().options.keyShift.isDown();
        int direction = (jump ? 1 : 0) - (sneak ? 1 : 0);
        if (direction == 0) return;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, motion.y + direction * verticalSpeed.getValue(), motion.z);
    }

    @Override
    protected void onDisable() { restore(); }

    /** Restores the abilities of the player we modified, not a later replacement. */
    private void restore() {
        if (!flightApplied || appliedPlayer == null) return;
        LocalPlayer player = appliedPlayer;
        Abilities abilities = player.getAbilities();
        abilities.mayfly = oldMayFly;
        abilities.flying = oldFlying;
        abilities.setFlyingSpeed(oldSpeed);
        player.onUpdateAbilities();
        if (sendPacket.getValue()) Mc.send(new ServerboundPlayerAbilitiesPacket(abilities));
        appliedPlayer = null;
        flightApplied = false;
    }
}

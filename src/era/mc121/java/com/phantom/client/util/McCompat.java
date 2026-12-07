package com.phantom.client.util;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.ParticleStatus;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * Era implementation of the version-varying {@link Mc} shortcuts for Minecraft 1.21-1.21.1.
 * Every loader build compiles exactly one era of this class; {@link Mc} delegates to it so the
 * shared module code stays identical across versions.
 */
final class McCompat {
    private McCompat() {}

    /** A write-through {@link PlayerInput} view over the player's vanilla {@link Input}. */
    static PlayerInput inputOf(LocalPlayer player) {
        Input raw = player.input;
        if (raw == null) return null;
        return new PlayerInput() {
            @Override public boolean jumping() { return raw.jumping; }
            @Override public void setJumping(boolean value) { raw.jumping = value; }
            @Override public boolean shiftKeyDown() { return raw.shiftKeyDown; }
            @Override public void setShiftKeyDown(boolean value) { raw.shiftKeyDown = value; }
            @Override public float forwardImpulse() { return raw.forwardImpulse; }
            @Override public void setForwardImpulse(float value) { raw.forwardImpulse = value; }
            @Override public float leftImpulse() { return raw.leftImpulse; }
            @Override public void setLeftImpulse(float value) { raw.leftImpulse = value; }
            @Override public boolean hasForwardImpulse() { return raw.hasForwardImpulse(); }
        };
    }

    static Packet<?> movePos(LocalPlayer player, double x, double y, double z, boolean onGround) {
        return new ServerboundMovePlayerPacket.Pos(x, y, z, onGround);
    }

    static Packet<?> movePosRot(LocalPlayer player, double x, double y, double z,
                                float yaw, float pitch, boolean onGround) {
        return new ServerboundMovePlayerPacket.PosRot(x, y, z, yaw, pitch, onGround);
    }

    static Packet<?> moveStatus(LocalPlayer player, boolean onGround) {
        return new ServerboundMovePlayerPacket.StatusOnly(onGround);
    }

    static Packet<?> moveRot(LocalPlayer player, float yaw, float pitch, boolean onGround) {
        return new ServerboundMovePlayerPacket.Rot(yaw, pitch, onGround);
    }

    static Packet<?> playerInput(float strafe, float forward, boolean jump, boolean sneak) {
        return new ServerboundPlayerInputPacket(strafe, forward, jump, sneak);
    }

    static int minBuildHeight(ClientLevel level) { return level.getMinBuildHeight(); }

    static int maxBuildHeight(ClientLevel level) { return level.getMaxBuildHeight(); }

    static DeltaTracker deltaTracker() { return Minecraft.getInstance().getTimer(); }

    static Entity createMarker(ClientLevel level) { return EntityType.MARKER.create(level); }

    static double armorDefense(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem armor ? armor.getDefense() : 0.0;
    }

    /** 1.21.1 has no equippable data component; the class check is the pre-existing behaviour. */
    static boolean isArmor(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem;
    }

    static int selectedSlot(LocalPlayer player) { return player.getInventory().selected; }

    static void setSelectedSlot(LocalPlayer player, int slot) { player.getInventory().selected = slot; }

    static Object captureParticles() { return Minecraft.getInstance().options.particles().get(); }

    static void setMinimalParticles() {
        Minecraft.getInstance().options.particles().set(ParticleStatus.MINIMAL);
    }

    static void restoreParticles(Object previous) {
        if (previous instanceof ParticleStatus status) {
            Minecraft.getInstance().options.particles().set(status);
        }
    }

    static void pushScale(GuiGraphics g, float px, float py, float scale) {
        g.pose().pushPose();
        g.pose().translate(px, py, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.pose().translate(-px, -py, 0.0F);
    }

    static void popScale(GuiGraphics g) { g.pose().popPose(); }
}

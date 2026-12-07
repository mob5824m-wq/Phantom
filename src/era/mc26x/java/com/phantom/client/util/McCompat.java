package com.phantom.client.util;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Era implementation of the version-varying {@link Mc} shortcuts for Minecraft 26.1-26.3.
 * Placeholder that mirrors the 1.21.9-11 era: 26.x has no official Mojang mappings yet and its
 * builds are allowed to fail in CI, so this is revisited in a dedicated 26.x mapping pass.
 * Every loader build compiles exactly one era of this class; {@link Mc} delegates to it so the
 * shared module code stays identical across versions.
 */
final class McCompat {
    private McCompat() {}

    /**
     * A write-through {@link PlayerInput} view over the vanilla {@link ClientInput}. Jump and sneak
     * flags live on the immutable {@link Input} record (swapped on set); the movement impulses live
     * in the {@code moveVector} Vec2.
     */
    static PlayerInput inputOf(LocalPlayer player) {
        ClientInput raw = player.input;
        if (raw == null) return null;
        return new PlayerInput() {
            @Override public boolean jumping() { return raw.keyPresses.jump(); }
            @Override public void setJumping(boolean value) {
                Input k = raw.keyPresses;
                raw.keyPresses = new Input(k.forward(), k.backward(), k.left(), k.right(),
                        value, k.shift(), k.sprint());
            }
            @Override public boolean shiftKeyDown() { return raw.keyPresses.shift(); }
            @Override public void setShiftKeyDown(boolean value) {
                Input k = raw.keyPresses;
                raw.keyPresses = new Input(k.forward(), k.backward(), k.left(), k.right(),
                        k.jump(), value, k.sprint());
            }
            @Override public float forwardImpulse() { return raw.moveVector.y; }
            @Override public void setForwardImpulse(float value) {
                raw.moveVector = new Vec2(raw.moveVector.x, value);
            }
            @Override public float leftImpulse() { return raw.moveVector.x; }
            @Override public void setLeftImpulse(float value) {
                raw.moveVector = new Vec2(value, raw.moveVector.y);
            }
            @Override public boolean hasForwardImpulse() { return raw.hasForwardImpulse(); }
        };
    }

    // Move packets carry a Vec3 position since 1.21.9.
    static Packet<?> movePos(LocalPlayer player, double x, double y, double z, boolean onGround) {
        return new ServerboundMovePlayerPacket.Pos(new Vec3(x, y, z), onGround, player.horizontalCollision);
    }

    static Packet<?> movePosRot(LocalPlayer player, double x, double y, double z,
                                float yaw, float pitch, boolean onGround) {
        return new ServerboundMovePlayerPacket.PosRot(new Vec3(x, y, z), yaw, pitch,
                onGround, player.horizontalCollision);
    }

    static Packet<?> moveStatus(LocalPlayer player, boolean onGround) {
        return new ServerboundMovePlayerPacket.StatusOnly(onGround, player.horizontalCollision);
    }

    static Packet<?> moveRot(LocalPlayer player, float yaw, float pitch, boolean onGround) {
        return new ServerboundMovePlayerPacket.Rot(yaw, pitch, onGround, player.horizontalCollision);
    }

    /** Maps the float impulses onto the 1.21.2+ boolean input record. */
    static Packet<?> playerInput(float strafe, float forward, boolean jump, boolean sneak) {
        return new ServerboundPlayerInputPacket(new Input(forward > 0.0F, forward < 0.0F,
                strafe > 0.0F, strafe < 0.0F, jump, sneak, false));
    }

    static int minBuildHeight(ClientLevel level) { return level.getMinY(); }

    static int maxBuildHeight(ClientLevel level) { return level.getMaxY(); }

    static DeltaTracker deltaTracker() { return Minecraft.getInstance().getDeltaTracker(); }

    static Entity createMarker(ClientLevel level) {
        return EntityType.MARKER.create(level, EntitySpawnReason.COMMAND);
    }

    static double armorDefense(ItemStack stack) {
        double[] total = {0.0};
        stack.forEachModifier(EquipmentSlotGroup.ANY, (attribute, modifier, display) -> {
            if (attribute.is(Attributes.ARMOR) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                total[0] += modifier.amount();
            }
        });
        return total[0];
    }

    static int selectedSlot(LocalPlayer player) { return player.getInventory().getSelectedSlot(); }

    static void setSelectedSlot(LocalPlayer player, int slot) { player.getInventory().setSelectedSlot(slot); }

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
        // 1.21.6+ GUI transforms use a 2D matrix stack instead of the PoseStack.
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().scale(scale, scale);
        g.pose().translate(-px, -py);
    }

    static void popScale(GuiGraphics g) { g.pose().popMatrix(); }
}

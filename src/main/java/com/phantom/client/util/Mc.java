package com.phantom.client.util;

import com.phantom.client.event.events.PacketEvent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Safe shortcuts for common client-side Minecraft operations. */
public final class Mc {
    private Mc() {}

    public static Minecraft mc() { return Minecraft.getInstance(); }
    public static LocalPlayer player() { return mc().player; }
    public static ClientLevel level() { return mc().level; }
    public static MultiPlayerGameMode gameMode() { return mc().gameMode; }

    public static boolean inGame() { return mc().level != null && mc().player != null && mc().gameMode != null; }

    // ── Version-stable accessors ────────────────────────────────────────────────
    // These wrap the client APIs that changed shape between Minecraft releases so modules stay
    // identical across versions; the per-era implementations live in this class only.

    /** A mutable view over the current player's movement input, or null when absent. */
    public static PlayerInput input() {
        LocalPlayer player = player();
        return player == null ? null : inputOf(player);
    }

    /** A mutable view over {@code player}'s movement input, or null when absent. */
    public static PlayerInput inputOf(LocalPlayer player) {
        if (player == null || player.input == null) return null;
        Input raw = player.input;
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

    /** Rebuilds a position move packet, preserving everything but the forced ground state. */
    public static Packet<?> movePos(ServerboundMovePlayerPacket.Pos original, double x, double y, double z,
                                    boolean onGround) {
        return new ServerboundMovePlayerPacket.Pos(x, y, z, onGround);
    }

    /** Rebuilds a position+rotation move packet, preserving everything but the ground state. */
    public static Packet<?> movePosRot(ServerboundMovePlayerPacket.PosRot original, double x, double y, double z,
                                       float yaw, float pitch, boolean onGround) {
        return new ServerboundMovePlayerPacket.PosRot(x, y, z, yaw, pitch, onGround);
    }

    /** A ground-state-only move packet (no position, no rotation). */
    public static Packet<?> moveStatus(boolean onGround) {
        return new ServerboundMovePlayerPacket.StatusOnly(onGround);
    }

    /** A rotation-only move packet. */
    public static Packet<?> moveRot(float yaw, float pitch, boolean onGround) {
        return new ServerboundMovePlayerPacket.Rot(yaw, pitch, onGround);
    }

    /**
     * A player-input packet: strafe (positive = left), forward impulse, jump and sneak flags.
     * Later Minecraft versions replaced the float arguments with an input record; this keeps the
     * float shape for callers.
     */
    public static Packet<?> playerInput(float strafe, float forward, boolean jump, boolean sneak) {
        return new ServerboundPlayerInputPacket(strafe, forward, jump, sneak);
    }

    /** The lowest buildable Y of {@code level} ({@code getMinBuildHeight} in 1.21.1). */
    public static int minBuildHeight() {
        ClientLevel level = level();
        return level == null ? 0 : level.getMinBuildHeight();
    }

    /** One above the highest buildable Y of {@code level} ({@code getMaxBuildHeight} in 1.21.1). */
    public static int maxBuildHeight() {
        ClientLevel level = level();
        return level == null ? 0 : level.getMaxBuildHeight();
    }

    /** The client's frame/partial-tick tracker ({@code getTimer} in 1.21.1). */
    public static DeltaTracker deltaTracker() {
        return mc().getTimer();
    }

    /** Creates a lightweight marker entity for camera/visual work, or null when unsupported. */
    public static Entity createMarker() {
        ClientLevel level = level();
        return level == null ? null : EntityType.MARKER.create(level);
    }

    /**
     * The armor points of an armor stack: 1.21.2+ moved the value from {@code ArmorItem.getDefense()}
     * to the item's attribute modifiers, which both eras expose through {@code forEachModifier}.
     */
    public static double armorDefense(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0;
        double[] total = {0.0};
        stack.forEachModifier(EquipmentSlotGroup.ANY, (attribute, modifier) -> {
            if (attribute.is(Attributes.ARMOR) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                total[0] += modifier.amount();
            }
        });
        return total[0];
    }

    public static void send(Packet<?> packet) {
        if (packet != null && mc().getConnection() != null) mc().getConnection().send(packet);
    }

    /**
     * Sends a replacement/held packet without firing Phantom's outbound hook again.
     * Restores the previous bypass state so nested sends cannot permanently disable it.
     */
    public static void sendBypassed(Packet<?> packet) {
        if (packet == null || mc().getConnection() == null) return;
        boolean previous = PacketEvent.isBypass();
        PacketEvent.setBypass(true);
        try { mc().getConnection().send(packet); }
        finally { PacketEvent.setBypass(previous); }
    }

    public static void message(String text) {
        if (player() != null) player().sendSystemMessage(Component.literal(text));
    }

    public static Vec3 eye() { return player() == null ? Vec3.ZERO : player().getEyePosition(); }

    public static float[] rotations(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new float[]{yaw, pitch};
    }

    public static float[] rotationsTo(Entity entity) {
        if (player() == null || entity == null) return new float[]{0F, 0F};
        return rotations(eye(), entity.getBoundingBox().getCenter());
    }

    public static float wrap(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    public static float angleDelta(float from, float to) { return wrap(to - from); }

    /** Instantly updates the real player rotation and notifies the server. */
    public static void rotate(float yaw, float pitch) {
        LocalPlayer player = player();
        if (player == null) return;
        player.setYRot(wrap(yaw));
        player.setXRot(Math.max(-90.0F, Math.min(90.0F, pitch)));
        send(moveRot(player.getYRot(), player.getXRot(), player.onGround()));
    }

    /** Rotates towards a target by at most {@code maxDegrees}, for smooth aim. */
    public static boolean smoothRotate(float yaw, float pitch, float maxDegrees) {
        LocalPlayer player = player();
        if (player == null) return false;
        float deltaYaw = angleDelta(player.getYRot(), yaw);
        float deltaPitch = angleDelta(player.getXRot(), pitch);
        float length = (float) Math.sqrt(deltaYaw * deltaYaw + deltaPitch * deltaPitch);
        if (length < 0.05F) { rotate(yaw, pitch); return true; }
        float factor = Math.min(1.0F, maxDegrees / length);
        rotate(player.getYRot() + deltaYaw * factor, player.getXRot() + deltaPitch * factor);
        return false;
    }

    public static double distanceTo(Entity entity) {
        return player() == null || entity == null ? Double.MAX_VALUE : player().distanceTo(entity);
    }

    public static void sendGroundState(boolean onGround) {
        send(moveStatus(onGround));
    }

    /** Inventory slot index (0-35) of the first matching item, or -1. */
    public static int findSlot(Item item) {
        LocalPlayer player = player();
        if (player == null || item == null) return -1;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() == item) return i;
        }
        return -1;
    }

    public static int findSlot(Class<? extends Item> itemClass) {
        LocalPlayer player = player();
        if (player == null || itemClass == null) return -1;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (itemClass.isInstance(player.getInventory().getItem(i).getItem())) return i;
        }
        return -1;
    }

    /** Converts an inventory index (0-35) to a survival container slot id. */
    public static int containerSlot(int inventoryIndex) {
        return inventoryIndex < 9 ? 36 + inventoryIndex : inventoryIndex;
    }

    public static void clickSlot(int containerId, int slot, int button, ClickType type) {
        LocalPlayer player = player();
        if (player != null && gameMode() != null) gameMode().handleInventoryMouseClick(containerId, slot, button, type, player);
    }

    public static void swapSlot(int inventoryIndex) {
        LocalPlayer player = player();
        if (player == null || inventoryIndex < 0 || inventoryIndex > 8) return;
        clickSlot(0, containerSlot(player.getInventory().selected), inventoryIndex, ClickType.SWAP);
    }

    public static ItemStack heldItem() {
        LocalPlayer player = player();
        return player == null ? ItemStack.EMPTY : player.getMainHandItem();
    }

    public static boolean isDamageable(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem();
    }

    public static int durability(ItemStack stack) {
        return stack.isEmpty() || !stack.isDamageableItem() ? 0 : stack.getMaxDamage() - stack.getDamageValue();
    }

    public static boolean isUsable(Entity entity) {
        return entity instanceof LivingEntity living && living.isAlive() && !living.isDeadOrDying();
    }
}

package com.phantom.client.util;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.event.events.PacketEvent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Safe shortcuts for common client-side Minecraft operations.
 *
 * <p>Minecraft reshapes these APIs between releases, so every call that varies per version
 * delegates to {@link McCompat}: each loader build compiles exactly one era implementation
 * (see {@code src/era/<era>/java}) and this class stays identical across versions.
 */
public final class Mc {
    private Mc() {}

    public static Minecraft mc() { return Minecraft.getInstance(); }
    public static LocalPlayer player() { return mc().player; }
    public static ClientLevel level() { return mc().level; }
    public static MultiPlayerGameMode gameMode() { return mc().gameMode; }

    public static boolean inGame() { return mc().level != null && mc().player != null && mc().gameMode != null; }

    /**
     * The screen currently shown, or null. Read through the era glue: 26.x moved the field
     * from {@link Minecraft} onto its {@code Gui}.
     */
    public static Screen screen() { return McCompat.screen(); }

    /** Shows a screen (null closes the current one), through the era glue. */
    public static void setScreen(Screen screen) { McCompat.setScreen(screen); }

    /**
     * Plays the hand-swing animation. The one-arg {@code swing} was reshaped in 26.x, so the
     * call is delegated to the era implementation.
     */
    public static void swingHand(LocalPlayer player, InteractionHand hand) {
        if (player != null) McCompat.swingHand(player, hand);
    }

    /** True when the packet is the player's arm-swing packet (renamed in the 26.x line). */
    public static boolean isSwingPacket(Packet<?> packet) { return McCompat.isSwingPacket(packet); }

    // ── Version-varying accessors (implemented per era in McCompat) ─────────────

    /** A mutable view over the current player's movement input, or null when absent. */
    public static PlayerInput input() {
        LocalPlayer player = player();
        return player == null ? null : inputOf(player);
    }

    /** A mutable view over {@code player}'s movement input, or null when absent. */
    public static PlayerInput inputOf(LocalPlayer player) {
        return player == null ? null : McCompat.inputOf(player);
    }

    /**
     * Posts the movement-input event at the end of vanilla's input tick. Called by the input
     * mixin; module writes land before the player consumes them.
     */
    public static void postMovementInput() {
        LocalPlayer player = player();
        PlayerInput input = inputOf(player);
        if (player != null && input != null) {
            PhantomClient.EVENTS.post(new MovementInputUpdateEvent(player, input));
        }
    }

    /** Rebuilds a position move packet, preserving the client's collision state. */
    public static Packet<?> movePos(double x, double y, double z, boolean onGround) {
        LocalPlayer player = player();
        return player == null ? null : McCompat.movePos(player, x, y, z, onGround);
    }

    /** Rebuilds a position+rotation move packet, preserving the client's collision state. */
    public static Packet<?> movePosRot(double x, double y, double z, float yaw, float pitch, boolean onGround) {
        LocalPlayer player = player();
        return player == null ? null : McCompat.movePosRot(player, x, y, z, yaw, pitch, onGround);
    }

    /** A ground-state-only move packet (no position, no rotation). */
    public static Packet<?> moveStatus(boolean onGround) {
        LocalPlayer player = player();
        return player == null ? null : McCompat.moveStatus(player, onGround);
    }

    /** A rotation-only move packet. */
    public static Packet<?> moveRot(float yaw, float pitch, boolean onGround) {
        LocalPlayer player = player();
        return player == null ? null : McCompat.moveRot(player, yaw, pitch, onGround);
    }

    /**
     * A player-input packet: strafe (positive = left), forward impulse, jump and sneak flags.
     * Later Minecraft versions replaced the float arguments with an input record; this keeps the
     * float shape for callers.
     */
    public static Packet<?> playerInput(float strafe, float forward, boolean jump, boolean sneak) {
        return McCompat.playerInput(strafe, forward, jump, sneak);
    }

    /** The lowest buildable Y of {@code level} ({@code getMinBuildHeight} before 1.21.2). */
    /** Current Minecraft version name, resilient to per-line field/API renames. */
    public static String minecraftVersion() { return McCompat.minecraftVersion(); }

    public static int minBuildHeight() {
        ClientLevel level = level();
        return level == null ? 0 : McCompat.minBuildHeight(level);
    }

    /** One above the highest buildable Y of {@code level} ({@code getMaxBuildHeight} before 1.21.2). */
    public static int maxBuildHeight() {
        ClientLevel level = level();
        return level == null ? 0 : McCompat.maxBuildHeight(level);
    }

    /** The client's frame/partial-tick tracker ({@code getTimer} before 1.21.2). */
    public static DeltaTracker deltaTracker() { return McCompat.deltaTracker(); }

    /** Creates a lightweight marker entity for camera/visual work, or null when unsupported. */
    public static Entity createMarker() {
        ClientLevel level = level();
        return level == null ? null : McCompat.createMarker(level);
    }

    /**
     * The armor points of an armor stack: 1.21.2 moved the value from {@code ArmorItem.getDefense()}
     * to the item's attribute modifiers, which both eras expose differently.
     */
    public static double armorDefense(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0;
        return McCompat.armorDefense(stack);
    }

    /**
     * True when the stack is an equippable piece (armor in every Minecraft era).
     * The data component only exists from 1.21.2 on, so the check is per era.
     */
    public static boolean isArmor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return McCompat.isArmor(stack);
    }

    /** Camera position for 3D-to-2D projection (1.21.9 renamed {@code getPosition} to {@code position}). */
    public static Vec3 cameraPos(net.minecraft.client.Camera camera) {
        return camera == null ? Vec3.ZERO : McCompat.cameraPos(camera);
    }

    /** The platform window handle (1.21.9 renamed {@code getWindow} to {@code handle}). */
    public static long windowHandle() {
        Minecraft mc = mc();
        return mc == null || mc.getWindow() == null ? 0L : McCompat.windowHandle(mc.getWindow());
    }

    /** A human-readable key name (1.21.9 changed {@code getKey} to take a {@code KeyEvent}). */
    public static String keyName(int key) {
        return McCompat.keyName(key);
    }

    /** The entity id carried by a server motion packet (26.x converted it to a record). */
    public static int motionEntityId(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return McCompat.motionEntityId(packet);
    }

    /** The velocity carried by a server motion packet (1.21.9+ uses a single Vec3). */
    public static Vec3 motionOf(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return McCompat.motionOf(packet);
    }

    /** Client-side weather helpers (26.x dropped ClientLevelData.isRaining/setRaining). */
    public static boolean isRaining(ClientLevel level) {
        return level != null && McCompat.isRaining(level);
    }

    public static void setRaining(ClientLevel level, boolean raining) {
        if (level != null) McCompat.setRaining(level, raining);
    }

    /** Integrated server world seed, or null when unavailable (26.x moved it onto WorldGenSettings). */
    public static Long worldSeed(net.minecraft.server.MinecraftServer server) {
        return server == null ? null : McCompat.worldSeed(server);
    }

    /** Applies a client-side velocity interpolation (1.21.9 takes a single Vec3). */
    public static void lerpMotion(Entity entity, Vec3 motion) {
        McCompat.lerpMotion(entity, motion);
    }

    /** Local player display name (authlib 7+ uses record accessors). */
    public static String profileName() {
        LocalPlayer p = player();
        return p == null ? "" : McCompat.profileName(p);
    }

    /** Resource-key path, resilient to 1.21.9+ {@code ResourceLocation}->{@code Identifier}. */
    public static String resourcePath(net.minecraft.resources.ResourceKey<?> key) {
        return key == null ? "" : McCompat.resourcePath(key);
    }

    /** True while a keyboard key is physically held (1.21.9 changed {@code isKeyDown}'s signature). */
    public static boolean isKeyDown(int key) {
        return inGame() && McCompat.isKeyDown(mc().getWindow(), key);
    }

    /** A namespaced id for a Step modifier (1.21.9 renamed {@code ResourceLocation} to {@code Identifier}). */
    public static Object stepModifierId() { return McCompat.resourceId("phantom", "step_height"); }
    public static void removeStepModifier(net.minecraft.world.entity.ai.attributes.AttributeInstance attribute) { McCompat.removeStepModifier(attribute); }
    public static void addStepModifier(net.minecraft.world.entity.ai.attributes.AttributeInstance attribute, double amount) { McCompat.addStepModifier(attribute, amount); }

    /** A block tag key (1.21.9 renamed {@code ResourceLocation} to {@code Identifier}). */
    public static net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> blockTag(String ns, String path) {
        return McCompat.blockTag(ns, path);
    }

    /** All registered block ids (era-typed; use {@link #blockIdPath(Object)} for the path). */
    public static java.util.Set<?> blockIds() { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet(); }

    /** The path component of a block registry id. */
    public static String blockIdPath(Object id) { return McCompat.blockIdPath(id); }

    /** The hotbar slot the player currently holds ({@code inventory.selected} before 1.21.5). */
    public static int selectedSlot(LocalPlayer player) {
        return player == null ? 0 : McCompat.selectedSlot(player);
    }

    /** Switches the held hotbar slot ({@code inventory.selected} write before 1.21.5). */
    public static void setSelectedSlot(LocalPlayer player, int slot) {
        if (player != null) McCompat.setSelectedSlot(player, slot);
    }

    /** Saves the current particle setting for a later {@link #restoreParticles(Object)}. */
    public static Object captureParticles() { return McCompat.captureParticles(); }

    /** Forces the minimal particle setting (the lightest option in every era). */
    public static void setMinimalParticles() { McCompat.setMinimalParticles(); }

    /** Restores a value saved by {@link #captureParticles()} across era-specific types. */
    public static void restoreParticles(Object previous) { McCompat.restoreParticles(previous); }

    /** Pushes a translate-to-point + scale transform onto the GUI's pose stack. */
    public static void pushScale(GuiGraphics g, float px, float py, float scale) {
        McCompat.pushScale(g, px, py, scale);
    }

    /** Pops a transform pushed by {@link #pushScale(GuiGraphics, float, float, float)}. */
    public static void popScale(GuiGraphics g) { McCompat.popScale(g); }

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
        LocalPlayer player = player();
        if (player != null) McCompat.sendMessage(player, Component.literal(text));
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
        if (player != null && gameMode() != null) McCompat.clickSlot(containerId, slot, button, type, player);
    }

    public static void swapSlot(int inventoryIndex) {
        LocalPlayer player = player();
        if (player == null || inventoryIndex < 0 || inventoryIndex > 8) return;
        clickSlot(0, containerSlot(selectedSlot(player)), inventoryIndex, ClickType.SWAP);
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

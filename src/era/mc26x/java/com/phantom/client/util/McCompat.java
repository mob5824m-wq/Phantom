package com.phantom.client.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Era implementation of the version-varying {@link Mc} shortcuts for Minecraft 26.1-26.3.
 * Minecraft 26 is unobfuscated (no official mappings are published) and reshaped its input,
 * GUI and inventory APIs, so this era mirrors the 1.21.9-11 shape where unchanged and adapts
 * the reworked APIs: the current screen lives on {@code Minecraft.gui}, {@code swing} takes a
 * {@link SwingAnimation}, the swing packet was renamed and {@code ClickType} became
 * {@code ContainerInput} (mapped by the era {@code ClickType} shim).
 * Every loader build compiles exactly one era of this class; {@link Mc} delegates to it so the
 * shared module code stays identical across versions.
 */
final class McCompat {
    private McCompat() {}
    /** Current Minecraft version name (field was renamed in newer lines). */
    static String minecraftVersion() { return net.minecraft.SharedConstants.getCurrentVersion().name(); }


    /**
     * A write-through {@link PlayerInput} view over the vanilla {@link ClientInput}. Jump and sneak
     * flags live on the immutable {@link Input} record (swapped on set). The movement impulses live
     * in the protected {@code moveVector} with no public setter, so impulse writes map onto the
     * directional flags of the public {@code keyPresses} record instead — vanilla recomputes the
     * impulses from those flags on its next input tick, so module writes apply one tick later.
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
            @Override public float forwardImpulse() { return raw.getMoveVector().y; }
            @Override public void setForwardImpulse(float value) {
                Input k = raw.keyPresses;
                raw.keyPresses = new Input(value > 0.0F, value < 0.0F, k.left(), k.right(),
                        k.jump(), k.shift(), k.sprint());
            }
            @Override public float leftImpulse() { return raw.getMoveVector().x; }
            @Override public void setLeftImpulse(float value) {
                Input k = raw.keyPresses;
                raw.keyPresses = new Input(k.forward(), k.backward(), value > 0.0F, value < 0.0F,
                        k.jump(), k.shift(), k.sprint());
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
        return EntityTypes.MARKER.create(level, EntitySpawnReason.COMMAND);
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

    /** 1.21.2+ exposes equippability as a data component. */
    static boolean isArmor(ItemStack stack) {
        return stack.get(DataComponents.EQUIPPABLE) != null;
    }

    static Vec3 cameraPos(net.minecraft.client.Camera camera) { return camera.position(); }
    static long windowHandle(com.mojang.blaze3d.platform.Window window) { return window.handle(); }
    static String keyName(int key) {
        return InputConstants.getKey(new net.minecraft.client.input.KeyEvent(key, 0, 0)).getDisplayName().getString();
    }
    static int motionEntityId(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return packet.id();
    }
    static Vec3 motionOf(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return packet.movement();
    }
    static void lerpMotion(Entity entity, Vec3 motion) { entity.lerpMotion(motion); }
    static String profileName(LocalPlayer player) { return player.getGameProfile().name(); }
    static String resourcePath(net.minecraft.resources.ResourceKey<?> key) { return key.identifier().getPath(); }
    static boolean isKeyDown(com.mojang.blaze3d.platform.Window window, int key) {
        return InputConstants.isKeyDown(key);
    }
    static Object resourceId(String ns, String path) { return net.minecraft.resources.Identifier.fromNamespaceAndPath(ns, path); }
    static net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> blockTag(String ns, String path) {
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath(ns, path));
    }
    static String blockIdPath(Object id) { return ((net.minecraft.resources.Identifier) id).getPath(); }
    static void removeStepModifier(net.minecraft.world.entity.ai.attributes.AttributeInstance attribute) {
        attribute.removeModifier((net.minecraft.resources.Identifier) resourceId("phantom", "step_height"));
    }
    static void addStepModifier(net.minecraft.world.entity.ai.attributes.AttributeInstance attribute, double amount) {
        attribute.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                (net.minecraft.resources.Identifier) resourceId("phantom", "step_height"), amount,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
    }

    static Object captureParticles() { return Minecraft.getInstance().options.particles().get(); }

    static void setMinimalParticles() {
        Minecraft.getInstance().options.particles().set(ParticleStatus.MINIMAL);
    }

    static void restoreParticles(Object previous) {
        if (previous instanceof ParticleStatus status) {
            Minecraft.getInstance().options.particles().set(status);
        }
    }

    // ── Screen, swing, swing-packet and slot-click glue for the 26.x line ──────
    // 26.x moved the current screen from Minecraft onto its Gui, reshaped the swing
    // overload, renamed the swing packet and replaced ClickType with ContainerInput.

    static Screen screen() { return Minecraft.getInstance().gui.screen(); }

    static void setScreen(Screen screen) { Minecraft.getInstance().gui.setScreen(screen); }

    static void swingHand(LocalPlayer player, InteractionHand hand) {
        player.swing(hand, SwingAnimation.DEFAULT, false);
    }

    static boolean isSwingPacket(Packet<?> packet) { return packet instanceof ServerboundPunchPacket; }

    static void sendMessage(LocalPlayer player, Component message) { player.sendSystemMessage(message); }

    static boolean isRaining(ClientLevel level) { return level.isRaining(); }

    static void setRaining(ClientLevel level, boolean raining) {
        // 26.x drives client rain visuals directly through Level.setRainLevel/setThunderLevel.
    }

    static Long worldSeed(MinecraftServer server) {
        return server.getWorldGenSettings() == null ? null : server.getWorldGenSettings().options().seed();
    }

    static void clickSlot(int containerId, int slot, int button, ClickType type, LocalPlayer player) {
        MultiPlayerGameMode mode = Minecraft.getInstance().gameMode;
        if (mode != null) mode.handleContainerInput(containerId, slot, button, type.toContainerInput(), player);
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

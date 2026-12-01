package com.phantom.client.module.modules.player;

import com.phantom.client.event.events.MouseScrollEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import org.lwjgl.glfw.GLFW;

/** Scrolls or presses bound keys to cycle the hotbar. */
public final class ItemScroller extends Module {
    private final KeybindSetting nextKey = keybindSetting("Next", GLFW.GLFW_KEY_RIGHT,
            "Key that selects the next hotbar slot.");
    private final KeybindSetting previousKey = keybindSetting("Previous", GLFW.GLFW_KEY_LEFT,
            "Key that selects the previous hotbar slot.");

    private boolean nextHeld;
    private boolean previousHeld;

    public ItemScroller() {
        super("ItemScroller", "Scrolls the hotbar with the wheel or bound keys.", Category.PLAYER);
        listen(MouseScrollEvent.class, this::onScroll);
    }

    private void onScroll(MouseScrollEvent event) {
        if (!Mc.inGame() || Mc.player().isSpectator() || Mc.mc().screen != null || Math.abs(event.getScrollDeltaY()) < 1.0E-6) return;
        cycle(event.getScrollDeltaY() > 0.0 ? -1 : 1);
        event.setCancelled(true);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || Mc.mc().screen != null) return;
        boolean next = down(nextKey.getValue());
        boolean previous = down(previousKey.getValue());
        if (next && !nextHeld) cycle(1);
        if (previous && !previousHeld) cycle(-1);
        nextHeld = next;
        previousHeld = previous;
    }

    private static void cycle(int direction) {
        LocalPlayer player = Mc.player();
        if (player == null) return;
        int slot = Math.floorMod(player.getInventory().selected + direction, 9);
        player.getInventory().selected = slot;
        Mc.send(new ServerboundSetCarriedItemPacket(slot));
    }

    private static boolean down(int key) {
        long window = Mc.mc().getWindow().getWindow();
        return key >= 0 && window != 0L && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }

    @Override
    protected void onDisable() {
        nextHeld = false;
        previousHeld = false;
    }
}

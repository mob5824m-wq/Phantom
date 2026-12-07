package com.phantom.client.gui.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.phantom.client.PhantomClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Owns HUD elements, their layout persistence and the drag-and-resize editor. */
public final class HudManager {
    public static volatile boolean EDITING = false;

    /** Bumped when default element sizes change; older layouts keep positions but adopt new sizes. */
    private static final int LAYOUT_VERSION = 2;

    private final List<HudElement> elements = new ArrayList<>();
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();

    public HudManager() {
        elements.add(new HudElements.Watermark());
        elements.add(new HudElements.Fps());
        elements.add(new HudElements.Ping());
        elements.add(new HudElements.Cps());
        elements.add(new HudElements.Memory());
        elements.add(new HudElements.Coordinates());
        elements.add(new HudElements.Keystrokes());
        elements.add(new HudElements.Armor());
        elements.add(new HudElements.Potions());
        elements.add(new HudElements.Minimap());
        elements.add(new HudElements.ModuleList(defaultScreenWidth() - 188, 8));
        HudElements.Target target = new HudElements.Target();
        target.setEnabled(false);
        elements.add(target);
        elements.add(new HudElements.Session());
    }

    private static int defaultScreenWidth() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getWindow() != null ? mc.getWindow().getGuiScaledWidth() : 1920;
    }

    public void tick(float delta, float partialTick) {
        for (HudElement element : elements) element.tick(delta);
        long now = System.currentTimeMillis();
        while (!leftClicks.isEmpty() && now - leftClicks.peekFirst() > 1000L) leftClicks.removeFirst();
        while (!rightClicks.isEmpty() && now - rightClicks.peekFirst() > 1000L) rightClicks.removeFirst();
    }

    /** GLFW mouse buttons: 0 = left, 1 = right. Other buttons are ignored. */
    public void registerClick(int button) {
        long now = System.currentTimeMillis();
        if (button == 1) rightClicks.addLast(now);
        else if (button == 0) leftClicks.addLast(now);
    }

    /** Kept for compatibility with callers that do not supply a button. */
    public void registerClick() { registerClick(0); }

    public int getLeftCps() { return leftClicks.size(); }
    public int getRightCps() { return rightClicks.size(); }
    public int getCps() { return leftClicks.size() + rightClicks.size(); }

    public void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.screen != null && !(mc.screen instanceof HudEditorScreen)) return;
        float partial = deltaTracker == null ? 0.0F : deltaTracker.getGameTimeDeltaPartialTick(true);
        for (HudElement element : elements) {
            if (!element.isEnabled()) continue;
            float scale = element.getScale();
            if (scale == 1.0F) {
                element.render(g, partial);
            } else {
                // Scale element contents around its top-left corner; layout positions stay in unscaled space.
                com.phantom.client.util.Mc.pushScale(g, element.getX(), element.getY(), scale);
                try { element.render(g, partial); } finally { com.phantom.client.util.Mc.popScale(g); }
            }
        }
    }

    public void toggleEditor() {
        if (EDITING) {
            EDITING = false;
            if (Minecraft.getInstance().screen instanceof HudEditorScreen) Minecraft.getInstance().setScreen(null);
            if (PhantomClient.config() != null) PhantomClient.config().save();
        } else {
            EDITING = true;
            Minecraft.getInstance().setScreen(new HudEditorScreen());
        }
    }

    public void resetLayout() {
        elements.clear();
        elements.add(new HudElements.Watermark());
        elements.add(new HudElements.Fps());
        elements.add(new HudElements.Ping());
        elements.add(new HudElements.Cps());
        elements.add(new HudElements.Memory());
        elements.add(new HudElements.Coordinates());
        elements.add(new HudElements.Keystrokes());
        elements.add(new HudElements.Armor());
        elements.add(new HudElements.Potions());
        elements.add(new HudElements.Minimap());
        elements.add(new HudElements.ModuleList(defaultScreenWidth() - 188, 8));
        HudElements.Target target = new HudElements.Target();
        target.setEnabled(false);
        elements.add(target);
        elements.add(new HudElements.Session());
    }

    public List<HudElement> getElements() { return elements; }

    public HudElement getElement(String name) {
        for (HudElement element : elements) if (element.getName().equalsIgnoreCase(name)) return element;
        return null;
    }

    public void saveLayout(JsonObject json) {
        json.addProperty("layoutVersion", LAYOUT_VERSION);
        for (HudElement element : elements) {
            JsonObject entry = new JsonObject();
            element.save(entry);
            json.add(element.getName(), entry);
        }
    }

    public void loadLayout(JsonObject json) {
        if (json == null) return;
        int version = json.has("layoutVersion") && json.get("layoutVersion").isJsonPrimitive()
                ? json.get("layoutVersion").getAsInt() : 1;
        for (HudElement element : elements) {
            JsonElement entry = json.get(element.getName());
            if (entry != null && entry.isJsonObject()) {
                JsonObject obj = entry.getAsJsonObject();
                if (version < LAYOUT_VERSION) {
                    // Pre-compact layout: keep the saved position/colour but adopt the new default size.
                    obj.remove("width");
                    obj.remove("height");
                }
                element.load(obj);
            }
        }
    }
}

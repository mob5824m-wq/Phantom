package com.phantom.client.gui.hud;

import com.phantom.client.PhantomClient;
import com.phantom.client.gui.clickgui.PhantomScreen;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/** Drag, resize, scale and toggle HUD elements in-game. */
public final class HudEditorScreen extends PhantomScreen {
    private static final int GRID = 8;
    private static final float[] ALPHA_STEPS = {1.0F, 0.75F, 0.5F, 0.25F};

    private final Set<HudElement> selectedElements = new LinkedHashSet<>();
    private HudElement selected;
    private boolean snapToGrid;
    private boolean dragging;
    private boolean resizing;
    private float offsetX;
    private float offsetY;

    public HudEditorScreen() {
        super(Component.literal("Phantom HUD Editor"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x9905080C);
        int theme = PhantomClient.config() == null ? 0xFF8B5CF6 : PhantomClient.config().getThemeColor();
        drawGrid(g, theme);
        HudManager manager = PhantomClient.hud();
        if (manager == null) return;
        manager.render(g, Mc.deltaTracker());
        for (HudElement element : manager.getElements()) {
            if (element.isEnabled()) element.drawOutline(g, selectedElements.contains(element));
        }
        Render2D.roundRect(g, width / 2 - 210, 12, 420, 34, 9, 0xE8171924);
        Render2D.roundOutline(g, width / 2 - 210, 12, 420, 34, 9, 1, theme);
        Render2D.centeredText(g, "PHANTOM HUD EDITOR", width / 2, 17, 0xFFF0F1F7, true);
        Render2D.centeredText(g, "Drag  |  Shift+click multi  |  arrows nudge  |  scroll scale  |  G grid  |  H hide  |  O opacity  |  R reset  |  Esc",
                width / 2, 31, 0xFF969CB2, false);
        if (selected != null) {
            String label = selectedElements.size() > 1
                    ? selected.getName() + " +" + (selectedElements.size() - 1)
                    : selected.getName();
            String info = label + "  x:" + selected.getX() + " y:" + selected.getY()
                    + "  " + selected.getWidth() + "x" + selected.getHeight()
                    + "  alpha:" + Math.round(selected.getAlpha() * 100) + "%"
                    + "  scale:" + Math.round(selected.getScale() * 100) + "%"
                    + (snapToGrid ? "  [GRID]" : "");
            Render2D.roundRect(g, width / 2 - 200, height - 42, 400, 26, 7, 0xD8171924);
            Render2D.centeredText(g, info, width / 2, height - 36, 0xFFD8DAE6, false);
        }
    }

    /** A faint grid is always visible while editing; it brightens when snapping is on. */
    private void drawGrid(GuiGraphics g, int theme) {
        int color = Render2D.withAlpha(theme, snapToGrid ? 30 : 12);
        for (int x = 0; x <= width; x += GRID) g.fill(x, 0, x + 1, height, color);
        for (int y = 0; y <= height; y += GRID) g.fill(0, y, width, y + 1, color);
    }

    @Override
    protected Boolean phantomClick(double mouseX, double mouseY, int button) {
        HudManager manager = PhantomClient.hud();
        if (manager == null) return null;
        if (mouseY < 50 && mouseY > 10) return true;
        boolean multi = shiftHeld();
        for (int i = manager.getElements().size() - 1; i >= 0; i--) {
            HudElement element = manager.getElements().get(i);
            if (!element.isEnabled()) continue;
            if (element.resizeHandleContains((int) mouseX, (int) mouseY)) {
                selectedElements.add(element);
                selected = element;
                resizing = true;
                offsetX = (float) (mouseX - element.getX());
                offsetY = (float) (mouseY - element.getY());
                return true;
            }
            if (element.contains((int) mouseX, (int) mouseY)) {
                if (multi && !selectedElements.add(element)) {
                    // Shift+click on an already selected element removes it from the group.
                    selectedElements.remove(element);
                    selected = selectedElements.isEmpty() ? null : selectedElements.iterator().next();
                } else {
                    if (!multi) selectOnly(element);
                    selected = element;
                }
                dragging = selected == element && selectedElements.contains(element);
                offsetX = (float) (mouseX - element.getX());
                offsetY = (float) (mouseY - element.getY());
                return true;
            }
        }
        clearSelection();
        return true;
    }

    private static boolean shiftHeld() {
        long window = Mc.windowHandle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    private void selectOnly(HudElement element) {
        selectedElements.clear();
        selectedElements.add(element);
    }

    private void clearSelection() {
        selectedElements.clear();
        selected = null;
        dragging = false;
        resizing = false;
    }

    @Override
    protected Boolean phantomDrag(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (selected == null) return null;
        if (dragging) {
            int x = (int) (mouseX - offsetX);
            int y = (int) (mouseY - offsetY);
            if (snapToGrid) {
                x = Math.round(x / (float) GRID) * GRID;
                y = Math.round(y / (float) GRID) * GRID;
            }
            selected.setPosition(x, y);
        } else if (resizing) {
            int w = (int) (mouseX - selected.getX());
            int h = (int) (mouseY - selected.getY());
            if (snapToGrid) {
                w = Math.max(GRID, Math.round(w / (float) GRID) * GRID);
                h = Math.max(GRID, Math.round(h / (float) GRID) * GRID);
            }
            selected.setSize(w, h);
        }
        return true;
    }

    @Override
    protected Boolean phantomRelease(double mouseX, double mouseY, int button) {
        dragging = false;
        resizing = false;
        return null;
    }

    @Override
    protected Boolean phantomKey(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) { closeEditor(); return true; }
        if (keyCode == GLFW.GLFW_KEY_G) { snapToGrid = !snapToGrid; return true; }
        if (keyCode == GLFW.GLFW_KEY_R) {
            HudManager manager = PhantomClient.hud();
            if (manager != null) manager.resetLayout();
            // The old element objects are gone after a reset; drop them immediately.
            clearSelection();
            return true;
        }
        if (selected == null) return null;
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> applyToSelected(element -> nudge(element, -1, 0));
            case GLFW.GLFW_KEY_RIGHT -> applyToSelected(element -> nudge(element, 1, 0));
            case GLFW.GLFW_KEY_UP -> applyToSelected(element -> nudge(element, 0, -1));
            case GLFW.GLFW_KEY_DOWN -> applyToSelected(element -> nudge(element, 0, 1));
            case GLFW.GLFW_KEY_H -> applyToSelected(element -> element.setEnabled(!element.isEnabled()));
            case GLFW.GLFW_KEY_O -> applyToSelected(element -> element.setAlpha(nextAlpha(element.getAlpha())));
            default -> { return null; }
        }
        return true;
    }

    private void applyToSelected(Consumer<HudElement> action) {
        for (HudElement element : new ArrayList<>(selectedElements)) action.accept(element);
    }

    private void nudge(HudElement element, int dx, int dy) {
        int step = snapToGrid ? GRID : 1;
        element.setPosition(element.getX() + dx * step, element.getY() + dy * step);
    }

    private static float nextAlpha(float current) {
        for (int i = 0; i < ALPHA_STEPS.length; i++) {
            if (Math.abs(current - ALPHA_STEPS[i]) < 0.01F) {
                return ALPHA_STEPS[(i + 1) % ALPHA_STEPS.length];
            }
        }
        return ALPHA_STEPS[0];
    }

    /** Scroll wheel on a selected element adjusts its per-element scale (0.5x-2x). */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (selected != null && scrollY != 0.0D) {
            float factor = scrollY > 0.0D ? 1.1F : 1.0F / 1.1F;
            applyToSelected(element -> element.setScale(element.getScale() * factor));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() { closeEditor(); }

    private void closeEditor() {
        if (PhantomClient.hud() != null) PhantomClient.hud().toggleEditor();
    }
}

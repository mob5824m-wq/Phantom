package com.phantom.client.gui.clickgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Era base for Phantom's screens: keeps the vanilla input overrides out of the
 * version-agnostic GUI code. This variant matches the 1.21.9+ input signatures, where
 * mouse/key/char events became record types ({@link MouseButtonEvent}, {@link KeyEvent},
 * {@link CharacterEvent}). {@code mouseScrolled(double,double,double,double)} is stable in
 * every era, so screens override it directly.
 *
 * <p>26.x removed {@code Screen.render} in the extract-render-state rework: vanilla now calls
 * {@link #extractRenderState(GuiGraphicsExtractor, int, int, float)}. That override bridges the
 * call back to the historical {@link #render(GuiGraphics, int, int, float)} hook (declared here
 * so the shared screens can keep overriding it) with the extractor wrapped in the era shim.
 */
public abstract class PhantomScreen extends Screen {
    protected PhantomScreen(Component title) { super(title); }

    /** Era-agnostic input hooks: return non-null to consume the event, null to fall through to vanilla. */
    protected Boolean phantomClick(double mouseX, double mouseY, int button) { return null; }
    protected Boolean phantomDrag(double mouseX, double mouseY, int button, double dragX, double dragY) { return null; }
    protected Boolean phantomRelease(double mouseX, double mouseY, int button) { return null; }
    protected Boolean phantomKey(int keyCode, int scanCode, int modifiers) { return null; }
    protected Boolean phantomChar(char character, int modifiers) { return null; }

    /**
     * Era-agnostic render hook, mirroring the pre-26.x {@code Screen.render}: draws the vanilla
     * widgets. The background is extracted by vanilla before {@code extractRenderState} runs.
     */
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g.unwrap(), mouseX, mouseY, delta);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        this.render(GuiGraphics.wrap(graphics), mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        Boolean handled = phantomClick(event.x(), event.y(), event.button());
        return handled != null ? handled : super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        Boolean handled = phantomDrag(event.x(), event.y(), event.button(), dragX, dragY);
        return handled != null ? handled : super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        Boolean handled = phantomRelease(event.x(), event.y(), event.button());
        return handled != null ? handled : super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        Boolean handled = phantomKey(event.key(), event.scancode(), event.modifiers());
        return handled != null ? handled : super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        Boolean handled = phantomChar((char) event.codepoint(), 0);
        return handled != null ? handled : super.charTyped(event);
    }
}

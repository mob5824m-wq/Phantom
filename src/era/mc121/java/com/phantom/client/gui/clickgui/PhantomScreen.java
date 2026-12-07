package com.phantom.client.gui.clickgui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Era base for Phantom's screens: keeps the vanilla input overrides out of the
 * version-agnostic GUI code. This variant matches the input signatures of Minecraft
 * 1.21-1.21.8 (primitive mouse/key/char arguments); the 1.21.9+ era has the record-based
 * variant. {@code mouseScrolled(double,double,double,double)} is stable in every era, so
 * screens override it directly.
 */
public abstract class PhantomScreen extends Screen {
    protected PhantomScreen(Component title) { super(title); }

    /** Era-agnostic input hooks: return non-null to consume the event, null to fall through to vanilla. */
    protected Boolean phantomClick(double mouseX, double mouseY, int button) { return null; }
    protected Boolean phantomDrag(double mouseX, double mouseY, int button, double dragX, double dragY) { return null; }
    protected Boolean phantomRelease(double mouseX, double mouseY, int button) { return null; }
    protected Boolean phantomKey(int keyCode, int scanCode, int modifiers) { return null; }
    protected Boolean phantomChar(char character, int modifiers) { return null; }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Boolean handled = phantomClick(mouseX, mouseY, button);
        return handled != null ? handled : super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        Boolean handled = phantomDrag(mouseX, mouseY, button, dragX, dragY);
        return handled != null ? handled : super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        Boolean handled = phantomRelease(mouseX, mouseY, button);
        return handled != null ? handled : super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Boolean handled = phantomKey(keyCode, scanCode, modifiers);
        return handled != null ? handled : super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        Boolean handled = phantomChar(character, modifiers);
        return handled != null ? handled : super.charTyped(character, modifiers);
    }
}

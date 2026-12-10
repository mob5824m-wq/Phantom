package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

/** Accessibility: force vanilla high-contrast mode for text/color; restores your setting when disabled. */
public final class HighContrast extends Module {
    private boolean previous;
    private boolean stored;

    public HighContrast() { super("HighContrast", "Enable high-contrast text and UI colours.", Category.MISC); }

    @Override
    protected void onEnable() {
        if (Mc.mc() == null || Mc.mc().options == null) return;
        previous = Mc.mc().options.highContrast().get();
        stored = true;
        Mc.mc().options.highContrast().set(true);
    }

    @Override
    public void onTick() {
        if (Mc.mc() == null || Mc.mc().options == null) return;
        Mc.mc().options.highContrast().set(true);
    }

    @Override
    protected void onDisable() {
        if (!stored || Mc.mc() == null || Mc.mc().options == null) return;
        Mc.mc().options.highContrast().set(previous);
        stored = false;
    }
}

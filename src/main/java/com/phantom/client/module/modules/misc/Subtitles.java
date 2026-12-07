package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

/** Accessibility: force vanilla spoken-sound subtitles on; restores your setting when disabled. */
public final class Subtitles extends Module {
    private boolean previous;
    private boolean stored;

    public Subtitles() { super("Subtitles", "Show subtitles for sounds; restores your setting when disabled.", Category.MISC); }

    @Override
    protected void onEnable() {
        if (Mc.mc() == null || Mc.mc().options == null) return;
        previous = Mc.mc().options.showSubtitles().get();
        stored = true;
        Mc.mc().options.showSubtitles().set(true);
    }

    @Override
    public void onTick() {
        if (Mc.mc() == null || Mc.mc().options == null) return;
        Mc.mc().options.showSubtitles().set(true);  // re-apply in case the game resets it
    }

    @Override
    protected void onDisable() {
        if (!stored || Mc.mc() == null || Mc.mc().options == null) return;
        Mc.mc().options.showSubtitles().set(previous);
        stored = false;
    }
}

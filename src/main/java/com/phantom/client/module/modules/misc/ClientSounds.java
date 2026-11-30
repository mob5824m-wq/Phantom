package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/** Plays vanilla UI sounds on module toggles and key presses (no audio files). */
public final class ClientSounds extends Module {
    private final BooleanSetting onToggle = bool("On Toggle", true, "Play a sound when this module toggles");
    private final BooleanSetting onKeypress = bool("On Key Press", false, "Play a sound whenever a key is pressed");
    private final NumberSetting pitch = number("Pitch", 1.0, 0.5, 2.0, 0.05, "UI sound pitch");

    public ClientSounds() {
        super("Client Sounds", "Plays vanilla UI sounds on client events", Category.MISC);
        listen(InputEvent.Key.class, this::onKey);
    }

    @Override
    protected void onEnable() { if (onToggle.getValue()) play(); }

    @Override
    protected void onDisable() { if (onToggle.getValue()) play(); }

    private void onKey(InputEvent.Key event) {
        if (onKeypress.getValue() && event != null && event.getAction() == GLFW.GLFW_PRESS) play();
    }

    private void play() {
        if (Mc.mc() == null || Mc.mc().getSoundManager() == null) return;
        SoundInstance sound = SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch.getValue().floatValue(), 0.6F);
        Mc.mc().getSoundManager().play(sound);
    }
}

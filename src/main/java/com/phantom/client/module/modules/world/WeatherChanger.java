package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.multiplayer.ClientLevel;

/** Overrides the client-side weather visuals using verified ClientLevel/Level APIs. */
public final class WeatherChanger extends Module {
    private final ModeSetting weather = mode("Weather", "Clear", new String[]{"Default", "Clear", "Rain", "Thunder"},
            "Client-side weather state to display");

    private ClientLevel savedLevel;
    private boolean savedRain;
    private float savedRainLevel;
    private float savedThunderLevel;
    private boolean hasSaved;

    public WeatherChanger() {
        super("Weather Changer", "Changes the client-side weather visuals", Category.WORLD);
    }

    @Override
    protected void onEnable() {
        ClientLevel level = Mc.level();
        if (level == null || hasSaved) return;
        savedLevel = level;
        savedRain = level.getLevelData().isRaining();
        savedRainLevel = level.getRainLevel(1.0F);
        savedThunderLevel = level.getThunderLevel(1.0F);
        hasSaved = true;
    }

    @Override
    protected void onDisable() {
        ClientLevel level = Mc.level();
        // Only restore on the same level the weather was saved from; after a world
        // change the old ClientLevel is unloaded and writes into it are lost.
        if (level != null && level == savedLevel && hasSaved) {
            level.setRainLevel(savedRainLevel);
            level.setThunderLevel(savedThunderLevel);
            level.getLevelData().setRaining(savedRain);
        }
        savedLevel = null;
        hasSaved = false;
    }

    @Override
    public void onTick() {
        ClientLevel level = Mc.level();
        if (level == null) return;
        if (!hasSaved || level != savedLevel) {
            hasSaved = false;
            onEnable();
            if (!hasSaved) return;
        }
        switch (weather.getValue()) {
            case "Clear" -> {
                level.setRainLevel(0.0F);
                level.setThunderLevel(0.0F);
                level.getLevelData().setRaining(false);
            }
            case "Rain" -> {
                level.setRainLevel(1.0F);
                level.setThunderLevel(0.0F);
                level.getLevelData().setRaining(true);
            }
            case "Thunder" -> {
                level.setRainLevel(1.0F);
                level.setThunderLevel(1.0F);
                level.getLevelData().setRaining(true);
            }
            default -> {
                level.setRainLevel(savedRainLevel);
                level.setThunderLevel(savedThunderLevel);
                level.getLevelData().setRaining(savedRain);
            }
        }
    }
}

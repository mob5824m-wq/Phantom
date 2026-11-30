package com.phantom.client.module.modules.render;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Render2D;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Top-right animated list of enabled modules, ordered by label width. */
public final class ArrayListModule extends Module {
    private final BooleanSetting rainbow = bool("Rainbow", true, "Animate the list colour");
    private final BooleanSetting background = bool("Background", true, "Draw a rounded background behind each entry");
    private final NumberSetting x = wholeNumber("X", 6, 0, 500, "Horizontal offset from the right edge");
    private final NumberSetting y = wholeNumber("Y", 6, 0, 500, "Vertical offset from the top edge");
    private final NumberSetting maxModules = wholeNumber("Max Modules", 16, 1, 64, "Maximum entries shown");
    private final ColorSetting color = color("Color", 0xFFB77BE8, "Static list colour");

    public ArrayListModule() {
        super("ArrayList", "Lists enabled modules in the top-right corner", Category.RENDER);
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (event == null) return;
        List<Module> modules = new ArrayList<>(PhantomClient.MODULES.getVisibleModules());
        if (modules.isEmpty()) return;
        modules.sort(Comparator.comparingInt((Module m) -> Render2D.textWidth(m.getName())).reversed());
        if (modules.size() > maxModules.getValue().intValue()) modules = modules.subList(0, maxModules.getValue().intValue());

        int right = event.graphics().guiWidth() - x.getValue().intValue();
        int top = y.getValue().intValue();
        int lineHeight = Render2D.textHeight() + 4;
        long time = System.currentTimeMillis();
        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            String label = module.getName();
            int width = Render2D.textWidth(label) + 10;
            int rowY = top + i * lineHeight;
            int entryColor = rainbow.getValue() ? animatedColor(time, i) : color.getValue();
            if (background.getValue()) {
                Render2D.roundRect(event.graphics(), right - width, rowY, width, lineHeight - 1, 3, 0x990A0A12);
                Render2D.roundOutline(event.graphics(), right - width, rowY, width, lineHeight - 1, 3, 1,
                        Render2D.withAlpha(entryColor, 160));
            }
            Render2D.text(event.graphics(), label, right - width + 5, rowY + 2, entryColor, false);
        }
    }

    private static int animatedColor(long time, int index) {
        float hue = ((time / 35L + index * 37L) % 360L) / 360.0F;
        float[] rgb = java.awt.Color.getHSBColor(hue, 0.65F, 1.0F).getRGBColorComponents(null);
        int r = (int) (rgb[0] * 255.0F), g = (int) (rgb[1] * 255.0F), b = (int) (rgb[2] * 255.0F);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}

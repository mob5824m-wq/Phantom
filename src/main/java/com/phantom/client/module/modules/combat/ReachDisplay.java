package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;

/** Shows the distance of the most recent attack for a short time. */
public final class ReachDisplay extends Module {
    private final NumberSetting duration;
    private final NumberSetting x;
    private final NumberSetting y;
    private final ColorSetting color;

    private Entity lastTarget;
    private long lastAttack;
    private double distance;

    public ReachDisplay() {
        super("ReachDisplay", "Displays the reach of your last attack", Category.COMBAT);
        duration = number("Duration", 3.0, 0.5, 10.0, 0.5, "Seconds to keep the display visible");
        x = wholeNumber("X", 10, 0, 2000, "Horizontal position");
        y = wholeNumber("Y", 70, 0, 2000, "Vertical position");
        color = color("Color", 0xFF52E0C0, "Text and border color");
        listen(AttackEvent.class, this::onAttack);
    }

    private void onAttack(AttackEvent event) {
        if (event == null || event.target() == null) return;
        long now = System.currentTimeMillis();
        // A module driven attack is also observed by the attack mixin; keep one reading.
        if (event.target() == lastTarget && now - lastAttack < 50L) return;
        lastTarget = event.target();
        lastAttack = now;
        distance = Mc.distanceTo(event.target());
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (event == null || !Mc.inGame()) return;
        if (System.currentTimeMillis() - lastAttack > duration.getValue() * 1000.0) return;
        GuiGraphics g = event.graphics();
        int px = x.getValue().intValue();
        int py = y.getValue().intValue();
        String label = String.format("Reach  %.2f", distance);
        int width = Math.max(70, Render2D.textWidth(label) + 12);
        Render2D.roundRect(g, px, py, width, 18, 4, Render2D.withAlpha(0xFF000000, 140));
        Render2D.roundOutline(g, px, py, width, 18, 4, 1, color.getValue());
        Render2D.text(g, label, px + 6, py + 4, color.getValue(), true);
    }
}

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

/** Counts consecutive successful attacks and draws the current combo. */
public final class ComboCounter extends Module {
    private final NumberSetting timeout;
    private final NumberSetting x;
    private final NumberSetting y;
    private final NumberSetting scale;
    private final ColorSetting color;

    private static int combo;
    private static long lastAttack;
    private Entity lastTarget;
    private long lastEvent;

    public ComboCounter() {
        super("ComboCounter", "Counts consecutive attacks", Category.COMBAT);
        timeout = number("Timeout", 3000.0, 500.0, 10000.0, 100.0, "Milliseconds before the combo resets");
        x = wholeNumber("X", 10, 0, 2000, "Horizontal position");
        y = wholeNumber("Y", 160, 0, 2000, "Vertical position");
        scale = number("Scale", 1.0, 0.5, 2.0, 0.05, "Text scale");
        color = color("Color", 0xFFF0A040, "Combo color");
        listen(AttackEvent.class, this::onAttack);
    }

    /** Current combo, readable by any HUD element. */
    public static int getCombo() { return combo; }

    private void onAttack(AttackEvent event) {
        if (event == null || event.target() == null) return;
        long now = System.currentTimeMillis();
        // Module driven attacks are also observed by the attack mixin.
        if (event.target() == lastTarget && now - lastEvent < 50L) return;
        lastTarget = event.target();
        lastEvent = now;
        lastAttack = now;
        combo++;
    }

    @Override
    public void onTick() {
        if (combo > 0 && System.currentTimeMillis() - lastAttack > timeout.getValue().longValue()) combo = 0;
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (event == null || combo < 2 || !Mc.inGame()) return;
        GuiGraphics g = event.graphics();
        int px = x.getValue().intValue();
        int py = y.getValue().intValue();
        float s = scale.getValue().floatValue();
        String label = combo + " COMBO";
        int width = Render2D.textWidth(label) + 12;
        g.pose().pushPose();
        g.pose().translate(px, py, 0.0F);
        g.pose().scale(s, s, 1.0F);
        g.pose().translate(-px, -py, 0.0F);
        Render2D.roundRect(g, px, py, width, 18, 4, Render2D.withAlpha(0xFF000000, 140));
        Render2D.centeredText(g, label, px + width / 2.0F, py + 4, color.getValue(), true);
        g.pose().popPose();
    }
}

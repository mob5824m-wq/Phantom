package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Draws information about the KillAura target, or the crosshair target. */
public final class TargetHud extends Module {
    private final NumberSetting x;
    private final NumberSetting y;
    private final NumberSetting scale;
    private final ColorSetting color;

    public TargetHud() {
        super("TargetHud", "Displays information about the current target", Category.COMBAT);
        x = wholeNumber("X", 10, 0, 2000, "Horizontal position");
        y = wholeNumber("Y", 120, 0, 2000, "Vertical position");
        scale = number("Scale", 1.0, 0.5, 2.0, 0.05, "Panel scale");
        color = color("Color", 0xFFE05252, "Accent color");
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (event == null || !Mc.inGame()) return;
        Entity target = KillAura.currentTarget;
        if (!isValid(target)) target = crosshairTarget();
        if (!isValid(target)) return;

        GuiGraphics g = event.graphics();
        int px = x.getValue().intValue();
        int py = y.getValue().intValue();
        float s = scale.getValue().floatValue();
        g.pose().pushPose();
        g.pose().translate(px, py, 0.0F);
        g.pose().scale(s, s, 1.0F);
        g.pose().translate(-px, -py, 0.0F);

        int width = 132;
        Render2D.roundRect(g, px, py, width, 46, 5, Render2D.withAlpha(0xFF000000, 150));
        Render2D.roundOutline(g, px, py, width, 46, 5, 1, color.getValue());

        String name = target.getName().getString();
        if (Render2D.textWidth(name) > width - 12) name = name.substring(0, Math.max(0, width / 8)) + "...";
        Render2D.text(g, name, px + 6, py + 5, 0xFFFFFFFF, true);

        float health = target instanceof LivingEntity living ? living.getHealth() : 0.0F;
        float maxHealth = target instanceof LivingEntity living ? living.getMaxHealth() : 1.0F;
        float ratio = maxHealth > 0.0F ? Math.max(0.0F, Math.min(1.0F, health / maxHealth)) : 0.0F;
        Render2D.text(g, String.format("HP %.1f / %.1f", health, maxHealth), px + 6, py + 17, color.getValue(), true);
        Render2D.text(g, String.format("%.1f m", Mc.distanceTo(target)), px + width - 46, py + 17, 0xFFB0B0B0, true);

        int barWidth = width - 12;
        g.fill(px + 6, py + 32, px + 6 + barWidth, py + 37, 0xFF333333);
        g.fill(px + 6, py + 32, px + 6 + (int) (barWidth * ratio), py + 37,
                ratio < 0.3F ? 0xFFFF4444 : color.getValue());
        g.pose().popPose();
    }

    private static boolean isValid(Entity entity) {
        return entity != null && entity.isAlive() && Mc.player() != null && entity != Mc.player();
    }

    /** Entity.pick(...) clips blocks only in 1.21.1, so use a ray/AABB check. */
    private static Entity crosshairTarget() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null) return null;
        double reach = 5.0;
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(reach));
        AABB area = new AABB(eye.x - reach, eye.y - reach, eye.z - reach,
                eye.x + reach, eye.y + reach, eye.z + reach);
        Entity best = null;
        double bestDistance = reach;
        for (Entity entity : Mc.level().getEntities(player, area, e ->
                e instanceof LivingEntity living && living.isAlive() && !living.isDeadOrDying())) {
            Optional<Vec3> hit = entity.getBoundingBox().clip(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.distanceTo(hit.get());
            if (distance < bestDistance && player.hasLineOfSight(entity)) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }
}

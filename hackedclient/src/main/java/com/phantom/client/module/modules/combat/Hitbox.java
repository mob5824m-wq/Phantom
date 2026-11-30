package com.phantom.client.module.modules.combat;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws slightly enlarged entity bounding boxes as a visual overlay. */
public final class Hitbox extends Module {
    private static Hitbox instance;

    private final NumberSetting expand;
    private final NumberSetting range;
    private final BooleanSetting players;
    private final BooleanSetting mobs;
    private final ColorSetting color;

    private Vec3 cameraPos;
    private Matrix4f modelView;
    private Matrix4f projection;
    private boolean hasMatrices;

    public Hitbox() {
        super("Hitbox", "Highlights entity hitboxes with an overlay", Category.COMBAT);
        expand = number("Expand", 0.05, 0.0, 0.5, 0.01, "Visual expansion in blocks");
        range = number("Range", 16.0, 4.0, 64.0, 1.0, "Rendering distance");
        players = bool("Players", true, "Show player hitboxes");
        mobs = bool("Mobs", true, "Show mob and animal hitboxes");
        color = color("Color", 0xFF52E0FF, "Box outline color");
        instance = this;
    }

    /** Visual expansion only; nothing on the server is changed. */
    public static double extraExpansion() {
        return instance != null && instance.isEnabled() ? instance.expand.getValue() : 0.0;
    }

    @Override
    protected void onEnable() { hasMatrices = false; }

    @Override
    protected void onDisable() { hasMatrices = false; }

    /** Capture world matrices here; the GUI projection is only available in Render2D. */
    @Override
    public void onRender3D(Render3DEvent event, float partialTick) {
        if (event == null || !Mc.inGame()) return;
        if (event.modelView() == null || event.projection() == null || event.camera() == null) return;
        Vec3 pos = event.camera().getPosition();
        cameraPos = new Vec3(pos.x, pos.y, pos.z);
        modelView = new Matrix4f(event.modelView());
        projection = new Matrix4f(event.projection());
        hasMatrices = true;
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (!hasMatrices || event == null || !Mc.inGame()) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        AABB area = AABB.ofSize(Mc.player().getEyePosition(), range.getValue() * 2.0,
                range.getValue() * 2.0, range.getValue() * 2.0);
        for (Entity entity : Mc.level().getEntities(Mc.player(), area, this::isValidType)) {
            AABB box = Render3D.expanded(entity.getBoundingBox(), expand.getValue());
            Render3D.drawBox(event.graphics(), box, cameraPos, modelView, projection,
                    width, height, color.getValue(), false, 1);
        }
    }

    private boolean isValidType(Entity entity) {
        if (entity == null || entity == Mc.player() || !entity.isAlive()) return false;
        if (!(entity instanceof LivingEntity living) || living.isDeadOrDying()) return false;
        if (entity instanceof Player) return players.getValue();
        if (entity instanceof Monster || entity instanceof Animal || entity instanceof Mob) return mobs.getValue();
        return false;
    }
}

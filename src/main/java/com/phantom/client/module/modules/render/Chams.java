package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Replaces or supplements the vanilla living-entity model with a projected HUD
 * silhouette. "Chams" cancels RenderLivingEvent.Pre so the body is replaced;
 * "Outline" leaves vanilla rendering untouched. Cancellation is only ever
 * applied while this module is enabled, and listeners are removed by
 * {@link Module#setEnabled(boolean)} on disable, so body rendering is restored
 * reliably. The per-frame set is also cleared on disable and after each HUD
 * draw to avoid stale entities.
 */
public final class Chams extends Module {
    private final ModeSetting mode = mode("Mode", "Outline", new String[]{"Outline", "Chams"}, "Outline adds a HUD silhouette; Chams replaces the model");
    private final BooleanSetting players = bool("Players", true, "Apply to players");
    private final BooleanSetting mobs = bool("Mobs", true, "Apply to mobs");
    private final BooleanSetting self = bool("Self", false, "Apply to the local player");
    private final BooleanSetting corners = bool("Corners", true, "Draw corner accents");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 6, "Silhouette thickness");
    private final ColorSetting color = color("Color", 0xFF66E0FF, "Silhouette colour");

    private final Set<Entity> highlighted = Collections.newSetFromMap(new IdentityHashMap<>());
    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public Chams() {
        super("Chams", "Projected silhouettes for living entities", Category.RENDER);
        listen(RenderLivingEvent.Pre.class, event -> onLivingPre((RenderLivingEvent.Pre<?, ?>) event));
    }

    private void onLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (event == null) return;
        Entity entity = event.getEntity();
        if (!accept(entity)) return;
        highlighted.add(entity);
        if ("Chams".equals(mode.getValue())) event.setCanceled(true);
    }

    private boolean accept(Entity entity) {
        if (entity == null || !Esp.shouldRender(entity)) return false;
        boolean isPlayer = entity instanceof Player;
        if (isPlayer && !players.getValue()) return false;
        if (!isPlayer && !mobs.getValue()) return false;
        if (entity == Mc.player() && !self.getValue()) return false;
        return true;
    }

    @Override
    protected void onEnable() {
        highlighted.clear();
        hasMatrices = false;
    }

    @Override
    protected void onDisable() {
        highlighted.clear();
        hasMatrices = false;
    }

    @Override
    public void onRender3D(Render3DEvent event, float partialTick) {
        if (event == null || event.camera() == null || event.modelView() == null || event.projection() == null) return;
        Vec3 pos = event.camera().getPosition();
        cameraPos = new Vec3(pos.x, pos.y, pos.z);
        modelView = new Matrix4f(event.modelView());
        projection = new Matrix4f(event.projection());
        hasMatrices = true;
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (highlighted.isEmpty() || !hasMatrices || event == null) return;
        ClientLevel level = Mc.level();
        if (level == null) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        try {
            for (Entity entity : highlighted) {
                if (entity == null || entity.isRemoved()) continue;
                Render3D.drawBox(event.graphics(), entity.getBoundingBox(), cameraPos, modelView, projection,
                        width, height, color.getValue(), corners.getValue(), thickness.getValue().intValue());
            }
        } finally {
            highlighted.clear();
        }
    }
}

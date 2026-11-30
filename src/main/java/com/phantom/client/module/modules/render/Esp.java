package com.phantom.client.module.modules.render;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Shared entity-ESP base. It projects bounding boxes onto the HUD and exposes
 * {@link #shouldRender(Entity)} so specialised ESP modules can reuse the same
 * validity checks (alive, loaded, visible, in range).
 */
public class Esp extends Module {
    protected final BooleanSetting showPlayers = bool("Players", true, "Outline other players");
    protected final BooleanSetting showMobs = bool("Mobs", true, "Outline living mobs");
    protected final BooleanSetting showItems = bool("Items", false, "Outline dropped items");
    protected final BooleanSetting showSelf = bool("Self", false, "Outline the local player");
    protected final BooleanSetting cornerMarks = bool("Corners", true, "Draw corner accents instead of a full outline");
    protected final NumberSetting range = number("Range", 96.0, 8.0, 256.0, 1.0, "Maximum render distance in blocks");
    protected final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Outline thickness in pixels");
    protected final ColorSetting playerColor = color("Player Color", 0xFF55E0FF, "Player box colour");
    protected final ColorSetting mobColor = color("Mob Color", 0xFFFF6B6B, "Mob box colour");
    protected final ColorSetting itemColor = color("Item Color", 0xFFFFE266, "Item box colour");

    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public Esp() {
        this("ESP", "Draws visible boxes around nearby entities");
    }

    /** Allows specialised ESP modules to share this behaviour under their own name. */
    protected Esp(String name, String description) {
        super(name, description, Category.RENDER);
    }

    /** Common validity check for entity overlays. */
    public static boolean shouldRender(Entity entity) {
        if (entity == null || entity.isRemoved() || !entity.isAlive()) return false;
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null) return false;
        if (entity.isInvisibleTo(player)) return false;
        return entity.distanceToSqr(player) <= 256.0 * 256.0;
    }

    protected boolean accept(Entity entity) {
        if (!shouldRender(entity)) return false;
        LocalPlayer player = Mc.player();
        if (entity == player && !showSelf.getValue()) return false;
        if (entity instanceof Player) return showPlayers.getValue();
        if (entity instanceof ItemEntity) return showItems.getValue();
        if (entity instanceof Mob) return showMobs.getValue();
        return false;
    }

    protected int colorFor(Entity entity) {
        if (entity instanceof Player) return playerColor.getValue();
        if (entity instanceof ItemEntity) return itemColor.getValue();
        return mobColor.getValue();
    }

    @Override
    protected void onEnable() { hasMatrices = false; }

    @Override
    protected void onDisable() { hasMatrices = false; }

    @Override
    public void onRender3D(Render3DEvent event, float partialTick) {
        if (event == null || event.camera() == null || event.modelView() == null || event.projection() == null) return;
        Vec3 pos = event.camera().getPosition();
        this.cameraPos = new Vec3(pos.x, pos.y, pos.z);
        this.modelView = new Matrix4f(event.modelView());
        this.projection = new Matrix4f(event.projection());
        this.hasMatrices = true;
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (!hasMatrices || event == null) return;
        ClientLevel level = Mc.level();
        if (level == null || Mc.player() == null) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        double maxSq = range.getValue() * range.getValue();
        for (Entity entity : level.entitiesForRendering()) {
            if (!accept(entity) || entity.distanceToSqr(Mc.player()) > maxSq) continue;
            Render3D.drawBox(event.graphics(), entity.getBoundingBox(), cameraPos, modelView, projection,
                    width, height, colorFor(entity), cornerMarks.getValue(), thickness.getValue().intValue());
        }
    }
}

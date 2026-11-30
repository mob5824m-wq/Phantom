package com.phantom.client.module.modules.render;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;

/** Suppresses chosen vanilla screen overlays (water, fire/lava glow, suffocation). */
public final class BlockOverlay extends Module {
    private final ModeSetting mode = mode("Mode", "Water", new String[]{"None", "Water", "Fire", "Lava/Fire", "Block", "All"},
            "Which block screen effects to hide");

    public BlockOverlay() {
        super("Block Overlay", "Hides selected block screen overlays", Category.RENDER);
        listen(RenderBlockScreenEffectEvent.class, this::onOverlay);
    }

    private void onOverlay(RenderBlockScreenEffectEvent event) {
        if (event == null || event.getOverlayType() == null) return;
        String selected = mode.getValue();
        if ("None".equals(selected)) return;
        if ("All".equals(selected)) {
            event.setCanceled(true);
            return;
        }
        RenderBlockScreenEffectEvent.OverlayType type = event.getOverlayType();
        boolean cancel = switch (selected) {
            case "Water" -> type == RenderBlockScreenEffectEvent.OverlayType.WATER;
            case "Fire", "Lava/Fire" -> type == RenderBlockScreenEffectEvent.OverlayType.FIRE;
            case "Block" -> type == RenderBlockScreenEffectEvent.OverlayType.BLOCK;
            default -> false;
        };
        if (cancel) event.setCanceled(true);
    }
}

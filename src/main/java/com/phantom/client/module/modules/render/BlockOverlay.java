package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.ScreenOverlayEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;

/** Suppresses chosen vanilla screen overlays (water, fire/lava glow, suffocation). */
public final class BlockOverlay extends Module {
    private final ModeSetting mode = mode("Mode", "Water", new String[]{"None", "Water", "Fire", "Lava/Fire", "Block", "All"},
            "Which block screen effects to hide");

    public BlockOverlay() {
        super("Block Overlay", "Hides selected block screen overlays", Category.RENDER);
        listen(ScreenOverlayEvent.class, this::onOverlay);
    }

    private void onOverlay(ScreenOverlayEvent event) {
        if (event == null || event.getOverlayType() == null) return;
        String selected = mode.getValue();
        if ("None".equals(selected)) return;
        if ("All".equals(selected)) {
            event.setCancelled(true);
            return;
        }
        ScreenOverlayEvent.OverlayType type = event.getOverlayType();
        boolean cancel = switch (selected) {
            case "Water" -> type == ScreenOverlayEvent.OverlayType.WATER;
            case "Fire", "Lava/Fire" -> type == ScreenOverlayEvent.OverlayType.FIRE;
            case "Block" -> type == ScreenOverlayEvent.OverlayType.BLOCK;
            default -> false;
        };
        if (cancel) event.setCancelled(true);
    }
}

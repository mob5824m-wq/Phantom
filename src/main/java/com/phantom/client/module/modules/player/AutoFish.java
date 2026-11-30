package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Items;

/** Watches the player's bobber for a bite and reels in automatically. */
public final class AutoFish extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 200, 0, 2000,
            "Minimum milliseconds between reel attempts.");
    private final TickTimer timer = new TickTimer();

    private double lastBobberY;
    private boolean tracked;

    public AutoFish() {
        super("AutoFish", "Automatically reels in when a fish bites.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || Mc.level() == null) return;
        LocalPlayer player = Mc.player();
        if (!player.getMainHandItem().is(Items.FISHING_ROD)) {
            tracked = false;
            return;
        }

        FishingHook bobber = findBobber(player);
        if (bobber == null) {
            tracked = false;
            return;
        }

        double y = bobber.getY();
        boolean bite = tracked && lastBobberY - y > 0.08;
        lastBobberY = y;
        tracked = true;
        if (!bite || !timer.tryUse(delay.getValue().longValue())) return;
        Mc.gameMode().useItem(player, InteractionHand.MAIN_HAND);
    }

    private FishingHook findBobber(LocalPlayer player) {
        for (Entity entity : Mc.level().entitiesForRendering()) {
            if (entity.getType() == EntityType.FISHING_BOBBER && entity instanceof FishingHook hook
                    && hook.getPlayerOwner() == player) {
                return hook;
            }
        }
        return null;
    }

    @Override
    protected void onDisable() {
        tracked = false;
    }
}

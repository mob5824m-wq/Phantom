package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

/** Repeats use-item-on while the use key is held. */
public final class FastPlace extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 100, 0, 1000,
            "Milliseconds between placements.");
    private final TickTimer timer = new TickTimer();

    public FastPlace() {
        super("FastPlace", "Places blocks faster while holding use.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || Mc.mc().screen != null) return;
        if (!Mc.mc().options.keyUse.isDown() || !timer.tryUse(delay.getValue().longValue())) return;
        LocalPlayer player = Mc.player();
        if (player.isUsingItem()) return;
        if (Mc.mc().hitResult instanceof BlockHitResult hit) {
            Mc.gameMode().useItemOn(player, InteractionHand.MAIN_HAND, hit);
        } else {
            Mc.gameMode().useItem(player, InteractionHand.MAIN_HAND);
        }
    }
}

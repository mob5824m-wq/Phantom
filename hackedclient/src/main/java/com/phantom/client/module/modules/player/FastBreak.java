package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.world.phys.BlockHitResult;

/** Continues breaking the crosshair block without waiting for manual clicks. */
public final class FastBreak extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 50, 0, 500,
            "Milliseconds between break attempts.");
    private final TickTimer timer = new TickTimer();

    public FastBreak() {
        super("FastBreak", "Breaks blocks faster while holding attack.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || Mc.mc().screen != null) return;
        if (!Mc.mc().options.keyAttack.isDown() || !timer.tryUse(delay.getValue().longValue())) return;
        if (!(Mc.mc().hitResult instanceof BlockHitResult hit)) return;
        Mc.gameMode().continueDestroyBlock(hit.getBlockPos(), hit.getDirection());
    }

    @Override
    protected void onDisable() {
        if (Mc.inGame() && Mc.gameMode() != null) Mc.gameMode().stopDestroyBlock();
    }
}

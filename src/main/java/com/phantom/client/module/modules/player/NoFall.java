package com.phantom.client.module.modules.player;

import com.phantom.client.event.events.PacketEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/** Rewrites movement packets near landing so the server treats the player as grounded. */
public final class NoFall extends Module {
    private final ModeSetting mode = mode("Mode", "Packet", new String[]{"Packet", "None"},
            "Packet rewrites grounded state; None leaves vanilla behaviour.");
    private final NumberSetting threshold = number("Threshold", 3.0, 0.5, 10.0, 0.5,
            "Fall distance at which the ground state is forced.");

    public NoFall() {
        super("NoFall", "Avoids fall damage near the ground.", Category.PLAYER);
        listen(PacketEvent.class, this::onPacket);
    }

    private void onPacket(PacketEvent event) {
        if (!"Packet".equals(mode.getValue()) || !Mc.inGame() || PacketEvent.isBypass()) return;
        if (event.direction() != PacketEvent.Direction.SENT) return;
        LocalPlayer player = Mc.player();
        if (player.onGround() || player.fallDistance <= threshold.getValue()) return;
        if (event.packet() instanceof ServerboundMovePlayerPacket.Pos pos) {
            event.setCancelled(true);
            Mc.sendBypassed(new ServerboundMovePlayerPacket.Pos(pos.getX(player.getX()), pos.getY(player.getY()),
                    pos.getZ(player.getZ()), true));
        } else if (event.packet() instanceof ServerboundMovePlayerPacket.PosRot posRot) {
            event.setCancelled(true);
            Mc.sendBypassed(new ServerboundMovePlayerPacket.PosRot(posRot.getX(player.getX()), posRot.getY(player.getY()),
                    posRot.getZ(player.getZ()), posRot.getYRot(player.getYRot()),
                    posRot.getXRot(player.getXRot()), true));
        } else if (event.packet() instanceof ServerboundMovePlayerPacket.StatusOnly) {
            event.setCancelled(true);
            Mc.sendBypassed(new ServerboundMovePlayerPacket.StatusOnly(true));
        }
    }

    @Override
    public void onTick() {
        if (!"Packet".equals(mode.getValue()) || !Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (!player.onGround() && player.fallDistance > threshold.getValue()) {
            Mc.sendBypassed(new ServerboundMovePlayerPacket.StatusOnly(true));
        }
    }
}

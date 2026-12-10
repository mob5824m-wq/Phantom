package com.phantom.client.event.events;

import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;

/** The player's movement input was (re)computed this tick; modules may rewrite it. */
public record MovementInputUpdateEvent(LocalPlayer getEntity, PlayerInput getInput) {}

package com.phantom.client.event.events;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;

public record MovementInputUpdateEvent(LocalPlayer getEntity, Input getInput) {}

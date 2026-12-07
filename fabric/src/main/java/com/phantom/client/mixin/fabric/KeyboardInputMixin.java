package com.phantom.client.mixin.fabric;

import com.phantom.client.util.Mc;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires the movement-input event when vanilla finishes recomputing keyboard input, so module
 * changes apply before the player consumes them. Targets {@link KeyboardInput#tick} by name only:
 * the signature differs per version ({@code tick(boolean,float)} before 1.21.4, argless after),
 * and in 1.21.1 this is the same point the old {@code LocalPlayer.aiStep} hook observed.
 */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void phantom$movementInput(CallbackInfo ci) {
        Mc.postMovementInput();
    }
}

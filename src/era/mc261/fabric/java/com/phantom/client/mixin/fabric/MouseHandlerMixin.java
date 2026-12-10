package com.phantom.client.mixin.fabric;

import com.phantom.client.FabricClient;
import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.MouseScrollEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void phantom$onPress(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (window == com.phantom.client.util.Mc.windowHandle()) {
            FabricClient.HOOKS.onMouse(info.button(), action);
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void phantom$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (window == com.phantom.client.util.Mc.windowHandle()) {
            double delta = client.options.discreteMouseScroll().get() ? Math.signum(vertical) : vertical;
            MouseScrollEvent event = new MouseScrollEvent(delta * client.options.mouseWheelSensitivity().get());
            PhantomClient.EVENTS.post(event);
            if (event.isCancelled()) ci.cancel();
        }
    }
}

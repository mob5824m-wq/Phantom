package com.phantom.client.mixin.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.LivingRenderEvent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    // 1.21.2+ renders from an EntityRenderState without an entity back-reference, so this legacy
    // signature no longer exists there; require = 0 keeps those versions from crashing on apply
    // (Chams' body-hiding is NeoForge-only until a state-based hook replaces this).
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void phantom$livingPre(LivingEntity entity, float yaw, float partialTick, PoseStack pose,
                                   MultiBufferSource buffers, int light, CallbackInfo ci) {
        LivingRenderEvent event = new LivingRenderEvent(entity);
        PhantomClient.EVENTS.post(event);
        if (event.isCancelled()) ci.cancel();
    }
}

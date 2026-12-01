package com.phantom.client.mixin.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.NameTagEvent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldShowName(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean phantom$showName(EntityRenderer<?> renderer, Entity entity, Operation<Boolean> original,
                                     @Share("phantomName") LocalRef<Component> name) {
        NameTagEvent event = new NameTagEvent(entity, entity.getDisplayName());
        PhantomClient.EVENTS.post(event);
        name.set(event.getContent());
        return switch (event.visibility()) {
            case SHOW -> true;
            case HIDE -> false;
            case DEFAULT -> original.call(renderer, entity);
        };
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;renderNameTag(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V"))
    private void phantom$name(EntityRenderer<?> renderer, Entity entity, Component content, PoseStack pose,
                              MultiBufferSource buffers, int light, float partialTick, Operation<Void> original,
                              @Share("phantomName") LocalRef<Component> name) {
        original.call(renderer, entity, name.get() != null ? name.get() : content, pose, buffers, light, partialTick);
    }
}

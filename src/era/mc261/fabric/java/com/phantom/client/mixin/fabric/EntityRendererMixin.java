package com.phantom.client.mixin.fabric;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.NameTagEvent;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.21.2+ variant. Nameplate visibility is decided by {@code shouldShowName(Entity, double)} and
 * the tag itself renders from an {@code EntityRenderState} with no entity back-reference, so only
 * the visibility decision is wrapped here; custom name content stays a 1.21.1-era capability.
 * Wrapping the method itself (instead of its call site) keeps this independent of how the
 * renderer's {@code render} signature evolves between these versions.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @WrapMethod(method = "shouldShowName")
    private boolean phantom$showName(Entity entity, double distance, Operation<Boolean> original) {
        NameTagEvent event = new NameTagEvent(entity, entity.getDisplayName());
        PhantomClient.EVENTS.post(event);
        return switch (event.visibility()) {
            case SHOW -> true;
            case HIDE -> false;
            case DEFAULT -> original.call(entity, distance);
        };
    }
}

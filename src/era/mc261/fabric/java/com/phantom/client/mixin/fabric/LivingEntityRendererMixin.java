package com.phantom.client.mixin.fabric;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 26.x no longer ships {@code MultiBufferSource} or the pre-1.21.2 entity-based {@code render}
 * overload, so this mixin is a compile-safe no-op placeholder on the 26.x era.
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
}

package io.github.herdesiress.halftime.mixin;

import io.github.herdesiress.halftime.minecraft.LiveHooks;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LevelRenderer.class)
abstract class EntityDistanceMixin {
    @ModifyArg(method = "extractVisibleEntities",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setViewScale(D)V"))
    private double halftime$entityRange(double original) {
        return LiveHooks.limitEntityDistance(original);
    }
}

package io.github.herdesiress.halftime.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import io.github.herdesiress.halftime.minecraft.LiveHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FramerateLimitTracker.class)
abstract class FrameLimitMixin {
    @ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
    private int halftime$limit(int original) {
        return LiveHooks.limitFps(original);
    }
}

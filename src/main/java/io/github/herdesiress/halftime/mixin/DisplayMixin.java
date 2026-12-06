package io.github.herdesiress.halftime.mixin;

import com.mojang.blaze3d.platform.Window;
import io.github.herdesiress.halftime.minecraft.LiveHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
abstract class DisplayMixin {
    @Inject(method = "updateDisplay", at = @At("RETURN"), require = 1)
    private void halftime$afterDisplayUpdate(CallbackInfo callback) {
        LiveHooks.markSwap();
    }
}

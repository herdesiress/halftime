package io.github.herdesiress.halftime.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.herdesiress.halftime.minecraft.LiveHooks;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = RenderSystem.class, priority = 900)
abstract class SwapMixin {
    @Redirect(method = "flipFrame", at = @At(value = "INVOKE",
        target = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V", remap = false), remap = false)
    private static void halftime$swap(long window) {
        GLFW.glfwSwapBuffers(window);
        LiveHooks.markSwap();
    }
}

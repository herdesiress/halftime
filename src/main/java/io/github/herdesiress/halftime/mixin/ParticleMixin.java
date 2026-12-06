package io.github.herdesiress.halftime.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.herdesiress.halftime.minecraft.LiveHooks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ParticleStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class ParticleMixin {
    @ModifyReturnValue(method = "calculateParticleLevel", at = @At("RETURN"))
    private ParticleStatus halftime$particleQuality(ParticleStatus original) {
        return LiveHooks.limitParticles(original);
    }
}

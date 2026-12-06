package io.github.herdesiress.halftime.minecraft;

import io.github.herdesiress.halftime.capture.FrameRing;
import io.github.herdesiress.halftime.control.Adjustments;
import net.minecraft.server.level.ParticleStatus;

public final class LiveHooks {
    static final FrameRing FRAMES = new FrameRing();
    static boolean recording;
    static Adjustments live = Adjustments.NONE;

    private LiveHooks() {}

    public static void markSwap() {
        if (recording) FRAMES.mark();
    }

    public static int limitFps(int vanilla) {
        return Math.min(vanilla, live.cap());
    }

    public static ParticleStatus limitParticles(ParticleStatus vanilla) {
        if (!live.particles()) return vanilla;
        return vanilla == ParticleStatus.ALL ? ParticleStatus.DECREASED : ParticleStatus.MINIMAL;
    }

    public static double limitEntityDistance(double vanilla) {
        return vanilla * live.entityScale();
    }
}

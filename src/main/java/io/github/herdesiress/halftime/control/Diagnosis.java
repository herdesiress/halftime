package io.github.herdesiress.halftime.control;

import io.github.herdesiress.halftime.capture.FrameWindow.Summary;
import io.github.herdesiress.halftime.capture.JvmSensors.Sample;

public record Diagnosis(Cause cause, double confidence, double targetMs, State state) {
    public Diagnosis {
        if ((state == State.DEGRADED) != (cause != null)) {
            throw new IllegalArgumentException("Only degraded states have a cause");
        }
    }
    public enum State { STABLE, DEGRADED, INSUFFICIENT_DATA }
    public enum Cause { GC, THERMAL, GPU, RENDER_CPU, SERVER_TICK, CLIENT_TICK, CHUNKS, MEMORY, BACKGROUND, UNKNOWN }

    public Diagnosis(Cause cause, double confidence, double targetMs) {
        this(cause, confidence, targetMs, State.DEGRADED);
    }

    public static Diagnosis classify(Summary frames, Sample vm, GameSample game, SystemSample system, double baselineMs) {
        double period = 1000.0 / game.settings().targetFps();
        double target = Math.max(period * 1.35, Math.min(period * 1.8, baselineMs * 1.2));
        if (frames.frames() < 12) return new Diagnosis(null, 0, target, State.INSUFFICIENT_DATA);
        boolean degrading = frames.p95() > target || frames.stutters() >= 2 || frames.p99() > target * 1.25;
        if (!degrading) return new Diagnosis(null, .9, target, State.STABLE);
        if (vm.pauses().max() >= Math.max(4, period * .35)) return new Diagnosis(Cause.GC, .85, target);
        if (system.thermal() >= 2) return new Diagnosis(Cause.THERMAL, .7, target);
        if (system.memoryPressure() >= 2) return new Diagnosis(Cause.MEMORY, .65, target);
        if (game.workload().serverTickMs() >= 50) return new Diagnosis(Cause.SERVER_TICK, .7, target);
        if (game.workload().clientTickMs() >= period * .75) return new Diagnosis(Cause.CLIENT_TICK, .7, target);
        if (game.workload().chunkQueue() >= 8) return new Diagnosis(Cause.CHUNKS, .65, target);
        if (vm.renderCpuPercent() >= 87) return new Diagnosis(Cause.RENDER_CPU, .75, target);
        if (system.gpu() >= 92) return new Diagnosis(Cause.GPU, .75, target);
        if (system.background() >= 70 && system.busiestCore() >= 95) return new Diagnosis(Cause.BACKGROUND, .6, target);
        if (vm.heapMax() > 0 && (double) vm.heapUsed() / vm.heapMax() >= .93) {
            return new Diagnosis(Cause.MEMORY, .5, target);
        }
        return new Diagnosis(Cause.UNKNOWN, .25, target);
    }
}

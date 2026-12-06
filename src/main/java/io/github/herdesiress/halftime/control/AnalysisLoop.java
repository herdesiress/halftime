package io.github.herdesiress.halftime.control;

import io.github.herdesiress.halftime.capture.FrameRing;
import io.github.herdesiress.halftime.capture.FrameWindow;
import io.github.herdesiress.halftime.capture.JvmSensors;
import io.github.herdesiress.halftime.telemetry.Sidecar;
import io.github.herdesiress.halftime.telemetry.Telemetry;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;

public final class AnalysisLoop implements AutoCloseable {
    private final Config config;
    private final FrameRing ring;
    private final Logger logger;
    private final Telemetry telemetry;
    private final JvmSensors jvm;
    private final Sidecar sidecar;
    private final OutcomeStats learning;
    private final Controller controller;
    private final AnalysisScheduler scheduler = new AnalysisScheduler();
    private final AtomicBoolean reset = new AtomicBoolean();
    private final AtomicLong generation = new AtomicLong();
    private final long[] slice = new long[4096];
    private final FrameWindow window = new FrameWindow();
    private volatile GameSample game = GameSample.EMPTY;
    private volatile Config.Mode mode;
    private volatile boolean export;
    private volatile Publication publication = Publication.EMPTY;
    private volatile boolean failed;
    private long cursor;
    private long previous;
    private long lastLog;
    private String lastAction = "";
    private Diagnosis.Cause lastCause;
    private Diagnosis.State lastState;
    private String baselineContext = "";
    private double baseline;
    private long lastGeneration;

    public AnalysisLoop(Path directory, Config config, FrameRing ring, Logger logger) throws IOException {
        this.config = config;
        this.ring = ring;
        this.logger = logger;
        mode = config.mode();
        learning = new OutcomeStats(directory.resolve("profiles.properties"));
        controller = new Controller(config, learning);
        telemetry = new Telemetry(directory, config.thresholdMs());
        sidecar = new Sidecar(directory.resolve("system.properties"), logger);
        jvm = new JvmSensors(logger);
        scheduler.start(this::run);
    }

    public void setGame(GameSample snapshot) { game = snapshot; }
    public Config.Mode mode() { return mode; }
    public Publication publication() { return publication; }

    public boolean setMode(Config.Mode next) {
        if (failed) return false;
        export = false;
        mode = next;
        generation.incrementAndGet();
        publication = Publication.EMPTY;
        return true;
    }

    public boolean export(boolean next) {
        if (failed) return false;
        export = next;
        return true;
    }
    public boolean capturing() { return export; }
    public String report() { return telemetry.report(); }
    public void reset() { reset.set(true); }

    private void run() {
        try {
            analyze();
        } catch (IOException | RuntimeException | LinkageError error) {
            failed = true;
            export = false;
            mode = Config.Mode.OFF;
            publication = Publication.EMPTY;
            scheduler.stop();
            logger.error("Halftime disabled after an internal error", error);
        }
    }

    private void analyze() throws IOException {
        GameSample sample = game;
        Config.Mode selected = mode;
        long revision = generation.get();
        long now = System.nanoTime();
        if (lastGeneration != revision) {
            lastGeneration = revision;
            controller.clear();
            if (!telemetry.exporting()) {
                cursor = ring.position();
                previous = 0;
            }
        }
        if (reset.getAndSet(false)) {
            learning.reset();
            controller.clear();
        }
        boolean requested = export;
        if (requested && !telemetry.exporting()) {
            cursor = ring.position();
            previous = 0;
            telemetry.startExport(selected.name().toLowerCase(Locale.ROOT));
        }
        if (selected != Config.Mode.OFF || telemetry.exporting()) consume();
        if (!requested && telemetry.exporting()) telemetry.finishExport();
        else telemetry.flushFrames();
        var frames = window.summarize(config.thresholdMs());
        if (selected == Config.Mode.OFF) {
            publication = Publication.EMPTY;
            controller.clear();
            telemetry.clearJournal();
            if (!requested) {
                previous = 0;
                cursor = ring.position();
            }
            return;
        }
        var vm = jvm.sample(now, sample.workload().renderThread());
        if (!baselineContext.equals(sample.scene().context())) {
            baselineContext = sample.scene().context();
            baseline = 1000.0 / sample.settings().targetFps();
        }
        var system = config.sidecar() ? sidecar.read() : SystemSample.EMPTY;
        var diagnosis = Diagnosis.classify(frames, vm, sample, system, baseline);
        if (diagnosis.state() == Diagnosis.State.STABLE && sample.scene().eligible()) {
            baseline = baseline * .97 + frames.p95() * .03;
        }
        var decision = controller.update(now, sample, frames, diagnosis, selected == Config.Mode.ACTIVE);
        Adjustments next = decision.overrides();
        if (next.equals(Adjustments.NONE)) telemetry.clearJournal();
        else telemetry.journal(sample);
        if (selected == mode && revision == generation.get() && !failed) {
            publication = new Publication(sample, next, now + 3_000_000_000L, String.format(Locale.ROOT,
                "%s | p99 %.1f ms | 1%% low %.1f FPS | %d stutters | %s (%.0f%%) | %s",
                selected.name().toLowerCase(Locale.ROOT), frames.p99(), frames.low1(), frames.stutters(),
                diagnosis.state() == Diagnosis.State.DEGRADED ? diagnosis.cause() : diagnosis.state(), diagnosis.confidence() * 100, decision.message()));
        }
        if (!decision.message().equals(lastAction) || diagnosis.cause() != lastCause || diagnosis.state() != lastState || now - lastLog > 10_000_000_000L) {
            telemetry.decision(sample, frames, vm, diagnosis, decision.message());
            lastAction = decision.message();
            lastCause = diagnosis.cause();
            lastState = diagnosis.state();
            lastLog = now;
        }
        learning.save();
    }

    private void consume() throws IOException {
        long limit = ring.position();
        if (limit - cursor >= FrameRing.CAPACITY) {
            cursor = limit - FrameRing.CAPACITY + 1;
            previous = 0;
        }
        while (cursor < limit) {
            int read = ring.read(cursor, limit, slice);
            if (read == 0) {
                cursor = limit;
                previous = 0;
                return;
            }
            cursor += read;
            for (int index = 0; index < read; index++) {
                long end = slice[index];
                if (previous != 0 && end > previous) {
                    long duration = end - previous;
                    window.add(duration);
                    telemetry.frame(end, duration);
                }
                previous = end;
            }
        }
    }

    @Override
    public void close() {
        mode = Config.Mode.OFF;
        publication = Publication.EMPTY;
        scheduler.stop();
        try {
            if (!scheduler.awaitStop()) return;
            if (telemetry.exporting()) consume();
            telemetry.clearJournal();
            telemetry.close();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (IOException error) {
            logger.warn("Could not close Halftime telemetry", error);
        } finally {
            jvm.close();
        }
    }

    public record Publication(GameSample game, Adjustments overrides, long expiresAt, String status) {
        static final Publication EMPTY = new Publication(GameSample.EMPTY, Adjustments.NONE, 0, "idle");
    }
}

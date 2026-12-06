package io.github.herdesiress.halftime.telemetry;

import io.github.herdesiress.halftime.capture.FrameWindow.Summary;
import io.github.herdesiress.halftime.capture.JvmSensors.Sample;
import io.github.herdesiress.halftime.control.Diagnosis;
import io.github.herdesiress.halftime.control.GameSample;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Locale;
import java.util.Properties;
import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE;

public final class Telemetry implements AutoCloseable {
    private final Path directory;
    private final Path recovery;
    private final long anchorNanos = System.nanoTime();
    private final long anchorEpoch = System.currentTimeMillis() * 1_000_000L;
    private final double threshold;
    private BufferedWriter decisions;
    private BufferedWriter frames;
    private Path captureFile;
    private CaptureStats captureStats;
    private volatile String lastReport = "No completed frame capture";

    public Telemetry(Path directory, double threshold) throws IOException {
        this.directory = directory;
        this.threshold = threshold;
        recovery = directory.resolve("recovery.properties");
        Path log = directory.resolve("decisions.tsv");
        if (Files.exists(log) && Files.size(log) > 4_000_000) {
            Files.move(log, directory.resolve("decisions.previous.tsv"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        decisions = Files.newBufferedWriter(log, CREATE, APPEND);
        if (Files.deleteIfExists(recovery)) {
            decisions.write(Instant.now() + "\tPrevious session ended with runtime overrides. Vanilla settings are loaded.\n");
            decisions.flush();
        }
    }

    public void journal(GameSample baseline) throws IOException {
        if (Files.exists(recovery)) return;
        var values = new Properties();
        values.setProperty("cap", Integer.toString(baseline.settings().userCap()));
        values.setProperty("particles", Integer.toString(baseline.settings().particles()));
        values.setProperty("entity_distance", Double.toString(baseline.settings().entityDistance()));
        PropertiesStore.write(recovery, values);
    }

    public void clearJournal() throws IOException {
        Files.deleteIfExists(recovery);
    }

    public void decision(GameSample game, Summary frame, Sample vm, Diagnosis diagnosis, String action) throws IOException {
        decisions.write(String.format(Locale.ROOT,
            "%s\t%s\t%s\t%.2f\t%s\tp95=%.2f p99=%.2f p999=%.2f low1=%.1f low01=%.1f stutters=%d/%d"
                + "\theap=%d/%d/%d alloc=%.0f gc=%d/%d/%d renderCPU=%.1f"
                + "\tclientTick=%.1f serverTick=%.1f chunks=%d entities=%d globalBE=%d particles=%d%n",
            Instant.now(), game.scene().context(), diagnosis.state() == Diagnosis.State.DEGRADED ? diagnosis.cause() : diagnosis.state(), diagnosis.confidence(), action,
            frame.p95(), frame.p99(), frame.p999(), frame.low1(), frame.low01(), frame.stutters(), frame.frames(),
            vm.heapUsed(), vm.heapCommitted(), vm.heapMax(), vm.allocationBytesPerSecond(),
            vm.pauses().count(), vm.pauses().total(), vm.pauses().max(), vm.renderCpuPercent(),
            game.workload().clientTickMs(), game.workload().serverTickMs(), game.workload().chunkQueue(), game.workload().entities(),
            game.workload().globalBlockEntities(), game.workload().liveParticles()));
        decisions.flush();
    }

    public boolean exporting() { return frames != null; }
    public String report() { return lastReport; }

    public void startExport(String mode) throws IOException {
        captureFile = Files.createTempFile(directory, mode + "-frames-", ".csv");
        captureStats = new CaptureStats();
        frames = Files.newBufferedWriter(captureFile);
        frames.write("end_epoch_ns,frame_ms,stutter,gc_overlap_ms,system_sample_end_ns,evidence\n");
    }

    public void finishExport() throws IOException {
        if (frames == null) return;
        frames.close();
        frames = null;
        String report = captureStats.report(captureFile.getFileName().toString(), threshold);
        Files.writeString(captureFile.resolveSibling(captureFile.getFileName() + ".txt"), report + "\n");
        lastReport = report;
        captureStats = null;
    }

    public void frame(long end, long duration) throws IOException {
        if (frames == null) return;
        double ms = duration / 1_000_000.0;
        frames.write(Long.toString(anchorEpoch + end - anchorNanos));
        frames.write(',');
        frames.write(Double.toString(ms));
        captureStats.add(ms, ms > threshold);
        frames.write(ms > threshold ? ",1,,,\n" : ",0,,,\n");
    }

    public void flushFrames() throws IOException {
        if (frames != null) frames.flush();
    }

    @Override
    public void close() throws IOException {
        try {
            finishExport();
        } finally {
            if (decisions != null) {
                decisions.close();
                decisions = null;
            }
        }
    }
}

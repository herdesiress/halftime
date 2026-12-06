package io.github.herdesiress.halftime.telemetry;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CaptureTest {
    @TempDir
    Path directory;

    @Test
    void producesStandaloneOffModeReport() throws Exception {
        try (var telemetry = new Telemetry(directory, 33.3)) {
            telemetry.startExport("off");
            for (int index = 1; index <= 99; index++) telemetry.frame(index * 16_000_000L, 16_000_000L);
            telemetry.frame(99 * 16_000_000L + 80_000_000L, 80_000_000L);
            telemetry.finishExport();
            try (var entries = Files.list(directory)) {
                var csv = entries.filter(path -> path.toString().endsWith(".csv")).findFirst().orElseThrow();
                assertTrue(csv.getFileName().toString().startsWith("off-frames-"));
                assertEquals(101, Files.readAllLines(csv).size());
                assertTrue(telemetry.report().contains("p99 16.00 ms | p99.9 80.00 ms | 1% low 12.5 FPS"));
                assertEquals(telemetry.report() + "\n", Files.readString(csv.resolveSibling(csv.getFileName() + ".txt")));
            }
        }
    }
}

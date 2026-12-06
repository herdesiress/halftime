package io.github.herdesiress.halftime;

import io.github.herdesiress.halftime.capture.FrameRing;
import io.github.herdesiress.halftime.capture.FrameWindow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class FrameStatsTest {
    @Test
    void rejectsOverwrittenFrames() {
        var ring = new FrameRing();
        for (int index = 0; index < FrameRing.CAPACITY + 12; index++) ring.mark();
        var values = new long[12];
        long end = ring.position();
        assertEquals(0, ring.read(0, end, values));
        assertEquals(12, ring.read(end - 12, end, values));
        assertTrue(values[11] >= values[0]);
    }

    @Test
    void reportsTailAndStutters() {
        var frames = new FrameWindow();
        for (int index = 0; index < 99; index++) frames.add(16_000_000);
        frames.add(80_000_000);
        var result = frames.summarize(33.3);
        assertEquals(100, result.frames());
        assertEquals(1, result.stutters());
        assertEquals(16, result.p99());
        assertEquals(80, result.p999());
        assertEquals(12.5, result.low1());
    }
}

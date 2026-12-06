package io.github.herdesiress.halftime.telemetry;

import java.util.Locale;

final class CaptureStats {
    private static final int OVERFLOW = 10_000;
    private final long[] count = new long[OVERFLOW + 1];
    private final double[] sum = new double[OVERFLOW + 1];
    private long frames;
    private long stutters;
    private double totalMs;

    void add(double ms, boolean stutter) {
        int bin = Math.min(OVERFLOW, (int) (ms * 10));
        count[bin]++;
        sum[bin] += ms;
        frames++;
        if (stutter) stutters++;
        totalMs += ms;
    }

    String report(String filename, double threshold) {
        if (frames == 0) return filename + ": no frame intervals recorded";
        return String.format(Locale.ROOT,
            "%s: %,d frames | %.2f stutters/min above %.1f ms | p99 %.2f ms | p99.9 %.2f ms | 1%% low %.1f FPS | 0.1%% low %.1f FPS",
            filename, frames, stutters * 60_000 / totalMs, threshold, percentile(.99), percentile(.999), low(.01), low(.001));
    }

    private double percentile(double fraction) {
        long rank = (long) Math.ceil(frames * fraction);
        for (int bin = 0; bin < count.length; bin++) {
            rank -= count[bin];
            if (rank <= 0) return sum[bin] / count[bin];
        }
        throw new IllegalStateException("Percentile is outside the capture");
    }

    private double low(double fraction) {
        long wanted = (long) Math.ceil(frames * fraction);
        long remaining = wanted;
        double duration = 0;
        for (int bin = count.length - 1; remaining > 0; bin--) {
            if (count[bin] == 0) continue;
            long take = Math.min(remaining, count[bin]);
            duration += (sum[bin] / count[bin]) * take;
            remaining -= take;
        }
        return wanted * 1000.0 / duration;
    }
}

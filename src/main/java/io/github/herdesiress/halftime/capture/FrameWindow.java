package io.github.herdesiress.halftime.capture;

import java.util.Arrays;

public final class FrameWindow {
    private final long[] durations = new long[FrameRing.CAPACITY];
    private int size;

    public void add(long nanos) {
        if (nanos > 0 && size < durations.length) durations[size++] = nanos;
    }

    public Summary summarize(double thresholdMs) {
        if (size == 0) return Summary.EMPTY;
        Arrays.sort(durations, 0, size);
        int stutters = 0;
        for (int i = size - 1; i >= 0 && durations[i] > thresholdMs * 1e6; i--) stutters++;
        Summary result = new Summary(size, percentile(.50), percentile(.95), percentile(.99), percentile(.999),
            low(.01), low(.001), stutters);
        size = 0;
        return result;
    }

    private double percentile(double fraction) {
        return durations[(int) Math.ceil(size * fraction) - 1] / 1e6;
    }

    private double low(double fraction) {
        int count = (int) Math.ceil(size * fraction);
        double total = 0;
        for (int i = size - count; i < size; i++) total += durations[i];
        return 1e9 * count / total;
    }

    public record Summary(int frames, double p50, double p95, double p99, double p999,
                          double low1, double low01, int stutters) {
        public static final Summary EMPTY = new Summary(0, 0, 0, 0, 0, 0, 0, 0);

        public double stutterRate() {
            return frames == 0 ? 0 : (double) stutters / frames;
        }
    }
}

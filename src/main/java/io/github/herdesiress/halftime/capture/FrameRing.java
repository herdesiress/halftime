package io.github.herdesiress.halftime.capture;

public final class FrameRing {
    public static final int CAPACITY = 1 << 15;

    private final long[] timestamps = new long[CAPACITY];
    private volatile long published;
    private long next;

    public void mark() {
        timestamps[(int) next & (CAPACITY - 1)] = System.nanoTime();
        published = ++next;
    }

    public long position() {
        return published;
    }

    public int read(long cursor, long limit, long[] target) {
        int length = (int) Math.min(target.length, limit - cursor);
        for (int i = 0; i < length; i++) {
            target[i] = timestamps[(int) (cursor + i) & (CAPACITY - 1)];
        }
        return published - cursor < CAPACITY ? length : 0;
    }
}

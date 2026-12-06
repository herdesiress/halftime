package io.github.herdesiress.halftime.control;

public record SystemSample(int thermal, int memoryPressure, double gpu, double busiestCore, double background) {
    public static final SystemSample EMPTY = new SystemSample(-1, -1, -1, -1, -1);
}

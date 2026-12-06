package io.github.herdesiress.halftime.control;

public record GameSample(Scene scene, Settings settings, Workload workload) {
    public static final GameSample EMPTY = new GameSample(new Scene(0, "", false),
        new Settings(60, 0, 0, 1), new Workload(0, 0, -1, -1, -1, -1, -1));

    public record Scene(long epoch, String context, boolean eligible) {}

    public record Settings(int targetFps, int userCap, int particles, double entityDistance) {}

    public record Workload(long renderThread, double clientTickMs, double serverTickMs, int chunkQueue,
                           int entities, int globalBlockEntities, int liveParticles) {}
}

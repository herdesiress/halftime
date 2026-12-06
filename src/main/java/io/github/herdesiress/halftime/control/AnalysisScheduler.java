package io.github.herdesiress.halftime.control;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class AnalysisScheduler {
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(job -> {
        Thread thread = new Thread(job, "Halftime analysis");
        thread.setDaemon(true);
        return thread;
    });

    void start(Runnable analyze) {
        worker.scheduleWithFixedDelay(analyze, 1, 1, TimeUnit.SECONDS);
    }

    void stop() {
        worker.shutdown();
    }

    boolean awaitStop() throws InterruptedException {
        if (worker.awaitTermination(1, TimeUnit.SECONDS)) return true;
        worker.shutdownNow();
        return worker.awaitTermination(1, TimeUnit.SECONDS);
    }
}

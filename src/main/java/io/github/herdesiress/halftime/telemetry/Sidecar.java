package io.github.herdesiress.halftime.telemetry;

import io.github.herdesiress.halftime.control.SystemSample;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.slf4j.Logger;

public final class Sidecar {
    private final Path file;
    private final Logger logger;
    private boolean warned;

    public Sidecar(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    public SystemSample read() {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > 4096) return SystemSample.EMPTY;
            Properties data = PropertiesStore.read(file);
            long age = System.currentTimeMillis() - Long.parseLong(data.getProperty("epoch_ms"));
            if (age < -1000 || age > 5000) return SystemSample.EMPTY;
            var sample = new SystemSample((int) value(data, "thermal", 3), (int) value(data, "memory_pressure", 3),
                value(data, "gpu_percent", 100), value(data, "busiest_core_percent", 100),
                value(data, "background_cpu_percent", 10000));
            warned = false;
            return sample;
        } catch (IOException | IllegalArgumentException | NullPointerException error) {
            if (!warned) logger.warn("Ignoring invalid Halftime sidecar data: {}", error.toString());
            warned = true;
            return SystemSample.EMPTY;
        }
    }

    private static double value(Properties data, String key, double max) {
        String text = data.getProperty(key);
        if (text == null) return -1;
        double result = Double.parseDouble(text);
        return result >= 0 && result <= max ? result : -1;
    }
}

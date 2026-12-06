package io.github.herdesiress.halftime.control;

import io.github.herdesiress.halftime.telemetry.PropertiesStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public record Config(Mode mode, double thresholdMs, int recoverySeconds, int cooldownSeconds,
                     boolean cap, boolean particles, boolean entities, boolean sidecar,
                     double capCost, double particleCost, double entityCost) {
    public enum Mode { OFF, MONITOR, ACTIVE }

    public static Config load(Path path) throws IOException {
        if (!Files.exists(path)) Files.writeString(path, """
            mode=monitor
            stutter_ms=33.3
            recovery_seconds=25
            cooldown_seconds=30
            cap=true
            particles=true
            entities=true
            sidecar=false
            cap_cost=1
            particle_cost=2
            entity_cost=3
            """);
        Properties p = PropertiesStore.read(path);
        return new Config(Mode.valueOf(p.getProperty("mode", "monitor").strip().toUpperCase(Locale.ROOT)),
            number(p, "stutter_ms", 33.3, 5, 1000),
            (int) number(p, "recovery_seconds", 25, 20, 300),
            (int) number(p, "cooldown_seconds", 30, 5, 600),
            enabled(p, "cap", true), enabled(p, "particles", true), enabled(p, "entities", true),
            enabled(p, "sidecar", false), number(p, "cap_cost", 1, .1, 100),
            number(p, "particle_cost", 2, .1, 100), number(p, "entity_cost", 3, .1, 100));
    }

    private static boolean enabled(Properties values, String key, boolean fallback) {
        String text = values.getProperty(key, Boolean.toString(fallback)).strip();
        if (!text.equalsIgnoreCase("true") && !text.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException(key + " must be true or false");
        }
        return Boolean.parseBoolean(text);
    }

    private static double number(Properties values, String key, double fallback, double low, double high) {
        double value = Double.parseDouble(values.getProperty(key, Double.toString(fallback)).strip());
        if (!Double.isFinite(value) || value < low || value > high) {
            throw new IllegalArgumentException(key + " must be between " + low + " and " + high);
        }
        return value;
    }

    boolean permits(Actuator actuator) {
        return switch (actuator) {
            case CAP -> cap;
            case PARTICLES -> particles;
            case ENTITIES -> entities;
            case NONE -> false;
        };
    }

    double cost(Actuator actuator) {
        return switch (actuator) {
            case CAP -> capCost;
            case PARTICLES -> particleCost;
            case ENTITIES -> entityCost;
            case NONE -> actuator.visualCost();
        };
    }
}

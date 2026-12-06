package io.github.herdesiress.halftime.control;

import io.github.herdesiress.halftime.telemetry.PropertiesStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Properties;

public final class OutcomeStats {
    private final Path file;
    private final LinkedHashMap<String, Estimate> entries = new LinkedHashMap<>();
    private boolean dirty;

    public OutcomeStats(Path file) throws IOException {
        this.file = file;
        if (!Files.isRegularFile(file)) return;
        Properties stored = PropertiesStore.read(file);
        for (String key : stored.stringPropertyNames()) {
            if (entries.size() >= 512) break;
            String[] values = stored.getProperty(key).split(",", -1);
            if (values.length != 2) continue;
            int count = Integer.parseInt(values[0]);
            double mean = Double.parseDouble(values[1]);
            if (count > 0 && Double.isFinite(mean)) entries.put(key, new Estimate(count, mean));
        }
    }

    public double score(String key) {
        var estimate = entries.get(key);
        return estimate == null ? 1 : estimate.mean + 1.0 / Math.sqrt(estimate.count);
    }

    public void record(String key, double benefit) {
        if (!entries.containsKey(key) && entries.size() >= 512) entries.pollFirstEntry();
        Estimate previous = entries.getOrDefault(key, new Estimate(0, 0));
        int count = Math.min(previous.count + 1, 1000);
        entries.put(key, new Estimate(count, previous.mean + (benefit - previous.mean) / count));
        dirty = true;
    }

    public void reset() throws IOException {
        entries.clear();
        dirty = true;
        save();
    }

    public void save() throws IOException {
        if (!dirty) return;
        var stored = new Properties();
        entries.forEach((key, estimate) -> stored.setProperty(key, estimate.count + "," + estimate.mean));
        PropertiesStore.write(file, stored);
        dirty = false;
    }

    private record Estimate(int count, double mean) {}
}

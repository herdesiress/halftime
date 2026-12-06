package io.github.herdesiress.halftime.telemetry;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class PropertiesStore {
    private PropertiesStore() {}

    public static Properties read(Path path) throws IOException {
        Properties values = new Properties();
        try (var input = Files.newInputStream(path)) {
            values.load(input);
        }
        return values;
    }

    public static void write(Path path, Properties values) throws IOException {
        var temporary = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary, java.nio.charset.StandardCharsets.ISO_8859_1)) {
                values.store(writer, null);
            }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}

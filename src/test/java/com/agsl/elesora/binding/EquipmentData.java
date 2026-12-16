package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

final class EquipmentData {
    private static final Path ROOT = Path.of("src/main/resources/data/elesora");

    private EquipmentData() {
    }

    static JsonElement json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(ROOT.resolve(path), StandardCharsets.UTF_8));
    }

    static List<JsonElement> all(String directory) throws IOException {
        Path dir = ROOT.resolve(directory);
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .map(path -> {
                        try {
                            return JsonParser.parseString(
                                    Files.readString(path, StandardCharsets.UTF_8));
                        } catch (IOException error) {
                            throw new UncheckedIOException(error);
                        }
                    })
                    .toList();
        }
    }
}

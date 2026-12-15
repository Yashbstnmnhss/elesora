package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedSpecTest {
    private static final Path DIR = Path.of("src/main/resources/data/elesora/binding/generated");

    @Test
    void decodeRequiresVersion() {
        GeneratedSpec valid = GeneratedSpec.decode(JsonParser.parseString("""
                {"version": 1, "source": "block/light", "type": "elesora:light"}
                """)).getOrThrow();
        assertEquals(1, valid.version());
        assertTrue(valid.mismatchWarning().isEmpty());
        assertTrue(GeneratedSpec.decode(JsonParser.parseString("""
                {"source": "block/light", "type": "elesora:light"}
                """)).error().isPresent());
        assertTrue(GeneratedSpec.decode(JsonParser.parseString("""
                {"version": "x", "source": "block/light", "type": "elesora:light"}
                """)).error().isPresent());
    }

    @Test
    void mismatchReportsWarning() {
        GeneratedSpec stale = new GeneratedSpec(0, "block/light", "elesora:light");
        assertTrue(stale.mismatchWarning().orElseThrow().contains("version 0"));
        assertTrue(stale.mismatchWarning().orElseThrow().contains("expected 1"));
    }

    @Test
    void bundledGeneratedFilesCarryCurrentVersion() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(DIR),
                "datapack directory not available from " + Path.of(".").toAbsolutePath());
        List<Path> files;
        try (Stream<Path> walk = Files.walk(DIR)) {
            files = walk.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            var element = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            GeneratedSpec spec = GeneratedSpec.decode(element).getOrThrow();
            assertEquals(GeneratedSpec.VERSION, spec.version(), file.toString());
            assertTrue(spec.mismatchWarning().isEmpty(), file.toString());
        }
    }
}

package com.agsl.elesora.binding;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BindingDataShapeTest {
    private static final Path ROOT = Path.of("src/main/resources/data/elesora/binding");

    @Test
    void noBindingJsonIsAnArray() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(ROOT),
                "datapack directory not available from " + Path.of(".").toAbsolutePath());
        List<String> arrays = new ArrayList<>();
        int count = 0;
        try (Stream<Path> walk = Files.walk(ROOT)) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                String text = Files.readString(path, StandardCharsets.UTF_8).trim();
                count++;
                if (text.startsWith("[")) {
                    arrays.add(ROOT.relativize(path).toString().replace('\\', '/'));
                }
                String relative = ROOT.relativize(path).toString().replace('\\', '/');
                if (relative.startsWith("conversion/") || relative.startsWith("reaction/")) {
                    assertTrue(text.startsWith("{"), "conversion/reaction must be single objects: " + relative);
                }
            }
        }
        assertTrue(count > 100, "binding scan must see the datapack, saw " + count);
        assertTrue(arrays.isEmpty(), "binding files must not be arrays: " + arrays);
    }

    @Test
    void splitConversionAndReactionFilesExist() {
        assertTrue(Files.isRegularFile(ROOT.resolve("conversion/convert_copper_exposed.json")));
        assertTrue(Files.isRegularFile(ROOT.resolve("conversion/wax_oxidized_copper.json")));
        assertTrue(Files.isRegularFile(ROOT.resolve("reaction/hydrate_white_concrete.json")));
        assertFalse(Files.exists(ROOT.resolve("reaction/infest_deepslate.json")));
        assertTrue(Files.isRegularFile(ROOT.resolve("domain/infested_deepslate.json")));
        assertTrue(Files.isRegularFile(ROOT.resolve("trait/carried_entity.json")));
        assertFalse(Files.exists(ROOT.resolve("conversion/copper_oxidation.json")));
        assertFalse(Files.exists(ROOT.resolve("conversion/copper_scrape.json")));
        assertFalse(Files.exists(ROOT.resolve("conversion/copper_wax.json")));
        assertFalse(Files.exists(ROOT.resolve("reaction/reaction-concrete_hydration.json")));
        assertFalse(Files.exists(ROOT.resolve("reaction/reaction-infested.json")));
    }
}

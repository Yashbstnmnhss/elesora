package com.agsl.elesora.content;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PredicateDataShapeTest {
    private static final Path ROOT = Path.of("src/main/resources/data/elesora");
    private static final Pattern CONDITION =
            Pattern.compile("\"condition\"\\s*:\\s*\"(elesora:[^\"]+)\"");
    private static final Set<String> ALLOWED = Set.of(
            "elesora:all_of",
            "elesora:any_of",
            "elesora:not",
            "elesora:inverted",
            "elesora:item_id",
            "elesora:match_block",
            "elesora:target_tag",
            "elesora:lacks_tag",
            "elesora:block_item",
            "elesora:is_container",
            "elesora:is_anchor",
            "elesora:material_property"
    );

    @Test
    void dataUsesOnlyRegisteredConditionTypes() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(ROOT),
                "datapack directory not available from " + Path.of(".").toAbsolutePath());
        Set<String> found = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(ROOT)) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                Matcher matcher = CONDITION.matcher(
                        Files.readString(path, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    found.add(matcher.group(1));
                }
            }
        }
        assertTrue(!found.isEmpty(), "condition scan must see the datapack");
        Set<String> unknown = new TreeSet<>(found);
        unknown.removeAll(ALLOWED);
        assertTrue(unknown.isEmpty(), "unregistered elesora condition types in data: " + unknown);
    }
}

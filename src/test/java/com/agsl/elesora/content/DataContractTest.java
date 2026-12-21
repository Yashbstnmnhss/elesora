package com.agsl.elesora.content;

import com.agsl.elesora.binding.ContributionSpec;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataContractTest {
    private static final Path ROOT = Path.of("src/main/resources/data/elesora");
    private static final Set<String> FORBIDDEN = Set.of("formula", "elements", "counts");
    private static final List<String> CONTRIBUTIONS_WITH_ENTITIES = List.of(
            "binding/contribution/heat/impact_dragon_fireball.json",
            "binding/contribution/heat/impact_fireball.json",
            "binding/contribution/heat/impact_small_fireball.json"
    );

    @Test
    void rulesAndPredicatesDoNotStoreFinalComposition() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(ROOT),
                "datapack directory not available from " + Path.of(".").toAbsolutePath());
        List<String> found = new ArrayList<>();
        int count = 0;
        for (String dir : List.of("rules", "preds")) {
            Path folder = ROOT.resolve(dir);
            Assumptions.assumeTrue(Files.isDirectory(folder), "missing datapack folder: " + folder);
            try (Stream<Path> walk = Files.walk(folder)) {
                for (Path path : walk.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                    count++;
                    collectForbiddenKeys(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)),
                            ROOT.relativize(path).toString().replace('\\', '/'), found);
                }
            }
        }
        assertTrue(count > 30, "scan must see the datapack, saw " + count);
        assertTrue(found.isEmpty(), "static rules and predicates must not store composition: " + found);
    }

    @Test
    void everyPredicateReferenceResolvesToAFile() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(ROOT.resolve("preds")), "preds directory not available");
        Set<String> names = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(ROOT)) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                collectReferences(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)), names);
            }
        }
        assertTrue(!names.isEmpty(), "reference scan must see the datapack");
        for (String name : names) {
            String id = name.substring(name.lastIndexOf(':') + 1);
            assertTrue(Files.isRegularFile(ROOT.resolve("preds").resolve(id + ".json")),
                    "predicate reference has no file: " + name);
        }
    }

    @Test
    void entitiesIsAContractFieldOfHeatContributions() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(ROOT), "datapack directory not available");
        for (String relative : CONTRIBUTIONS_WITH_ENTITIES) {
            Path path = ROOT.resolve(relative);
            Assumptions.assumeTrue(Files.isRegularFile(path), "missing contribution file: " + relative);
            ContributionSpec spec = ContributionSpec.decode(
                    JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))).getOrThrow();
            assertFalse(spec.entities().isEmpty(), "entities must decode and be consumed: " + relative);
        }
    }

    private static void collectForbiddenKeys(JsonElement element, String path, List<String> found) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                if (FORBIDDEN.contains(entry.getKey())) {
                    found.add(path + ": " + entry.getKey());
                }
                collectForbiddenKeys(entry.getValue(), path, found);
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                collectForbiddenKeys(array.get(i), path, found);
            }
        }
    }

    private static void collectReferences(JsonElement element, Set<String> names) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            JsonElement condition = object.get("condition");
            JsonElement name = object.get("name");
            if (condition != null && condition.isJsonPrimitive()
                    && condition.getAsString().endsWith(":reference")
                    && name != null && name.isJsonPrimitive()) {
                names.add(name.getAsString());
            }
            for (var entry : object.entrySet()) {
                collectReferences(entry.getValue(), names);
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                collectReferences(array.get(i), names);
            }
        }
    }
}

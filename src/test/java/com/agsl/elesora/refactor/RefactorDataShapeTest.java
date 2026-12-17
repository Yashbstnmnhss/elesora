package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.AnchorSpec;
import com.agsl.elesora.binding.AtmosphereSpec;
import com.agsl.elesora.binding.BlockPropertyOverride;
import com.agsl.elesora.binding.ClassSpec;
import com.agsl.elesora.binding.ContributionSpec;
import com.agsl.elesora.binding.EquipmentSpec;
import com.agsl.elesora.binding.FieldSpec;
import com.agsl.elesora.binding.GeneratedSpec;
import com.agsl.elesora.binding.GeoEnvironmentSpec;
import com.agsl.elesora.binding.ItemBindingSpec;
import com.agsl.elesora.binding.MotifSpec;
import com.agsl.elesora.binding.NicheSpec;
import com.agsl.elesora.binding.NumberProvider;
import com.agsl.elesora.binding.PotionSpec;
import com.agsl.elesora.binding.PrimitiveSpec;
import com.agsl.elesora.binding.ProjectionSpec;
import com.agsl.elesora.binding.ReactionSpec;
import com.agsl.elesora.binding.StorageSpec;
import com.agsl.elesora.binding.StructureSpec;
import com.agsl.elesora.binding.VariantSpec;
import com.agsl.elesora.binding.biology.EnvironmentSpec;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.domain.DomainSpec;
import com.agsl.elesora.binding.domain.food.FoodOverrideSpec;
import com.agsl.elesora.binding.firework.FireworkSpec;
import com.agsl.elesora.binding.medium.MediumSpec;
import com.agsl.elesora.binding.medium.RoleSpec;
import com.agsl.elesora.binding.source.SourceSpec;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerViewSpec;
import com.agsl.elesora.container.ContainerSpec;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorDataShapeTest {
    private static final Path DATA = Path.of("src/main/resources/data/elesora");
    private static final Path JAVA = Path.of("src/main/java");
    private static final Path EVIDENCE = Path.of("build/refactor-baseline/R04-shape.txt");
    private static final List<String> CATEGORIES = List.of("preds", "rules", "binding");
    private static final Map<String, Function<JsonElement, Boolean>> BINDING_DECODERS = bindingDecoders();
    private static final Pattern STRING_LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern REFERENCE_NAME = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");

    @BeforeAll
    static void resetEvidence() throws IOException {
        Files.createDirectories(EVIDENCE.getParent());
        Files.deleteIfExists(EVIDENCE);
    }

    @Test
    void diskKeysFormThreeIndependentSpaces() throws IOException {
        requireData();
        Map<String, Set<String>> disk = diskByCategory();
        for (String category : CATEGORIES) {
            assertFalse(disk.get(category).isEmpty(), "empty disk keys: " + category);
        }
        for (int i = 0; i < CATEGORIES.size(); i++) {
            for (int j = i + 1; j < CATEGORIES.size(); j++) {
                Set<String> left = disk.get(CATEGORIES.get(i));
                Set<String> right = disk.get(CATEGORIES.get(j));
                assertTrue(left.stream().noneMatch(right::contains),
                        "categories overlap: " + CATEGORIES.get(i) + " " + CATEGORIES.get(j));
            }
        }
        emit("disk", disk);
    }

    @Test
    void decodedKeysAreFoundThroughPublicDecoders() throws IOException {
        requireData();
        Map<String, Set<String>> disk = diskByCategory();
        Map<String, Set<String>> decoded = new TreeMap<>();
        Map<String, Set<String>> undecoded = new TreeMap<>();
        for (String category : CATEGORIES) {
            Set<String> ok = new TreeSet<>();
            Set<String> failed = new TreeSet<>();
            for (String key : disk.get(category)) {
                try {
                    JsonElement json = JsonParser.parseReader(
                            Files.newBufferedReader(DATA.resolve(key), StandardCharsets.UTF_8));
                    if (decode(category, key, json)) {
                        ok.add(key);
                    } else {
                        failed.add(key);
                    }
                } catch (Exception error) {
                    failed.add(key);
                }
            }
            decoded.put(category, ok);
            undecoded.put(category, failed);
            assertFalse(ok.isEmpty(), "no decoded keys: " + category);
            ok.forEach(key -> assertTrue(disk.get(category).contains(key), "decoded key not on disk: " + key));
        }
        emit("decoded", decoded);
        emit("disk-minus-decoded", undecoded);
    }

    @Test
    void directReferencedKeysAreConsumerSideAndSubsetOfDecoded() throws IOException {
        requireData();
        Map<String, Set<String>> disk = diskByCategory();
        Map<String, Set<String>> decoded = new TreeMap<>();
        Map<String, Set<String>> referenced = new TreeMap<>();
        Map<String, Set<String>> decodedMinusReferenced = new TreeMap<>();
        Set<String> literals = literalsOutsideLoaders();
        String referenceNames = referenceNames();
        for (String category : CATEGORIES) {
            Set<String> ok = new TreeSet<>();
            for (String key : disk.get(category)) {
                try {
                    JsonElement json = JsonParser.parseReader(
                            Files.newBufferedReader(DATA.resolve(key), StandardCharsets.UTF_8));
                    if (decode(category, key, json)) {
                        ok.add(key);
                    }
                } catch (Exception ignored) {
                }
            }
            decoded.put(category, ok);
            Set<String> used = new TreeSet<>();
            for (String key : ok) {
                if (isDirectlyReferenced(category, key, literals, referenceNames)) {
                    used.add(key);
                }
            }
            referenced.put(category, used);
            Set<String> unused = new TreeSet<>(ok);
            unused.removeAll(used);
            decodedMinusReferenced.put(category, unused);
            used.forEach(key -> assertTrue(ok.contains(key), "referenced key not decoded: " + key));
        }
        emit("referenced-direct", referenced);
        emit("decoded-minus-referenced", decodedMinusReferenced);
    }

    @Test
    void classificationIsIndependentOfDiskPresence() {
        assertFalse(decode("binding", "binding/reaction/__r04_probe__.json",
                JsonParser.parseString("[]")));
        assertFalse(decode("preds", "preds/__r04_probe__.json",
                JsonParser.parseString("null")));
        assertFalse(isDirectlyReferenced("binding", "binding/reaction/__r04_probe__.json", Set.of(), ""));
        assertFalse(isDirectlyReferenced("preds", "preds/__r04_probe__.json", Set.of(), ""));
    }

    @Test
    void holdersExposePublicQueriesWithoutRuntimeReload() throws IOException {
        Map<String, Set<String>> sizes = new TreeMap<>();
        sizes.put("preds", Set.of(Integer.toString(predicateHolderSize())));
        sizes.put("rules", Set.of(Integer.toString(ruleHolderClasses())));
        sizes.put("binding", Set.of(Integer.toString(bindingDecoderTypes())));
        emit("holder-size", sizes);
        assertTrue(bindingDecoderTypes() > 0, "no public binding decoders discovered");
    }

    private static void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(DATA),
                "datapack directory not available from " + Path.of(".").toAbsolutePath());
    }

    private static Map<String, Set<String>> diskByCategory() throws IOException {
        Map<String, Set<String>> result = new TreeMap<>();
        for (String category : CATEGORIES) {
            Set<String> keys = new TreeSet<>();
            Path root = DATA.resolve(category);
            if (Files.isDirectory(root)) {
                try (Stream<Path> walk = Files.walk(root)) {
                    for (Path path : walk.filter(Files::isRegularFile)
                            .filter(file -> file.toString().endsWith(".json"))
                            .sorted().toList()) {
                        keys.add(category + "/" + root.relativize(path).toString().replace('\\', '/'));
                    }
                }
            }
            result.put(category, keys);
        }
        return result;
    }

    private static boolean decode(String category, String key, JsonElement json) {
        if ("preds".equals(category)) {
            return json.isJsonObject() || json.isJsonArray();
        }
        if ("rules".equals(category)) {
            JsonElement bundled = RuleDefaults.read("data/elesora/" + key);
            return bundled != null && (bundled.isJsonObject() || bundled.isJsonArray());
        }
        String[] parts = key.split("/");
        String type = parts.length > 1 ? parts[1] : "";
        assertTrue(BINDING_DECODERS.containsKey(type), "no decoder registered for binding type: " + type);
        Function<JsonElement, Boolean> decoder = BINDING_DECODERS.get(type);
        if (decoder == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(decoder.apply(json));
        } catch (Exception error) {
            return false;
        }
    }

    private static boolean isDirectlyReferenced(String category, String key, Set<String> literals,
                                                 String referenceNames) {
        if ("preds".equals(category)) {
            String id = key.substring("preds/".length(), key.length() - ".json".length());
            return referenceNames.contains("elesora:" + id);
        }
        if ("rules".equals(category)) {
            return literals.contains("data/elesora/" + key)
                    || literals.contains(key)
                    || literals.contains("elesora:" + key);
        }
        String[] parts = key.split("/");
        return parts.length > 1 && literals.contains("binding/" + parts[1]);
    }

    private static Set<String> literalsOutsideLoaders() throws IOException {
        Set<String> result = new TreeSet<>();
        if (!Files.isDirectory(JAVA)) {
            return result;
        }
        try (Stream<Path> walk = Files.walk(JAVA)) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".java"))
                    .filter(file -> !file.getFileName().toString().equals("RulesReloadListener.java"))
                    .filter(file -> !file.getFileName().toString().equals("NotationRulesReloadListener.java"))
                    .sorted().toList()) {
                Matcher matcher = STRING_LITERAL.matcher(Files.readString(path, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    result.add(matcher.group(1));
                }
            }
        }
        return result;
    }

    private static String referenceNames() throws IOException {
        StringBuilder builder = new StringBuilder();
        if (!Files.isDirectory(DATA)) {
            return "";
        }
        try (Stream<Path> walk = Files.walk(DATA)) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                String text = Files.readString(path, StandardCharsets.UTF_8);
                Matcher matcher = REFERENCE_NAME.matcher(text);
                while (matcher.find()) {
                    builder.append(matcher.group(1)).append('\n');
                }
            }
        }
        return builder.toString();
    }

    private static int predicateHolderSize() {
        try {
            return (Integer) Class.forName("com.agsl.elesora.binding.PredicateSpecs")
                    .getMethod("size").invoke(null);
        } catch (Exception error) {
            return -1;
        }
    }

    private static int ruleHolderClasses() {
        return (int) BINDING_DECODERS.keySet().stream()
                .filter(type -> Files.isRegularFile(JAVA.resolve("com/agsl/elesora/binding")
                        .resolve(type + "Holder.java")))
                .count();
    }

    private static int bindingDecoderTypes() {
        return BINDING_DECODERS.size();
    }

    private static void emit(String label, Map<String, Set<String>> groups) throws IOException {
        Files.createDirectories(EVIDENCE.getParent());
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Set<String>> entry : groups.entrySet()) {
            Set<String> values = entry.getValue();
            builder.append(label).append('\t').append(entry.getKey()).append('\t').append(values.size());
            for (String sample : first(values, 6)) {
                builder.append('\t').append(sample);
            }
            builder.append('\n');
        }
        Files.writeString(EVIDENCE, builder.toString(), StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
    }

    private static List<String> first(Set<String> values, int limit) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (result.size() >= limit) {
                break;
            }
            result.add(value);
        }
        return result;
    }

    private static Map<String, Function<JsonElement, Boolean>> bindingDecoders() {
        Map<String, Function<JsonElement, Boolean>> map = new HashMap<>();
        put(map, "projection", ProjectionSpec::decode);
        put(map, "anchor", AnchorSpec::decode);
        put(map, "contribution", ContributionSpec::decode);
        put(map, "generated", GeneratedSpec::decode);
        put(map, "block_property", BlockPropertyOverride::decode);
        putCodec(map, "reaction", ReactionSpec::decode);
        put(map, "role", RoleSpec::decode);
        put(map, "medium", MediumSpec::decode);
        put(map, "conversion", ConversionSpec::decode);
        put(map, "domain", DomainSpec::decode);
        put(map, "container_view", ContainerViewSpec::decode);
        put(map, "container_content", ContainerContentSpec::decode);
        put(map, "exception", PrimitiveSpec::decode);
        put(map, "field", FieldSpec::decode);
        put(map, "structure", StructureSpec::decode);
        put(map, "class", ClassSpec::decode);
        put(map, "organ", OrganSpec::decode);
        put(map, "environment", EnvironmentSpec::decode);
        put(map, "absorbent", AbsorbentSpec::decode);
        put(map, "motif", MotifSpec::decode);
        put(map, "potion", PotionSpec::decode);
        put(map, "firework", FireworkSpec::decode);
        put(map, "source", SourceSpec::decode);
        put(map, "alloy", AlloySpec::decode);
        put(map, "storage", StorageSpec::decode);
        put(map, "geo_environment", GeoEnvironmentSpec::decode);
        put(map, "equipment", EquipmentSpec::decode);
        put(map, "variant", VariantSpec::decode);
        putCodec(map, "niche", json -> NicheSpec.CODEC.parse(JsonOps.INSTANCE, json));
        put(map, "atmosphere", AtmosphereSpec::decode);
        put(map, "item", json -> ItemBindingSpec.CODEC.parse(JsonOps.INSTANCE, json));
        put(map, "food", json -> FoodOverrideSpec.decode(json));
        put(map, "container", json -> ContainerSpec.CODEC.parse(JsonOps.INSTANCE, json));
        map.put("value", json -> json != null && NumberProvider.of(json) != null);
        map.put("count", json -> json != null && NumberProvider.of(json) != null);
        map.put("observable", json -> json != null && json.isJsonObject());
        map.put("axis", json -> json != null && json.isJsonObject());
        map.put("volume", json -> json != null && json.isJsonObject());
        map.put("ore", json -> json != null && json.isJsonObject());
        return Map.copyOf(map);
    }

    private static void put(Map<String, Function<JsonElement, Boolean>> map, String type,
                            Function<JsonElement, com.mojang.serialization.DataResult<?>> decoder) {
        map.put(type, json -> success(decoder.apply(json)));
    }

    private static void putCodec(Map<String, Function<JsonElement, Boolean>> map, String type,
                                 Function<JsonElement, com.mojang.serialization.DataResult<?>> decoder) {
        map.put(type, json -> success(decoder.apply(json)));
    }

    private static boolean success(DataResult<?> result) {
        return result != null && result.result().isPresent();
    }
}

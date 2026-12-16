package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.binding.medium.RoleSpec;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

public final class BiologyFixtures {
    private static final Path DATA = Path.of("src/main/resources/data/elesora");

    private BiologyFixtures() {
    }

    public static BiologyRules rules() throws Exception {
        return BiologyRules.CODEC.parse(JsonOps.INSTANCE, read("rules/biology.json"))
                .result().orElseThrow();
    }

    public static List<OrganSpec> organs() throws Exception {
        return decode("binding/organ", OrganSpec::decode);
    }

    public static List<EnvironmentSpec> environments() throws Exception {
        return decode("binding/environment", EnvironmentSpec::decode);
    }

    public static void loadHolders() throws Exception {
        RoleHolder.set(decode("binding/role", RoleSpec::decode));
        OrganHolder.set(organs());
        EnvironmentHolder.set(environments());
    }

    public static ElementTable table() {
        List<Element> elements = List.of(
                element(0, "insulating", 1, 5.0, 1.0),
                element(1, "hard", 2, 4.0, 2.0),
                element(2, "skeletal", 3, 3.0, 3.0),
                element(3, "catalytic", 4, 2.0, 9.0),
                element(4, "luminescent", 5, 6.0, 5.0),
                element(5, "inert", 6, 1.0, 4.0),
                element(6, "volatile", 8, 7.0, 6.0),
                element(7, "conductive", 7, 8.0, 7.0)
        );
        return new ElementTable(0L, elements);
    }

    private static Element element(int index, String tag, int valence, double cohesion, double energy) {
        return new Element(index, 1, 1 + index, "E" + index, "element" + index, valence,
                1.0, cohesion, 1.0, energy, List.of(tag), false);
    }

    private static <T> List<T> decode(String directory, Function<JsonElement, DataResult<T>> decoder)
            throws Exception {
        Path root = DATA.resolve(directory);
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        List<T> result = new ArrayList<>();
        for (Path file : files) {
            JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            T value = decoder.apply(json).result().orElseThrow();
            result.add(value);
        }
        return List.copyOf(result);
    }

    private static JsonElement read(String path) throws Exception {
        return JsonParser.parseString(Files.readString(DATA.resolve(path), StandardCharsets.UTF_8));
    }

    public static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }
}

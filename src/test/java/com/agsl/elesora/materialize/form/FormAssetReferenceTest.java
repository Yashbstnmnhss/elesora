package com.agsl.elesora.materialize.form;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FormAssetReferenceTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/elesora");
    private static final List<String> ITEM_FORMS = List.of(
            "raw", "nugget", "dust", "gem", "ingot", "plate", "rod", "brick", "shard");
    private static final List<String> BLOCK_FORMS = List.of(
            "block", "slab", "stairs", "wall", "fence", "fence_gate", "door",
            "trapdoor", "pane", "bars", "pillar", "carpet", "cluster");

    @Test
    void allItemAndBlockFormsHaveModelsAndTextures() throws IOException {
        for (String form : ITEM_FORMS) {
            Path model = ASSETS.resolve("models/item/form_" + form + ".json");
            assertTrue(Files.isRegularFile(model), "missing item model " + form);
            JsonObject json = parse(model);
            String layer = json.getAsJsonObject("textures").get("layer0").getAsString();
            assertTexture(layer);
        }
        for (String form : BLOCK_FORMS) {
            Path blockstate = ASSETS.resolve("blockstates/form_" + form + ".json");
            assertTrue(Files.isRegularFile(blockstate), "missing blockstate " + form);
            JsonObject itemModel = parse(ASSETS.resolve("models/item/form_" + form + ".json"));
            String parent = itemModel.get("parent").getAsString();
            if (parent.startsWith("elesora:")) {
                assertTrue(Files.isRegularFile(ASSETS.resolve("models/block/"
                        + parent.substring("elesora:block/".length()) + ".json")),
                        "missing parent model " + parent);
            } else if (itemModel.has("textures")) {
                assertTexture(itemModel.getAsJsonObject("textures").get("layer0").getAsString());
            }
            collectModels(parse(blockstate), form);
        }
    }

    @Test
    void blockModelsReferenceTexturesAndAreTintable() throws IOException {
        try (var stream = Files.list(ASSETS.resolve("models/block"))) {
            for (Path model : stream.filter(path -> path.getFileName().toString().startsWith("form_"))
                    .filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                JsonObject json = parse(model);
                assertTrue(json.has("elements"), "missing elements in " + model.getFileName());
                for (JsonElement element : json.getAsJsonArray("elements")) {
                    JsonObject faces = element.getAsJsonObject().getAsJsonObject("faces");
                    for (Map.Entry<String, JsonElement> face : faces.entrySet()) {
                        JsonObject properties = face.getValue().getAsJsonObject();
                        assertTrue(properties.has("tintindex") && properties.get("tintindex").getAsInt() == 0,
                                model.getFileName() + " face " + face.getKey() + " is not tinted");
                    }
                }
                if (json.has("textures")) {
                    for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("textures").entrySet()) {
                        String value = entry.getValue().getAsString();
                        if (value.startsWith("elesora:")) {
                            assertTexture(value);
                        }
                    }
                }
            }
        }
    }

    @Test
    void translucentAndHeldFormsKeepDisplayAndCutout() throws IOException {
        for (String form : List.of("door", "trapdoor")) {
            try (var stream = Files.list(ASSETS.resolve("models/block"))) {
                for (Path model : stream.filter(path -> path.getFileName().toString().startsWith("form_" + form + "_"))
                        .filter(path -> path.toString().endsWith(".json")).toList()) {
                    JsonObject json = parse(model);
                    assertTrue(json.has("render_type")
                                    && json.get("render_type").getAsString().equals("minecraft:cutout"),
                            "missing cutout render type: " + model.getFileName());
                }
            }
        }
        for (String model : List.of("form_wall_inventory", "form_fence_inventory",
                "form_fence_gate", "form_stairs", "form_trapdoor_bottom")) {
            JsonObject display = parse(ASSETS.resolve("models/block/" + model + ".json"))
                    .getAsJsonObject("display");
            for (String context : List.of("gui", "fixed", "thirdperson_righthand", "firstperson_righthand")) {
                assertTrue(display.has(context), model + " missing display " + context);
            }
        }
    }

    private static void collectModels(JsonElement element, String form) throws IOException {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                collectModels(child, form);
            }
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("model")) {
                String reference = object.get("model").getAsString();
                if (reference.startsWith("elesora:block/")) {
                    String name = reference.substring("elesora:block/".length());
                    assertTrue(Files.isRegularFile(ASSETS.resolve("models/block/" + name + ".json")),
                            "missing model " + reference + " for " + form);
                }
            }
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (!entry.getKey().equals("model")) {
                    collectModels(entry.getValue(), form);
                }
            }
        }
    }

    private static void assertTexture(String reference) {
        assertTrue(reference.startsWith("elesora:"), "expected elesora texture: " + reference);
        String path = reference.substring("elesora:".length());
        Path file = ASSETS.resolve("textures").resolve(path + ".png");
        assertTrue(Files.isRegularFile(file), "missing texture " + reference);
    }

    private static JsonObject parse(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}

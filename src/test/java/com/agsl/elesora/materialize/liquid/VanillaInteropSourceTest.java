package com.agsl.elesora.materialize.liquid;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanillaInteropSourceTest {
    private static String source(String name) throws Exception {
        Path source = Path.of("src/main/java/com/agsl/elesora/materialize/liquid", name);
        Assumptions.assumeTrue(Files.isRegularFile(source),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(source, StandardCharsets.UTF_8);
    }

    @Test
    void ourLiquidNeverInjectsTheVanillaWaterView() throws Exception {
        String text = source("LiquidFieldManager.java");
        int start = text.indexOf("private static double add(ServerLevel level, BlockPos pos,"
                + " CompositionData species,");
        assertTrue(start >= 0, "private add is missing");
        int end = text.indexOf("public static void spill", start);
        String body = text.substring(start, end);
        assertFalse(body.contains("setValue(BlockStateProperties.WATERLOGGED, true)"),
                "our liquid must not present a vanilla water view");
        assertTrue(body.contains("clearWaterlogged(level, pos)"),
                "our cell must take ownership of the void by clearing vanilla water");
    }

    @Test
    void reservoirCouplingHasNoConcreteVanillaNames() throws Exception {
        String text = source("LiquidReaction.java");
        for (String forbidden : new String[]{"Blocks.LAVA", "Blocks.WATER", "FluidTags.LAVA",
                "FluidTags.WATER", "\"minecraft:water\"", "\"minecraft:lava\""}) {
            assertFalse(text.contains(forbidden), "concrete vanilla name in code: " + forbidden);
        }
        assertTrue(text.contains("Reservoir.entryAt"),
                "the boundary must be resolved through the reservoir rules");
        assertTrue(text.contains("reactWithReservoir"),
                "the boundary must use the reaction anchor mechanism");
    }

    @Test
    void reactionAnchorsCoverBothVapourDirections() throws Exception {
        Path rules = Path.of("src/main/resources/data/elesora/rules/fluid.json");
        Assumptions.assumeTrue(Files.isRegularFile(rules), "rules not available");
        JsonObject json = JsonParser.parseString(
                Files.readString(rules, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray reactions = json.getAsJsonArray("reactions");
        Set<String> vapors = new HashSet<>();
        for (JsonElement element : reactions) {
            JsonObject anchor = element.getAsJsonObject();
            vapors.add(anchor.get("vapor").getAsString());
        }
        assertTrue(vapors.contains("a"), "water-side vapour anchor is missing");
        assertTrue(vapors.contains("b"), "hot-side vapour anchor is missing");
    }
}

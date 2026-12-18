package com.agsl.elesora.binding;

import com.agsl.elesora.Elesora;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class PredicateGameTests {
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");
    private static final ResourceLocation DIAMOND = ResourceLocation.parse("minecraft:diamond");
    private static final ResourceLocation PROBE = ResourceLocation.parse("elesora:test_probe");

    private PredicateGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void predicateReferenceResolvesThroughPreds(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> saved = PredicateSpecs.all();
        Map<ResourceLocation, JsonElement> probe = new LinkedHashMap<>(saved);
        probe.put(PROBE, JsonParser.parseString(
                "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}"));
        PredicateSpecs.set(probe);
        try {
            if (!Predicates.test(reference(PROBE), STONE)) {
                helper.fail("reference did not resolve to the pred body");
                return;
            }
            if (Predicates.test(reference(PROBE), DIAMOND)) {
                helper.fail("reference matched the wrong item");
                return;
            }
        } finally {
            PredicateSpecs.set(saved);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void predicateCompositionHonoursInvertedAndAllOf(GameTestHelper helper) {
        JsonObject inverted = JsonParser.parseString(
                "{\"condition\":\"minecraft:inverted\",\"term\":{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}}")
                .getAsJsonObject();
        if (!Predicates.test(inverted, DIAMOND)) {
            helper.fail("inverted predicate did not invert");
            return;
        }
        if (Predicates.test(inverted, STONE)) {
            helper.fail("inverted predicate matched its term");
            return;
        }
        JsonArray allOf = JsonParser.parseString(
                "[{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"},"
                        + "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}]")
                .getAsJsonArray();
        if (!Predicates.test(allOf, STONE)) {
            helper.fail("array predicate did not behave as all_of");
            return;
        }
        if (Predicates.test(reference(ResourceLocation.parse("elesora:missing_probe")), STONE)) {
            helper.fail("missing reference must not match");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void failedPredicateParseIsNotCached(GameTestHelper helper) {
        JsonObject invalid = JsonParser.parseString(
                "{\"condition\":\"minecraft:missing_condition_for_test\"}").getAsJsonObject();
        if (Predicates.test(invalid, STONE)) {
            helper.fail("invalid predicate matched");
            return;
        }
        if (Predicates.cachedParsed(invalid)) {
            helper.fail("failed predicate parse was cached");
            return;
        }
        if (Predicates.test(reference(ResourceLocation.parse("elesora:missing_probe")), STONE)) {
            helper.fail("missing reference matched");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void matchBlockMatchesBlockItemsByIdTagAndList(GameTestHelper helper) {
        if (!Predicates.test(matchBlock("\"minecraft:stone\""), STONE)) {
            helper.fail("match_block did not match the block item id");
            return;
        }
        if (Predicates.test(matchBlock("\"minecraft:stone\""), DIAMOND)) {
            helper.fail("match_block matched a non-block item");
            return;
        }
        if (!Predicates.test(matchBlock("\"#minecraft:anvil\""),
                ResourceLocation.parse("minecraft:anvil"))) {
            helper.fail("match_block did not match a block tag");
            return;
        }
        if (!Predicates.test(matchBlock("[\"minecraft:dirt\",\"minecraft:stone\"]"), STONE)) {
            helper.fail("match_block did not match a block list");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void matchBlockComposesWithReferenceAndInverted(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> saved = PredicateSpecs.all();
        Map<ResourceLocation, JsonElement> probe = new LinkedHashMap<>(saved);
        probe.put(PROBE, matchBlock("\"minecraft:stone\""));
        PredicateSpecs.set(probe);
        try {
            if (!Predicates.test(reference(PROBE), STONE)) {
                helper.fail("reference did not resolve to the match_block body");
                return;
            }
            if (Predicates.test(reference(PROBE), DIAMOND)) {
                helper.fail("reference matched a non-block item");
                return;
            }
            if (!Predicates.test(inverted(matchBlock("\"minecraft:stone\"")), DIAMOND)) {
                helper.fail("inverted match_block did not invert");
                return;
            }
            if (Predicates.test(inverted(matchBlock("\"minecraft:stone\"")), STONE)) {
                helper.fail("inverted match_block matched its term");
                return;
            }
        } finally {
            PredicateSpecs.set(saved);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void documentedConditionTypesAreRegistered(GameTestHelper helper) {
        for (String id : new String[]{
                "elesora:item_id", "elesora:target_tag", "elesora:lacks_tag",
                "elesora:block_item", "elesora:match_block"}) {
            if (!BuiltInRegistries.LOOT_CONDITION_TYPE.containsKey(ResourceLocation.parse(id))) {
                helper.fail("documented condition type not registered: " + id);
                return;
            }
        }
        for (String id : new String[]{
                "elesora:has_tag", "elesora:is_container", "elesora:is_anchor"}) {
            if (BuiltInRegistries.LOOT_CONDITION_TYPE.containsKey(ResourceLocation.parse(id))) {
                helper.fail("out-of-list condition type registered: " + id);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void unsupportedConditionVocabularyIsRejected(GameTestHelper helper) {
        for (String condition : new String[]{
                "elesora:has_tag", "elesora:ratio", "elesora:is_container"}) {
            JsonElement element = JsonParser.parseString(
                    "{\"condition\":\"" + condition + "\",\"tag\":\"x\"}");
            if (Predicates.test(element, STONE)) {
                helper.fail("unsupported condition matched: " + condition);
                return;
            }
            if (Predicates.cachedParsed(element)) {
                helper.fail("unsupported condition was cached: " + condition);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void waterNotFlammableAnchorHitsItsItem(GameTestHelper helper) {
        ResourceLocation water = ResourceLocation.parse("minecraft:water_bucket");
        if (!Anchors.anchored(water)) {
            helper.fail("water_not_flammable anchor never hits its item");
            return;
        }
        if (Anchors.anchored(STONE)) {
            helper.fail("water_not_flammable anchor matched an unrelated item");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void randomChanceUsesDeterministicContextRng(GameTestHelper helper) {
        JsonObject chance = JsonParser.parseString(
                "{\"condition\":\"minecraft:random_chance\",\"chance\":0.5}").getAsJsonObject();
        boolean first = Predicates.test(chance, STONE);
        for (int index = 0; index < 8; index++) {
            if (Predicates.test(chance, STONE) != first) {
                helper.fail("random_chance depended on mutable world rng");
                return;
            }
        }
        helper.succeed();
    }

    private static JsonObject reference(ResourceLocation name) {
        JsonObject object = new JsonObject();
        object.addProperty("condition", "minecraft:reference");
        object.addProperty("name", name.toString());
        return object;
    }

    private static JsonObject matchBlock(String blocksJson) {
        JsonObject object = new JsonObject();
        object.addProperty("condition", "elesora:match_block");
        object.add("blocks", JsonParser.parseString(blocksJson));
        return object;
    }

    private static JsonObject inverted(JsonObject term) {
        JsonObject object = new JsonObject();
        object.addProperty("condition", "minecraft:inverted");
        object.add("term", term);
        return object;
    }
}

package com.agsl.elesora.binding.firework;

import com.agsl.elesora.binding.MaterialIdentity;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.platform.network.FireworkPayload;
import com.agsl.elesora.presentation.client.FireworkPattern;
import com.agsl.elesora.presentation.client.FireworkView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbFireworkCodecTest {
    private static final ResourceLocation ROCKET = ResourceLocation.parse("minecraft:firework_rocket");
    private static final ResourceLocation STAR = ResourceLocation.parse("minecraft:firework_star");
    private static final ResourceLocation TRAIL = ResourceLocation.parse("elesora:firework/trail");
    private static final ResourceLocation TWINKLE = ResourceLocation.parse("elesora:firework/twinkle");
    private static final ResourceLocation GUNPOWDER = ResourceLocation.parse("minecraft:gunpowder");
    private static final ResourceLocation RED_DYE = ResourceLocation.parse("minecraft:red_dye");
    private static final ResourceLocation BLUE_DYE = ResourceLocation.parse("minecraft:blue_dye");
    private static final List<Integer> TINTS = List.of(0xFF0000, 0x00FF00, 0x0000FF);
    private static final long FIXED_SEED = 9048769737941066169L;
    private static final long EMPTY_SEED = -3750763034362895579L;

    @AfterEach
    void reset() {
        ColorRules.set(Map.of());
        CompositionStore.clear();
        FireworkView.clear();
    }

    private static FireworkPayload roundTrip(FireworkPayload payload) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            FireworkPayload.CODEC.encode(buffer, payload);
            FireworkPayload decoded = FireworkPayload.CODEC.decode(buffer);
            assertEquals(0, buffer.readableBytes());
            return decoded;
        } finally {
            buffer.release();
        }
    }

    private static FireworkSnapshot snapshot(ResourceLocation id, String shape, long seed, int rays, int layers,
                                             int colors, int flight, boolean trail, boolean twinkle,
                                             List<Integer> tint) {
        return new FireworkSnapshot(id, shape,
                new FireworkSnapshot.Params(0.75, 0.4, 0.8, colors),
                seed, rays, layers, colors, flight, trail, twinkle, tint);
    }

    private static FireworkInput input(ResourceLocation id, List<ElementCount> composition,
                                       Set<ResourceLocation> tags, List<ResourceLocation> parts,
                                       int gunpowderParts, List<ResourceLocation> dyeParts,
                                       List<Integer> tint) {
        return FireworkInput.of(id, composition,
                Map.of(0, new ElementProfile(6, 0.8, 0.8), 1, new ElementProfile(4, 0.2, 0.7)),
                tags, parts, gunpowderParts, dyeParts, 1.0, tint);
    }

    private static FireworkRules fixedRules() {
        return new FireworkRules(List.of(new FireworkRules.Shape(
                ResourceLocation.parse("elesora:shape/ring"), "ring", false, Map.of(),
                FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY)),
                List.of("#elesora:firework/trail"), List.of("#elesora:firework/twinkle"),
                "#elesora:firework/dye", "#elesora:firework/gunpowder");
    }

    @Test
    void payloadRoundTripsEmptyAndPreservesEverySnapshotField() {
        FireworkPayload empty = roundTrip(new FireworkPayload(Map.of()));
        assertTrue(empty.snapshots().isEmpty());
        assertEquals(FireworkPayload.TYPE, empty.type());

        FireworkSnapshot rocket = snapshot(ROCKET, "ring", 12345L, 12, 2, 3, 2,
                true, false, TINTS);
        FireworkSnapshot star = snapshot(STAR, "star", FIXED_SEED, 7, 3, 0, 3,
                false, true, List.of());
        Map<ResourceLocation, FireworkSnapshot> original = new LinkedHashMap<>();
        original.put(ROCKET, rocket);
        original.put(STAR, star);
        FireworkPayload decoded = roundTrip(new FireworkPayload(original));

        assertEquals(2, decoded.snapshots().size());
        assertEquals(rocket, decoded.snapshots().get(ROCKET));
        assertEquals(star, decoded.snapshots().get(STAR));
        FireworkSnapshot actual = decoded.snapshots().get(ROCKET);
        assertEquals("ring", actual.shape());
        assertEquals(0.75, actual.params().symmetry());
        assertEquals(0.4, actual.params().energy());
        assertEquals(0.8, actual.params().cohesion());
        assertEquals(3, actual.params().colors());
        assertEquals(3, actual.colors());
        assertEquals(12345L, actual.seed());
        assertEquals(12, actual.rays());
        assertEquals(2, actual.layers());
        assertEquals(2, actual.flight());
        assertTrue(actual.trail());
        assertFalse(actual.twinkle());
        assertEquals(TINTS, actual.tint());
    }

    @Test
    void payloadRejectsNullInputsAndCopiesMutableInputs() {
        assertThrows(NullPointerException.class, () -> new FireworkPayload(null));
        assertThrows(NullPointerException.class, () -> snapshot(ROCKET, "ring", 1L, 8, 1, 1, 1,
                false, false, null));
        Map<ResourceLocation, FireworkSnapshot> source = new HashMap<>();
        FireworkSnapshot value = snapshot(ROCKET, "burst", 9L, 8, 1, 1, 1, false, false, TINTS);
        source.put(ROCKET, value);
        FireworkPayload payload = new FireworkPayload(source);
        source.clear();
        assertEquals(Map.of(ROCKET, value), payload.snapshots());

        List<Integer> tint = new ArrayList<>(TINTS);
        FireworkSnapshot copied = snapshot(ROCKET, "burst", 9L, 8, 1, 3, 1, false, false, tint);
        tint.clear();
        assertEquals(TINTS, copied.tint());
    }

    @Test
    void invalidSpecJsonAndRuleSpecsReportDiagnostics() {
        DataResult<FireworkSpec> missingId = FireworkSpec.decode(
                JsonParser.parseString("{\"kind\":\"shape\",\"generator\":\"ring\"}"));
        assertTrue(missingId.result().isEmpty());

        DataResult<FireworkSpec> badKind = FireworkSpec.decode(
                JsonParser.parseString("{\"id\":\"elesora:test/bad\",\"kind\":\"not_a_kind\"}"));
        assertTrue(badKind.result().isEmpty());
        assertTrue(badKind.error().orElseThrow().message().contains("unknown firework kind"));

        DataResult<FireworkSpec> noGenerator = FireworkSpec.decode(
                JsonParser.parseString("{\"id\":\"elesora:test/bad\",\"kind\":\"shape\"}"));
        assertTrue(noGenerator.result().isEmpty());
        assertTrue(noGenerator.error().orElseThrow().message().contains("needs a generator"));

        DataResult<FireworkSpec> inverted = FireworkSpec.decode(JsonParser.parseString(
                "{\"id\":\"elesora:test/bad\",\"kind\":\"shape\",\"generator\":\"ring\","
                        + "\"when\":{\"energy\":{\"min\":0.8,\"max\":0.2}}}"));
        assertTrue(inverted.result().isEmpty());
        assertTrue(inverted.error().orElseThrow().message().contains("inverted range"));

        DataResult<FireworkSpec> wrongType = FireworkSpec.decode(JsonParser.parseString(
                "{\"id\":\"elesora:test/bad\",\"kind\":\"shape\",\"generator\":\"ring\","
                        + "\"when\":{\"energy\":{\"min\":\"high\",\"max\":1.0}}}"));
        assertTrue(wrongType.result().isEmpty());

        FireworkSpec minimal = FireworkSpec.decode(JsonParser.parseString(
                "{\"id\":\"elesora:test/star\",\"kind\":\"star\"}")).getOrThrow();
        assertEquals(FireworkSpec.Kind.STAR, minimal.kind());
        assertEquals("", minimal.generator());
        assertFalse(minimal.preset());
        assertTrue(minimal.when().isEmpty());
        assertEquals(FireworkSpec.Mapping.EMPTY, minimal.rays());
        assertEquals(FireworkSpec.Mapping.EMPTY, minimal.layers());
        JsonElement encoded = FireworkSpec.CODEC.encodeStart(JsonOps.INSTANCE, minimal).getOrThrow();
        assertEquals(minimal, FireworkSpec.decode(encoded).getOrThrow());
    }

    @Test
    void rulesLoaderWarnsAndSkipsUnknownGeneratorsAndConflictingTags() {
        List<FireworkSpec> specs = List.of(
                new FireworkSpec(ResourceLocation.parse("elesora:shape/unknown"), FireworkSpec.Kind.SHAPE,
                        "spiral_unknown", false, Map.of(), FireworkSpec.Mapping.EMPTY,
                        FireworkSpec.Mapping.EMPTY, "", "", "", ""),
                new FireworkSpec(ResourceLocation.parse("elesora:shape/two"), FireworkSpec.Kind.SHAPE,
                        "ring", false, Map.of("energy", new FireworkSpec.Range(0.0, 1.0),
                        "cohesion", new FireworkSpec.Range(0.0, 1.0)),
                        FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY, "", "", "", ""),
                new FireworkSpec(ResourceLocation.parse("elesora:shape/one"), FireworkSpec.Kind.SHAPE,
                        "sphere", false, Map.of("energy", new FireworkSpec.Range(0.0, 1.0)),
                        FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY, "", "", "", ""),
                new FireworkSpec(ResourceLocation.parse("elesora:star/a"), FireworkSpec.Kind.STAR,
                        "", false, Map.of(), FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY,
                        "", "", "#elesora:firework/dye", "#elesora:firework/gunpowder"),
                new FireworkSpec(ResourceLocation.parse("elesora:star/b"), FireworkSpec.Kind.STAR,
                        "", false, Map.of(), FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY,
                        "", "", "#elesora:firework/other_dye", "#elesora:firework/other_gunpowder"));
        List<String> warnings = new ArrayList<>();
        FireworkRules rules = FireworkRules.load(specs, warnings::add);

        assertEquals(2, rules.shapes().size());
        assertEquals("ring", rules.shapes().get(0).generator());
        assertEquals("sphere", rules.shapes().get(1).generator());
        assertTrue(warnings.stream().anyMatch(warning -> warning.contains("unknown generator")));
        assertTrue(warnings.stream().anyMatch(warning -> warning.contains("conflicting dye tag")));
        assertTrue(warnings.stream().anyMatch(warning -> warning.contains("conflicting gunpowder tag")));
        assertEquals("#elesora:firework/dye", rules.dyeTag());
        assertEquals("#elesora:firework/gunpowder", rules.gunpowderTag());
    }

    @Test
    void emptyInputsUseDefinedFallbacksAndBudgets() {
        FireworkInput empty = input(STAR, List.of(), Set.of(), List.of(), 0, List.of(), List.of());
        assertEquals(EMPTY_SEED, Fireworks.seedOf(List.of()));
        FireworkSnapshot.Params params = Fireworks.paramsOf(empty, FireworkBudget.DEFAULT);
        assertEquals(new FireworkSnapshot.Params(0.5, 0.5, 0.5, 0), params);
        FireworkSnapshot snapshot = Fireworks.compute(empty, FireworkRules.EMPTY, FireworkBudget.DEFAULT);
        assertEquals("burst", snapshot.shape());
        assertEquals(EMPTY_SEED, snapshot.seed());
        assertEquals(1, snapshot.flight());
        assertFalse(snapshot.trail());
        assertFalse(snapshot.twinkle());
        assertTrue(snapshot.tint().isEmpty());
        assertTrue(snapshot.rays() >= 1);
        assertTrue(snapshot.layers() >= 1);
        assertTrue(snapshot.rays() * snapshot.layers() <= FireworkBudget.DEFAULT.rayLayerBudget());

        assertTrue(FireworkPattern.of(null, FireworkBudget.DEFAULT).isEmpty());
        FireworkSnapshot untinted = snapshot(STAR, "sphere", 5L, 4, 1, 0, 1,
                false, false, List.of());
        List<FireworkPattern.Spark> sparks = FireworkPattern.of(untinted, FireworkBudget.DEFAULT);
        assertEquals(4, sparks.size());
        assertTrue(sparks.stream().allMatch(spark -> spark.color() == 0xFFFFFF));
        assertTrue(sparks.stream().allMatch(spark -> Double.isFinite(spark.x())
                && Double.isFinite(spark.y()) && Double.isFinite(spark.z())));

        FireworkInput noisy = input(STAR, List.of(ElementCount.of(0, -4)), Set.of(),
                List.of(GUNPOWDER), 4, List.of(RED_DYE), List.of(-1, 0x123456, -2, 0x123456));
        FireworkSnapshot filtered = Fireworks.compute(noisy, FireworkRules.EMPTY, FireworkBudget.DEFAULT);
        assertEquals(1, filtered.params().colors());
        assertEquals(List.of(0x123456), filtered.tint());
        assertEquals(3, filtered.flight());
        assertNull(Fireworks.parseTag(null));
        assertNull(Fireworks.parseTag(""));
        assertFalse(Fireworks.hasTag(Set.of(TRAIL), List.of("#", "")));

        FireworkRules previous = FireworkRulesHolder.get();
        try {
            FireworkRulesHolder.set(null);
            assertEquals(FireworkRules.EMPTY, FireworkRulesHolder.get());
        } finally {
            FireworkRulesHolder.set(previous);
        }
    }

    @Test
    void fixedSeedDisplayIsReproducibleAcrossComputePayloadAndPattern() {
        List<ElementCount> composition = List.of(ElementCount.of(0, 3), ElementCount.of(1, 2));
        List<ElementCount> reordered = List.of(ElementCount.of(1, 2), ElementCount.of(0, 3));
        assertEquals(FIXED_SEED, Fireworks.seedOf(composition));
        assertEquals(FIXED_SEED, Fireworks.seedOf(reordered));
        assertNotEquals(FIXED_SEED, Fireworks.seedOf(
                List.of(new ElementCount(0, 1, 3), ElementCount.of(1, 2))));

        FireworkInput input = input(STAR, composition, Set.of(TRAIL, TWINKLE),
                List.of(GUNPOWDER, GUNPOWDER, RED_DYE, BLUE_DYE), 2,
                List.of(RED_DYE, BLUE_DYE), List.of(0xFF0000, 0x00FF00, 0xFF0000));
        FireworkRules rules = fixedRules();
        FireworkSnapshot first = Fireworks.compute(input, rules, FireworkBudget.DEFAULT);
        FireworkSnapshot second = Fireworks.compute(input, rules, FireworkBudget.DEFAULT);
        assertEquals(first, second);
        assertEquals(FIXED_SEED, first.seed());
        assertEquals("ring", first.shape());
        assertEquals(2, first.flight());
        assertTrue(first.trail());
        assertTrue(first.twinkle());
        assertEquals(List.of(0xFF0000, 0x00FF00), first.tint());
        assertEquals(2, first.params().colors());

        List<FireworkPattern.Spark> sparks = FireworkPattern.of(first, FireworkBudget.DEFAULT);
        assertEquals(first.rays() * first.layers(), sparks.size());
        assertFalse(sparks.isEmpty());
        assertTrue(sparks.stream().allMatch(spark -> Double.isFinite(spark.x())
                && Double.isFinite(spark.y()) && Double.isFinite(spark.z())
                && Double.isFinite(spark.vx()) && Double.isFinite(spark.vy())
                && Double.isFinite(spark.vz())));
        assertEquals(sparks, FireworkPattern.of(second, FireworkBudget.DEFAULT));

        FireworkPayload payload = roundTrip(new FireworkPayload(Map.of(STAR, first)));
        FireworkSnapshot decoded = payload.snapshots().get(STAR);
        assertEquals(first, decoded);
        assertEquals(sparks, FireworkPattern.of(decoded, FireworkBudget.DEFAULT));
    }

    @Test
    void viewConsumesSnapshotsWithoutWritingBackIdentityOrPayload() {
        List<ElementCount> composition = List.of(ElementCount.of(0, 3), ElementCount.of(1, 2));
        FireworkInput input = input(STAR, composition, Set.of(TRAIL),
                List.of(GUNPOWDER, RED_DYE), 1, List.of(RED_DYE), TINTS);
        FireworkSnapshot original = Fireworks.compute(input, fixedRules(), FireworkBudget.DEFAULT);
        assertEquals(composition, input.composition());
        assertEquals(List.of(GUNPOWDER, RED_DYE), input.parts());
        assertEquals(TINTS, input.tint());
        assertEquals(3, original.tint().size());
        assertEquals("ring", original.shape());

        CompositionStore.put(STAR, composition);
        String identity = MaterialIdentity.of(STAR);
        Map<ResourceLocation, List<ElementCount>> stored = CompositionStore.all();
        FireworkPayload payload = new FireworkPayload(Map.of(STAR, original));
        List<FireworkPattern.Spark> sparks = FireworkPattern.of(original, FireworkBudget.DEFAULT);

        FireworkView.accept(payload);
        assertSame(original, FireworkView.of(STAR));
        assertEquals(payload.snapshots(), FireworkView.all());
        assertEquals(sparks, FireworkPattern.of(FireworkView.of(STAR), FireworkBudget.DEFAULT));
        assertEquals(sparks, FireworkPattern.of(original, FireworkBudget.DEFAULT));
        assertEquals(original, payload.snapshots().get(STAR));
        assertEquals(identity, MaterialIdentity.of(STAR));
        assertEquals(stored, CompositionStore.all());

        FireworkView.clear();
        assertNull(FireworkView.of(STAR));
        assertTrue(FireworkView.all().isEmpty());
        assertEquals(identity, MaterialIdentity.of(STAR));
    }

    @Test
    void colorNeverDeterminesMaterialIdentityOrSeed() {
        ColorRules.set(Map.of("shared", "#336699"));
        ResourceLocation alpha = ResourceLocation.fromNamespaceAndPath("test", "shared_alpha");
        ResourceLocation beta = ResourceLocation.fromNamespaceAndPath("test", "shared_beta");
        assertEquals(0x336699, ColorRules.colorOf(alpha));
        assertEquals(ColorRules.colorOf(alpha), ColorRules.colorOf(beta));

        CompositionStore.put(alpha, List.of(ElementCount.of(0, 2)));
        CompositionStore.put(beta, List.of(ElementCount.of(1, 3)));
        String alphaIdentity = MaterialIdentity.of(alpha);
        String betaIdentity = MaterialIdentity.of(beta);
        assertNotEquals(alphaIdentity, betaIdentity);
        assertTrue(alphaIdentity.startsWith("composition:"));
        assertTrue(betaIdentity.startsWith("composition:"));
        ColorRules.colorOf(alpha);
        assertEquals(alphaIdentity, MaterialIdentity.of(alpha));
        assertEquals(betaIdentity, MaterialIdentity.of(beta));

        int sharedTint = ColorRules.colorOf(alpha);
        FireworkInput alphaInput = input(alpha, List.of(ElementCount.of(0, 2)), Set.of(),
                List.of(RED_DYE), 1, List.of(RED_DYE), List.of(sharedTint));
        FireworkInput betaInput = input(beta, List.of(ElementCount.of(1, 3)), Set.of(),
                List.of(RED_DYE), 1, List.of(RED_DYE), List.of(sharedTint));
        FireworkSnapshot alphaSnapshot = Fireworks.compute(alphaInput, fixedRules(), FireworkBudget.DEFAULT);
        FireworkSnapshot betaSnapshot = Fireworks.compute(betaInput, fixedRules(), FireworkBudget.DEFAULT);
        assertEquals(alphaSnapshot.tint(), betaSnapshot.tint());
        assertEquals(alphaSnapshot.params().colors(), betaSnapshot.params().colors());
        assertNotEquals(alphaSnapshot.seed(), betaSnapshot.seed());
        assertNotEquals(alphaSnapshot.id(), betaSnapshot.id());

        FireworkInput warmer = input(alpha, List.of(ElementCount.of(0, 2)), Set.of(),
                List.of(RED_DYE), 1, List.of(RED_DYE), List.of(0x112233));
        FireworkInput cooler = input(alpha, List.of(ElementCount.of(0, 2)), Set.of(),
                List.of(RED_DYE), 1, List.of(RED_DYE), List.of(0x445566));
        FireworkSnapshot warmSnapshot = Fireworks.compute(warmer, fixedRules(), FireworkBudget.DEFAULT);
        FireworkSnapshot coolSnapshot = Fireworks.compute(cooler, fixedRules(), FireworkBudget.DEFAULT);
        assertNotEquals(warmSnapshot.tint(), coolSnapshot.tint());
        assertEquals(warmSnapshot.seed(), coolSnapshot.seed());
        assertEquals(alphaIdentity, MaterialIdentity.of(alpha));
    }
}

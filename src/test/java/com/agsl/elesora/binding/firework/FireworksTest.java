package com.agsl.elesora.binding.firework;

import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FireworksTest {
    private static final ResourceLocation ID = ResourceLocation.parse("minecraft:firework_star");
    private static final ResourceLocation TRAIL = ResourceLocation.parse("elesora:firework/trail");
    private static final ResourceLocation TWINKLE = ResourceLocation.parse("elesora:firework/twinkle");
    private static final ResourceLocation GUNPOWDER = ResourceLocation.parse("minecraft:gunpowder");
    private static final ResourceLocation DYE = ResourceLocation.parse("minecraft:red_dye");
    private static final ResourceLocation DYE_TWO = ResourceLocation.parse("minecraft:blue_dye");

    private static FireworkInput input(List<ElementCount> composition, Set<ResourceLocation> tags,
                                       List<ResourceLocation> parts, int gunpowderParts,
                                       List<ResourceLocation> dyeParts, double perGunpowder,
                                       List<Integer> tint) {
        return FireworkInput.of(ID, composition,
                Map.of(0, new ElementProfile(6, 0.8, 0.8), 1, new ElementProfile(4, 0.2, 0.7)),
                tags, parts, gunpowderParts, dyeParts, perGunpowder, tint);
    }

    private static FireworkRules observableRules() {
        return new FireworkRules(List.of(), List.of("#elesora:firework/trail"),
                List.of("#elesora:firework/twinkle"), "#elesora:firework/dye",
                "#elesora:firework/gunpowder");
    }

    @Test
    void seedIsSortedCompositionHash() {
        List<ElementCount> first = List.of(ElementCount.of(1, 2), ElementCount.of(0, 3));
        List<ElementCount> reordered = List.of(ElementCount.of(0, 3), ElementCount.of(1, 2));
        assertEquals(Fireworks.seedOf(first), Fireworks.seedOf(reordered));
        assertNotEquals(Fireworks.seedOf(first),
                Fireworks.seedOf(List.of(ElementCount.of(0, 3), ElementCount.of(1, 3))));
    }

    @Test
    void sameCompositionProducesSameSnapshot() {
        FireworkInput input = input(List.of(ElementCount.of(0, 3), ElementCount.of(1, 1)),
                Set.of(), List.of(), 1, List.of(), 1.0, List.of());
        FireworkSnapshot first = Fireworks.compute(input, observableRules(), FireworkBudget.DEFAULT);
        FireworkSnapshot second = Fireworks.compute(input, observableRules(), FireworkBudget.DEFAULT);
        assertEquals(first, second);
        assertEquals(Fireworks.seedOf(input.composition()), first.seed());
    }

    @Test
    void paramsAreDerivedDeterministicallyFromComposition() {
        FireworkInput dense = input(List.of(ElementCount.of(0, 5), ElementCount.of(1, 4)),
                Set.of(), List.of(), 1, List.of(), 1.0, List.of());
        FireworkInput sparse = input(List.of(ElementCount.of(0, 1), ElementCount.of(1, 1)),
                Set.of(), List.of(), 1, List.of(), 1.0, List.of());
        FireworkSnapshot.Params a = Fireworks.paramsOf(dense, FireworkBudget.DEFAULT);
        FireworkSnapshot.Params b = Fireworks.paramsOf(dense, FireworkBudget.DEFAULT);
        FireworkSnapshot.Params c = Fireworks.paramsOf(sparse, FireworkBudget.DEFAULT);
        assertEquals(a, b);
        assertTrue(a.symmetry() > c.symmetry());
        assertTrue(a.energy() > c.energy());
        assertTrue(a.cohesion() > c.cohesion());
    }

    @Test
    void budgetCapsRaysLayersColorsAndParticleCount() {
        FireworkRules rules = new FireworkRules(List.of(new FireworkRules.Shape(
                ResourceLocation.parse("elesora:shape/burst"), "burst", false,
                Map.of(),
                new FireworkSpec.Mapping("energy", 4.0, 1, 64),
                new FireworkSpec.Mapping("layer_count", 1.0, 1, 8))), List.of(), List.of(), "", "");
        FireworkInput input = input(List.of(ElementCount.of(0, 8)), Set.of(),
                List.of(GUNPOWDER, GUNPOWDER, GUNPOWDER, DYE), 3, List.of(DYE, DYE), 1.0,
                List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10));
        FireworkBudget budget = FireworkBudget.of(12, 2, 4);
        FireworkSnapshot snapshot = Fireworks.compute(input, rules, budget);
        assertTrue(snapshot.rays() * snapshot.layers() <= budget.rayLayerBudget());
        assertTrue(snapshot.rays() > 0);
        assertTrue(snapshot.layers() <= budget.maxLayers());
        assertTrue(snapshot.colors() <= budget.maxColors());
        assertEquals(budget.maxColors(), snapshot.tint().size());
    }

    @Test
    void trailAndTwinkleAreTagDerivedObservables() {
        FireworkInput plain = input(List.of(ElementCount.of(0, 2)), Set.of(),
                List.of(), 0, List.of(), 1.0, List.of());
        FireworkInput special = input(List.of(ElementCount.of(0, 2)), Set.of(TRAIL, TWINKLE),
                List.of(), 0, List.of(), 1.0, List.of());
        FireworkSnapshot plainShape = Fireworks.compute(plain, observableRules(), FireworkBudget.DEFAULT);
        FireworkSnapshot specialShape = Fireworks.compute(special, observableRules(), FireworkBudget.DEFAULT);
        assertFalse(plainShape.trail());
        assertFalse(plainShape.twinkle());
        assertTrue(specialShape.trail());
        assertTrue(specialShape.twinkle());
        assertTrue(Fireworks.hasTag(Set.of(TRAIL), observableRules().trailTags()));
        assertFalse(Fireworks.hasTag(Set.of(TWINKLE), observableRules().trailTags()));
    }

    @Test
    void gunpowderPartsAndDyePartsAreResolvedByTagMembership() {
        List<ResourceLocation> parts = List.of(GUNPOWDER, GUNPOWDER, DYE, DYE_TWO);
        assertEquals(2, Fireworks.partsInTag(parts, Set.of(GUNPOWDER)).size());
        assertEquals(2, Fireworks.partsInTag(parts, Set.of(DYE, DYE_TWO)).size());
        assertTrue(Fireworks.partsInTag(parts, Set.of()).isEmpty());
        FireworkInput input = input(List.of(ElementCount.of(0, 4)), Set.of(),
                parts, 2, List.of(DYE, DYE_TWO), 1.0, List.of());
        FireworkSnapshot snapshot = Fireworks.compute(input, observableRules(), FireworkBudget.DEFAULT);
        assertEquals(2, snapshot.flight());
        assertEquals(2, snapshot.colors());
    }

    @Test
    void flightIsClampedToOneThroughThree() {
        FireworkInput tooFew = input(List.of(ElementCount.of(0, 1)), Set.of(),
                List.of(), 0, List.of(), 1.0, List.of());
        FireworkInput tooMany = input(List.of(ElementCount.of(0, 1)), Set.of(),
                List.of(), 5, List.of(), 1.0, List.of());
        assertEquals(1, Fireworks.compute(tooFew, observableRules(), FireworkBudget.DEFAULT).flight());
        assertEquals(3, Fireworks.compute(tooMany, observableRules(), FireworkBudget.DEFAULT).flight());
    }

    @Test
    void shapeSelectionFollowsParameterRanges() {
        FireworkRules rules = shapeRules();
        assertEquals("ring", Fireworks.selectShape(
                new FireworkSnapshot.Params(0.9, 0.2, 0.9, 2), 1, rules).generator());
        assertEquals("sphere", Fireworks.selectShape(
                new FireworkSnapshot.Params(0.3, 0.2, 0.9, 2), 1, rules).generator());
        assertEquals("burst", Fireworks.selectShape(
                new FireworkSnapshot.Params(0.2, 0.9, 0.2, 4), 1, rules).generator());
        assertEquals("large_ball", Fireworks.selectShape(
                new FireworkSnapshot.Params(0.2, 0.4, 0.4, 2), 1, rules).generator());
    }

    @Test
    void datapackShapesDecodeWithoutWarnings() throws Exception {
        List<FireworkSpec> specs = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Path dir = Path.of("src/main/resources/data/elesora/binding/firework");
        try (var files = Files.list(dir)) {
            for (Path file : files.sorted().toList()) {
                JsonElement json = JsonParser.parseString(
                        Files.readString(file, StandardCharsets.UTF_8));
                specs.add(FireworkSpec.decode(json).result().orElseThrow());
            }
        }
        FireworkRules rules = FireworkRules.load(specs, warnings::add);
        assertTrue(warnings.isEmpty(), () -> "warnings: " + warnings);
        assertEquals(9, rules.shapes().size());
        assertEquals(5, rules.shapes().stream().filter(FireworkRules.Shape::preset).count());
        Set<String> generators = Set.of("sphere", "ring", "star", "burst");
        assertTrue(generators.stream().allMatch(generator -> rules.shapes().stream()
                .anyMatch(shape -> !shape.preset() && shape.generator().equals(generator))));
        assertEquals("#elesora:firework/trail", rules.trailTags().getFirst());
        assertEquals("#elesora:firework/twinkle", rules.twinkleTags().getFirst());
        assertEquals("#elesora:firework/dye", rules.dyeTag());
        assertEquals("#elesora:firework/gunpowder", rules.gunpowderTag());
    }

    private static FireworkRules shapeRules() {
        return new FireworkRules(List.of(
                new FireworkRules.Shape(ResourceLocation.parse("elesora:shape/ring"), "ring", false,
                        Map.of("cohesion", new FireworkSpec.Range(0.6, 1.0),
                                "symmetry", new FireworkSpec.Range(0.6, 1.0)),
                        FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY),
                new FireworkRules.Shape(ResourceLocation.parse("elesora:shape/sphere"), "sphere", false,
                        Map.of("cohesion", new FireworkSpec.Range(0.6, 1.0),
                                "energy", new FireworkSpec.Range(0.0, 0.4)),
                        FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY),
                new FireworkRules.Shape(ResourceLocation.parse("elesora:shape/burst"), "burst", false,
                        Map.of("energy", new FireworkSpec.Range(0.6, 1.0),
                                "cohesion", new FireworkSpec.Range(0.0, 0.5)),
                        FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY),
                new FireworkRules.Shape(ResourceLocation.parse("elesora:preset/large_ball"), "large_ball",
                        true, Map.of("energy", new FireworkSpec.Range(0.25, 0.55)),
                        FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY)),
                List.of(), List.of(), "", "");
    }
}

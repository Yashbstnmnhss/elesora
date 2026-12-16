package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.GeneratedSources;
import com.agsl.elesora.binding.GeneratedSpec;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.source.SourceSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedBiomassTest {
    private static final GeneratedSpec BIOMASS_SPEC =
            new GeneratedSpec(GeneratedSpec.VERSION, "item/biomass", "elesora:source");

    private ElementTable table;
    private BiologyRules rules;

    @BeforeEach
    void setUp() throws Exception {
        BiologyFixtures.loadHolders();
        Biomass.clearGenerated();
        SourceHolder.clear();
        table = BiologyFixtures.table();
        rules = BiologyFixtures.rules();
    }

    @AfterEach
    void tearDown() {
        Biomass.clearGenerated();
        SourceHolder.clear();
    }

    @Test
    void shippedBiomassGeneratedSourceDeclaresCurrentVersion() throws IOException {
        Path file = Path.of("src/main/resources/data/elesora/binding/generated/item/biomass.json");
        Assumptions.assumeTrue(Files.isRegularFile(file),
                "datapack file not available from " + Path.of(".").toAbsolutePath());
        GeneratedSpec spec = GeneratedSpec.decode(JsonParser.parseString(
                Files.readString(file, StandardCharsets.UTF_8))).getOrThrow();
        assertEquals(1, spec.version());
        assertEquals("item/biomass", spec.source());
        assertEquals("elesora:source", spec.type());
        assertTrue(spec.mismatchWarning().isEmpty());
        assertTrue(GeneratedSources.biomassEnabled(List.of(spec)));
    }

    @Test
    void matchesComputeBackboneSizeEnvironmentAndOrgan() {
        ResourceLocation beef = BiologyFixtures.id("minecraft:beef");
        ResourceLocation string = BiologyFixtures.id("minecraft:string");
        GeneratedSources.SourceEntity aquatic =
                new GeneratedSources.SourceEntity("WATER_CREATURE",
                        BiologyFixtures.id("minecraft:overworld"), Set.of());
        GeneratedSources.SourceEntity nether =
                new GeneratedSources.SourceEntity("MONSTER",
                        BiologyFixtures.id("minecraft:the_nether"), Set.of());
        List<GeneratedSources.BiomassInput> inputs = List.of(
                new GeneratedSources.BiomassInput(beef, Set.of(), nether, 2.0),
                new GeneratedSources.BiomassInput(string, Set.of(), aquatic, 0.3));

        Map<ResourceLocation, Biomass.Composition> generated =
                GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules, inputs);

        assertEquals(2, generated.size());
        Biomass.Composition beefComposition = generated.get(beef);
        assertEquals(BiologyFixtures.id("elesora:flesh"), beefComposition.organ());
        assertEquals(BiologyFixtures.id("elesora:nether"), beefComposition.environment());
        assertEquals(Biomass.Size.LARGE, beefComposition.size());
        assertEquals(3, beefComposition.backbone());
        assertEquals(Biomass.of(table, beef, Set.of(), "MONSTER",
                BiologyFixtures.id("minecraft:the_nether"), 2.0, rules), beefComposition);

        Biomass.Composition stringComposition = generated.get(string);
        assertEquals(BiologyFixtures.id("elesora:fibrous"), stringComposition.organ());
        assertEquals(BiologyFixtures.id("elesora:aquatic"), stringComposition.environment());
        assertEquals(Biomass.Size.SMALL, stringComposition.size());
        assertEquals(1, stringComposition.backbone());
    }

    @Test
    void environmentFallsBackToSourceOriginWithoutEntitySource() {
        ResourceLocation leather = BiologyFixtures.id("minecraft:leather");
        SourceHolder.set(List.of(new SourceSpec("elesora:aquatic_origin", "aquatic", List.of(leather))));
        List<GeneratedSources.BiomassInput> inputs = List.of(
                new GeneratedSources.BiomassInput(leather, Set.of(), null, 0.3));

        Biomass.Composition composition = GeneratedSources.biomass(
                List.of(BIOMASS_SPEC), table, rules, inputs).get(leather);

        assertEquals(BiologyFixtures.id("elesora:aquatic"), composition.environment());
        assertEquals(BiologyFixtures.id("elesora:hide"), composition.organ());
        assertEquals(1, composition.backbone());
    }

    @Test
    void entityTraitsSelectEnvironment() {
        ResourceLocation bone = BiologyFixtures.id("minecraft:bone");
        GeneratedSources.SourceEntity cold =
                new GeneratedSources.SourceEntity("UNKNOWN", null, Set.of("cold"));
        Biomass.Composition composition = GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules,
                List.of(new GeneratedSources.BiomassInput(bone, Set.of(), cold, 1.0))).get(bone);

        assertEquals(BiologyFixtures.id("elesora:cold"), composition.environment());
        assertEquals(BiologyFixtures.id("elesora:skeletal"), composition.organ());
        assertEquals(2, composition.backbone());
    }

    @Test
    void unmatchedOrAmbiguousItemsAreNotGenerated() {
        ResourceLocation redstone = BiologyFixtures.id("minecraft:redstone");
        ResourceLocation beef = BiologyFixtures.id("minecraft:beef");
        List<GeneratedSources.BiomassInput> inputs = List.of(
                new GeneratedSources.BiomassInput(redstone, Set.of(), null, 0.3),
                new GeneratedSources.BiomassInput(beef, Set.of(), null, 0.3));
        assertFalse(GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules, inputs)
                .containsKey(redstone));

        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(new OrganSpec(BiologyFixtures.id("elesora:ambiguous"), "hard", List.of(beef),
                List.of(), List.of()));
        OrganHolder.set(specs);
        assertTrue(GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules, inputs).isEmpty());
    }

    @Test
    void disabledDeclarationProducesNoGeneratedComposition() {
        ResourceLocation beef = BiologyFixtures.id("minecraft:beef");
        List<GeneratedSources.BiomassInput> inputs = List.of(
                new GeneratedSources.BiomassInput(beef, Set.of(), null, 0.3));
        GeneratedSpec other = new GeneratedSpec(1, "item/food", "elesora:food");
        assertTrue(GeneratedSources.biomass(List.of(other), table, rules, inputs).isEmpty());
        assertTrue(GeneratedSources.biomass(List.of(), table, rules, inputs).isEmpty());
        assertFalse(GeneratedSources.biomassEnabled(List.of(other)));
    }

    @Test
    void generatedCompositionIsDeterministicAndConserved() {
        ResourceLocation beef = BiologyFixtures.id("minecraft:beef");
        ResourceLocation bone = BiologyFixtures.id("minecraft:bone");
        Set<String> firstTags = new LinkedHashSet<>(List.of("a", "b"));
        Set<String> secondTags = new LinkedHashSet<>(List.of("b", "a"));
        List<GeneratedSources.BiomassInput> first = List.of(
                new GeneratedSources.BiomassInput(beef, firstTags, null, 0.3),
                new GeneratedSources.BiomassInput(bone, Set.of(), null, 1.0));
        List<GeneratedSources.BiomassInput> second = List.of(
                new GeneratedSources.BiomassInput(bone, Set.of(), null, 1.0),
                new GeneratedSources.BiomassInput(beef, secondTags, null, 0.3));

        Map<ResourceLocation, Biomass.Composition> left =
                GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules, first);
        Map<ResourceLocation, Biomass.Composition> right =
                GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules, second);
        assertEquals(left, right);
        assertEquals(left, GeneratedSources.biomass(List.of(BIOMASS_SPEC), table, rules, first));

        for (Biomass.Composition composition : left.values()) {
            Map<Integer, Integer> accumulated = new TreeMap<>();
            for (ElementCount count : composition.counts()) {
                assertTrue(count.count() > 0);
                accumulated.merge(count.elementIndex(), count.count(), Integer::sum);
            }
            assertEquals(Conservation.reduceCounts(accumulated), composition.counts());
        }
    }

    @Test
    void publishedGeneratedMapIsReadByItem() {
        ResourceLocation beef = BiologyFixtures.id("minecraft:beef");
        Biomass.setGenerated(Map.of(beef, Biomass.of(table, beef, Set.of(), "CREATURE",
                BiologyFixtures.id("minecraft:overworld"), 0.3, rules)));
        assertEquals(1, Biomass.generatedCount());
        assertEquals(BiologyFixtures.id("elesora:flesh"), Biomass.generated(beef).organ());
        assertNull(Biomass.generated(BiologyFixtures.id("minecraft:redstone")));
    }
}

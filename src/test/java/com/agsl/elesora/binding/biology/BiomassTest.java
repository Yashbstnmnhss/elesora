package com.agsl.elesora.binding.biology;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BiomassTest {
    private static final Set<String> NO_TAGS = Set.of();

    private ElementTable table;
    private com.agsl.elesora.binding.BiologyRules rules;

    @BeforeEach
    void setUp() throws Exception {
        BiologyFixtures.loadHolders();
        table = BiologyFixtures.table();
        rules = BiologyFixtures.rules();
    }

    @Test
    void compositionIsBackboneTimesEnvironmentTimesOrgan() {
        Biomass.Composition result = Biomass.of(table, BiologyFixtures.id("minecraft:beef"), NO_TAGS,
                "CREATURE", BiologyFixtures.id("minecraft:overworld"), 2.0, rules);

        assertTrue(result.resolved());
        assertEquals(BiologyFixtures.id("elesora:flesh"), result.organ());
        assertEquals(BiologyFixtures.id("elesora:temperate"), result.environment());
        assertEquals(Biomass.Size.LARGE, result.size());
        assertEquals(3, result.backbone());
        assertEquals(List.of(new ElementCount(3, 1), new ElementCount(5, 2), new ElementCount(6, 3)),
                result.counts());
    }

    @Test
    void backboneAndEnvironmentAreDerivedFromBulkAndSource() {
        assertEquals(Biomass.Size.SMALL, Biomass.sizeOf(0.3, rules));
        assertEquals(Biomass.Size.MEDIUM, Biomass.sizeOf(1.0, rules));
        assertEquals(Biomass.Size.LARGE, Biomass.sizeOf(1.2, rules));
        assertEquals(1, Biomass.backboneOf(Biomass.Size.SMALL, rules));
        assertEquals(2, Biomass.backboneOf(Biomass.Size.MEDIUM, rules));
        assertEquals(3, Biomass.backboneOf(Biomass.Size.LARGE, rules));

        Biomass.Composition result = Biomass.of(table, BiologyFixtures.id("minecraft:leather"), NO_TAGS,
                "MONSTER", BiologyFixtures.id("minecraft:the_nether"), 0.3, rules);
        assertEquals(BiologyFixtures.id("elesora:hide"), result.organ());
        assertEquals(BiologyFixtures.id("elesora:nether"), result.environment());
        assertEquals(List.of(new ElementCount(1, 1), new ElementCount(3, 1), new ElementCount(6, 1)),
                result.counts());

        Biomass.Composition aquatic = Biomass.of(table, BiologyFixtures.id("minecraft:string"), NO_TAGS,
                "WATER_CREATURE", BiologyFixtures.id("minecraft:overworld"), 0.3, rules);
        assertEquals(BiologyFixtures.id("elesora:aquatic"), aquatic.environment());
        assertEquals(BiologyFixtures.id("elesora:fibrous"), aquatic.organ());
    }

    @Test
    void inorganicDropGetsNoFabricatedComposition() {
        Biomass.Composition result = Biomass.of(table, BiologyFixtures.id("minecraft:redstone"), NO_TAGS,
                "MONSTER", BiologyFixtures.id("minecraft:overworld"), 0.3, rules);
        assertFalse(result.resolved());
        assertTrue(result.counts().isEmpty());
        assertEquals(0, result.backbone());
    }

    @Test
    void derivationIsDeterministicRegardlessOfTagOrder() {
        Set<String> first = new LinkedHashSet<>(List.of("a", "b"));
        Set<String> second = new LinkedHashSet<>(List.of("b", "a"));
        Biomass.Composition left = Biomass.of(table, BiologyFixtures.id("minecraft:bone"), first,
                "CREATURE", BiologyFixtures.id("minecraft:the_end"), 1.0, rules);
        Biomass.Composition right = Biomass.of(table, BiologyFixtures.id("minecraft:bone"), second,
                "CREATURE", BiologyFixtures.id("minecraft:the_end"), 1.0, rules);
        assertEquals(left, right);
        assertEquals(left, Biomass.of(table, BiologyFixtures.id("minecraft:bone"), first,
                "CREATURE", BiologyFixtures.id("minecraft:the_end"), 1.0, rules));
    }

    @Test
    void traceReusesClassGroupElementWithoutANewElement() {
        List<ElementCount> trace = Biomass.trace(table, rules);
        assertEquals(List.of(new ElementCount(2, 1)), trace);
        assertTrue(table.elements().get(2).tags().contains("skeletal"));
        assertTrue(table.elements().stream().noneMatch(element -> element.key().contains("trace")));
        assertEquals(trace, Biomass.trace(table, rules));
    }
}

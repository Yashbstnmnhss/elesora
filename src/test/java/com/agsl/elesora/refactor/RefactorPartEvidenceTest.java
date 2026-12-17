package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.MaterialIdentity;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.medium.RoleSpec;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorPartEvidenceTest {
    @AfterEach
    void reset() {
        CompositionStore.clear();
        PartLedger.clear();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    private static ElementTable oreTable() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "G", "g", 1, 9.0, 1.0, 1.0, 1.0,
                        List.of(), false),
                new Element(1, 1, 2, "M", "m", 4, 1.0, 9.0, 9.0, 9.0,
                        List.of(), false)));
    }

    @Test
    void oreToIngotKeepsMetalAndSeparatesGangue() {
        ElementTable table = oreTable();
        ResourceLocation ore = id("ore");
        ResourceLocation ingot = id("ingot");
        ResourceLocation gangue = id("gangue");
        ElementCount metal = new ElementCount(1, 3);
        ElementCount waste = new ElementCount(0, 7);
        CompositionStore.put(ore, List.of(waste, metal));
        CompositionStore.put(ingot, List.of(metal));
        CompositionStore.put(gangue, List.of(waste));

        Map<ResourceLocation, List<ResourceLocation>> adjacency = new LinkedHashMap<>();
        adjacency.put(ore, List.of(ingot, gangue));
        adjacency.put(ingot, List.of());
        adjacency.put(gangue, List.of());
        List<ResourceLocation> component = Conservation.components(adjacency).stream()
                .filter(values -> values.contains(ore))
                .findFirst()
                .orElseThrow();
        assertEquals(3, Conservation.components(adjacency).size());
        assertEquals(List.of(ore), component);
        assertTrue(adjacency.get(ore).contains(ingot));
        assertFalse(component.contains(ingot));
        assertFalse(component.contains(gangue));

        assertEquals(0.3, OreView.mineralFraction(table, ore, ingot), 1e-9);
        Bundle oreBundle = Bundle.normalize(Map.of("gangue", 7.0, "mineral", 3.0));
        assertEquals(0.7, oreBundle.fractionOf("gangue"), 1e-9);
        assertEquals(0.3, oreBundle.fractionOf("mineral"), 1e-9);
        assertEquals(3.8, oreBundle.mass(Map.of("gangue", 2.0, "mineral", 8.0)), 1e-9);
        assertEquals(1.4, oreBundle.mass(Map.of("gangue", 2.0, "mineral", 8.0))
                - 0.3 * 8.0, 1e-9);

        assertTrue(CompositionStore.get(ore).contains(metal));
        assertTrue(CompositionStore.get(ingot).contains(metal));
        assertNotEquals(CompositionStore.get(ore), CompositionStore.get(ingot));
    }

    @Test
    void reversibleCompressionIsNineToOneAndKeepsSpecies() {
        CompositionData material = new CompositionData("M3",
                List.of(new ElementCount(1, 3)));
        int ingot = FormConversion.units(form("ingot"));
        int block = FormConversion.units(form("block"));
        assertEquals(9, block / ingot);

        FormConversion.Plan packed = FormConversion.plan(form("ingot"), material,
                ingot * 9, form("block"), "crafting").orElseThrow();
        assertEquals(1, packed.count());
        assertEquals(material, packed.material());
        assertEquals(block, ingot * 9);

        FormConversion.Plan unpacked = FormConversion.plan(form("block"), material,
                block, form("ingot"), "crafting").orElseThrow();
        assertEquals(9, unpacked.count());
        assertEquals(material, unpacked.material());
        assertEquals(ingot * 9, block);

        assertTrue(FormConversion.plan(form("ingot"), material,
                ingot * 10, form("block"), "crafting").isEmpty());
        assertEquals(1, 10 % 9);
    }

    @Test
    void alloyFourPlusFourRetainsPartsAndMass() throws IOException {
        String text = Files.readString(
                Path.of("src/main/resources/data/elesora/binding/alloy/netherite.json"),
                StandardCharsets.UTF_8);
        AlloySpec alloy = AlloySpec.decode(JsonParser.parseString(text)).getOrThrow();
        assertEquals(ResourceLocation.parse("minecraft:netherite_ingot"), alloy.id());
        assertEquals(8, alloy.totalCount());
        assertEquals(4, alloy.parts().get("minecraft:netherite_scrap"));
        assertEquals(4, alloy.parts().get("minecraft:gold_ingot"));

        Bundle bundle = alloy.bundle();
        assertEquals(2, bundle.fractions().size());
        assertEquals(0.5, bundle.fractionOf("minecraft:netherite_scrap"), 1e-9);
        assertEquals(0.5, bundle.fractionOf("minecraft:gold_ingot"), 1e-9);
        assertTrue(bundle.fractions().keySet().containsAll(alloy.parts().keySet()));

        assertEquals(4 * 18.0 + 4 * 19.3,
                alloy.mass(item -> "minecraft:netherite_scrap".equals(item.toString())
                        ? 18.0 : 19.3), 1e-9);
    }

    @Test
    void toolPartsReturnSeparatelyAndSlotsKeepMultiplicity() {
        ResourceLocation tool = id("tool");
        ResourceLocation head = id("head");
        ResourceLocation handle = id("handle");
        ElementCount metal = new ElementCount(1, 2);
        ElementCount carbon = new ElementCount(0, 6);
        CompositionStore.put(head, List.of(metal));
        CompositionStore.put(handle, List.of(carbon));
        CompositionStore.put(tool, List.of(metal, carbon));
        PartLedger.put(tool, List.of(head, head, handle));

        RoleSpec headRole = RoleSpec.decode(JsonParser.parseString(
                "{\"id\":\"head\",\"tag\":\"elesora:head\"}")).getOrThrow();
        RoleSpec handleRole = RoleSpec.decode(JsonParser.parseString(
                "{\"id\":\"handle\",\"tag\":\"elesora:handle\"}")).getOrThrow();
        assertEquals("head", headRole.id());
        assertEquals("handle", handleRole.id());
        assertEquals("max", headRole.order());

        assertEquals(List.of(head, handle), PartLedger.partsOf(tool));
        assertEquals(List.of(head, head, handle), PartLedger.slotsOf(tool));
        assertEquals(3, PartLedger.slotsOf(tool).size());
        assertEquals(2, PartLedger.partsOf(tool).size());
        assertEquals(1, PartLedger.slotsOf(tool).size() - PartLedger.partsOf(tool).size());

        List<ElementCount> returned = new ArrayList<>(CompositionStore.get(head));
        returned.addAll(CompositionStore.get(handle));
        assertEquals(CompositionStore.get(tool), returned);
        assertTrue(returned.contains(metal));
        assertTrue(returned.contains(carbon));
    }

    @Test
    void speciesIdentitySeparatesMetalContinuityFromWholeItemFormula() {
        ElementCount metal = new ElementCount(1, 0, 3);
        CompositionData first = new CompositionData("M3",
                new SpeciesIdentity(List.of(metal), Optional.of(11L)));
        CompositionData second = new CompositionData("M3",
                new SpeciesIdentity(List.of(metal), Optional.of(22L)));

        assertEquals(first.counts(), second.counts());
        assertEquals(first.formula(), second.formula());
        assertEquals(List.of(metal), first.counts());
        assertTrue(first.canonicalKey().endsWith("#11"));
        assertTrue(second.canonicalKey().endsWith("#22"));
        assertNotEquals(first, second);
        assertNotEquals(first.canonicalKey(), second.canonicalKey());
        assertNotEquals(MaterialIdentity.ofSpecies(first), MaterialIdentity.ofSpecies(second));
    }

    @Test
    void itemIdEvidenceDropsStructureWhileSpeciesCodecKeepsIt() {
        ElementCount metal = new ElementCount(1, 0, 3);
        CompositionData first = new CompositionData("M3",
                new SpeciesIdentity(List.of(metal), Optional.of(11L)));
        CompositionData second = new CompositionData("M3",
                new SpeciesIdentity(List.of(metal), Optional.of(22L)));

        var encoded = CompositionData.CODEC.encodeStart(JsonOps.INSTANCE, first).getOrThrow();
        assertEquals(first, CompositionData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        assertEquals(first.formula(),
                CompositionData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().formula());

        ResourceLocation alpha = id("alpha");
        ResourceLocation beta = id("beta");
        CompositionStore.put(alpha, first.counts());
        CompositionStore.put(beta, second.counts());

        assertEquals("composition:1:0:3,", MaterialIdentity.of(alpha));
        assertEquals(MaterialIdentity.of(alpha), MaterialIdentity.of(beta));
        assertFalse(MaterialIdentity.of(alpha).contains("#"));
        assertFalse(MaterialIdentity.of(beta).contains("#"));
        assertNotEquals(first.canonicalKey(), second.canonicalKey());
    }

    @Test
    void sameSamplePairHasContradictoryEqualityUnderTwoViews() {
        ElementCount metal = new ElementCount(1, 0, 3);
        CompositionData continuous = new CompositionData("M3",
                new SpeciesIdentity(List.of(metal), Optional.of(11L)));
        CompositionData other = new CompositionData("M3",
                new SpeciesIdentity(List.of(metal), Optional.of(22L)));
        ResourceLocation sampleA = id("sample_a");
        ResourceLocation sampleB = id("sample_b");
        CompositionStore.put(sampleA, continuous.counts());
        CompositionStore.put(sampleB, other.counts());

        assertTrue(MaterialIdentity.of(sampleA).equals(MaterialIdentity.of(sampleB)));
        assertFalse(continuous.equals(other));
        assertNotEquals(MaterialIdentity.ofSpecies(continuous), MaterialIdentity.ofSpecies(other));
    }
}

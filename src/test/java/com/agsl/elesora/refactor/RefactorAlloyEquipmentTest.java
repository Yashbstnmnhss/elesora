package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.MaterialIdentity;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorAlloyEquipmentTest {
    private static final double EPS = 1.0e-9;

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    @BeforeEach
    void install() {
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        PartLedger.clear();
    }

    @AfterEach
    void restore() {
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        PartLedger.clear();
    }

    @Test
    void oreInclusionKeepsEveryMineralAndGangue() {
        OreView.OreSpec recorded = new OreView.OreSpec(rl("iron_ore"), rl("iron_ingot"), 0.3, 1.0);
        assertEquals(rl("iron_ore"), recorded.ore());
        assertEquals(rl("iron_ingot"), recorded.mineral());
        assertEquals(0.3, recorded.grade(), EPS);

        Bundle ore = Bundle.normalize(Map.of("gangue", 0.7, "mineral", 0.3));
        assertEquals(2, ore.fractions().size());
        assertEquals(0.7, ore.fractionOf("gangue"), EPS);
        assertEquals(0.3, ore.fractionOf("mineral"), EPS);
        assertEquals(1.0, ore.fractions().values().stream()
                .mapToDouble(Double::doubleValue).sum(), EPS);
        assertEquals(0.7 * 2.0 + 0.3 * 8.0,
                ore.mass(Map.of("gangue", 2.0, "mineral", 8.0)), EPS);

        CompositionData gangue = species("G", new ElementCount(0, 1));
        CompositionData mineral = species("M", new ElementCount(1, 1));
        ContentCell cell = ContentCell.of(gangue, 7.0, 0.7).add(mineral, 3.0, 0.3, 1.0).cell();
        assertEquals(2, cell.moles().size());
        assertEquals(7.0, cell.moles().get(gangue), EPS);
        assertEquals(3.0, cell.moles().get(mineral), EPS);
        assertEquals(Map.of(mineral, 3.0), cell.remove(gangue, 7.0).moles());
        assertTrue(cell.remove(gangue, 7.0).remove(mineral, 3.0).empty());
    }

    @Test
    void meltIsHeldPerSpeciesAndRemovalNeverDuplicates() {
        CompositionData a = species("A", new ElementCount(0, 1));
        CompositionData b = species("B", new ElementCount(1, 1));
        ContentCell melt = ContentCell.fromEntries(2.0, List.of(
                new ContentCell.Entry(a, 4.0), new ContentCell.Entry(b, 4.0)), 300.0);
        assertEquals(2, melt.moles().size());
        assertEquals(4.0, melt.moles().get(a), EPS);
        assertEquals(4.0, melt.moles().get(b), EPS);
        assertEquals(0.5, melt.fractions().get(a), EPS);
        assertEquals(0.5, melt.fractions().get(b), EPS);

        ContentCell withoutA = melt.remove(a, 4.0);
        assertEquals(Map.of(b, 4.0), withoutA.moles());
        assertEquals(Map.of(b, 4.0), withoutA.remove(a, 4.0).moles());
        ContentCell empty = withoutA.remove(b, 4.0);
        assertTrue(empty.empty());
        assertTrue(empty.remove(a, 4.0).empty());
        assertTrue(empty.remove(b, 4.0).empty());
    }

    @Test
    void alloyFourPlusFourRetainsComponentIdentities() {
        ResourceLocation scrap = rl("netherite_scrap");
        ResourceLocation gold = rl("gold_ingot");
        AlloySpec alloy = new AlloySpec(rl("netherite_ingot"),
                List.of(new AlloySpec.Component(scrap, 4), new AlloySpec.Component(gold, 4)),
                AlloySpec.DEFAULT_ROLE);
        assertEquals(8, alloy.totalCount());
        assertEquals(4, alloy.parts().get(scrap.toString()));
        assertEquals(4, alloy.parts().get(gold.toString()));

        Bundle bundle = alloy.bundle();
        assertEquals(2, bundle.fractions().size());
        assertEquals(0.5, bundle.fractionOf(scrap.toString()), EPS);
        assertEquals(0.5, bundle.fractionOf(gold.toString()), EPS);
        assertTrue(bundle.fractions().keySet().containsAll(alloy.parts().keySet()));
        assertEquals(4 * 18.0 + 4 * 19.3,
                alloy.mass(id -> scrap.equals(id) ? 18.0 : 19.3), EPS);
    }

    @Test
    void toolPartsKeepHeadWhenHandleIsSwapped() {
        ResourceLocation tool = rl("pickaxe");
        ResourceLocation head = rl("iron_head");
        ResourceLocation handle = rl("oak_handle");
        ResourceLocation newHandle = rl("spruce_handle");

        PartLedger.put(tool, List.of(head, handle));
        assertEquals(List.of(head, handle), PartLedger.partsOf(tool));
        assertEquals(List.of(head, handle), PartLedger.slotsOf(tool));

        CompositionData blade = species("HEAD", new ElementCount(0, 2));
        String source = MaterialIdentity.ofSpecies(blade);

        PartLedger.put(tool, List.of(head, newHandle));
        assertEquals(List.of(head, newHandle), PartLedger.partsOf(tool));
        assertEquals(head, PartLedger.partsOf(tool).getFirst());
        assertEquals(newHandle, PartLedger.partsOf(tool).getLast());

        PartLedger.put(tool, List.of(head, newHandle, newHandle));
        assertEquals(List.of(head, newHandle), PartLedger.partsOf(tool));
        assertEquals(2, PartLedger.partsOf(tool).size());
        assertEquals(source, MaterialIdentity.ofSpecies(blade));
    }

    @Test
    void sameBaseMaterialKeepsSourceAcrossForms() {
        CompositionData material = species("X2", new ElementCount(0, 2));
        String source = MaterialIdentity.ofSpecies(material);

        FormConversion.Plan block = FormConversion.plan(form("block"), material,
                FormConversion.units(form("block")), form("ingot"), "crafting").orElseThrow();
        FormConversion.Plan ingot = FormConversion.plan(form("ingot"), material,
                FormConversion.units(form("ingot")), form("plate"), "crafting").orElseThrow();

        assertSame(material, block.material());
        assertSame(material, ingot.material());
        assertEquals(source, MaterialIdentity.ofSpecies(block.material()));
        assertEquals(source, MaterialIdentity.ofSpecies(ingot.material()));
        assertEquals(material.counts(), block.material().counts());
        assertEquals(material.counts(), ingot.material().counts());
        assertEquals(9, block.count());
        assertEquals(3, ingot.count());
    }

    @Test
    void upgradeAndDisassemblyRecoverEachPartOnce() {
        ResourceLocation upgraded = rl("netherite_pickaxe");
        ResourceLocation addition = rl("netherite_ingot");
        ResourceLocation base = rl("diamond_pickaxe");

        PartLedger.put(upgraded, List.of(addition, base));
        assertEquals(List.of(addition, base), PartLedger.partsOf(upgraded));
        PartLedger.put(upgraded, List.of(addition, base, addition));
        assertEquals(List.of(addition, base), PartLedger.partsOf(upgraded));

        CompositionData additionSpecies = species("ALLOY", new ElementCount(1, 1));
        CompositionData baseSpecies = species("BASE", new ElementCount(0, 1));
        ContentCell upgradedCell = ContentCell.of(baseSpecies, 1.0, 0.5)
                .add(additionSpecies, 1.0, 0.5, 1.0).cell();
        assertEquals(2, upgradedCell.moles().size());

        ContentCell baseRecovered = upgradedCell.remove(baseSpecies, 1.0);
        assertEquals(Map.of(additionSpecies, 1.0), baseRecovered.moles());
        ContentCell empty = baseRecovered.remove(additionSpecies, 1.0);
        assertTrue(empty.empty());
        assertTrue(empty.remove(baseSpecies, 1.0).empty());
        assertTrue(empty.remove(additionSpecies, 1.0).empty());
    }
}

package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.ItemBindingSpec;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormHeat;
import com.agsl.elesora.materialize.form.FormPhysical;
import com.agsl.elesora.materialize.form.HeatData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1DropUnitAuditTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;
    private static ElementTable table;
    private static boolean bootstrapped;

    @BeforeAll
    static void install() {
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            bootstrapped = true;
            record("setup", "bootstrap=ok");
        } catch (RuntimeException | LinkageError error) {
            record("setup", "bootstrap=FAILED " + error.getClass().getName());
        }
        table = new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "G", "g", 1, 9.0, 9.0, 1.0, 1.0, List.of(), false),
                new Element(1, 1, 2, "M", "m", 4, 1.0, 1.0, 9.0, 9.0, List.of(), false)));
        ElementTableHolder.set(table);
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        record("setup", "table=" + table.seed() + " elements=" + table.elements().size()
                + " ingotUnits=" + units("ingot") + " blockUnits=" + units("block")
                + " ledgerSizeAtStart=" + MassLedger.size());
    }

    @AfterEach
    void reset() {
        BindingRulesHolder.set(BindingRules.EMPTY);
        CompositionStore.clear();
    }

    @AfterAll
    static void save() throws IOException {
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-drop-audit-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-DROP-AUDIT] " + text);
    }

    private static int units(String form) {
        return FormConversion.units(ResourceLocation.fromNamespaceAndPath("elesora", form));
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.parse(path);
    }

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static Binding probe(String fixture, String id, String family, ElementCount... counts) {
        if (!bootstrapped) {
            record(fixture, "binding id=" + id
                    + " UNCOVERED registryNotBootstrapped any opaque/0.0 is a harness artifact");
            return null;
        }
        ResourceLocation target = rl(id);
        CompositionStore.put(target, List.of(counts));
        BindingRulesHolder.set(new BindingRules(BindingRules.EMPTY.observables(), List.of(),
                List.of(), List.of(), Map.of(target,
                new ItemBindingSpec(family, Map.of()))));
        try {
            Binding binding = BindingSolver.resolve(target);
            record(fixture, "binding id=" + id + " opaque=" + binding.opaque()
                    + " formula=" + binding.formula() + " mass=" + binding.mass()
                    + " volumeMass=" + MassAudit.volumeMassOf(target)
                    + " ledger=" + MassLedger.massOf(target)
                    + " pathsAgree=" + MassAudit.massPathsAgree(target, binding));
            return binding;
        } catch (RuntimeException | LinkageError error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            record(fixture, "binding id=" + id + " UNRESOLVED=" + error.getClass().getName()
                    + " cause=" + cause.getClass().getName() + " message=" + cause.getMessage());
            return null;
        }
    }

    @Test
    void emptyContainer() {
        CompositionData stored = null;
        ContentCell cell = ContentCell.EMPTY;
        record("emptyContainer", "composition=" + stored + " volume=" + cell.volume()
                + " moles=" + cell.moles().size() + " totalMoles=" + cell.totalMoles()
                + " empty=" + cell.empty() + " temperature=" + cell.temperature());
        assertFalse(cell.empty() == false);
        assertEquals(0.0, cell.volume(), EPS);
        assertEquals(0.0, cell.totalMoles(), EPS);
        Exception failure = assertThrows(Exception.class, () -> LiquidCarrier.sampleOf(cell));
        record("emptyContainer", "sampleOf(EMPTY) UNRESOLVED=" + failure.getClass().getName());
        Binding binding = probe("emptyContainer", "minecraft:glass_bottle",
                "elesora:empty_shell", new ElementCount(0, 1));
        record("emptyContainer", "shellMassFromBinding="
                + (binding == null ? "unknown" : binding.mass()) + " shellMassFromCell=none");
    }

    @Test
    void fullContainer() {
        CompositionData solute = species("M", new ElementCount(1, 1));
        ContentCell full = ContentCell.of(solute, 2.0, 1.0);
        CompositionData sample = LiquidCarrier.sampleOf(full);
        double molar = CompoundMetrics.of(table, sample.counts()).mass();
        double cellMass = molar * full.moles().get(sample);
        record("fullContainer", "volume=" + full.volume() + " moles=" + full.totalMoles()
                + " sample=" + sample.formula() + " molarMass=" + molar
                + " cellMass=" + cellMass + " viewMass=" + molar * full.totalMoles()
                + " mixture=" + full.mixture().getFirst().count());
        assertEquals(1.0, full.volume(), EPS);
        assertEquals(2.0, full.totalMoles(), EPS);
        assertEquals(solute, sample);
        record("fullContainer", "doubleCount samplePlusCell=" + (cellMass + cellMass)
                + " expectedOnce=" + cellMass);
    }

    @Test
    void dynamicAlloy() throws IOException {
        String text = Files.readString(
                Path.of("src/main/resources/data/elesora/binding/alloy/netherite.json"),
                StandardCharsets.UTF_8);
        AlloySpec alloy = AlloySpec.decode(JsonParser.parseString(text)).getOrThrow();
        Bundle bundle = alloy.bundle();
        Map<String, Integer> parts = alloy.parts();
        double probeScrap = probeMass("dynamicAlloy", "minecraft:netherite_scrap",
                "elesora:scrap", new ElementCount(0, 1));
        double probeGold = probeMass("dynamicAlloy", "minecraft:gold_ingot",
                "elesora:gold", new ElementCount(1, 1));
        double scrapMass = Double.isFinite(probeScrap) ? probeScrap : 18.0;
        double goldMass = Double.isFinite(probeGold) ? probeGold : 19.3;
        record("dynamicAlloy", "probeInputMass scrap=" + probeScrap + " gold=" + probeGold
                + " syntheticFallbackFromExistingTest=18.0/19.3");
        double alloyMass = alloy.mass(id -> {
            String key = id.toString();
            if (key.endsWith("netherite_scrap")) {
                return scrapMass;
            }
            if (key.endsWith("gold_ingot")) {
                return goldMass;
            }
            return Double.NaN;
        });
        record("dynamicAlloy", "id=" + alloy.id() + " totalCount=" + alloy.totalCount()
                + " parts=" + parts + " fractions=" + bundle.fractions()
                + " scrapMass=" + scrapMass + " goldMass=" + goldMass
                + " alloyMass=" + alloyMass);
        assertEquals(8, alloy.totalCount());
        assertEquals(0.5, bundle.fractionOf("minecraft:netherite_scrap"), EPS);
        double result = probeMass("dynamicAlloy", "minecraft:netherite_ingot",
                "elesora:alloy", new ElementCount(0, 4), new ElementCount(1, 4));
        CompositionData alloySpecies = species("G4M4", new ElementCount(0, 4), new ElementCount(1, 4));
        double formOne = FormPhysical.mass(table, alloySpecies,
                ResourceLocation.fromNamespaceAndPath("elesora", "ingot"));
        record("dynamicAlloy", "alloyMassFromAlloySpec=" + alloyMass
                + " bindingMassPerItem=" + result + " countScalingInAlloySpec=none"
                + " formMassOneIngot=" + formOne + " formMassStack64=" + formOne * 64.0);
    }

    private static double probeMass(String fixture, String id, String family, ElementCount... counts) {
        Binding binding = probe(fixture, id, family, counts);
        return binding == null ? Double.NaN : binding.mass();
    }

    @Test
    void waxedItem() {
        CompositionData base = species("G", new ElementCount(0, 1));
        CompositionData finish = species("M", new ElementCount(1, 1));
        FinishAssembly parts = new FinishAssembly(base, finish,
                List.of(rl("minecraft:iron_ingot"), rl("minecraft:honeycomb")));
        CompositionData total = new CompositionData("GM", parts.counts());
        double baseMass = FormPhysical.mass(table, base,
                ResourceLocation.fromNamespaceAndPath("elesora", "ingot"));
        double finishMass = FormPhysical.mass(table, finish,
                ResourceLocation.fromNamespaceAndPath("elesora", "ingot"));
        double totalMass = FormPhysical.mass(table, total,
                ResourceLocation.fromNamespaceAndPath("elesora", "ingot"));
        record("waxedItem", "base=" + base.counts() + " finish=" + finish.counts()
                + " parts=" + parts.counts() + " total=" + total.counts()
                + " baseMass=" + baseMass + " finishMass=" + finishMass
                + " totalMass=" + totalMass + " inputs=" + parts.inputs());
        assertEquals(parts.counts(), total.counts());
        assertEquals(baseMass + finishMass, totalMass, EPS);
        record("waxedItem", "doubleCount totalPlusParts=" + (totalMass + baseMass + finishMass)
                + " expectedOnce=" + totalMass);
    }

    @Test
    void rawOre() {
        ResourceLocation ore = rl("minecraft:iron_ore");
        ResourceLocation ingot = rl("minecraft:iron_ingot");
        ResourceLocation gangue = rl("test:gangue");
        ElementCount metal = new ElementCount(1, 3);
        ElementCount waste = new ElementCount(0, 7);
        CompositionStore.put(ore, List.of(waste, metal));
        CompositionStore.put(ingot, List.of(metal));
        CompositionStore.put(gangue, List.of(waste));
        double fraction = OreView.mineralFraction(table, ore, ingot);
        OreView.OreSpec spec = new OreView.OreSpec(ore, ingot, fraction, 1.0);
        double oreMass = probeMass("rawOre", "minecraft:iron_ore",
                "elesora:ore", new ElementCount(0, 7), new ElementCount(1, 3));
        record("rawOre", "ore=" + ore + " mineral=" + ingot + " grade=" + spec.grade()
                + " atomShare=" + fraction + " oreMassPerItem=" + oreMass
                + " infernallyNoGangueSeparationInBinding=see bundle");
        assertEquals(0.3, fraction, EPS);
        Bundle bundle = Bundle.normalize(Map.of("gangue", 7.0, "mineral", 3.0));
        double gangueMass = CompoundMetrics.of(table, List.of(waste)).mass();
        double mineralMass = CompoundMetrics.of(table, List.of(metal)).mass();
        record("rawOre", "bundle=" + bundle.fractions() + " mineralFraction=" + bundle.fractionOf("mineral")
                + " gangueMass=" + gangueMass + " mineralMass=" + mineralMass
                + " bundleMass=" + bundle.mass(Map.of("gangue", gangueMass, "mineral", mineralMass)));
    }

    @Test
    void noBinding() {
        ResourceLocation target = rl("minecraft:saddle");
        BindingRulesHolder.set(BindingRules.EMPTY);
        Binding binding = BindingSolver.resolve(target);
        record("noBinding", "id=" + target + " opaque=" + binding.opaque()
                + " mass=" + binding.mass() + " formula='" + binding.formula()
                + "' volumeMass=" + MassAudit.volumeMassOf(target)
                + " ledger=" + MassLedger.massOf(target)
                + " worldVerification=" + (bootstrapped ? "unit" : "uncovered-registryNotBootstrapped"));
        assertTrue(binding.opaque());
        assertEquals(0.0, binding.mass(), EPS);
        record("noBinding", "unknownMassNotInvented=true formPath="
                + FormPhysical.mass(table, species("G", new ElementCount(0, 1)),
                ResourceLocation.fromNamespaceAndPath("elesora", "ingot")));
    }

    @Test
    void heatAndCountUnits() {
        double ingotUnit = units("ingot");
        CompositionData material = species("G", new ElementCount(0, 1));
        double molar = CompoundMetrics.of(table, material.counts()).mass();
        double one = FormPhysical.mass(table, material,
                ResourceLocation.fromNamespaceAndPath("elesora", "ingot"));
        double stack = one * 64;
        record("heatAndCountUnits", "unitsPerIngot=" + ingotUnit + " molarMass=" + molar
                + " massOne=" + one + " massStack64=" + stack
                + " bindingMassIgnoresCount=true formMassScalesByCount=true");
        HeatData merged = FormHeat.merge(Arrays.asList(null, null), List.of(3, 1));
        record("heatAndCountUnits", "heatQuantization=" + FormHeat.quantization()
                + " heatMergeCountsAsWeights=" + (merged == null ? "null" : merged.temperature())
                + " worldScanCoveredInUnitContext=false");
        assertEquals(molar * ingotUnit, one, EPS);
        assertEquals(64 * one, stack, EPS);
    }
}

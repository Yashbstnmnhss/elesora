package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormPhysical;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbAccountancyOwnershipTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;
    private static final ResourceLocation INGOT = ResourceLocation.fromNamespaceAndPath("elesora", "ingot");
    private static final ResourceLocation BLOCK = ResourceLocation.fromNamespaceAndPath("elesora", "block");
    private static ElementTable previousTable;
    private static FormConversionRules previousConversions;
    private static ElementTable table;

    @BeforeAll
    static void install() {
        previousTable = ElementTableHolder.get();
        previousConversions = FormConversionRules.Holder.get();
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        table = new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "G", "g", 1, 9.0, 9.0, 1.0, 1.0, List.of(), false),
                new Element(1, 1, 2, "M", "m", 4, 1.0, 1.0, 9.0, 9.0, List.of(), false)));
        ElementTableHolder.set(table);
        record("setup", "tableSeed=" + table.seed() + " elements=" + table.elements().size()
                + " ingotUnits=" + FormConversion.units(INGOT)
                + " blockUnits=" + FormConversion.units(BLOCK));
    }

    @AfterAll
    static void restore() throws IOException {
        ElementTableHolder.set(previousTable);
        FormConversionRules.Holder.set(previousConversions);
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-wb-b04-accountancy-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-B04] " + text);
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.parse(path);
    }

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static CompositionData structured(String formula, long hash, ElementCount... counts) {
        return new CompositionData(formula, new SpeciesIdentity(List.of(counts), Optional.of(hash)));
    }

    private static double cellMass(ContentCell cell) {
        double total = 0.0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            total += CompoundMetrics.of(table, entry.getKey().counts()).mass() * entry.getValue();
        }
        return total;
    }

    @Test
    void emptyAndFullContentCellOwnsQuantityWhileCompositionIsOnlyAView() {
        ContentCell empty = ContentCell.EMPTY;
        record("emptyCell", "before volume=" + empty.volume() + " totalMoles=" + empty.totalMoles()
                + " empty=" + empty.empty() + " temperature=" + empty.temperature());
        Exception failure = assertThrows(NoSuchElementException.class, () -> LiquidCarrier.sampleOf(empty));
        record("emptyCell", "after sampleOf(EMPTY) throws=" + failure.getClass().getSimpleName()
                + " composition=unknown quantity=0.0");

        CompositionData solute = species("M", new ElementCount(1, 1));
        ContentCell full = ContentCell.of(solute, 2.0, 1.0);
        CompositionData fullSample = LiquidCarrier.sampleOf(full);
        double molar = CompoundMetrics.of(table, fullSample.counts()).mass();
        double ownedMass = cellMass(full);
        record("fullCell", "before volume=" + full.volume() + " totalMoles=" + full.totalMoles()
                + " composition=" + fullSample.formula() + " compositionCounts=" + fullSample.counts()
                + " compositionMolarMass=" + molar);
        record("fullCell", "after ownedContentMass=" + ownedMass
                + " sumCompositionMolarPlusCell=" + (molar + ownedMass)
                + " doubleCountExistingD0=" + (ownedMass + ownedMass));

        ContentCell partial = ContentCell.of(solute, 0.25, 0.5);
        CompositionData partialSample = LiquidCarrier.sampleOf(partial);
        double partialMass = cellMass(partial);
        record("partialCell", "volume=" + partial.volume() + " totalMoles=" + partial.totalMoles()
                + " composition=" + partialSample.formula() + " compositionCounts=" + partialSample.counts()
                + " ownedContentMass=" + partialMass);
        assertEquals(solute, fullSample);
        assertEquals(solute, partialSample);
        assertEquals(1.0, full.volume(), EPS);
        assertEquals(2.0, full.totalMoles(), EPS);
        assertEquals(12.0, molar, EPS);
        assertEquals(24.0, ownedMass, EPS);
        assertEquals(3.0, partialMass, EPS);
        assertEquals(36.0, molar + ownedMass, EPS);
        assertEquals(48.0, ownedMass + ownedMass, EPS);
        assertFalse(full.empty());
        assertTrue(partialSample.equals(fullSample));
    }

    @Test
    void mixedCellCompositionRoundsFormulaAndCannotReplaceMoles() {
        CompositionData first = species("G", new ElementCount(0, 1));
        CompositionData second = species("M", new ElementCount(1, 1));
        ContentCell cell = new ContentCell(0.5, Map.of(first, 0.25, second, 0.25), 300.0);
        double ownedMass = cellMass(cell);
        CompositionData sample = LiquidCarrier.sampleOf(cell);
        double viewMolarMass = CompoundMetrics.of(table, sample.counts()).mass();
        record("mixedCell", "before volume=" + cell.volume() + " totalMoles=" + cell.totalMoles()
                + " species=" + cell.moles().size() + " ownedContentMass=" + ownedMass);
        record("mixedCell", "after sampleFormula=" + sample.formula()
                + " sampleCounts=" + sample.counts() + " sampleMolarMass=" + viewMolarMass
                + " sumWithContent=" + (ownedMass + viewMolarMass));
        assertEquals(0.5, cell.totalMoles(), EPS);
        assertEquals(10.0, ownedMass, EPS);
        assertEquals("GM", sample.formula());
        assertEquals(List.of(new ElementCount(0, 0, 1), new ElementCount(1, 0, 1)), sample.counts());
        assertEquals(40.0, viewMolarMass, EPS);
        assertEquals(50.0, ownedMass + viewMolarMass, EPS);
        assertNotEquals(first, sample);
        assertNotEquals(second, sample);
    }

    @Test
    void finishAssemblyPartsAndTotalCompositionAreOneOwnershipNotTwo() {
        CompositionData base = species("G", new ElementCount(0, 1));
        CompositionData finish = species("M", new ElementCount(1, 1));
        FinishAssembly parts = new FinishAssembly(base, finish,
                List.of(rl("minecraft:iron_ingot"), rl("minecraft:honeycomb")));
        CompositionData total = new CompositionData("GM", parts.counts());
        double baseOne = FormPhysical.mass(table, base, INGOT);
        double finishOne = FormPhysical.mass(table, finish, INGOT);
        double totalOne = FormPhysical.mass(table, total, INGOT);
        double totalStack64 = FormPhysical.quantity(table, total, INGOT, 64).orElseThrow().mass();
        record("waxedParts", "before baseCounts=" + base.counts() + " finishCounts=" + finish.counts()
                + " partsCounts=" + parts.counts() + " totalCounts=" + total.counts());
        record("waxedParts", "after baseOne=" + baseOne + " finishOne=" + finishOne
                + " partsSum=" + (baseOne + finishOne) + " totalOne=" + totalOne
                + " totalPlusParts=" + (totalOne + baseOne + finishOne)
                + " totalStack64=" + totalStack64);
        assertEquals(parts.counts(), total.counts());
        assertEquals(6451200.0, baseOne, EPS);
        assertEquals(2764800.0, finishOne, EPS);
        assertEquals(9216000.0, totalOne, EPS);
        assertEquals(baseOne + finishOne, totalOne, EPS);
        assertEquals(18432000.0, totalOne + baseOne + finishOne, EPS);
        assertEquals(totalOne * 64.0, totalStack64, EPS);

        CompositionData structuredBase = structured("G", 11L, new ElementCount(0, 1));
        CompositionData structuredFinish = structured("M", 22L, new ElementCount(1, 1));
        FinishAssembly structuredParts = new FinishAssembly(structuredBase, structuredFinish,
                List.of(rl("minecraft:iron_ingot"), rl("minecraft:honeycomb")));
        CompositionData structuredTotal = new CompositionData("GM", structuredParts.counts());
        record("waxedIdentity", "baseHash=" + structuredParts.base().identity().structureHash()
                + " finishHash=" + structuredParts.finish().identity().structureHash()
                + " partsCounts=" + structuredParts.counts()
                + " totalHash=" + structuredTotal.identity().structureHash());
        assertEquals(Optional.of(11L), structuredParts.base().identity().structureHash());
        assertEquals(Optional.of(22L), structuredParts.finish().identity().structureHash());
        assertEquals(Optional.empty(), structuredTotal.identity().structureHash());
        assertEquals(structuredParts.counts(), structuredTotal.counts());
    }

    @Test
    void structureAndVariantIdentitiesStaySeparateInCellButCollapseInMixtureView() {
        CompositionData main = structured("A2", 11L, new ElementCount(0, 0, 2));
        CompositionData other = structured("A2", 22L, new ElementCount(0, 0, 2));
        CompositionData variant = species("A2", new ElementCount(0, 1, 2));
        ContentCell cell = new ContentCell(1.0, Map.of(main, 1.0, other, 1.0, variant, 1.0), 300.0);
        List<ElementCount> mixture = cell.mixture();
        double mainMolar = CompoundMetrics.of(table, main.counts()).mass();
        double otherMolar = CompoundMetrics.of(table, other.counts()).mass();
        double variantMolar = CompoundMetrics.of(table, variant.counts()).mass();
        double ownedMass = cellMass(cell);
        record("structureVariant", "before keys main=" + main.canonicalKey()
                + " other=" + other.canonicalKey() + " variant=" + variant.canonicalKey()
                + " cellSpecies=" + cell.moles().size() + " totalMoles=" + cell.totalMoles());
        record("structureVariant", "after mixtureCounts=" + mixture + " ownedMass=" + ownedMass
                + " molarMain=" + mainMolar + " molarOther=" + otherMolar
                + " molarVariant=" + variantMolar);
        assertNotEquals(main, other);
        assertNotEquals(main, variant);
        assertEquals(3, cell.moles().size());
        assertEquals(3.0, cell.totalMoles(), EPS);
        assertEquals(List.of(new ElementCount(0, 0, 4), new ElementCount(0, 1, 2)), mixture);
        assertEquals(56.0, mainMolar, EPS);
        assertEquals(56.0, otherMolar, EPS);
        assertEquals(56.0, variantMolar, EPS);
        assertEquals(168.0, ownedMass, EPS);
        double mainIngotMass = FormPhysical.mass(table, main, INGOT);
        assertEquals(56.0 * 230400.0, mainIngotMass, EPS);
        assertEquals(mainIngotMass, FormPhysical.mass(table, other, INGOT), EPS);
        assertEquals(mainIngotMass, FormPhysical.mass(table, variant, INGOT), EPS);
    }

    @Test
    void formPhysicalIsPerItemDerivedAndCountScalesLinearly() {
        CompositionData material = species("G", new ElementCount(0, 1));
        FormPhysical.Quantity one = FormPhysical.quantity(table, material, INGOT, 1).orElseThrow();
        FormPhysical.Quantity nine = FormPhysical.quantity(table, material, INGOT, 9).orElseThrow();
        FormPhysical.Quantity block = FormPhysical.quantity(table, material, BLOCK, 1).orElseThrow();
        FormPhysical.Quantity stack64 = FormPhysical.quantity(table, material, INGOT, 64).orElseThrow();
        double molar = CompoundMetrics.of(table, material.counts()).mass();
        double perItemMass = FormPhysical.mass(table, material, INGOT);
        record("formUnits", "molarMassPerFormulaUnit=" + molar
                + " ingotUnits=" + FormConversion.units(INGOT)
                + " blockUnits=" + FormConversion.units(BLOCK));
        record("formUnits", "oneMoles=" + one.moles() + " oneMass=" + one.mass()
                + " nineMoles=" + nine.moles() + " nineMass=" + nine.mass()
                + " blockMoles=" + block.moles() + " blockMass=" + block.mass()
                + " stack64Moles=" + stack64.moles() + " stack64Mass=" + stack64.mass());
        assertEquals(28.0, molar, EPS);
        assertEquals(230400.0, one.moles(), EPS);
        assertEquals(molar * one.moles(), one.mass(), EPS);
        assertEquals(perItemMass, one.mass(), EPS);
        assertEquals(9.0 * one.moles(), nine.moles(), EPS);
        assertEquals(block.moles(), nine.moles(), EPS);
        assertEquals(block.mass(), nine.mass(), EPS);
        assertEquals(64.0 * one.moles(), stack64.moles(), EPS);
        assertEquals(64.0 * one.mass(), stack64.mass(), EPS);
        assertTrue(FormPhysical.quantity(table, material, INGOT, 0).isEmpty());
        assertTrue(FormPhysical.quantity(table, CompositionData.EMPTY, INGOT, 1).isEmpty());
        assertEquals(0.0, FormPhysical.mass(table, CompositionData.EMPTY, INGOT), EPS);
    }

    @Test
    void massAuditLedgerAndBindingAreParallelPerItemViewsNotAddends() {
        ResourceLocation probe = ResourceLocation.fromNamespaceAndPath("elesora", "wb_b04_mass_probe");
        Double beforeLedger = MassLedger.massOf(probe);
        double beforeVolume = MassAudit.volumeMassOf(probe);
        double resolved = MassAudit.resolveMass(probe, 5.126);
        double afterVolume = MassAudit.volumeMassOf(probe);
        Binding matching = Binding.of(probe, "elesora:wb_b04", Bundle.of("probe", 1.0), "X", 5.13,
                List.of());
        Binding different = Binding.of(probe, "elesora:wb_b04", Bundle.of("probe", 1.0), "X", 999.0,
                List.of());
        record("massPaths", "before ledger=" + beforeLedger + " volumeMass=" + beforeVolume);
        record("massPaths", "after resolved=" + resolved + " volumeMass=" + afterVolume
                + " ledger=" + MassLedger.massOf(probe)
                + " agreeMatching=" + MassAudit.massPathsAgree(probe, matching)
                + " agreeDifferent=" + MassAudit.massPathsAgree(probe, different)
                + " bindingMass=" + matching.mass());
        assertNull(beforeLedger);
        assertEquals(0.0, beforeVolume, EPS);
        assertEquals(5.13, resolved, EPS);
        assertEquals(5.13, afterVolume, EPS);
        assertNull(MassLedger.massOf(probe));
        assertTrue(MassAudit.massPathsAgree(probe, matching));
        assertTrue(MassAudit.massPathsAgree(probe, different));
        double overwritten = MassAudit.resolveMass(probe, 10.0);
        record("massPaths", "overwrite resolved=" + overwritten
                + " volumeMass=" + MassAudit.volumeMassOf(probe)
                + " sumBindingPlusVolume=" + (matching.mass() + MassAudit.volumeMassOf(probe)));
        assertEquals(10.0, overwritten, EPS);
        assertEquals(10.0, MassAudit.volumeMassOf(probe), EPS);
        assertEquals(15.13, matching.mass() + MassAudit.volumeMassOf(probe), EPS);
    }
}

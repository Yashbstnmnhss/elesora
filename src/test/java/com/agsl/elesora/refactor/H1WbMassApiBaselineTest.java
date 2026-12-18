package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormPhysical;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbMassApiBaselineTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;
    private static final ResourceLocation INGOT = ResourceLocation.fromNamespaceAndPath("elesora", "ingot");
    private static final ResourceLocation BLOCK = ResourceLocation.fromNamespaceAndPath("elesora", "block");
    private static final ResourceLocation CANDLE = ResourceLocation.parse("minecraft:candle");
    private static final ResourceLocation DYE = ResourceLocation.parse("minecraft:cyan_dye");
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
        record("setup", "seed=" + table.seed() + " elements=" + table.elements().size()
                + " ingotUnits=" + FormConversion.units(INGOT)
                + " blockUnits=" + FormConversion.units(BLOCK)
                + " scope=modelQueriesOnly stackQueriesNeedRegistry=true"
                + " unitSystem=model-mass-not-kg absoluteCalibration=unknown");
    }

    @AfterEach
    void clearSharedState() {
        BindingRulesHolder.set(BindingRules.EMPTY);
        CompositionStore.clear();
    }

    @AfterAll
    static void restore() throws IOException {
        ElementTableHolder.set(previousTable);
        FormConversionRules.Holder.set(previousConversions);
        Path file = Path.of("build", "h1-wb-f01-mass-api-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-F01] " + text);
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
    void apiInventoryExposesPerItemAndDerivedModelQuantities() {
        CompositionData material = species("G", new ElementCount(0, 1));
        double compoundMolar = CompoundMetrics.of(table, material.counts()).mass();
        double solverMolar = CompositionSolver.molarMass(table, material.counts());
        int units = FormConversion.units(INGOT);
        assertTrue(units > 0);
        assertTrue(compoundMolar > 0.0);
        assertEquals(compoundMolar, solverMolar, EPS);
        double perItem = FormPhysical.mass(table, material, INGOT);
        assertEquals(compoundMolar * units, perItem, EPS);
        record("apiInventory", "CompoundMetrics.mass=" + compoundMolar
                + " owner=formulaView unit=modelMassPerFormulaUnit count=none"
                + " CompositionSolver.molarMass=" + solverMolar + " rounded=true");
        record("apiInventory", "FormPhysical.mass(CompositionData,form)=" + perItem
                + " owner=singleItem unit=modelMass count=1 noStackScale=true");
        record("apiInventory", "FormConversion.units=" + units
                + " owner=formUnitSystem unit=conversionUnitsPerItem notMass=true");

        ResourceLocation probe = rl("elesora:f01_wb_mass_api_probe");
        Binding binding = Binding.of(probe, "elesora:f01_probe", Bundle.of("probe", 1.0),
                "G", 5.13, List.of());
        record("apiInventory", "Binding.mass=" + binding.mass()
                + " owner=compiledItemBinding unit=modelMass count=1 rounded2=true opaque=false");
        record("apiInventory", "MassLedger.massOf probe=" + MassLedger.massOf(probe)
                + " owner=globalCompiledLedger key=itemId count=1 nullable=true");
        record("apiInventory", "MassAudit.volumeMassOf probe=" + MassAudit.volumeMassOf(probe)
                + " owner=auditVolumeMap key=itemId count=1 defaultWhenMissing=0.0");

        ResourceLocation unknown = rl("elesora:f01_wb_mass_api_unknown");
        Binding opaque = Binding.opaque(unknown, List.of());
        assertTrue(opaque.opaque());
        assertEquals(0.0, opaque.mass(), EPS);
        assertNull(MassLedger.massOf(unknown));
        assertEquals(0.0, MassAudit.volumeMassOf(unknown), EPS);
        record("apiInventory", "unknownBinding opaque=" + opaque.opaque()
                + " sentinelMass=" + opaque.mass() + " ledger=" + MassLedger.massOf(unknown)
                + " volumeMass=" + MassAudit.volumeMassOf(unknown)
                + " meaning=unknownNotZero absoluteCalibration=unknown");
    }

    @Test
    void formPhysicalScalesByItemCountAcrossModelSample() {
        CompositionData material = species("G", new ElementCount(0, 1));
        int units = FormConversion.units(INGOT);
        double molar = CompoundMetrics.of(table, material.counts()).mass();
        double perItem = FormPhysical.mass(table, material, INGOT);
        for (int count : List.of(1, 2, 64)) {
            FormPhysical.Quantity quantity = FormPhysical.quantity(table, material, INGOT, count).orElseThrow();
            assertEquals(units * (double) count, quantity.moles(), EPS);
            assertEquals(molar * units * count, quantity.mass(), EPS);
            record("formPhysical", "count=" + count + " units=" + units
                    + " quantityMoles=" + quantity.moles() + " quantityMass=" + quantity.mass()
                    + " perItemMass=" + perItem + " owner=stack unit=modelMass+moles"
                    + " countSemantics=perItem integerCount=explicit");
        }
        assertTrue(FormPhysical.quantity(table, material, INGOT, 0).isEmpty());
        assertTrue(FormPhysical.quantity(table, CompositionData.EMPTY, INGOT, 1).isEmpty());
        assertEquals(0.0, FormPhysical.mass(table, CompositionData.EMPTY, INGOT), EPS);
        record("formPhysical", "invalidAndEmpty quantity=Optional.empty mass=0.0"
                + " unknownSentinelConflatesWithDefinedZero=true");

        ResourceLocation absent = rl("elesora:f01_wb_form_absent");
        assertEquals(0, FormConversion.units(absent));
        assertTrue(FormPhysical.quantity(table, material, absent, 1).isEmpty());
        assertEquals(0.0, FormPhysical.mass(table, material, absent), EPS);
        record("formPhysical", "unknownForm=" + absent + " units=0 quantity=empty mass=0.0"
                + " meaning=unknownFormNotCalibrated absoluteCalibration=unknown");

        FormPhysical.Quantity block = FormPhysical.quantity(table, material, BLOCK, 1).orElseThrow();
        FormPhysical.Quantity nineIngots = FormPhysical.quantity(table, material, INGOT, 9).orElseThrow();
        assertEquals(nineIngots.moles(), block.moles(), EPS);
        assertEquals(nineIngots.mass(), block.mass(), EPS);
        record("formPhysical", "blockMoles=" + block.moles() + " blockMass=" + block.mass()
                + " nineIngotMoles=" + nineIngots.moles() + " nineIngotMass=" + nineIngots.mass()
                + " equal=true owner=formUnitConversion");
    }

    @Test
    void contentCellAndFinishAssemblySampleReportsOwnershipWithoutDoubleCount() {
        CompositionData base = species("G", new ElementCount(0, 1));
        CompositionData finish = species("M", new ElementCount(1, 1));
        CompositionData solute = species("M", new ElementCount(1, 1));
        FinishAssembly parts = new FinishAssembly(base, finish, List.of(CANDLE, DYE));
        CompositionData total = new CompositionData("GM", parts.counts());
        ContentCell full = ContentCell.of(solute, 2.0, 1.0);
        assertEquals(parts.counts(), total.counts());
        double baseOne = FormPhysical.mass(table, base, INGOT);
        double finishOne = FormPhysical.mass(table, finish, INGOT);
        double totalOne = FormPhysical.mass(table, total, INGOT);
        double soluteMolar = CompoundMetrics.of(table, solute.counts()).mass();
        double contentMass = cellMass(full);
        assertEquals(baseOne + finishOne, totalOne, EPS);
        assertEquals(soluteMolar * 2.0, contentMass, EPS);
        record("mixedSample", "inputs baseCounts=" + base.counts() + " finishCounts=" + finish.counts()
                + " contentSpecies=" + solute.formula() + " contentMoles=" + full.totalMoles()
                + " contentVolume=" + full.volume() + " partsInputs=" + parts.inputs());
        record("mixedSample", "outputs baseMass=" + baseOne + " finishMass=" + finishOne
                + " partsMassSum=" + (baseOne + finishOne) + " totalMass=" + totalOne
                + " contentDerivedMass=" + contentMass
                + " totalPlusContent=" + (totalOne + contentMass)
                + " doubleCountIfPartsAddedToTotal=" + (totalOne + baseOne + finishOne)
                + " owner=baseFinishPartsOrTotalView contentCellOwnsContentOnly");

        for (int count : List.of(1, 2, 64)) {
            FormPhysical.Quantity baseQuantity = FormPhysical.quantity(table, base, INGOT, count).orElseThrow();
            FormPhysical.Quantity finishQuantity = FormPhysical.quantity(table, finish, INGOT, count).orElseThrow();
            FormPhysical.Quantity totalQuantity = FormPhysical.quantity(table, total, INGOT, count).orElseThrow();
            assertEquals(totalQuantity.mass(), baseQuantity.mass() + finishQuantity.mass(), EPS);
            assertEquals(totalOne * count, totalQuantity.mass(), EPS);
            record("finishAssembly", "count=" + count + " baseMass=" + baseQuantity.mass()
                    + " finishMass=" + finishQuantity.mass() + " totalMass=" + totalQuantity.mass()
                    + " doubleCountIfSummed=" + (totalQuantity.mass() + baseQuantity.mass() + finishQuantity.mass())
                    + " owner=itemHolder once integerCount=explicit");
        }

        ContentCell partial = ContentCell.of(solute, 0.5, 0.25);
        ContentCell empty = ContentCell.EMPTY;
        ContentCell rejectedZero = ContentCell.of(solute, 0.0, 1.0);
        double partialMass = cellMass(partial);
        assertEquals(soluteMolar * 0.5, partialMass, EPS);
        assertTrue(empty.empty());
        assertEquals(0.0, empty.totalMoles(), EPS);
        assertEquals(0.0, cellMass(empty), EPS);
        assertEquals(ContentCell.EMPTY, rejectedZero);
        record("contentCell", "fullMoles=" + full.totalMoles() + " fullVolume=" + full.volume()
                + " derivedMass=" + contentMass + " partialMoles=" + partial.totalMoles()
                + " partialDerivedMass=" + partialMass + " empty=" + empty.empty()
                + " emptyMoles=" + empty.totalMoles() + " zeroRequestRejected=" + (rejectedZero == ContentCell.EMPTY)
                + " owner=ContentCellCellLevel countSemantics=unknownSingleComponentPerStack"
                + " absoluteCalibration=unknown");

        int stackCount = 64;
        double unscaledContentMass = cellMass(full);
        assertEquals(contentMass, unscaledContentMass, EPS);
        record("contentCell", "stackCountInput=" + stackCount + " contentCellHasCountApi=false"
                + " contentMassUnscaled=" + unscaledContentMass
                + " perItemOrWholeStack=unknown notInvented=true");
        record("mixedStack", "contentCellAndFinishAssemblyComponentStackQueries=uncoveredInPlainUnitTest"
                + " reason=noRegistryBootstrap existingSourceContract=quantityRejectsPresence"
                + " massStackLacksGuard absoluteCalibration=unknown");
    }

    @Test
    void sameCompositionDifferentStructuresStaySeparateInCellButShareMolarMass() {
        CompositionData main = structured("G", 11L, new ElementCount(0, 1));
        CompositionData other = structured("G", 22L, new ElementCount(0, 1));
        CompositionData plain = species("G", new ElementCount(0, 1));
        assertNotEquals(main, other);
        assertNotEquals(main, plain);
        assertNotEquals(other, plain);
        double mainMolar = CompoundMetrics.of(table, main.counts()).mass();
        double otherMolar = CompoundMetrics.of(table, other.counts()).mass();
        assertEquals(mainMolar, otherMolar, EPS);
        assertEquals(FormPhysical.mass(table, main, INGOT), FormPhysical.mass(table, other, INGOT), EPS);
        assertEquals(FormPhysical.mass(table, main, INGOT), FormPhysical.mass(table, plain, INGOT), EPS);

        ContentCell cell = new ContentCell(1.0, Map.of(main, 1.0, other, 1.0, plain, 1.0), 300.0);
        assertEquals(3, cell.moles().size());
        assertEquals(3.0, cell.totalMoles(), EPS);
        double ownedMass = cellMass(cell);
        assertEquals(mainMolar * 3.0, ownedMass, EPS);
        assertEquals(1, cell.mixture().size());
        assertEquals(3, cell.mixture().getFirst().count());
        assertEquals(1.0 / 3.0, cell.fractions().get(main), EPS);
        record("structure", "mainHash=" + main.identity().structureHash()
                + " otherHash=" + other.identity().structureHash()
                + " plainHash=" + plain.identity().structureHash()
                + " molarMain=" + mainMolar + " molarOther=" + otherMolar
                + " cellSpecies=" + cell.moles().size() + " cellMoles=" + cell.totalMoles()
                + " cellOwnedMass=" + ownedMass + " mixture=" + cell.mixture()
                + " fractions=" + cell.fractions()
                + " owner=contentCellDistinctSpecies molarIgnoresStructureHash=true");

        for (int count : List.of(1, 2, 64)) {
            FormPhysical.Quantity mainQuantity = FormPhysical.quantity(table, main, INGOT, count).orElseThrow();
            FormPhysical.Quantity otherQuantity = FormPhysical.quantity(table, other, INGOT, count).orElseThrow();
            assertEquals(mainQuantity.moles(), otherQuantity.moles(), EPS);
            assertEquals(mainQuantity.mass(), otherQuantity.mass(), EPS);
            record("structure", "count=" + count + " mainMass=" + mainQuantity.mass()
                    + " otherMass=" + otherQuantity.mass()
                    + " identityPreservedInCompositionData=true massViewIgnoresStructure=true");
        }

        ContentCell zeroEntry = new ContentCell(1.0, Map.of(main, 0.0), 300.0);
        assertTrue(zeroEntry.empty());
        assertEquals(0, zeroEntry.moles().size());
        record("structure", "zeroEntryCanonicalizedToEmpty=true moles=" + zeroEntry.moles().size());
    }

    @Test
    void bundleAlloyAuditAndLedgerRemainDerivedViewsWithUnknowns() {
        Bundle bundle = Bundle.normalize(Map.of("b", 1.0, "a", 2.0));
        assertEquals(2.0 / 3.0, bundle.fractionOf("a"), EPS);
        assertEquals(1.0 / 3.0, bundle.fractionOf("b"), EPS);
        double bundleMass = bundle.mass(Map.of("a", 30.0, "b", 60.0));
        assertEquals(40.0, bundleMass, EPS);
        double missingUnitMass = bundle.mass(Map.of("a", 30.0));
        assertEquals(20.0, missingUnitMass, EPS);
        double missingUnitContribution = missingUnitMass - bundle.fractionOf("a") * 30.0;
        assertEquals(0.0, missingUnitContribution, EPS);
        record("bundle", "fractions=" + bundle.fractions() + " mass=" + bundleMass
                + " missingUnitMass=" + missingUnitMass + " missingUnitContribution=" + missingUnitContribution
                + " owner=BundleFormulaUnitView"
                + " count=none missingUnitMassTreatedAsZero=true");

        AlloySpec alloy = new AlloySpec(rl("elesora:f01_wb_alloy"),
                List.of(new AlloySpec.Component(rl("test:a"), 2), new AlloySpec.Component(rl("test:b"), 1)),
                AlloySpec.DEFAULT_ROLE);
        double alloyMass = alloy.mass(id -> id.getPath().equals("a") ? 30.0 : id.getPath().equals("b") ? 60.0 : Double.NaN);
        assertEquals(120.0, alloyMass, EPS);
        assertEquals(3, alloy.totalCount());
        assertEquals(2, alloy.parts().get("test:a"));
        record("alloy", "id=" + alloy.id() + " parts=" + alloy.parts() + " totalCount=" + alloy.totalCount()
                + " mass=" + alloyMass + " owner=AlloyBatchInputSpec unit=componentCountTimesUnitMass"
                + " count=batchPartsNotItemStack");

        ResourceLocation probe = rl("elesora:f01_wb_mass_audit_probe");
        assertNull(MassLedger.massOf(probe));
        assertEquals(0.0, MassAudit.volumeMassOf(probe), EPS);
        double resolved = MassAudit.resolveMass(probe, 5.126);
        assertEquals(5.13, resolved, EPS);
        assertEquals(5.13, MassAudit.volumeMassOf(probe), EPS);
        Binding matching = Binding.of(probe, "elesora:f01_audit", Bundle.of("probe", 1.0), "G", 5.13, List.of());
        Binding different = Binding.of(probe, "elesora:f01_audit", Bundle.of("probe", 1.0), "G", 999.0, List.of());
        assertTrue(MassAudit.massPathsAgree(probe, matching));
        assertTrue(MassAudit.massPathsAgree(probe, different));
        record("massAudit", "probe=" + probe + " beforeLedger=null beforeVolume=0.0"
                + " resolve(5.126)=" + resolved + " volumeMass=" + MassAudit.volumeMassOf(probe)
                + " agreeMatching=" + MassAudit.massPathsAgree(probe, matching)
                + " agreeDifferent=" + MassAudit.massPathsAgree(probe, different)
                + " ledgerStillNull=" + (MassLedger.massOf(probe) == null)
                + " agreementNotEvaluatedWithoutLedger=true"
                + " owner=MassAuditPerItemBridge count=1 rounded2=true");

        record("unknownBoundary", "absoluteCalibration=unknown kgUnitUnavailable=true"
                + " tooltipNotUsed=true noDefaultMassInvented=true");
    }
}

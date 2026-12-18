package com.agsl.elesora.binding;

import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormPhysical;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.isotope.IsotopeGenerator;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class H1WbVariantMassChainTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;
    private static final ResourceLocation INGOT = ResourceLocation.fromNamespaceAndPath("elesora", "ingot");
    private static final ResourceLocation PLATE = ResourceLocation.fromNamespaceAndPath("elesora", "plate");
    private static final ResourceLocation BLOCK = ResourceLocation.fromNamespaceAndPath("elesora", "block");
    private static IsotopeParameters previousIsotopes;
    private static FormConversionRules previousConversions;

    @BeforeAll
    static void install() {
        previousIsotopes = IsotopeParameters.get();
        previousConversions = FormConversionRules.Holder.get();
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
    }

    @AfterAll
    static void tearDown() throws IOException {
        IsotopeParameters.set(previousIsotopes);
        FormConversionRules.Holder.set(previousConversions);
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-wb-b18-variant-mass-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-B18-VARIANTS] " + text);
    }

    private static Element baseElement() {
        return new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5,
                List.of("hard"), false);
    }

    private static Element simpleElement() {
        return new Element(0, 1, 1, "A", "a", 2, 5.0, 2.0, 4.0, 3.0,
                List.of(), false, 3, 1.0, true);
    }

    private static VariantTable syntheticTableWithDifferentCoreCounts(int variantCount, int rareVariantId) {
        IsotopeParameters.set(new IsotopeParameters(variantCount, variantCount,
                0.6, 0.95, 0.01, 0.25, 1.0, 0.2));
        Element element = simpleElement();
        for (long seed = 1234L; seed < 1500L; seed++) {
            ElementTable candidate = new ElementTable(seed, List.of(element));
            IsotopeGenerator.Variant main = candidate.variantView(0, 0);
            IsotopeGenerator.Variant rare = candidate.variantView(0, rareVariantId);
            if (main != null && rare != null && main.coreCount() != rare.coreCount()) {
                return new VariantTable(seed, candidate, main, rare);
            }
        }
        fail("no synthetic seed produced distinct variant core counts");
        return null;
    }

    private static GeneratedTable generatedTableWithDifferentVariantCores() {
        IsotopeParameters.set(new IsotopeParameters(4, 4,
                0.6, 0.95, 0.01, 0.25, 1.0, 0.2));
        for (long seed = 1234L; seed < 1300L; seed++) {
            ElementTable candidate = ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
            for (int index = 0; index < candidate.elements().size(); index++) {
                IsotopeGenerator.Variant main = candidate.variantView(index, 0);
                IsotopeGenerator.Variant rare = candidate.variantView(index, 1);
                if (main != null && rare != null && main.coreCount() != rare.coreCount()) {
                    return new GeneratedTable(seed, candidate, index, main, rare);
                }
            }
        }
        fail("no generated table element produced distinct variant core counts");
        return null;
    }

    @Test
    void variantMassTestHeavierVariantIsElementDefaultCoreNotVariantId() {
        Element lightElement = baseElement();
        Element heavyElement = baseElement().withVariant(40, 0.1, true);
        ElementTable lightTable = new ElementTable(1234L, List.of(lightElement));
        ElementTable heavyTable = new ElementTable(1234L, List.of(heavyElement));
        List<ElementCount> composition = List.of(new ElementCount(0, 2));
        double light = CompositionSolver.molarMass(lightTable, composition);
        double dense = CompositionSolver.molarMass(heavyTable, composition);
        assertEquals(40.0, light, EPS);
        assertEquals(56.0, dense, EPS);
        assertTrue(dense > light);
        double lightCompound = CompoundMetrics.of(lightTable, composition).mass();
        double heavyCompound = CompoundMetrics.of(heavyTable, composition).mass();
        assertEquals(40.0, lightCompound, EPS);
        assertEquals(40.0, heavyCompound, EPS);
        CompositionData data = new CompositionData("X2", composition);
        FormPhysical.Quantity lightQuantity = FormPhysical.quantity(lightTable, data, INGOT, 1).orElseThrow();
        FormPhysical.Quantity heavyQuantity = FormPhysical.quantity(heavyTable, data, INGOT, 1).orElseThrow();
        int units = FormConversion.units(INGOT);
        assertEquals(lightQuantity.moles(), heavyQuantity.moles(), EPS);
        assertEquals(lightQuantity.mass(), heavyQuantity.mass(), EPS);
        assertEquals(units, heavyQuantity.moles(), EPS);
        assertEquals(40.0 * units, heavyQuantity.mass(), EPS);
        record("elementDefaultCore", "lightCore=" + lightElement.coreCount()
                + " heavyCore=" + heavyElement.coreCount()
                + " molarLight=" + light + " molarHeavy=" + dense
                + " compoundLight=" + lightCompound + " compoundHeavy=" + heavyCompound
                + " ingotUnits=" + units + " lightMoles=" + lightQuantity.moles()
                + " heavyMoles=" + heavyQuantity.moles()
                + " lightMass=" + lightQuantity.mass() + " heavyMass=" + heavyQuantity.mass()
                + " variantIdInput=0");
    }

    @Test
    void variantIdCoreCountIsNotUsedByMolarMassOrFormMass() {
        try {
            VariantTable fixture = syntheticTableWithDifferentCoreCounts(8, 7);
            ElementTable table = fixture.table();
            Element element = table.at(0);
            assertNotEquals(fixture.main().coreCount(), fixture.rare().coreCount());
            CompositionData main = new CompositionData("A2", List.of(new ElementCount(0, 0, 2)));
            CompositionData rare = new CompositionData("A2", List.of(new ElementCount(0, 7, 2)));
            assertNotEquals(main.canonicalKey(), rare.canonicalKey());
            String mainFormula = CompositionSolver.formula(table, main.counts());
            String rareFormula = CompositionSolver.formula(table, rare.counts());
            assertEquals("A2", mainFormula);
            assertEquals("A-" + fixture.rare().coreCount() + "2", rareFormula);
            assertEquals("A2", CompoundMetrics.of(table, main.counts()).formula());
            assertEquals("A2", CompoundMetrics.of(table, rare.counts()).formula());
            double mainMolar = CompositionSolver.molarMass(table, main.counts());
            double rareMolar = CompositionSolver.molarMass(table, rare.counts());
            double mainCompound = CompoundMetrics.of(table, main.counts()).mass();
            double rareCompound = CompoundMetrics.of(table, rare.counts()).mass();
            assertEquals(28.84, mainMolar, EPS);
            assertEquals(mainMolar, rareMolar, EPS);
            assertEquals(28.0, mainCompound, EPS);
            assertEquals(mainCompound, rareCompound, EPS);
            int units = FormConversion.units(INGOT);
            assertEquals(230400, units);
            FormPhysical.Quantity mainQuantity = FormPhysical.quantity(table, main, INGOT, 1).orElseThrow();
            FormPhysical.Quantity rareQuantity = FormPhysical.quantity(table, rare, INGOT, 1).orElseThrow();
            assertEquals(units, mainQuantity.moles(), EPS);
            assertEquals(mainQuantity.moles(), rareQuantity.moles(), EPS);
            assertEquals(mainCompound * units, mainQuantity.mass(), EPS);
            assertEquals(mainQuantity.mass(), rareQuantity.mass(), EPS);
            record("variantIdIgnored", "seed=" + fixture.seed()
                    + " elementCohesion=" + element.cohesion()
                    + " elementDefaultCore=" + element.coreCount()
                    + " variant0=" + fixture.main() + " variant7=" + fixture.rare()
                    + " mainKey=" + main.canonicalKey() + " rareKey=" + rare.canonicalKey()
                    + " molarMain=" + mainMolar + " molarRare=" + rareMolar
                    + " molarDelta=" + (rareMolar - mainMolar)
                    + " compoundMain=" + mainCompound + " compoundRare=" + rareCompound
                    + " compoundDelta=" + (rareCompound - mainCompound)
                    + " mainFormula=" + mainFormula + " rareFormula=" + rareFormula
                    + " ingotUnits=" + units
                    + " mainMoles=" + mainQuantity.moles() + " rareMoles=" + rareQuantity.moles()
                    + " mainMass=" + mainQuantity.mass() + " rareMass=" + rareQuantity.mass()
                    + " massDelta=" + (rareQuantity.mass() - mainQuantity.mass()));
        } finally {
            IsotopeParameters.set(previousIsotopes);
        }
    }

    @Test
    void generatedTableUsesMainVariantCoreAsElementDefaultForAllVariantMasses() {
        try {
            GeneratedTable fixture = generatedTableWithDifferentVariantCores();
            ElementTable table = fixture.table();
            int index = fixture.elementIndex();
            Element element = table.at(index);
            assertEquals(fixture.main().coreCount(), element.coreCount());
            assertNotEquals(fixture.main().coreCount(), fixture.rare().coreCount());
            CompositionData main = new CompositionData(element.symbol(),
                    List.of(new ElementCount(index, 0, 1)));
            CompositionData rare = new CompositionData(element.symbol(),
                    List.of(new ElementCount(index, 1, 1)));
            String mainFormula = CompositionSolver.formula(table, main.counts());
            String rareFormula = CompositionSolver.formula(table, rare.counts());
            assertEquals(element.symbol(), mainFormula);
            assertEquals(element.symbol() + "-" + fixture.rare().coreCount(), rareFormula);
            double mainMolar = CompositionSolver.molarMass(table, main.counts());
            double rareMolar = CompositionSolver.molarMass(table, rare.counts());
            double mainCompound = CompoundMetrics.of(table, main.counts()).mass();
            double rareCompound = CompoundMetrics.of(table, rare.counts()).mass();
            double expectedCompound = 10.0 + element.cohesion() * 2.0;
            double expectedMolar = Math.round(expectedCompound
                    * (1.0 + element.coreCount() / 100.0) * 100.0) / 100.0;
            assertEquals(expectedMolar, mainMolar, EPS);
            assertEquals(mainMolar, rareMolar, EPS);
            assertEquals(expectedCompound, mainCompound, EPS);
            assertEquals(mainCompound, rareCompound, EPS);
            record("generatedTable", "seed=" + fixture.seed() + " index=" + index
                    + " symbol=" + element.symbol() + " cohesion=" + element.cohesion()
                    + " elementDefaultCore=" + element.coreCount()
                    + " variant0=" + fixture.main() + " variant1=" + fixture.rare()
                    + " mainFormula=" + mainFormula + " rareFormula=" + rareFormula
                    + " molarMain=" + mainMolar + " molarRare=" + rareMolar
                    + " compoundMain=" + mainCompound + " compoundRare=" + rareCompound);
        } finally {
            IsotopeParameters.set(previousIsotopes);
        }
    }

    @Test
    void formUnitsAndCountScaleLinearlyWithoutVariantCoreTerm() {
        try {
            VariantTable fixture = syntheticTableWithDifferentCoreCounts(8, 7);
            ElementTable table = fixture.table();
            CompositionData main = new CompositionData("A2", List.of(new ElementCount(0, 0, 2)));
            CompositionData rare = new CompositionData("A2", List.of(new ElementCount(0, 7, 2)));
            int ingotUnits = FormConversion.units(INGOT);
            int plateUnits = FormConversion.units(PLATE);
            int blockUnits = FormConversion.units(BLOCK);
            assertEquals(230400, ingotUnits);
            assertEquals(76800, plateUnits);
            assertEquals(2073600, blockUnits);
            assertEquals(3 * plateUnits, ingotUnits);
            assertEquals(9 * ingotUnits, blockUnits);
            double expectedCompound = CompoundMetrics.of(table, main.counts()).mass();
            for (ResourceLocation form : List.of(INGOT, PLATE, BLOCK)) {
                int units = FormConversion.units(form);
                FormPhysical.Quantity mainQuantity = FormPhysical.quantity(table, main, form, 1).orElseThrow();
                FormPhysical.Quantity rareQuantity = FormPhysical.quantity(table, rare, form, 1).orElseThrow();
                double singleMass = FormPhysical.mass(table, main, form);
                assertEquals(units, mainQuantity.moles(), EPS);
                assertEquals(mainQuantity.moles(), rareQuantity.moles(), EPS);
                assertEquals(expectedCompound * units, mainQuantity.mass(), EPS);
                assertEquals(mainQuantity.mass(), rareQuantity.mass(), EPS);
                assertEquals(mainQuantity.mass(), singleMass, EPS);
                record("formUnit", "form=" + form + " units=" + units
                        + " mainMoles=" + mainQuantity.moles() + " rareMoles=" + rareQuantity.moles()
                        + " mainMass=" + mainQuantity.mass() + " rareMass=" + rareQuantity.mass()
                        + " mass(form,count=1)=" + singleMass);
            }
            FormPhysical.Quantity ingotOne = FormPhysical.quantity(table, main, INGOT, 1).orElseThrow();
            FormPhysical.Quantity ingotStack = FormPhysical.quantity(table, main, INGOT, 64).orElseThrow();
            assertEquals(ingotOne.moles() * 64.0, ingotStack.moles(), EPS);
            assertEquals(ingotOne.mass() * 64.0, ingotStack.mass(), EPS);
            record("stackScale", "ingotCount1Moles=" + ingotOne.moles() + " ingotCount1Mass=" + ingotOne.mass()
                    + " ingotCount64Moles=" + ingotStack.moles() + " ingotCount64Mass=" + ingotStack.mass()
                    + " linearMassRatio=" + (ingotStack.mass() / ingotOne.mass()));
        } finally {
            IsotopeParameters.set(previousIsotopes);
        }
    }

    private record VariantTable(long seed, ElementTable table,
                                 IsotopeGenerator.Variant main, IsotopeGenerator.Variant rare) {
    }

    private record GeneratedTable(long seed, ElementTable table, int elementIndex,
                                  IsotopeGenerator.Variant main, IsotopeGenerator.Variant rare) {
    }
}

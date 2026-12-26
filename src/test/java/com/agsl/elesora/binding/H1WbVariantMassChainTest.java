package com.agsl.elesora.binding;

import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormPhysical;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementMass;
import com.agsl.elesora.substance.element.ElementMassModel;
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
    private static ElementMassModel previousMassModel;

    @BeforeAll
    static void install() {
        previousIsotopes = IsotopeParameters.get();
        previousConversions = FormConversionRules.Holder.get();
        previousMassModel = ElementMass.model();
        ElementMass.setModel(ElementMassModel.DEFAULT);
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
    }

    @AfterAll
    static void tearDown() throws IOException {
        IsotopeParameters.set(previousIsotopes);
        FormConversionRules.Holder.set(previousConversions);
        ElementMass.setModel(previousMassModel);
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

    private static double expectedMass(Element element,int coreCount,int count) {
        return count*(10.0+2.0*element.cohesion())*(1.0+0.01*Math.max(0,coreCount));
    }

    @Test
    void elementDefaultCoreDoesNotOverrideResolvedVariant() {
        Element lightElement=baseElement();
        Element heavyElement=baseElement().withVariant(40,0.1,true);
        ElementTable lightTable=new ElementTable(1234L,List.of(lightElement));
        ElementTable heavyTable=new ElementTable(1234L,List.of(heavyElement));
        var counts=List.of(new ElementCount(0,2));
        var data=new CompositionData("X2",counts);
        int units=FormConversion.units(INGOT);
        for(var table:List.of(lightTable,heavyTable)) {
            double expected=expectedMass(table.at(0),table.variantView(0,0).coreCount(),2);
            assertEquals(expected,CompositionSolver.molarMass(table,counts),EPS);
            assertEquals(expected,CompoundMetrics.of(table,counts).mass(),EPS);
            var quantity=FormPhysical.quantity(table,data,INGOT,1).orElseThrow();
            assertEquals(units,quantity.moles(),EPS);
            assertEquals(expected*units,quantity.mass(),1e-7);
        }
        record("resolvedVariantCore","light="+lightTable.variantView(0,0).coreCount()+" heavy="+heavyTable.variantView(0,0).coreCount());
    }

    @Test
    void variantCoreCountIsUsedByMolarMassAndFormMass() {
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
            assertEquals(expectedMass(element,fixture.main().coreCount(),2),mainMolar,EPS);
            assertEquals(expectedMass(element,fixture.rare().coreCount(),2),rareMolar,EPS);
            assertNotEquals(mainMolar,rareMolar);
            assertEquals(mainMolar,mainCompound,EPS);
            assertEquals(rareMolar,rareCompound,EPS);
            int units = FormConversion.units(INGOT);
            assertEquals(230400, units);
            FormPhysical.Quantity mainQuantity = FormPhysical.quantity(table, main, INGOT, 1).orElseThrow();
            FormPhysical.Quantity rareQuantity = FormPhysical.quantity(table, rare, INGOT, 1).orElseThrow();
            assertEquals(units, mainQuantity.moles(), EPS);
            assertEquals(mainQuantity.moles(), rareQuantity.moles(), EPS);
            assertEquals(mainCompound * units, mainQuantity.mass(), 1e-7);
            assertEquals(rareCompound*units,rareQuantity.mass(),1e-7);
            record("variantCoreUsed", "seed=" + fixture.seed()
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
    void generatedTableUsesEachResolvedVariantCoreForMass() {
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
            assertEquals(expectedMass(element,fixture.main().coreCount(),1),mainMolar,EPS);
            assertEquals(expectedMass(element,fixture.rare().coreCount(),1),rareMolar,EPS);
            assertNotEquals(mainMolar,rareMolar);
            assertEquals(mainMolar,mainCompound,EPS);
            assertEquals(rareMolar,rareCompound,EPS);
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
    void formUnitsAndCountScaleLinearlyWithVariantMass() {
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
            double expectedCompound = expectedMass(table.at(0),fixture.main().coreCount(),2);
            double expectedRare = expectedMass(table.at(0),fixture.rare().coreCount(),2);
            for (ResourceLocation form : List.of(INGOT, PLATE, BLOCK)) {
                int units = FormConversion.units(form);
                FormPhysical.Quantity mainQuantity = FormPhysical.quantity(table, main, form, 1).orElseThrow();
                FormPhysical.Quantity rareQuantity = FormPhysical.quantity(table, rare, form, 1).orElseThrow();
                double singleMass = FormPhysical.mass(table, main, form);
                assertEquals(units, mainQuantity.moles(), EPS);
                assertEquals(mainQuantity.moles(), rareQuantity.moles(), EPS);
                assertEquals(expectedCompound * units, mainQuantity.mass(), 1e-7);
                assertEquals(expectedRare * units, rareQuantity.mass(), 1e-7);
                assertEquals(mainQuantity.mass(), singleMass, EPS);
                record("formUnit", "form=" + form + " units=" + units
                        + " mainMoles=" + mainQuantity.moles() + " rareMoles=" + rareQuantity.moles()
                        + " mainMass=" + mainQuantity.mass() + " rareMass=" + rareQuantity.mass()
                        + " mass(form,count=1)=" + singleMass);
            }
            FormPhysical.Quantity ingotOne = FormPhysical.quantity(table, main, INGOT, 1).orElseThrow();
            FormPhysical.Quantity ingotStack = FormPhysical.quantity(table, main, INGOT, 64).orElseThrow();
            assertEquals(ingotOne.moles() * 64.0, ingotStack.moles(), EPS);
            assertEquals(ingotOne.mass() * 64.0, ingotStack.mass(), 1e-5);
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

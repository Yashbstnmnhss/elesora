package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormPhysical;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementMass;
import com.agsl.elesora.substance.element.ElementMassModel;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1DropVariantMassTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;
    private static final ResourceLocation INGOT = ResourceLocation.fromNamespaceAndPath("elesora", "ingot");
    private static ElementTable previousTable;
    private static IsotopeParameters previousIsotopes;
    private static FormConversionRules previousConversions;
    private static ElementMassModel previousMassModel;
    private static ElementTable table;
    private static IsotopeGenerator.Variant mainVariant;
    private static IsotopeGenerator.Variant rareVariant;

    @BeforeAll
    static void install() {
        previousTable = ElementTableHolder.get();
        previousIsotopes = IsotopeParameters.get();
        previousConversions = FormConversionRules.Holder.get();
        previousMassModel = ElementMass.model();
        ElementMass.setModel(ElementMassModel.DEFAULT);
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        IsotopeParameters.set(new IsotopeParameters(8, 8, 0.6, 0.95, 0.01, 0.25, 1.0, 0.2));
        Element element = new Element(0, 1, 1, "A", "a", 2, 5.0, 2.0, 4.0, 3.0,
                List.of(), false, 3, 1.0, true);
        long chosen = 1234L;
        for (long seed = 1234L; seed < 1300L; seed++) {
            ElementTable candidate = new ElementTable(seed, List.of(element));
            IsotopeGenerator.Variant first = candidate.variantView(0, 0);
            IsotopeGenerator.Variant seventh = candidate.variantView(0, 7);
            if (first != null && seventh != null && first.coreCount() != seventh.coreCount()) {
                chosen = seed;
                break;
            }
        }
        table = new ElementTable(chosen, List.of(element));
        ElementTableHolder.set(table);
        mainVariant = table.variantView(0, 0);
        rareVariant = table.variantView(0, 7);
        record("setup", "seed=" + chosen + " elementCohesion=" + element.cohesion()
                + " elementCoreCount=" + element.coreCount()
                + " variant0=" + mainVariant + " variant7=" + rareVariant
                + " ingotUnits=" + FormConversion.units(INGOT));
    }

    @AfterAll
    static void save() throws IOException {
        ElementTableHolder.set(previousTable);
        IsotopeParameters.set(previousIsotopes);
        FormConversionRules.Holder.set(previousConversions);
        ElementMass.setModel(previousMassModel);
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-drop-variant-mass-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-DROP-VARIANT-MASS] " + text);
    }

    @Test
    void variantCoreCountChangesMassButNotMoles() {
        assertNotNull(mainVariant);
        assertNotNull(rareVariant);
        assertNotEquals(mainVariant.coreCount(), rareVariant.coreCount());
        CompositionData main = new CompositionData("A2", List.of(new ElementCount(0, 0, 2)));
        CompositionData rare = new CompositionData("A2", List.of(new ElementCount(0, 7, 2)));
        double mainMolar = CompoundMetrics.of(table, main.counts()).mass();
        double rareMolar = CompoundMetrics.of(table, rare.counts()).mass();
        FormPhysical.Quantity mainOne = FormPhysical.quantity(table, main, INGOT, 1).orElseThrow();
        FormPhysical.Quantity rareOne = FormPhysical.quantity(table, rare, INGOT, 1).orElseThrow();
        FormPhysical.Quantity mainStack = FormPhysical.quantity(table, main, INGOT, 64).orElseThrow();
        double units = FormConversion.units(INGOT);
        record("variantMass", "countsMain=" + main.counts() + " countsRare=" + rare.counts()
                + " coreMain=" + mainVariant.coreCount() + " coreRare=" + rareVariant.coreCount()
                + " coreDifferent=" + (mainVariant.coreCount() != rareVariant.coreCount()));
        record("variantMass", "molarMain=" + mainMolar + " molarRare=" + rareMolar
                + " molarDelta=" + (rareMolar - mainMolar)
                + " mainKey=" + main.canonicalKey() + " rareKey=" + rare.canonicalKey());
        record("variantMass", "ingotUnits=" + units
                + " mainOneMoles=" + mainOne.moles() + " mainOneMass=" + mainOne.mass()
                + " rareOneMoles=" + rareOne.moles() + " rareOneMass=" + rareOne.mass()
                + " massDelta=" + (rareOne.mass() - mainOne.mass()));
        record("variantMass", "mainStack64Moles=" + mainStack.moles()
                + " mainStack64Mass=" + mainStack.mass()
                + " stackEqualsOneTimes64=" + Math.abs(mainStack.mass() - mainOne.mass() * 64.0));
        assertEquals(2*(10.0+2.0*2.0)*(1+0.01*Math.max(0,mainVariant.coreCount())),mainMolar,EPS);
        assertEquals(2*(10.0+2.0*2.0)*(1+0.01*Math.max(0,rareVariant.coreCount())),rareMolar,EPS);
        assertNotEquals(mainMolar,rareMolar);
        assertEquals(units, mainOne.moles(), EPS);
        assertEquals(mainMolar * units, mainOne.mass(), 1e-7);
        assertEquals(mainOne.moles(), rareOne.moles(), EPS);
        assertEquals(rareMolar*units, rareOne.mass(), 1e-7);
        assertEquals(mainOne.moles() * 64.0, mainStack.moles(), EPS);
        assertEquals(mainOne.mass() * 64.0, mainStack.mass(), 1e-5);
        assertFalse(main.canonicalKey().equals(rare.canonicalKey()));
    }

    @Test
    void countsAreNotRatioReducedAndSameVariantDuplicatesMerge() {
        CompositionData doubled = new CompositionData("A4", List.of(new ElementCount(0, 0, 4)));
        double singleMolar = CompoundMetrics.of(table,
                List.of(new ElementCount(0, 0, 2))).mass();
        double doubledMolar = CompoundMetrics.of(table, doubled.counts()).mass();
        CompositionData merged = new CompositionData("A5", List.of(
                new ElementCount(0, 0, 2), new ElementCount(0, 0, 3)));
        CompositionData splitVariant = new CompositionData("A5", List.of(
                new ElementCount(0, 0, 2), new ElementCount(0, 7, 3)));
        record("ratio", "singleCounts=" + List.of(new ElementCount(0, 0, 2))
                + " singleMolar=" + singleMolar + " doubledCounts=" + doubled.counts()
                + " doubledMolar=" + doubledMolar
                + " ratio=" + (doubledMolar / singleMolar) + " gcdReduced=false");
        record("ratio", "duplicateSameVariantCounts=" + merged.counts()
                + " duplicateSameVariantMolar=" + CompoundMetrics.of(table, merged.counts()).mass()
                + " mixedVariantCounts=" + splitVariant.counts()
                + " mixedVariantMolar=" + CompoundMetrics.of(table, splitVariant.counts()).mass());
        assertEquals(List.of(new ElementCount(0, 0, 4)), doubled.counts());
        assertEquals(2.0 * singleMolar, doubledMolar, EPS);
        assertEquals(List.of(new ElementCount(0, 0, 5)), merged.counts());
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(0, 7, 3)),
                splitVariant.counts());
        assertTrue(splitVariant.counts().size() == 2);
    }
}

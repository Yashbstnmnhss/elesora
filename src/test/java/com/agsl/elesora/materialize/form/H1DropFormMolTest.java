package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1DropFormMolTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;
    private static final List<String> FORMS = List.of("ingot", "block", "plate");

    private static ElementTable previousTable;
    private static ElementTable table;
    private static CompositionData marked;
    private static CompositionData plain;
    private static IsotopeParameters previousIsotopes;

    @BeforeAll
    static void install() {
        previousIsotopes = IsotopeParameters.get();
        IsotopeParameters.set(new IsotopeParameters(8, 8, 0.6, 0.95, 0.01, 0.25, 1.0, 0.2));
        previousTable = ElementTableHolder.get();
        table = new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false, 3, 1.0, true),
                new Element(1, 1, 2, "B", "b", 2, 7, 6.0, 6, 5.0,
                        List.of(), false, 5, 1.0, true)));
        ElementTableHolder.set(table);
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        marked = new CompositionData("A2", new SpeciesIdentity(
                List.of(new ElementCount(0, 3, 2)), Optional.of(4021L)));
        plain = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        record("setup", "seed=" + table.seed() + " reactionMoles="
                + FormKineticsRules.Holder.get().reactionMoles()
                + " note=unitTestHasNoNeoForgeRegistry; volume/FormMaterializer/convert measured in GameTest");
    }

    @AfterAll
    static void save() throws IOException {
        ElementTableHolder.set(previousTable);
        IsotopeParameters.set(previousIsotopes);
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-drop-form-mol-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-FORM-MOL] " + text);
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    private static String identity(CompositionData value) {
        return "formula=" + value.formula() + " counts=" + value.counts()
                + " variants=" + value.counts().stream().map(ElementCount::variantId).toList()
                + " structureHash=" + value.identity().structureHash()
                + " canonicalKey=" + value.canonicalKey();
    }

    @Test
    void formsExposeIdentityUnitsAtomMolesAndFixedMoles() {
        double fixed = FormKineticsRules.Holder.get().reactionMoles();
        for (String path : FORMS) {
            ResourceLocation id = form(path);
            int units = FormConversion.units(id);
            double mass = FormPhysical.mass(table, marked, id);
            ContentCell cell = ContentCell.of(marked, fixed, 1.0);
            record("identity", "form=" + id + " " + identity(marked)
                    + " plainHasNoHash=" + plain.identity().structureHash().isEmpty());
            record("units", "form=" + id + " units=" + units + " mass=" + mass
                    + " massPerUnit=" + (mass / units)
                    + " volume=seeGameTest dissolveMoles=seeGameTest");
            record("semantics", "form=" + id + " fixedReactionMoles=" + fixed
                    + " overheatFixedReactionMoles=" + fixed
                    + " dissolveVolumeTimesReactionMoles=seeGameTest");
            record("cell", "form=" + id + " moles=" + cell.moles() + " totalMoles=" + cell.totalMoles()
                    + " atomMoles=" + cell.atomMoles() + " volume=" + cell.volume());
            assertTrue(units > 0);
            assertTrue(mass > 0.0);
            assertEquals(fixed, cell.moles().get(marked), EPS);
            assertTrue(cell.atomMoles().values().stream().anyMatch(value -> value > 0.0));
            assertEquals(3, marked.counts().getFirst().variantId());
            assertTrue(marked.identity().structureHash().isPresent());
            assertFalse(plain.identity().structureHash().isPresent());
            assertFalse(marked.counts().equals(plain.counts()));
        }
    }

    @Test
    void conversionPlanPreservesIdentityAndConservesUnits() {
        record("conversion", "note=FormConversion.plan uses integer units, not volume or mol");
        assertPlan("ingot", "block", 9L, 1);
        assertPlan("block", "ingot", 1L, 9);
        assertPlan("ingot", "plate", 1L, 3);
        assertTrue(FormConversion.plan(form("plate"), marked, FormConversion.units(form("plate")),
                form("ingot"), "crafting").isEmpty(), "plate_to_ingot has no conversion rule");
        record("conversion", "rule=plate_to_ingot station=crafting result=NO_REAL_ENTRY readOnlyComparison");
    }

    private static void assertPlan(String inputPath, String outputPath, long multiples, int expectedCount) {
        int inputUnits = FormConversion.units(form(inputPath));
        int total = (int) (inputUnits * multiples);
        FormConversion.Plan plan = FormConversion.plan(form(inputPath), marked, total,
                form(outputPath), "crafting").orElse(null);
        assertNotNull(plan, "no conversion plan " + inputPath + "->" + outputPath);
        int outputUnits = FormConversion.units(plan.form());
        record("conversion", inputPath + "->" + outputPath
                + " inputForm=" + form(inputPath) + " inputUnits=" + total
                + " outputForm=" + plan.form() + " count=" + plan.count()
                + " outputUnits=" + (outputUnits * plan.count())
                + " unitConserved=" + (total == outputUnits * plan.count())
                + " material=" + identity(plan.material())
                + " identityPreserved=" + marked.equals(plan.material()));
        assertEquals(expectedCount, plan.count());
        assertEquals(total, outputUnits * plan.count());
        assertEquals(marked, plan.material());
        assertEquals(form(outputPath), plan.form());
    }
}

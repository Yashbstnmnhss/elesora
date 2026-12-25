package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.VolumeHolder;
import com.agsl.elesora.binding.VolumeRules;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementMass;
import com.agsl.elesora.substance.element.ElementMassModel;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

import sun.misc.Unsafe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbConservationDiagnosticsTest {
    private static final double EPS = 1.0e-6;
    private static final List<String> LINES = new ArrayList<>();

    private static Field edgesField;
    private static Field unstableField;
    private static Field volumeMassesField;
    private static Unsafe unsafe;
    private static Object stagesBase;
    private static long stagesOffset;
    private static Map<String, Function<ResourceLocation, Optional<Binding>>> previousStages;
    private static List<String> previousOrder;

    @TempDir
    Path temp;

    private Map<ResourceLocation, List<RecipeGraph.Edge>> previousEdges;
    private Map<ResourceLocation, List<ElementCount>> previousCompositions;
    private Map<ResourceLocation, List<ResourceLocation>> previousPartSlots;
    private Map<ResourceLocation, ResourceLocation> previousRoots;
    private Map<ResourceLocation, Bundle> previousBundles;
    private ElementTable previousTable;
    private VolumeRules previousVolume;
    private ElementMassModel previousMassModel;
    private Set<ResourceLocation> previousUnstable;
    private Map<ResourceLocation, Double> previousVolumeMasses;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void locateState() throws Exception {
        edgesField = RecipeGraph.class.getDeclaredField("edges");
        edgesField.setAccessible(true);
        unstableField = MassAudit.class.getDeclaredField("unstable");
        unstableField.setAccessible(true);
        volumeMassesField = MassAudit.class.getDeclaredField("VOLUME_MASSES");
        volumeMassesField.setAccessible(true);
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        unsafe = (Unsafe) unsafeField.get(null);
        BindingSolver.resetSources();
        Field stagesField = BindingSolver.class.getDeclaredField("STAGES");
        stagesField.setAccessible(true);
        stagesBase = unsafe.staticFieldBase(stagesField);
        stagesOffset = unsafe.staticFieldOffset(stagesField);
        previousStages = (Map<String, Function<ResourceLocation, Optional<Binding>>>) unsafe.getObject(stagesBase,
                stagesOffset);
        previousOrder = SolverStages.order();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void snapshotState() throws Exception {
        previousMassModel = ElementMass.model();
        ElementMass.setModel(new ElementMassModel(10.0, 2.0, 0.0));
        previousEdges = new LinkedHashMap<>((Map<ResourceLocation, List<RecipeGraph.Edge>>) edgesField.get(null));
        previousCompositions = new LinkedHashMap<>(CompositionStore.all());
        previousPartSlots = new LinkedHashMap<>(PartLedger.slotsAll());
        previousRoots = new LinkedHashMap<>(RootHolder.all());
        previousBundles = new LinkedHashMap<>(BundleHolder.all());
        previousTable = ElementTableHolder.get();
        previousVolume = VolumeHolder.get();
        previousUnstable = new LinkedHashSet<>((Set<ResourceLocation>) unstableField.get(null));
        previousVolumeMasses = new LinkedHashMap<>((Map<ResourceLocation, Double>) volumeMassesField.get(null));
    }

    @AfterEach
    @SuppressWarnings("unchecked")
    void restoreState() throws Exception {
        ElementMass.setModel(previousMassModel);
        edgesField.set(null, previousEdges);
        CompositionStore.clear();
        previousCompositions.forEach(CompositionStore::put);
        PartLedger.clear();
        previousPartSlots.forEach(PartLedger::put);
        RootHolder.set(previousRoots);
        BundleHolder.set(previousBundles);
        ElementTableHolder.set(previousTable);
        SubstanceGroups.clear();
        VolumeHolder.set(previousVolume);
        unsafe.putObject(stagesBase, stagesOffset, previousStages);
        SolverStages.set(previousOrder);
        unstableField.set(null, new LinkedHashSet<>(previousUnstable));
        Map<ResourceLocation, Double> volumeMasses = (Map<ResourceLocation, Double>) volumeMassesField.get(null);
        volumeMasses.clear();
        volumeMasses.putAll(previousVolumeMasses);
    }

    @AfterAll
    static void writeEvidence() throws IOException {
        Path file = Path.of(System.getProperty("user.dir", "."))
                .resolve("build").resolve("h1-wb-c10-conservation-evidence.txt");
        Files.createDirectories(file.getParent());
        List<String> ordered = new ArrayList<>(LINES);
        Collections.sort(ordered);
        Files.writeString(file, String.join("\n", ordered) + "\n", StandardCharsets.UTF_8);
    }

    @Test
    void supportExpansionIsDiagnosedButNotTaggedNonSynthesis() throws Exception {
        ElementTable table = table();
        ResourceLocation input = ResourceLocation.parse("minecraft:granite");
        ResourceLocation output = ResourceLocation.parse("minecraft:polished_granite");
        List<ElementCount> inputCounts = List.of(new ElementCount(0, 3));
        List<ElementCount> outputCounts = List.of(new ElementCount(0, 1), new ElementCount(1, 1));
        install(table, Map.of(input, inputCounts, output, outputCounts),
                Map.of(output, List.of(edge(output, 1, input))), true);

        Binding inputBinding = BindingSolver.resolve(input);
        Binding outputBinding = BindingSolver.resolve(output);
        assertFalse(inputBinding.opaque());
        assertFalse(outputBinding.opaque());
        double inputMass = inputBinding.mass();
        double outputMass = outputBinding.mass();
        assertEquals(30.0, inputMass, EPS);
        assertEquals(30.0, outputMass, EPS);

        Set<Integer> inputSupport = Conservation.inputSupport(output);
        Set<Integer> outputSupport = new TreeSet<>(elements(outputCounts));
        assertEquals(Set.of(0), inputSupport);
        assertEquals(Set.of(0, 1), outputSupport);
        Set<Integer> missing = new TreeSet<>(outputSupport);
        missing.removeAll(inputSupport);
        assertEquals(Set.of(1), missing);

        MassAudit.Conservation report = MassAudit.conservation();
        assertEquals(2, report.checked());
        assertEquals(0, report.partViolations());
        assertEquals(1, report.elementViolations());
        assertTrue(report.elementSamples().contains("polished_granite missing=[1]"));
        assertEquals(outputCounts, CompositionStore.get(output));

        MassAudit.Report audit = MassAudit.classify();
        assertEquals(1, audit.conserved());
        assertEquals(0, audit.loss());
        assertEquals(0, audit.gain());
        assertEquals(0, audit.unstable());
        assertFalse(MassAudit.flagged().contains(output));
        assertNull(MassAudit.write(temp));

        record("support-expansion",
                "input=" + input + " counts=" + countsText(inputCounts) + " mass=" + fmt(inputMass)
                        + "|output=" + output + " counts=" + countsText(outputCounts) + " mass=" + fmt(outputMass)
                        + "|basis=molarUnit=10+2*cohesion A=10.0 B=20.0 volume=1.0 factor=1.0"
                        + " perElement input={0:3,1:0} output={0:1,1:1} missing=1"
                        + " inputSupport=" + inputSupport + " outputSupport=" + outputSupport
                        + " ratio=" + fmt(outputMass / inputMass)
                        + "|diagnostic=conservation.elementViolations=" + report.elementViolations()
                        + " conservation.samples=" + report.elementSamples()
                        + " classify.conserved=" + audit.conserved()
                        + " classify.gain=" + audit.gain()
                        + " nonSynthesis=" + MassAudit.flagged().contains(output)
                        + " rejected=false outputUnchanged=true");
    }

    @Test
    void elementCountIncreaseWithEqualTotalMassIsNotRejectedOrTagged() throws Exception {
        ElementTable table = table();
        ResourceLocation input = ResourceLocation.parse("minecraft:diorite");
        ResourceLocation output = ResourceLocation.parse("minecraft:polished_diorite");
        List<ElementCount> inputCounts = List.of(new ElementCount(0, 1), new ElementCount(1, 2));
        List<ElementCount> outputCounts = List.of(new ElementCount(0, 3), new ElementCount(1, 1));
        install(table, Map.of(input, inputCounts, output, outputCounts),
                Map.of(output, List.of(edge(output, 1, input))), true);

        Binding inputBinding = BindingSolver.resolve(input);
        Binding outputBinding = BindingSolver.resolve(output);
        double inputMass = inputBinding.mass();
        double outputMass = outputBinding.mass();
        assertEquals(50.0, inputMass, EPS);
        assertEquals(50.0, outputMass, EPS);

        Set<Integer> inputSupport = Conservation.inputSupport(output);
        Set<Integer> outputSupport = new TreeSet<>(elements(outputCounts));
        assertEquals(Set.of(0, 1), inputSupport);
        assertEquals(Set.of(0, 1), outputSupport);

        MassAudit.Conservation report = MassAudit.conservation();
        assertEquals(2, report.checked());
        assertEquals(0, report.partViolations());
        assertEquals(0, report.elementViolations());
        assertTrue(report.elementSamples().isEmpty());
        assertEquals(outputCounts, CompositionStore.get(output));

        MassAudit.Report audit = MassAudit.classify();
        assertEquals(1, audit.conserved());
        assertEquals(0, audit.loss());
        assertEquals(0, audit.gain());
        assertEquals(0, audit.unstable());
        assertFalse(MassAudit.flagged().contains(output));
        assertNull(MassAudit.write(temp));

        Map<Integer, Integer> before = countMap(inputCounts);
        Map<Integer, Integer> after = countMap(outputCounts);
        record("element-increase-equal-mass",
                "input=" + input + " counts=" + countsText(inputCounts) + " mass=" + fmt(inputMass)
                        + "|output=" + output + " counts=" + countsText(outputCounts) + " mass=" + fmt(outputMass)
                        + "|basis=molarUnit=10+2*cohesion A=10.0 B=20.0 volume=1.0 factor=1.0"
                        + " perElement E0=" + before.getOrDefault(0, 0) + "->" + after.getOrDefault(0, 0)
                        + " delta=" + (after.getOrDefault(0, 0) - before.getOrDefault(0, 0))
                        + " E1=" + before.getOrDefault(1, 0) + "->" + after.getOrDefault(1, 0)
                        + " delta=" + (after.getOrDefault(1, 0) - before.getOrDefault(1, 0))
                        + " supportSame=true ratio=" + fmt(outputMass / inputMass)
                        + "|diagnostic=conservation.elementViolations=" + report.elementViolations()
                        + " classify.conserved=" + audit.conserved()
                        + " nonSynthesis=" + MassAudit.flagged().contains(output)
                        + " rejected=false perElementCountViolation=notChecked outputUnchanged=true");
    }

    @Test
    void massIncreaseIsFlaggedNonSynthesisAndWritten() throws Exception {
        ElementTable table = table();
        ResourceLocation input = ResourceLocation.parse("minecraft:andesite");
        ResourceLocation output = ResourceLocation.parse("minecraft:polished_andesite");
        List<ElementCount> inputCounts = List.of(new ElementCount(0, 1));
        List<ElementCount> outputCounts = List.of(new ElementCount(0, 1));
        install(table, Map.of(input, inputCounts, output, outputCounts),
                Map.of(output, List.of(edge(output, 2, input))), true);

        Binding inputBinding = BindingSolver.resolve(input);
        Binding outputBinding = BindingSolver.resolve(output);
        assertFalse(inputBinding.opaque(), "inputBinding=" + inputBinding);
        assertFalse(outputBinding.opaque(), "outputBinding=" + outputBinding);
        double inputMass = inputBinding.mass();
        double outputUnitMass = outputBinding.mass();
        assertEquals(10.0, inputMass, EPS, "inputBinding=" + inputBinding);
        assertEquals(10.0, outputUnitMass, EPS, "outputBinding=" + outputBinding);

        MassAudit.Conservation report = MassAudit.conservation();
        assertEquals(2, report.checked());
        assertEquals(0, report.partViolations());
        assertEquals(1, report.elementViolations());
        assertTrue(report.elementSamples().contains("polished_andesite mass=20.0 inputs=10.0 produced=2"));
        assertEquals(outputCounts, CompositionStore.get(output));

        MassAudit.Report audit = MassAudit.classify();
        assertEquals(0, audit.conserved());
        assertEquals(0, audit.loss());
        assertEquals(1, audit.gain());
        assertEquals(1, audit.unstable());
        assertTrue(MassAudit.flagged().contains(output));
        assertTrue(MassAudit.unstable(output));
        assertTrue(audit.gains().contains("minecraft:polished_andesite minecraft:crafting input=10.0 output=20.0"),
                "gains=" + audit.gains());

        Path file = MassAudit.write(temp);
        assertNotNull(file);
        assertEquals(temp.resolve("elesora").resolve("non_synthesis.json"), file);
        String text = Files.readString(file, StandardCharsets.UTF_8);
        JsonObject json = JsonParser.parseString(text).getAsJsonObject();
        assertEquals(1, json.getAsJsonArray("non_synthesis").size());
        assertEquals(output.toString(), json.getAsJsonArray("non_synthesis").get(0).getAsString());

        record("mass-increase",
                "input=" + input + " counts=" + countsText(inputCounts) + " mass=" + fmt(inputMass)
                        + "|output=" + output + " countsPerItem=" + countsText(outputCounts)
                        + " produced=2 totalCounts={0:2} unitMass=" + fmt(outputUnitMass)
                        + " totalMass=" + fmt(outputUnitMass * 2.0)
                        + "|basis=molarUnit=10+2*cohesion A=10.0 volume=1.0 factor=1.0"
                        + " ratio=" + fmt(outputUnitMass * 2.0 / inputMass)
                        + "|diagnostic=conservation.elementViolations=" + report.elementViolations()
                        + " conservation.samples=" + report.elementSamples()
                        + " classify.gain=" + audit.gain()
                        + " classify.unstable=" + audit.unstable()
                        + " nonSynthesis=" + MassAudit.flagged().contains(output)
                        + " file=" + file.getFileName() + " containsOutput=true rejected=false");
    }

    @Test
    void missingTrustedMassConversionLeavesMassTermUnverifiable() throws Exception {
        ElementTable table = table();
        ResourceLocation input = ResourceLocation.fromNamespaceAndPath("h1wb_c10", "unregistered_input");
        ResourceLocation output = ResourceLocation.fromNamespaceAndPath("h1wb_c10", "unregistered_output");
        List<ElementCount> inputCounts = List.of(new ElementCount(0, 1));
        List<ElementCount> outputCounts = List.of(new ElementCount(0, 1));
        install(table, Map.of(input, inputCounts, output, outputCounts),
                Map.of(output, List.of(edge(output, 2, input))), false);

        Binding inputBinding = BindingSolver.resolve(input);
        Binding outputBinding = BindingSolver.resolve(output);
        assertTrue(inputBinding.opaque());
        assertTrue(outputBinding.opaque());
        assertEquals(0.0, inputBinding.mass(), EPS);
        assertEquals(0.0, outputBinding.mass(), EPS);
        assertEquals(10.0, CompositionSolver.molarMass(table, inputCounts), EPS);

        MassAudit.Conservation report = MassAudit.conservation();
        assertEquals(2, report.checked());
        assertEquals(0, report.partViolations());
        assertEquals(0, report.elementViolations());
        assertTrue(report.elementSamples().isEmpty());
        assertEquals(outputCounts, CompositionStore.get(output));

        MassAudit.Report audit = MassAudit.classify();
        assertEquals(0, audit.conserved());
        assertEquals(0, audit.loss());
        assertEquals(0, audit.gain());
        assertEquals(0, audit.unstable());
        assertTrue(MassAudit.flagged().isEmpty());
        assertNull(MassAudit.writeConservation(temp, report));
        assertNull(MassAudit.write(temp));
        assertFalse(Files.exists(temp.resolve("elesora").resolve("mass_conservation.json")));
        assertFalse(Files.exists(temp.resolve("elesora").resolve("non_synthesis.json")));

        record("missing-mass-conversion",
                "input=" + input + " counts=" + countsText(inputCounts)
                        + " molarMassIfConverted=" + fmt(CompositionSolver.molarMass(table, inputCounts))
                        + " bindingOpaque=true bindingMass=0.0"
                        + "|output=" + output + " countsPerItem=" + countsText(outputCounts)
                        + " produced=2 totalCounts={0:2} expectedTotalMassIfConverted="
                        + fmt(CompositionSolver.molarMass(table, outputCounts) * 2.0)
                        + " bindingOpaque=true bindingMass=0.0"
                        + "|basis=inputMass=0.0 from opaque binding; mass branch gated by inputMass>0 skipped;"
                        + " molar fallback only catches throw and is not reached"
                        + "|diagnostic=conservation.elementViolations=" + report.elementViolations()
                        + " massTerm=unverifiable(not passed) classify.allZero=true"
                        + " nonSynthesis=false rejected=false files=null outputUnchanged=true");
    }

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "A", "a", 1, 5.0, 0.0, 5.0, 5.0, List.of(), false);
        Element second = new Element(1, 1, 2, "B", "b", 1, 5.0, 5.0, 5.0, 5.0, List.of(), false);
        return new ElementTable(1234L, List.of(first, second));
    }

    private static void install(ElementTable table,
            Map<ResourceLocation, List<ElementCount>> compositions,
            Map<ResourceLocation, List<RecipeGraph.Edge>> edges,
            boolean resolveBindings) throws Exception {
        ElementTableHolder.set(table);
        CompositionStore.clear();
        compositions.forEach(CompositionStore::put);
        PartLedger.clear();
        BundleHolder.set(Map.of());
        RootHolder.clear();
        VolumeHolder.set(VolumeRules.DEFAULT);
        Map<ResourceLocation, Binding> bindings = new LinkedHashMap<>();
        if (resolveBindings) {
            for (Map.Entry<ResourceLocation, List<ElementCount>> entry : compositions.entrySet()) {
                List<ElementCount> counts = entry.getValue();
                bindings.put(entry.getKey(), Binding.of(entry.getKey(), "h1wb:diagnostic_family",
                        Bundle.of("h1wb:diagnostic_family", 1.0),
                        CompositionSolver.formula(table, counts),
                        CompositionSolver.molarMass(table, counts), List.of()));
            }
        }
        Map<String, Function<ResourceLocation, Optional<Binding>>> stages = new LinkedHashMap<>();
        stages.put("direct", id -> Optional.ofNullable(bindings.get(id)));
        unsafe.putObject(stagesBase, stagesOffset, Map.copyOf(stages));
        SolverStages.set(List.of("direct"));
        edgesField.set(null, new LinkedHashMap<>(edges));
    }

    private static RecipeGraph.Edge edge(ResourceLocation output, int count, ResourceLocation input) {
        return new RecipeGraph.Edge(output, "minecraft:crafting", count,
                List.of(new RecipeGraph.Slot(List.of(input))), false, null);
    }

    private static Set<Integer> elements(List<ElementCount> counts) {
        Set<Integer> result = new TreeSet<>();
        for (ElementCount count : counts) {
            result.add(count.elementIndex());
        }
        return result;
    }

    private static Map<Integer, Integer> countMap(List<ElementCount> counts) {
        Map<Integer, Integer> result = new TreeMap<>();
        for (ElementCount count : counts) {
            result.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        return result;
    }

    private static String countsText(List<ElementCount> counts) {
        return countMap(counts).toString();
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-C10] " + text);
    }
}

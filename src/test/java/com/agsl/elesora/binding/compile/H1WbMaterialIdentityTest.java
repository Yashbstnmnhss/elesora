package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.AxisMap;
import com.agsl.elesora.binding.AxisMapHolder;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.MaterialIdentity;
import com.agsl.elesora.binding.ProjectionSpec;
import com.agsl.elesora.binding.VariantSpec;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.compound.StructureHash;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbMaterialIdentityTest {
    private static final long[] SEEDS = {0L, 3854815890466530797L};
    private static final List<String> CANONICAL = List.of(
            "minecraft:raw_iron", "minecraft:raw_iron_block",
            "minecraft:raw_gold", "minecraft:raw_gold_block",
            "minecraft:raw_copper", "minecraft:raw_copper_block",
            "minecraft:netherite_ingot");
    private static final Map<String, String> PROJECTIONS = Map.of(
            "minecraft:raw_iron", "binding/projection/raw_iron_family.json",
            "minecraft:raw_gold", "binding/projection/raw_gold_family.json",
            "minecraft:raw_copper", "binding/projection/raw_copper_family.json");
    private static final Map<String, VariantLink> VARIANTS = Map.of(
            "minecraft:iron_block", new VariantLink("minecraft:iron_ingot", "binding/variant/physical_iron.json"),
            "minecraft:iron_nugget", new VariantLink("minecraft:iron_ingot", "binding/variant/physical_iron.json"),
            "minecraft:gold_block", new VariantLink("minecraft:gold_ingot", "binding/variant/physical_gold.json"),
            "minecraft:gold_nugget", new VariantLink("minecraft:gold_ingot", "binding/variant/physical_gold.json"),
            "#elesora:variant/physical/copper", new VariantLink("minecraft:copper_ingot", "binding/variant/physical_copper.json"),
            "minecraft:raw_iron_block", new VariantLink("minecraft:raw_iron", "binding/variant/physical_raw_iron.json"),
            "minecraft:raw_gold_block", new VariantLink("minecraft:raw_gold", "binding/variant/physical_raw_gold.json"),
            "minecraft:raw_copper_block", new VariantLink("minecraft:raw_copper", "binding/variant/physical_raw_copper.json"));
    private static final String ALLOY_FILE = "binding/alloy/netherite.json";
    private static final List<String> LINES = new ArrayList<>();

    private static PeriodicLaw law;
    private static MarkovNames names;
    private static ThermoRules previousThermo;
    private static AxisMap previousAxis;
    private static double mdlPerAtom;

    private record VariantLink(String base, String file) {
    }

    private record MaterialRow(String id, String source, String composition, String identityKey,
                               String materialIdentity, String formula, String structureHash,
                               int atoms, int bonds, double molarMass, String metrics,
                               double cohesionMean, double reactivityMean, double energyMean,
                               double affinityMean, double valenceMean, String phase,
                               double melting, double boiling, double stability, double polarity,
                               double compoundEnergy, double compoundMass, String resolution) {
    }

    private record SeedResult(long seed, long tableSeed, String elementDigest,
                              Map<String, MaterialRow> rows, Map<String, String> rawText) {
    }

    @BeforeAll
    static void loadShippedRules() throws Exception {
        law = readCodec("rules/periodic_law.json", PeriodicLaw.CODEC);
        names = readCodec("rules/markov_en.json", MarkovNames.CODEC);
        ThermoRules thermo = readCodec("rules/thermodynamics.json", ThermoRules.CODEC);
        previousThermo = currentThermo();
        previousAxis = AxisMapHolder.get();
        ThermoHolder.set(thermo);
        mdlPerAtom = readJson("binding/axis/mdl.json").getAsJsonObject().get("mdl_per_atom").getAsDouble();
        AxisMapHolder.set(new AxisMap(Map.of(), mdlPerAtom));
    }

    @AfterEach
    void clearSolver() {
        CompositionSolver.clear();
    }

    @AfterAll
    static void restoreAndSave() throws IOException {
        CompositionSolver.clear();
        ThermoHolder.set(previousThermo);
        AxisMapHolder.set(previousAxis);
        Path file = Path.of(System.getProperty("user.dir", "."))
                .resolve("build").resolve("h1-wb-b02-material-identity-evidence.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    @Test
    void shippedMaterialDataRelationsDecode() throws Exception {
        for (Map.Entry<String, String> entry : PROJECTIONS.entrySet()) {
            ProjectionSpec spec = readDecode(entry.getValue(), ProjectionSpec::decode);
            assertFalse(spec.id().isBlank());
            assertFalse(spec.profile().isEmpty(), "projection profile missing for " + entry.getKey());
            LINES.add("data|projection|" + entry.getKey() + "|file=" + entry.getValue()
                    + "|family=" + spec.id() + "|profile=" + new TreeMap<>(spec.profile()));
        }
        List<Map<String, Double>> profiles = new ArrayList<>();
        for (String id : List.of("minecraft:raw_iron", "minecraft:raw_gold", "minecraft:raw_copper")) {
            profiles.add(readDecode(PROJECTIONS.get(id), ProjectionSpec::decode).profile());
        }
        assertTrue(!profiles.get(0).equals(profiles.get(1))
                        && !profiles.get(0).equals(profiles.get(2))
                        && !profiles.get(1).equals(profiles.get(2)),
                "raw metal projection profiles must not collapse in data");
        for (Map.Entry<String, VariantLink> entry : VARIANTS.entrySet()) {
            VariantSpec spec = readDecode(entry.getValue().file(), VariantSpec::decode);
            assertTrue(spec.physical());
            assertEquals(entry.getValue().base(), spec.base().toString());
            assertFalse(spec.members().stream().anyMatch(member -> member.equals("minecraft:raw_iron")
                    || member.equals("minecraft:raw_gold") || member.equals("minecraft:raw_copper")
                    || member.equals("minecraft:iron_ingot") || member.equals("minecraft:gold_ingot")
                    || member.equals("minecraft:copper_ingot")), "raw material and refined ingot must not be physical aliases");
            assertTrue(spec.members().contains(entry.getKey()), "variant data misses " + entry.getKey());
            LINES.add("data|variant|" + entry.getKey() + "|file=" + entry.getValue().file()
                    + "|kind=" + spec.kind() + "|base=" + spec.base() + "|members=" + spec.members());
        }
        AlloySpec alloy = readDecode(ALLOY_FILE, AlloySpec::decode);
        assertEquals("minecraft:netherite_ingot", alloy.id().toString());
        assertEquals(4, alloy.parts().get("minecraft:netherite_scrap"));
        assertEquals(4, alloy.parts().get("minecraft:gold_ingot"));
        assertEquals(8, alloy.totalCount());
        assertEquals(0.5, alloy.bundle().fractionOf("minecraft:netherite_scrap"), 1.0e-12);
        assertEquals(0.5, alloy.bundle().fractionOf("minecraft:gold_ingot"), 1.0e-12);
        LINES.add("data|alloy|" + alloy.id() + "|file=" + ALLOY_FILE
                + "|parts=" + new TreeMap<>(alloy.parts())
                + "|fractions=" + new TreeMap<>(alloy.bundle().fractions())
                + "|role=" + alloy.role());
    }

    @Test
    void sameSeedReplayIsIdentical() throws Exception {
        for (long seed : SEEDS) {
            SeedResult first = resolve(seed, CANONICAL);
            SeedResult second = resolve(seed, CANONICAL);
            assertEquals(first.elementDigest(), second.elementDigest());
            assertEquals(first.rows(), second.rows());
            assertEquals(render(first), render(second));
            recordSeed(first);
        }
    }

    @Test
    void orderPermutationKeepsRows() throws Exception {
        for (long seed : SEEDS) {
            List<String> reversed = new ArrayList<>(CANONICAL);
            Collections.reverse(reversed);
            List<String> rotated = new ArrayList<>(CANONICAL);
            Collections.rotate(rotated, 3);
            SeedResult canonical = resolve(seed, CANONICAL);
            SeedResult backward = resolve(seed, reversed);
            SeedResult rolled = resolve(seed, rotated);
            assertEquals(canonical.rows(), backward.rows(), "reverse order changed rows for seed " + seed);
            assertEquals(canonical.rows(), rolled.rows(), "rotated order changed rows for seed " + seed);
            LINES.add("permutation|seed=" + seed + "|canonical=" + canonical.rows().keySet()
                    + "|reversed=" + backward.rows().keySet()
                    + "|rotated=" + rolled.rows().keySet() + "|rowsEqual=true");
        }
    }

    @Test
    void materialRowsFollowDataRelationsAndStayWellFormed() throws Exception {
        for (long seed : SEEDS) {
            SeedResult result = resolve(seed, CANONICAL);
            for (Map.Entry<String, String> entry : PROJECTIONS.entrySet()) {
                MaterialRow row = result.rows().get(entry.getKey());
                assertNotNull(row);
                assertEquals("resolved", row.resolution());
                assertFalse(row.formula().isBlank());
                assertTrue(row.molarMass() > 0.0);
                assertTrue(row.atoms() > 0);
                assertFalse(row.structureHash().isBlank());
                assertNotNull(row.phase());
                assertTrue(Double.isFinite(row.melting()));
                assertTrue(Double.isFinite(row.boiling()));
                assertTrue(row.identityKey().contains("#"));
            }
            for (Map.Entry<String, VariantLink> entry : VARIANTS.entrySet()) {
                if (!PROJECTIONS.containsKey(entry.getValue().base())) {
                    continue;
                }
                MaterialRow member = result.rows().get(entry.getKey());
                MaterialRow base = result.rows().get(entry.getValue().base());
                assertNotNull(member);
                assertNotNull(base);
                assertEquals(base.composition(), member.composition());
                assertEquals(base.identityKey(), member.identityKey());
                assertEquals(base.formula(), member.formula());
                assertEquals(base.structureHash(), member.structureHash());
                assertEquals(base.molarMass(), member.molarMass(), 0.0);
                assertTrue(member.source().contains(entry.getValue().file()));
            }
            MaterialRow alloy = result.rows().get("minecraft:netherite_ingot");
            assertNotNull(alloy);
            assertEquals("unresolved-pure-unit", alloy.resolution());
            assertTrue(alloy.source().contains(ALLOY_FILE));
            assertTrue(alloy.source().contains("minecraft:netherite_scrap"));
            assertTrue(alloy.source().contains("minecraft:gold_ingot"));
            classifyLayers(result);
        }
    }

    private static SeedResult resolve(long seed, List<String> order) throws IOException {
        CompositionSolver.clear();
        ElementTable table = ElementTableGenerator.generate(seed, law, names);
        Map<String, MaterialRow> rows = new LinkedHashMap<>();
        Map<String, String> texts = new LinkedHashMap<>();
        Map<String, List<ElementCount>> baseCompositions = new LinkedHashMap<>();
        Map<String, MaterialRow> baseRows = new LinkedHashMap<>();
        for (String id : order) {
            if (PROJECTIONS.containsKey(id)) {
                ProjectionSpec spec = readDecode(PROJECTIONS.get(id), ProjectionSpec::decode);
                List<ElementCount> composition = CompositionSolver.solve(table, spec.id(), spec.profile())
                        .orElseThrow(() -> new IllegalStateException("no composition for " + id + " seed " + seed));
                MaterialRow row = row(table, id, "projection:" + PROJECTIONS.get(id)
                        + "|family=" + spec.id() + "|profile=" + new TreeMap<>(spec.profile()),
                        composition);
                baseCompositions.put(id, composition);
                baseRows.put(id, row);
                rows.put(id, row);
                texts.put(id, render(row));
            }
        }
        for (String id : order) {
            if (!VARIANTS.containsKey(id)) {
                continue;
            }
            VariantLink link = VARIANTS.get(id);
            List<ElementCount> composition = baseCompositions.get(link.base());
            MaterialRow base = baseRows.get(link.base());
            if (composition != null && base != null) {
                MaterialRow row = row(table, id, "variant:" + link.file() + "|base=" + link.base()
                        + "|baseSource=" + base.source() + "|physicalAlias=true", composition);
                rows.put(id, row);
                texts.put(id, render(row));
            }
        }
        for (String id : order) {
            if (!"minecraft:netherite_ingot".equals(id)) {
                continue;
            }
            AlloySpec alloy = readDecode(ALLOY_FILE, AlloySpec::decode);
            MaterialRow gold = rows.get("minecraft:gold_ingot");
            String source = "alloy:" + ALLOY_FILE + "|parts=" + new TreeMap<>(alloy.parts())
                    + "|fractions=" + new TreeMap<>(alloy.bundle().fractions())
                    + "|resolvedComponents=minecraft:gold_ingot"
                    + "|unresolvedComponents=minecraft:netherite_scrap"
                    + "|goldIngotIdentity=" + (gold == null ? "unknown" : gold.identityKey());
            MaterialRow row = new MaterialRow(id, source, "unresolved", "unresolved", "unresolved",
                    "", "", 0, 0, 0.0, "unresolved", 0.0, 0.0, 0.0, 0.0, 0.0,
                    null, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "unresolved-pure-unit");
            rows.put(id, row);
            texts.put(id, render(row));
        }
        Map<String, MaterialRow> orderedRows = new LinkedHashMap<>();
        Map<String, String> orderedTexts = new LinkedHashMap<>();
        for (String id : CANONICAL) {
            if (rows.containsKey(id)) {
                orderedRows.put(id, rows.get(id));
                orderedTexts.put(id, texts.get(id));
            }
        }
        StringBuilder digest = new StringBuilder();
        for (var element : table.elements()) {
            digest.append(element.index()).append(':').append(element.symbol()).append(':')
                    .append(element.cohesion()).append(':').append(element.reactivity()).append(':')
                    .append(element.energy()).append(':').append(element.affinity()).append(';');
        }
        return new SeedResult(seed, table.seed(), digest.toString(), orderedRows, orderedTexts);
    }

    private static MaterialRow row(ElementTable table, String id, String source,
                                   List<ElementCount> composition) {
        Compound compound = CompoundGenerator.create(table, composition);
        MoleculeGraph graph = compound.graph();
        long structureHash = StructureHash.hash(graph);
        assertEquals(compound.structureHash(), structureHash);
        SpeciesIdentity identity = new SpeciesIdentity(composition, Optional.of(structureHash));
        CompositionData data = new CompositionData(CompositionSolver.formula(table, composition), identity);
        CompoundMetrics metrics = CompoundMetrics.of(table, composition);
        Phase phase = CompositionSolver.phaseOf(table, composition);
        return new MaterialRow(id, source, compositionText(composition), identity.key(),
                MaterialIdentity.ofSpecies(data), CompositionSolver.formula(table, composition),
                Long.toHexString(structureHash), graph.atoms().size(), graph.bonds().size(),
                CompositionSolver.molarMass(table, composition),
                metricsText(metrics),
                mean(table, composition, "cohesion"), mean(table, composition, "reactivity"),
                mean(table, composition, "energy"), mean(table, composition, "affinity"),
                mean(table, composition, "valence"), phase == null ? "null" : phase.name(),
                CompositionSolver.meltingPoint(table, composition),
                CompositionSolver.boilingPoint(table, composition),
                compound.stability(), compound.polarity(), compound.energy(), compound.mass(),
                "resolved");
    }

    private static String compositionText(List<ElementCount> composition) {
        StringBuilder out = new StringBuilder("[");
        for (ElementCount count : composition) {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append(count.elementIndex()).append(':').append(count.variantId()).append(':')
                    .append(count.count());
        }
        return out.append(']').toString();
    }

    private static String metricsText(CompoundMetrics metrics) {
        return "formula=" + metrics.formula()
                + ",mass=" + fixed(metrics.mass())
                + ",cohesion=" + fixed(metrics.cohesion())
                + ",valence=" + fixed(metrics.valence())
                + ",energy=" + fixed(metrics.energy())
                + ",polarity=" + fixed(metrics.polarity());
    }

    private static double mean(ElementTable table, List<ElementCount> composition, String axis) {
        return CompositionSolver.mean(table, composition, axis);
    }

    private static String render(MaterialRow row) {
        return "row|" + row.id()
                + "|source=" + row.source()
                + "|resolution=" + row.resolution()
                + "|composition=" + row.composition()
                + "|identity=" + row.identityKey()
                + "|materialIdentity=" + row.materialIdentity()
                + "|formula=" + row.formula()
                + "|structureHash=" + row.structureHash()
                + "|atoms=" + row.atoms()
                + "|bonds=" + row.bonds()
                + "|molarMass=" + fixed(row.molarMass())
                + "|metrics=" + row.metrics()
                + "|meanCohesion=" + fixed(row.cohesionMean())
                + "|meanReactivity=" + fixed(row.reactivityMean())
                + "|meanEnergy=" + fixed(row.energyMean())
                + "|meanAffinity=" + fixed(row.affinityMean())
                + "|meanValence=" + fixed(row.valenceMean())
                + "|phase=" + row.phase()
                + "|melting=" + fixed(row.melting())
                + "|boiling=" + fixed(row.boiling())
                + "|stability=" + fixed(row.stability())
                + "|polarity=" + fixed(row.polarity())
                + "|compoundEnergy=" + fixed(row.compoundEnergy())
                + "|compoundMass=" + fixed(row.compoundMass());
    }

    private static String render(SeedResult result) {
        StringBuilder out = new StringBuilder();
        out.append("seed=").append(result.seed())
                .append("|tableSeed=").append(result.tableSeed())
                .append("|elementDigestLength=").append(result.elementDigest().length()).append('\n');
        for (Map.Entry<String, String> entry : result.rawText().entrySet()) {
            out.append(entry.getKey()).append('|').append(entry.getValue()).append('\n');
        }
        return out.toString();
    }

    private static void recordSeed(SeedResult result) {
        LINES.add("replay|seed=" + result.seed() + "|tableSeed=" + result.tableSeed()
                + "|elementDigestLength=" + result.elementDigest().length() + "|identical=true");
        for (Map.Entry<String, String> entry : result.rawText().entrySet()) {
            LINES.add("seed=" + result.seed() + "|" + entry.getValue());
        }
    }

    private static void classifyLayers(SeedResult result) {
        Map<String, List<String>> byIdentity = new TreeMap<>();
        Map<String, List<String>> byFormula = new TreeMap<>();
        Map<String, List<String>> byMass = new TreeMap<>();
        for (MaterialRow row : result.rows().values()) {
            if (!"resolved".equals(row.resolution())) {
                continue;
            }
            byIdentity.computeIfAbsent(row.identityKey(), key -> new ArrayList<>()).add(row.id());
            byFormula.computeIfAbsent(row.formula(), key -> new ArrayList<>()).add(row.id());
            byMass.computeIfAbsent(String.format(Locale.ROOT, "%.6f", row.molarMass()),
                    key -> new ArrayList<>()).add(row.id());
        }
        for (var entry : byIdentity.entrySet()) {
            if (entry.getValue().size() > 1) {
                String layer = isPhysicalPair(entry.getValue()) ? "data-physical-variant"
                        : entry.getValue().stream().allMatch(PROJECTIONS::containsKey)
                        ? "identity-projection-collision" : "identity-collision";
                LINES.add("collision|seed=" + result.seed() + "|layer=" + layer
                        + "|identity=" + entry.getKey() + "|ids=" + entry.getValue());
            }
        }
        for (var entry : byFormula.entrySet()) {
            if (distinctIdentities(result, entry.getValue()) > 1) {
                LINES.add("collision|seed=" + result.seed() + "|layer=view-formula"
                        + "|formula=" + entry.getKey() + "|ids=" + entry.getValue());
            }
        }
        for (var entry : byMass.entrySet()) {
            if (distinctIdentities(result, entry.getValue()) > 1) {
                LINES.add("collision|seed=" + result.seed() + "|layer=view-molarMass"
                        + "|molarMass=" + entry.getKey() + "|ids=" + entry.getValue());
            }
        }
    }

    private static boolean isPhysicalPair(List<String> ids) {
        if (ids.size() != 2) {
            return false;
        }
        String first = ids.get(0);
        String second = ids.get(1);
        VariantLink left = VARIANTS.get(first);
        VariantLink right = VARIANTS.get(second);
        return left != null && left.base().equals(second) && PROJECTIONS.containsKey(second)
                || right != null && right.base().equals(first) && PROJECTIONS.containsKey(first);
    }

    private static long distinctIdentities(SeedResult result, List<String> ids) {
        return ids.stream().map(id -> result.rows().get(id).identityKey()).distinct().count();
    }

    private static String fixed(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }

    private static ThermoRules currentThermo() {
        try {
            return ThermoHolder.get();
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static JsonElement readJson(String path) throws IOException {
        String resource = "/data/elesora/" + path;
        try (InputStream stream = H1WbMaterialIdentityTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "missing resource " + resource);
            return GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
    }

    private static <T> T readCodec(String path, Codec<T> codec) throws IOException {
        return codec.parse(JsonOps.INSTANCE, readJson(path)).result().orElseThrow();
    }

    private static <T> T readDecode(String path, Function<JsonElement, DataResult<T>> decoder)
            throws IOException {
        return decoder.apply(readJson(path)).result().orElseThrow();
    }
}

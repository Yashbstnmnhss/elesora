package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.FieldSpec;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.substance.element.ElesoraRules;
import com.agsl.elesora.substance.element.WorldTableFactory;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class RefactorBindingBaselineGameTests {
    private static final List<ResourceLocation> SAMPLES = List.of(
            ResourceLocation.parse("minecraft:raw_iron"),
            ResourceLocation.parse("minecraft:raw_gold"),
            ResourceLocation.parse("minecraft:raw_copper"),
            ResourceLocation.parse("minecraft:iron_ingot"),
            ResourceLocation.parse("minecraft:gold_ingot"),
            ResourceLocation.parse("minecraft:netherite_ingot"),
            ResourceLocation.parse("minecraft:bucket"),
            ResourceLocation.parse("minecraft:water_bucket"));
    private static final String BATCH = "serial_refactor_binding_baseline";
    private static final Path OUT = Path.of("build/h1-task2");
    private static final long SEED_B_XOR = 0x9E3779B97F4A7C15L;

    private RefactorBindingBaselineGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = BATCH)
    public static void seededBindingBaselineIsReproducible(GameTestHelper helper) {
        Map<ResourceLocation, List<ElementCount>> compositions = CompositionStore.all();
        Map<ResourceLocation, List<ResourceLocation>> parts = PartLedger.slotsAll();
        String first = renderLive(helper, compositions, parts);
        String second = renderLive(helper, compositions, parts);
        if (!first.equals(second)) {
            helper.fail("same world seed produced different binding snapshots");
            return;
        }
        try {
            Path dir = Path.of("run/elesora/refactor");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("binding-baseline-" + helper.getLevel().getSeed() + ".txt"),
                    first, StandardCharsets.UTF_8);
        } catch (IOException e) {
            helper.fail("could not write binding baseline: " + e);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 800, batch = BATCH)
    public static void fourSeededCompilesAreDeterministicAndBounded(GameTestHelper helper) {
        long worldSeed = helper.getLevel().getSeed();
        ElementTable live = ElementTableHolder.get();
        long rulesHash = RulesReloadListener.contentHash();
        long recipeHash = RecipeGraph.fingerprint();
        long liveFingerprint = BindingSavedData.fingerprint(live, configSalt(), rulesHash);
        BindingSavedData saved = BindingSavedData.get(helper.getLevel());
        boolean liveCacheLoaded = saved.matches(live.seed(), liveFingerprint) && saved.compositions() > 0;

        ElementTable tableA = tableFor(worldSeed, helper);
        ElementTable tableB = tableFor(worldSeed ^ SEED_B_XOR, helper);
        if (tableA.seed() == tableB.seed()) {
            helper.fail("seed B collided with seed A: " + tableB.seed());
            return;
        }

        Output a1 = compile("A1", tableA, false, liveCacheLoaded, rulesHash, recipeHash, worldSeed);
        Output a2 = compile("A2", tableA, false, liveCacheLoaded, rulesHash, recipeHash, worldSeed);
        Output b1 = compile("B1", tableB, false, liveCacheLoaded, rulesHash, recipeHash, worldSeed);
        Output b2 = compile("B2", tableB, false, liveCacheLoaded, rulesHash, recipeHash, worldSeed);

        try {
            Files.createDirectories(OUT);
            Files.writeString(OUT.resolve("compile-A1.txt"), text(a1), StandardCharsets.UTF_8);
            Files.writeString(OUT.resolve("compile-A2.txt"), text(a2), StandardCharsets.UTF_8);
            Files.writeString(OUT.resolve("compile-B1.txt"), text(b1), StandardCharsets.UTF_8);
            Files.writeString(OUT.resolve("compile-B2.txt"), text(b2), StandardCharsets.UTF_8);
            Files.writeString(OUT.resolve("comparison.txt"), comparison(a1, a2, b1, b2),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            helper.fail("could not write seeded compile outputs: " + e);
            return;
        }

        if (!body(a1).equals(body(a2))) {
            helper.fail("seed A reruns differ after stable sorting");
            return;
        }
        if (!body(b1).equals(body(b2))) {
            helper.fail("seed B reruns differ after stable sorting");
            return;
        }
        String violation = hardConstraints(a1, b1);
        if (violation != null) {
            helper.fail("cross-seed hard constraint: " + violation);
            return;
        }
        helper.succeed();
    }

    private static ElementTable tableFor(long seed, GameTestHelper helper) {
        ResourceLocation dimension = helper.getLevel().dimension().location();
        Map<String, Double> bias = Map.copyOf(FieldSpec.Holder.biasFor(dimension));
        return WorldTableFactory.generateHealthy(seed, bias, ElesoraRules.law(),
                ElesoraRules.names(), ThermoHolder.get());
    }

    private static long configSalt() {
        long salt = 1125899906842597L;
        salt = salt * 31L + Config.BINDING_DETAIL.get();
        salt = salt * 31L + Config.BINDING_MATERIAL_TARGET.get();
        salt = salt * 31L + Config.BINDING_TARGET_TOLERANCE.get();
        salt = salt * 31L + Config.FORMULA_ELEMENT_CAP.get();
        return salt;
    }

    private static Output compile(String label, ElementTable table, boolean cacheLoaded,
                                  boolean liveCacheLoaded, long rulesHash, long recipeHash,
                                  long worldSeed) {
        var savedCompositions=CompositionStore.allIdentities();
        var savedBundles=com.agsl.elesora.binding.BundleComponentStore.all();
        Map<ResourceLocation, List<ResourceLocation>> savedParts = PartLedger.slotsAll();
        Map<ResourceLocation, ResourceLocation> savedRoots = RootHolder.all();
        Map<ResourceLocation, List<ElementCount>> savedForced = new HashMap<>();
        for (ResourceLocation id : savedCompositions.keySet()) {
            List<ElementCount> forced = CompositionSolver.forced(id);
            if (forced != null && !forced.isEmpty()) {
                savedForced.put(id, forced);
            }
        }
        for (ResourceLocation id : SAMPLES) {
            if (savedForced.containsKey(id)) {
                continue;
            }
            List<ElementCount> forced = CompositionSolver.forced(id);
            if (forced != null && !forced.isEmpty()) {
                savedForced.put(id, forced);
            }
        }
        ElementTable savedTable = ElementTableHolder.get();

        Map<ResourceLocation, Binding> bindings = new LinkedHashMap<>();
        Map<ResourceLocation, String> stages = new LinkedHashMap<>();
        Map<String, Integer> totals = new TreeMap<>();
        Map<ResourceLocation, List<ElementCount>> compositions = new TreeMap<>();
        Map<ResourceLocation, List<ResourceLocation>> parts = Map.of();
        try {
            ElementTableHolder.set(table);
            CompositionStore.clear();
            PartLedger.clear();
            RootHolder.clear();
            CompositionSolver.clear();
            BindingCompile.begin();
            try {
                for (ResourceLocation id : SAMPLES) {
                    BindingSolver.resetSources();
                    Binding binding = BindingSolver.resolve(id);
                    Map<String, Integer> hits = BindingSolver.sources();
                    for (Map.Entry<String, Integer> hit : hits.entrySet()) {
                        totals.merge(hit.getKey(), hit.getValue(), Integer::sum);
                    }
                    bindings.put(id, binding);
                    stages.put(id, stageText(hits));
                }
            } finally {
                BindingCompile.end();
            }
            compositions.putAll(CompositionStore.all());
            parts = PartLedger.slotsAll();
        } finally {
            ElementTableHolder.set(savedTable);
            CompositionStore.clear();
            savedCompositions.forEach(CompositionStore::putIdentity);
            com.agsl.elesora.binding.BundleComponentStore.install(savedBundles);
            PartLedger.clear();
            savedParts.forEach(PartLedger::put);
            RootHolder.clear();
            RootHolder.set(savedRoots);
            CompositionSolver.clear();
            savedForced.forEach(CompositionSolver::force);
        }

        SortedMap<ResourceLocation, String> rows = new TreeMap<>();
        for (ResourceLocation id : bindings.keySet()) {
            rows.put(id, row(id, bindings.get(id), stages.get(id), compositions, parts));
        }
        long bindingHash = BindingSavedData.fingerprint(table, configSalt(), rulesHash);
        return new Output(label, worldSeed, table.seed(), cacheLoaded, liveCacheLoaded,
                rulesHash, recipeHash, bindingHash, compositions.size(), parts.size(),
                Map.copyOf(totals), rows, Map.copyOf(compositions), Map.copyOf(bindings));
    }

    private static String renderLive(GameTestHelper helper,
                                     Map<ResourceLocation, List<ElementCount>> compositions,
                                     Map<ResourceLocation, List<ResourceLocation>> parts) {
        StringBuilder out = new StringBuilder();
        out.append("seed=").append(helper.getLevel().getSeed()).append('\n');
        out.append("bindings=").append(BindingSavedData.get(helper.getLevel()).compositions()).append('\n');
        for (ResourceLocation id : SAMPLES) {
            BindingSolver.resetSources();
            Binding binding = BindingSolver.resolve(id);
            out.append(row(id, binding, stageText(BindingSolver.sources()), compositions, parts))
                    .append('\n');
        }
        return out.toString();
    }

    private static String row(ResourceLocation id, Binding binding, String stage,
                              Map<ResourceLocation, List<ElementCount>> compositions,
                              Map<ResourceLocation, List<ResourceLocation>> parts) {
        return "row|" + id
                + "|stage=" + stage
                + "|opaque=" + binding.opaque()
                + "|family=" + binding.family()
                + "|formula=" + binding.formula()
                + "|mass=" + String.format("%.6f", binding.mass())
                + "|parts=" + parts.getOrDefault(id, List.of())
                + "|composition=" + compositions.getOrDefault(id, List.of())
                + "|text=" + compositionText(binding.composition());
    }

    private static String stageText(Map<String, Integer> hits) {
        if (hits.isEmpty()) {
            return "unknown";
        }
        return new TreeMap<>(hits).entrySet().stream()
                .map(hit -> hit.getKey() + "=" + hit.getValue())
                .reduce((left, right) -> left + "," + right).orElse("unknown");
    }

    private static String compositionText(Bundle bundle) {
        if (bundle.fractions().isEmpty()) {
            return "(none)";
        }
        return bundle.fractions().entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> String.format("%.1f%% %s", entry.getValue() * 100.0, entry.getKey()))
                .reduce((left, right) -> left + " | " + right).orElse("(none)");
    }

    private static String text(Output output) {
        return "run=" + output.label() + '\n' + body(output);
    }

    private static String body(Output output) {
        StringBuilder out = new StringBuilder();
        out.append("worldSeed=").append(output.worldSeed()).append('\n');
        out.append("seed=").append(output.seed()).append('\n');
        out.append("cacheLoaded=").append(output.cacheLoaded()).append('\n');
        out.append("liveCacheLoaded=").append(output.liveCacheLoaded()).append('\n');
        out.append("rulesFingerprint=").append(output.rulesHash()).append('\n');
        out.append("recipeFingerprint=").append(output.recipeHash()).append('\n');
        out.append("bindingFingerprint=").append(output.bindingHash()).append('\n');
        out.append("compositionsCount=").append(output.compositionsCount()).append('\n');
        out.append("partsCount=").append(output.partsCount()).append('\n');
        out.append("stageHits=").append(output.totals()).append('\n');
        for (String row : output.rows().values()) {
            out.append(row).append('\n');
        }
        return out.toString();
    }

    private static String comparison(Output a1, Output a2, Output b1, Output b2) {
        StringBuilder out = new StringBuilder();
        out.append("sameSeedA=").append(body(a1).equals(body(a2))).append('\n');
        out.append("sameSeedB=").append(body(b1).equals(body(b2))).append('\n');
        out.append("rulesFingerprintStable=").append(a1.rulesHash() == b1.rulesHash()).append('\n');
        out.append("recipeFingerprintStable=").append(a1.recipeHash() == b1.recipeHash()).append('\n');
        out.append("bindingFingerprintDiffersBySeed=")
                .append(a1.bindingHash() != b1.bindingHash()).append('\n');
        out.append("hardConstraints=").append(hardConstraints(a1, b1) == null ? "ok" : "failed").append('\n');
        return out.toString();
    }

    private static String hardConstraints(Output a, Output b) {
        if (a.rulesHash() != b.rulesHash() || a.recipeHash() != b.recipeHash()) {
            return "rules or recipes differ across seeds";
        }
        int identityChanges = 0;
        for (ResourceLocation id : SAMPLES) {
            Binding ba = a.bindings().get(id);
            Binding bb = b.bindings().get(id);
            List<ElementCount> ca = a.compositions().getOrDefault(id, List.of());
            List<ElementCount> cb = b.compositions().getOrDefault(id, List.of());
            String ea = conservationError(ba, ca, a.seed());
            if (ea != null) {
                return id + " seed=" + a.seed() + ": " + ea;
            }
            String eb = conservationError(bb, cb, b.seed());
            if (eb != null) {
                return id + " seed=" + b.seed() + ": " + eb;
            }
            if (!ca.equals(cb)) {
                identityChanges++;
                if (!ba.opaque() && !bb.opaque() && ba.formula().equals(bb.formula())) {
                    return id + " changed composition but kept the same formula; identity merged";
                }
            }
        }
        if (identityChanges == 0) {
            return "both seeds produced identical compositions; identities merged or cache leaked";
        }
        return null;
    }

    private static String conservationError(Binding binding, List<ElementCount> counts, long seed) {
        if (binding.opaque()) {
            return binding.mass() == 0.0 && binding.formula().isEmpty() ? null
                    : "opaque binding carries mass or formula";
        }
        if (counts.isEmpty()) {
            return "bound binding without composition";
        }
        for (ElementCount count : counts) {
            if (count.count() <= 0) {
                return "non-positive element count for " + count.elementIndex();
            }
        }
        if (!Double.isFinite(binding.mass()) || binding.mass() < 0.0) {
            return "invalid mass projection: " + binding.mass();
        }
        if (binding.formula().isEmpty()) {
            return "bound binding without formula";
        }
        return null;
    }

    private record Output(String label, long worldSeed, long seed, boolean cacheLoaded,
                          boolean liveCacheLoaded, long rulesHash, long recipeHash,
                          long bindingHash, int compositionsCount, int partsCount,
                          Map<String, Integer> totals,
                          SortedMap<ResourceLocation, String> rows,
                          Map<ResourceLocation, List<ElementCount>> compositions,
                          Map<ResourceLocation, Binding> bindings) {
    }
}

package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.NumberProviders;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;

import static com.agsl.elesora.binding.compile.Conservation.inputSupport;

public final class MassAudit {
    private static final double DEFAULT_CONSERVED = 0.05;
    private static final double DEFAULT_TOLERANCE = 0.25;
    private static volatile Set<ResourceLocation> unstable = Set.of();
    private static final Map<ResourceLocation, Double> VOLUME_MASSES = new ConcurrentHashMap<>();

    private MassAudit() {
    }

    public record Yield(RecipeGraph.Edge edge, double minInput, double maxInput, double output) {
        public double minRatio() {
            return output / maxInput;
        }

        public double maxRatio() {
            return output / minInput;
        }

        public boolean gain(double band) {
            return minRatio() > 1.0 + band;
        }

        public boolean loss(double band) {
            return maxRatio() < 1.0 - band;
        }
    }

    public static long eligibleEdges(ResourceLocation id) {
        return RecipeGraph.edgesOf(id).stream()
                .filter(edge -> !edge.selfReferential() && edge.count() > 0 && !edge.slots().isEmpty())
                .count();
    }

    public static List<Yield> yields(ResourceLocation id, Binding binding) {
        if (binding.opaque() || !Double.isFinite(binding.mass())
                || binding.mass() <= 0.0) {
            return List.of();
        }

        List<Yield> result = new ArrayList<>();
        for (var edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential() || edge.count() <= 0
                    || edge.slots().isEmpty()) {
                continue;
            }

            double minInput = 0.0;
            double maxInput = 0.0;
            boolean complete = true;

            for (var slot : edge.slots()) {
                double min = Double.POSITIVE_INFINITY;
                double max = Double.NEGATIVE_INFINITY;

                for (var candidate : slot.candidates()) {
                    Binding in = BindingSolver.resolve(candidate);
                    double mass = in.mass();
                    if (in.opaque() || !Double.isFinite(mass)
                            || mass <= 0.0 || !massPathsAgree(candidate, in)) {
                        complete = false;
                        break;
                    }
                    min = Math.min(min, mass);
                    max = Math.max(max, mass);
                }

                if (!complete || !Double.isFinite(min)
                        || !Double.isFinite(max)) {
                    complete = false;
                    break;
                }
                minInput += min;
                maxInput += max;
            }

            double output = binding.mass() * edge.count();
            if (complete && minInput > 0.0
                    && Double.isFinite(minInput)
                    && Double.isFinite(maxInput)
                    && Double.isFinite(output)) {
                result.add(new Yield(edge, minInput, maxInput, output));
            }
        }
        return List.copyOf(result);
    }

    public static void clear() {
        VOLUME_MASSES.clear();
        unstable = Set.of();
    }

    public static double resolveMass(ResourceLocation id, double volumeMass) {
        double rounded = round2(volumeMass);
        VOLUME_MASSES.put(id, rounded);
        Double ledger = MassLedger.massOf(id);
        return ledger != null ? ledger : rounded;
    }

    public static double volumeMassOf(ResourceLocation id) {
        Double value = VOLUME_MASSES.get(id);
        return value == null ? 0.0 : value;
    }

    public static boolean massPathsAgree(ResourceLocation id, Binding binding) {
        Double ledger = MassLedger.massOf(id);
        if (ledger == null) {
            return true;
        }
        return Math.abs(binding.mass() - ledger) <= 0.005;
    }

    public record Unallocated(ResourceLocation base, double baseMass, double extraMass) {
    }

    public static Optional<Unallocated> unallocated(ResourceLocation id, Binding output) {
        ResourceLocation base = MassLedger.sameFormBase(id);
        if (base == null || base.equals(id) || MassLedger.massOf(id) == null
                || !massPathsAgree(id, output) || !PartLedger.slotsOf(id).isEmpty()) {
            return Optional.empty();
        }
        return unallocated(base, output.mass(), RecipeGraph.edgesOf(id), candidate -> {
            Binding input = BindingSolver.resolve(candidate);
            return input.opaque() || !massPathsAgree(candidate, input) ? Double.NaN : input.mass();
        });
    }

    static Optional<Unallocated> unallocated(ResourceLocation base, double output,
            List<RecipeGraph.Edge> edges, ToDoubleFunction<ResourceLocation> mass) {
        if (edges.size() != 1 || !Double.isFinite(output) || output <= 0.0) {
            return Optional.empty();
        }
        RecipeGraph.Edge edge = edges.getFirst();
        if (edge.count() <= 0 || edge.selfReferential() || edge.slots().size() < 2) {
            return Optional.empty();
        }
        int bases = 0;
        double extra = 0.0;
        double retained = 0.0;
        for (RecipeGraph.Slot slot : edge.slots()) {
            if (slot.candidates().size() != 1) {
                return Optional.empty();
            }
            ResourceLocation candidate = slot.candidates().getFirst();
            double value = mass.applyAsDouble(candidate);
            if (!Double.isFinite(value) || value <= 0.0 || candidate.equals(edge.output())) {
                return Optional.empty();
            }
            if (candidate.equals(base)) {
                bases++;
                retained = value;
            } else {
                extra += value;
            }
        }
        return bases == edge.count() && Double.isFinite(extra) && extra > 0.0
                && Math.abs(output - retained) <= 0.005
                        ? Optional.of(new Unallocated(base, retained, extra / edge.count()))
                        : Optional.empty();
    }

    public static boolean unstable(ResourceLocation id) {
        return unstable.contains(id);
    }

    public static int unstableCount() {
        return unstable.size();
    }

    public static Report classify() {
        int conserved = 0;
        int loss = 0;
        int gain = 0;
        List<String> gains = new ArrayList<>();
        Set<ResourceLocation> flagged = new LinkedHashSet<>();
        List<String> samples = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<RecipeGraph.Edge>> entry : RecipeGraph.edges().entrySet()) {
            ResourceLocation output = entry.getKey();
            if (BindingSolver.ignored(output)) {
                continue;
            }
            Binding binding = BindingSolver.resolve(output);
            if (binding.opaque()) {
                continue;
            }

            double worst = 0.0;
            double band = conservedBand(output);
            for (Yield y : yields(output, binding)) {
                if (y.gain(band)) {
                    gain++;
                    if (gains.size() < 8) {
                        gains.add(output + " " + y.edge().type()
                                + " input=" + round2(y.maxInput())
                                + " output=" + round2(y.output()));
                    }
                    worst = Math.max(worst, y.minRatio() - 1.0);
                } else if (y.loss(band)) {
                    loss++;
                } else if (y.minRatio() >= 1.0 - band && y.maxRatio() <= 1.0 + band) {
                    conserved++;
                }
            }
            if (worst > tolerance(output)) {
                flagged.add(output);
                if (samples.size() < 6) {
                    samples.add(output.getPath() + " ±" + Math.round(worst * 100) + "%");
                }
            }
        }
        unstable = Set.copyOf(flagged);
        return new Report(conserved, loss, gain, flagged.size(), List.copyOf(samples), List.copyOf(gains));
    }

    public static double conservedBand(ResourceLocation id) {
        return threshold("mass_audit_conserved", id, DEFAULT_CONSERVED);
    }

    public static double tolerance(ResourceLocation id) {
        return threshold("mass_audit_tolerance", id, DEFAULT_TOLERANCE);
    }

    private static double threshold(String key, ResourceLocation id, double fallback) {
        ResourceLocation providerId = ResourceLocation.fromNamespaceAndPath("elesora", "values/" + key);
        if (NumberProviders.has(providerId)) {
            return fallback;
        }
        double value = NumberProviders.value(providerId, id, "mass_audit");
        return value > 0.0 ? value : fallback;
    }

    public static Set<ResourceLocation> flagged() {
        return Set.copyOf(new HashSet<>(unstable));
    }

    public record Conservation(int checked, int partViolations, int elementViolations,
            List<String> partSamples, List<String> elementSamples) {
    }

    public static Conservation conservation() {
        Map<ResourceLocation, List<ElementCount>> compositions = CompositionStore.all();
        int checked = 0;
        int partViolations = 0;
        int elementViolations = 0;
        List<String> partSamples = new ArrayList<>();
        List<String> elementSamples = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<ElementCount>> entry : compositions.entrySet()) {
            ResourceLocation id = entry.getKey();
            List<ElementCount> product = entry.getValue();
            if (product.isEmpty()) {
                continue;
            }
            checked++;
            Set<Integer> support = elementsOf(product);
            List<ResourceLocation> parts = PartLedger.partsOf(id);
            if (parts.size() >= 2) {
                Set<Integer> partSupport = new HashSet<>();
                boolean complete = true;
                for (ResourceLocation part : parts) {
                    List<ElementCount> partComposition = compositions.get(part);
                    if (partComposition == null || partComposition.isEmpty()) {
                        complete = false;
                        break;
                    }
                    partSupport.addAll(elementsOf(partComposition));
                }
                if (complete && !support.containsAll(partSupport)) {
                    partViolations++;
                    if (partSamples.size() < 8) {
                        partSamples.add(id.getPath() + " parts=" + parts.size()
                                + " extra=" + subtract(partSupport, support));
                    }
                }
            }
            List<RecipeGraph.Edge> edges = RecipeGraph.primaryEdges(id);
            if (edges.isEmpty()) {
                edges = RecipeGraph.edgesOf(id);
            }
            Set<Integer> unionSupport = inputSupport(id);
            if (!unionSupport.isEmpty()) {
                Set<Integer> missing = subtract(support, unionSupport);
                if (!missing.isEmpty()) {
                    elementViolations++;
                    if (elementSamples.size() < 8) {
                        elementSamples.add(id.getPath() + " missing=" + missing);
                    }
                }
            }
            boolean flaggedElement = false;
            for (RecipeGraph.Edge edge : edges) {
                if (edge.selfReferential()) {
                    continue;
                }
                double inputMass = 0.0;
                boolean complete = true;
                for (RecipeGraph.Slot slot : edge.slots()) {
                    int seen = 0;
                    double slotMass = 0.0;
                    for (ResourceLocation candidate : slot.candidates()) {
                        List<ElementCount> candidateComposition = compositions.get(candidate);
                        if (candidateComposition == null || candidateComposition.isEmpty()) {
                            continue;
                        }
                        slotMass += itemMass(candidate, candidateComposition);
                        seen++;
                    }
                    if (seen == 0) {
                        complete = false;
                        break;
                    }
                    inputMass += slotMass / seen;
                }
                if (!complete) {
                    continue;
                }
                int produced = Math.max(1, edge.count());
                double productMass = itemMass(id, product) * produced;
                if (inputMass > 0.0 && productMass > inputMass * (1.0 + tolerance(id))) {
                    elementViolations++;
                    flaggedElement = true;
                    if (elementSamples.size() < 8) {
                        elementSamples.add(id.getPath() + " mass=" + round2(productMass)
                                + " inputs=" + round2(inputMass) + " produced=" + produced);
                    }
                }
                if (flaggedElement) {
                    break;
                }
            }
        }
        return new Conservation(checked, partViolations, elementViolations,
                List.copyOf(partSamples), List.copyOf(elementSamples));
    }

    private static double itemMass(ResourceLocation id, List<ElementCount> composition) {
        try {
            return BindingSolver.resolve(id).mass();
        } catch (RuntimeException | LinkageError error) {
            ElementTable table = ElementTableHolder.get();
            return table == null ? 0.0 : CompositionSolver.molarMass(table, composition);
        }
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static Set<Integer> elementsOf(List<ElementCount> composition) {
        Set<Integer> elements = new HashSet<>();
        for (ElementCount count : composition) {
            elements.add(count.elementIndex());
        }
        return elements;
    }

    private static Set<Integer> subtract(Set<Integer> left, Set<Integer> right) {
        Set<Integer> extra = new LinkedHashSet<>(left);
        extra.removeAll(right);
        return extra;
    }

    public static Path write(Path root) {
        if (unstable.isEmpty() || root == null) {
            return null;
        }
        try {
            Path dir = root.resolve("elesora");
            Files.createDirectories(dir);
            Path file = dir.resolve("non_synthesis.json");
            JsonObject json = new JsonObject();
            JsonArray array = new JsonArray();
            unstable.stream().map(ResourceLocation::toString).sorted().forEach(array::add);
            json.add("non_synthesis", array);
            Files.writeString(file, new GsonBuilder()
                    .setPrettyPrinting().create().toJson(json));
            return file;
        } catch (IOException error) {
            return null;
        }
    }

    public static Path writeConservation(Path root, Conservation report) {
        if (root == null || report == null
                || (report.partViolations() == 0 && report.elementViolations() == 0)) {
            return null;
        }
        try {
            Path dir = root.resolve("elesora");
            Files.createDirectories(dir);
            JsonObject json = new JsonObject();
            json.addProperty("checked", report.checked());
            json.addProperty("part_violations", report.partViolations());
            json.addProperty("element_violations", report.elementViolations());
            JsonArray parts = new JsonArray();
            report.partSamples().forEach(parts::add);
            json.add("parts", parts);
            JsonArray elements = new JsonArray();
            report.elementSamples().forEach(elements::add);
            json.add("elements", elements);
            Path file = dir.resolve("mass_conservation.json");
            Files.writeString(file, new GsonBuilder()
                    .setPrettyPrinting().create().toJson(json));
            return file;
        } catch (IOException error) {
            return null;
        }
    }

    public record Report(int conserved, int loss, int gain, int unstable,
            List<String> samples, List<String> gains) {
    }
}

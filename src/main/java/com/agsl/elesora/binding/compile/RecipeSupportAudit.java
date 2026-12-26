package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.ReactionHolder;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import com.agsl.elesora.substance.element.ElementTableHolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;

public final class RecipeSupportAudit {
    private RecipeSupportAudit() {}

    public enum Status { GUARANTEED, UNION_ONLY, UNSUPPORTED, UNKNOWN }

    public record Result(Status status, Set<ElementVariantKey> missingGuaranteed, Set<ElementVariantKey> missingUnion,
                         Set<ResourceLocation> unresolved, boolean exactRetention) {}

    static Result inspect(RecipeGraph.Edge edge, List<ElementCount> output,
            Function<ResourceLocation, List<ElementCount>> source) {
        var wanted = support(output);
        var guaranteed = new TreeSet<ElementVariantKey>();
        var union = new TreeSet<ElementVariantKey>();
        var unresolved = new TreeSet<ResourceLocation>();
        boolean exact = !wanted.isEmpty() && edge.count() == 1 && edge.slots().size() == 1;
        for (var slot : edge.slots()) {
            Set<ElementVariantKey> intersection = null;
            for (var candidate : slot.candidates()) {
                var values = source.apply(candidate);
                if (values == null || values.isEmpty()) {
                    unresolved.add(candidate);
                    exact = false;
                    values = List.of();
                }
                var available = support(values);
                union.addAll(available);
                if (intersection == null) {
                    intersection = available;
                } else {
                    intersection.retainAll(available);
                }
                exact &= MineralLineage.contains(values, output);
            }
            if (intersection != null) {
                guaranteed.addAll(intersection);
            } else {
                unresolved.add(edge.output());
                exact = false;
            }
        }
        var missingGuaranteed = new TreeSet<>(wanted);
        missingGuaranteed.removeAll(guaranteed);
        var missingUnion = new TreeSet<>(wanted);
        missingUnion.removeAll(union);
        Status status = wanted.isEmpty() || !unresolved.isEmpty() || edge.slots().isEmpty() ? Status.UNKNOWN
                : missingGuaranteed.isEmpty() ? Status.GUARANTEED
                : missingUnion.isEmpty() ? Status.UNION_ONLY : Status.UNSUPPORTED;
        return new Result(status, Collections.unmodifiableSet(missingGuaranteed), Collections.unmodifiableSet(missingUnion),
                Collections.unmodifiableSet(unresolved), exact);
    }

    private static TreeSet<ElementVariantKey> support(List<ElementCount> values) {
        var result = new TreeSet<ElementVariantKey>();
        values.forEach(count -> result.add(ElementVariantKey.of(count)));
        return result;
    }

    public static Path write(Path root) {
        var file = root.resolve("elesora/bind_recipe_support.tsv");
        var rows = new ArrayList<String>();
        rows.add("edge_key\toutput\ttype\tcount\tcandidates\tstatus\tmissing_guaranteed\tmissing_union\tunresolved\texact_retention\texternal_reaction\trefining\tobserved_niches\tniches_met");
        var tally = new EnumMap<Status, Integer>(Status.class);
        var fuel = AbstractFurnaceBlockEntity.getFuel();
        var table = ElementTableHolder.get();
        for (var entry : new TreeMap<>(RecipeGraph.edges()).entrySet()) {
            if (BindingSolver.ignored(entry.getKey())) {
                continue;
            }
            var output = CompositionStore.get(entry.getKey());
            int index = 0;
            for (var edge : entry.getValue()) {
                int ordinal = index++;
                if (edge.selfReferential()) {
                    continue;
                }
                var result = inspect(edge, output, CompositionStore::get);
                String candidates = String.join(";", edge.slots().stream().map(slot -> String.join("|",
                        slot.candidates().stream().map(ResourceLocation::toString).toList())).toList());
                tally.merge(result.status(), 1, Integer::sum);
                boolean refining = MineralLineage.refiningEdge(edge);
                var niches = refining ? MineralLineage.observedNiches(entry.getKey(), fuel) : List.<com.agsl.elesora.binding.NicheSpec>of();
                rows.add(String.join("\t", entry.getKey() + "#" + ordinal, entry.getKey().toString(), edge.type(),
                        Integer.toString(edge.count()), candidates, result.status().name(), keys(result.missingGuaranteed()),
                        keys(result.missingUnion()), String.join("|", result.unresolved().stream().map(ResourceLocation::toString).toList()),
                        Boolean.toString(result.exactRetention()), Boolean.toString(ReactionHolder.byProduct(entry.getKey()) != null
                                && !ReactionHolder.byProduct(entry.getKey()).add().isEmpty()), Boolean.toString(refining), String.join("|", niches.stream().map(com.agsl.elesora.binding.NicheSpec::id).toList()),
                        Boolean.toString(niches.isEmpty() || table != null && MineralLineage.acceptsNiches(table, output, niches))));
            }
        }
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, rows);
            var dynamicRows = new ArrayList<String>();
            dynamicRows.add("recipe\tserializer\tadvertised_item\tstatus");
            for (var recipe : RecipeGraph.dynamicRecipes()) {
                dynamicRows.add(String.join("\t", recipe.id().toString(), recipe.serializer() == null ? "" : recipe.serializer().toString(),
                        recipe.advertised() == null ? "" : recipe.advertised().toString(), "RUNTIME_OUTPUT_UNVERIFIED"));
            }
            Files.write(file.resolveSibling("bind_dynamic_recipes.tsv"), dynamicRows);
            Elesora.LOGGER.info("binding per-recipe variant support: {} file={}", tally, file);
        } catch (IOException error) {
            Elesora.LOGGER.warn("Could not write recipe support audit {}", file, error);
            return null;
        }
        return file;
    }

    private static String keys(Set<ElementVariantKey> keys) {
        return String.join("|", keys.stream().map(key -> key.elementIndex() + ":" + key.variantId()).toList());
    }
}

package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.binding.compile.BindingCompile;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.SolubleExtraction;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public record ContainerContentSpec(ResourceLocation id, Map<String, Double> profile, Phase phase, ResourceLocation sourceItem, Packing packing,
                                   ResourceLocation speciesReference, List<ResourceLocation> phaseMembers,
                                   ResourceLocation bodySpecies, StructureKind contentStructure, ResourceLocation extractionProduct, ResourceLocation solventReference, boolean uncharacterized) {
    public ContainerContentSpec {
        phaseMembers = List.copyOf(phaseMembers);
        if (uncharacterized && (!profile.isEmpty() || sourceItem!=null || packing!=null || speciesReference!=null
                || !phaseMembers.isEmpty() || bodySpecies!=null || extractionProduct!=null || solventReference!=null)) {
            throw new IllegalArgumentException("uncharacterized content cannot declare a chemical source");
        }
        if (speciesReference != null && (sourceItem != null || !profile.isEmpty() || id.equals(speciesReference))) {
            throw new IllegalArgumentException("invalid shared species reference");
        }
        if (bodySpecies != null && (sourceItem != null || speciesReference != null || !profile.isEmpty())) {
            throw new IllegalArgumentException("body species must be the content source");
        }
        if (extractionProduct != null && (packing == null || profile.isEmpty() || phase == null
                || sourceItem != null || speciesReference != null || bodySpecies != null)) {
            throw new IllegalArgumentException("extraction requires independent carrier and content profile");
        }
        if (solventReference != null && (extractionProduct == null || id.equals(solventReference))) {
            throw new IllegalArgumentException("solvent requires an extraction product");
        }
        if (!phaseMembers.isEmpty() && phase == null) {
            throw new IllegalArgumentException("phase members require a declared phase");
        }
    }

    public ContainerContentSpec(ResourceLocation id, Map<String, Double> profile, Phase phase, ResourceLocation sourceItem, Packing packing) {
        this(id, profile, phase, sourceItem, packing, null, List.of(), null, null, null, null, false);
    }
    public ContainerContentSpec(ResourceLocation id, Map<String, Double> profile, Phase phase) {
        this(id, profile, phase, null, null);
    }
    public ContainerContentSpec(ResourceLocation id, Map<String, Double> profile, Phase phase, ResourceLocation sourceItem) {
        this(id, profile, phase, sourceItem, null);
    }

    public record Packing(ResourceLocation carrier, ResourceLocation packed, int units) {
        public Packing {
            if (carrier.equals(packed) || units < 2) {
                throw new IllegalArgumentException("invalid content packing");
            }
        }
    }

    public static final ResourceLocation DEFAULT = ResourceLocation.parse("elesora:content/default");

    public static DataResult<ContainerContentSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            Map<String, Double> profile = new LinkedHashMap<>();
            if (object.has("profile") && object.get("profile").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry
                        : object.getAsJsonObject("profile").entrySet()) {
                    profile.put(entry.getKey(), entry.getValue().getAsDouble());
                }
            }
            Phase phase = object.has("phase")
                    ? Phase.valueOf(object.get("phase").getAsString().toUpperCase(Locale.ROOT))
                    : null;
            ResourceLocation source = object.has("source_item") ? ResourceLocation.parse(object.get("source_item").getAsString()) : null;
            Packing packing = null;
            if (object.has("packing")) {
                var value = object.getAsJsonObject("packing");
                packing = new Packing(ResourceLocation.parse(value.get("carrier").getAsString()),
                        ResourceLocation.parse(value.get("packed").getAsString()), value.get("units").getAsInt());
            }
            ResourceLocation reference = object.has("species_reference") ? ResourceLocation.parse(object.get("species_reference").getAsString()) : null;
            var members = new ArrayList<ResourceLocation>();
            if (object.has("phase_members")) {
                for (var member : object.getAsJsonArray("phase_members")) {
                    members.add(ResourceLocation.parse(member.getAsString()));
                }
            }
            ResourceLocation bodySpecies = object.has("body_species") ? ResourceLocation.parse(object.get("body_species").getAsString()) : null;
            StructureKind structure = object.has("structure") ? StructureKind.valueOf(object.get("structure").getAsString().toUpperCase(Locale.ROOT)) : null;
            ResourceLocation extraction = object.has("extraction_product") ? ResourceLocation.parse(object.get("extraction_product").getAsString()) : null;
            ResourceLocation solvent = object.has("solvent_reference") ? ResourceLocation.parse(object.get("solvent_reference").getAsString()) : null;
            return DataResult.success(new ContainerContentSpec(id, Map.copyOf(profile), phase, source, packing, reference, members, bodySpecies, structure, extraction, solvent,
                    object.has("uncharacterized") && object.get("uncharacterized").getAsBoolean()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad container content: " + error.getMessage());
        }
    }

    private static ContainerContentSpec explicit(String content) {
        var id = ResourceLocation.tryParse("elesora:content/" + content);
        return id == null ? null : Holder.get(id);
    }

    public static boolean uncharacterized(ContainerView.Content content) {
        if (content==null || !content.present()) return false;
        var spec=explicit(content.content());
        return spec!=null && spec.uncharacterized();
    }

    public static Optional<List<ElementCount>> resolve(ElementTable table, ResourceLocation target,
                                                        ContainerView.Content content,
                                                        Function<ResourceLocation, List<ElementCount>> source) {
        var spec = explicit(content.content());
        if (spec!=null && spec.uncharacterized()) return Optional.empty();
        Optional<List<ElementCount>> base;
        if (spec != null && spec.sourceItem() != null) {
            var counts = source.apply(spec.sourceItem());
            base = counts == null || counts.isEmpty() ? Optional.empty() : Optional.of(List.copyOf(counts));
        } else if (spec != null) {
            base = composition(table, content.content());
        } else if (FoodSystem.content(target) != null) {
            base = FoodSystem.recipeContent(target, content.shellId(), RecipeGraph.edgesOf(target), source);
        } else {
            base = composition(table, content.content());
        }
        if (base.isEmpty() || base.get().isEmpty()) {
            return Optional.empty();
        }
        var counts = new ArrayList<>(base.get());
        for (var additive : content.additives()) {
            if (target.equals(additive) || content.shellId().equals(additive)) {
                return Optional.empty();
            }
            var added = source.apply(additive);
            if (content.contentOnlyAdditives().contains(additive)) {
                var ingredientView = ContainerView.of(additive);
                if (!ingredientView.present() || ingredientView.shellId() == null) {
                    return Optional.empty();
                }
                var ingredientSpec = explicit(ingredientView.content());
                if (ingredientSpec != null && ingredientView.additives().isEmpty()) {
                    added = composition(table, ingredientSpec, new HashSet<>()).orElse(List.of());
                } else {
                    var ingredientShell = source.apply(ingredientView.shellId());
                    if (added == null || added.isEmpty() || ingredientShell == null || ingredientShell.isEmpty()) {
                        return Optional.empty();
                    }
                    added = subtract(added, scale(ingredientShell, ingredientView.portions())).orElse(List.of());
                }
            }
            if (added == null || added.isEmpty()) {
                return Optional.empty();
            }
            counts.addAll(added);
        }
        return Optional.of(new SpeciesIdentity(counts, Optional.empty()).counts());
    }

    public static List<ElementCount> combine(List<ElementCount> first, List<ElementCount> second) {
        var atoms = new ArrayList<>(first);
        atoms.addAll(second);
        return new SpeciesIdentity(atoms, Optional.empty()).counts();
    }

    public static List<ElementCount> scale(List<ElementCount> counts, int portions) {
        if (portions < 1 || portions > 64) {
            throw new IllegalArgumentException("invalid content portions");
        }
        return counts.stream().map(atom -> new ElementCount(atom.elementIndex(), atom.variantId(),
                Math.multiplyExact(atom.count(), portions))).toList();
    }

    public static List<ElementCount> combinePortioned(List<ElementCount> shell, List<ElementCount> content, int portions) {
        return combine(scale(shell, portions), content);
    }

    public static Optional<List<ElementCount>> subtract(List<ElementCount> combined, List<ElementCount> part) {
        var counts = new TreeMap<ElementVariantKey, Integer>();
        combined.forEach(atom -> counts.merge(ElementVariantKey.of(atom), atom.count(), Math::addExact));
        for (var atom : part) {
            var key = ElementVariantKey.of(atom);
            int left = counts.getOrDefault(key, 0) - atom.count();
            if (left < 0) {
                return Optional.empty();
            }
            if (left == 0) {
                counts.remove(key);
            } else {
                counts.put(key, left);
            }
        }
        return counts.isEmpty() ? Optional.empty() : Optional.of(counts.entrySet().stream()
                .map(entry -> entry.getKey().withCount(entry.getValue())).toList());
    }

    public static Packing packingOf(ResourceLocation item) {
        return Holder.specs.values().stream().map(ContainerContentSpec::packing).filter(Objects::nonNull)
                .filter(packing -> item.equals(packing.carrier()) || item.equals(packing.packed()))
                .findFirst().orElse(null);
    }

    public static ResourceLocation sourceItem(ContainerView.Content content) {
        var spec = content.present() ? explicit(content.content()) : null;
        return spec == null ? null : spec.sourceItem();
    }

    public static int freezeExplicit(ElementTable table) {
        if (!BindingCompile.active()) {
            throw new IllegalStateException("Outside binding compilation");
        }
        int changed = 0;
        for (var id : CompositionStore.allIdentities().keySet()) {
            var content = ContainerView.of(id);
            if (!content.present() || content.shellId() == null || id.equals(content.shellId())) {
                continue;
            }
            var source = sourceItem(content);
            var spec = explicit(content.content());
            if (spec == null && FoodSystem.content(id) == null) {
                continue;
            }
            var shell = CompositionStore.get(content.shellId());
            var resolved = resolve(table, id, content, CompositionStore::get);
            if (shell.isEmpty() || resolved.isEmpty() || resolved.get().isEmpty() || id.equals(source)) {
                continue;
            }
            var combined = combinePortioned(shell, resolved.get(), content.portions());
            if (!CompositionStore.get(id).equals(combined)) {
                CompositionSolver.force(id, combined);
                CompositionStore.put(id, combined);
                changed++;
            }
            if (content.portions() > 1) {
                PartLedger.remove(id);
            } else if (source != null || !content.additives().isEmpty()) {
                var parts = new ArrayList<ResourceLocation>();
                parts.add(content.shellId());
                if (source != null) {
                    parts.add(source);
                }
                content.additives().stream().filter(additive -> !content.contentOnlyAdditives().contains(additive))
                        .forEach(parts::add);
                PartLedger.put(id, parts);
            }
            if (spec != null && spec.packing() != null && id.equals(spec.packing().carrier())) {
                var packing = spec.packing();
                var packed = packing.packed();
                if (!CompositionStore.get(packed).equals(resolved.get())) {
                    CompositionSolver.force(packed, resolved.get());
                    CompositionStore.put(packed, resolved.get());
                    changed++;
                }
                PartLedger.remove(id);
                PartLedger.remove(packed);
                if (SourceHolder.has(id)) {
                    var roots = new TreeMap<>(RootHolder.all());
                    roots.put(id, id);
                    roots.put(packed, id);
                    RootHolder.set(roots);
                }
            }
        }
        return changed;
    }

    public static Optional<BindingIdentity> frozenIdentity(ResourceLocation target, ContainerView.Content content,
                                                             BindingView view) {
        if (!content.present() || content.shellId() == null || uncharacterized(content)) {
            return Optional.empty();
        }
        var spec = explicit(content.content());
        var shell = view.identity(content.shellId()).orElse(List.of());
        var total = view.identity(target).orElse(List.of());
        if (shell.isEmpty() || total.isEmpty()) {
            return Optional.empty();
        }
        Optional<BindingIdentity> candidate;
        if (spec != null && spec.sourceItem() != null && content.additives().isEmpty()) {
            candidate = view.bindingIdentity(spec.sourceItem());
        } else if (spec != null) {
            candidate = subtract(total, scale(shell, content.portions())).map(counts -> new BindingIdentity(new SpeciesIdentity(counts, Optional.empty())));
        } else if (FoodSystem.content(target) != null) {
            candidate = FoodSystem.recipeContent(target, content.shellId(), RecipeGraph.edgesOf(target),
                    id -> view.identity(id).orElse(List.of()))
                    .map(counts -> new BindingIdentity(new SpeciesIdentity(counts, Optional.empty())));
        } else {
            return Optional.empty();
        }
        return candidate.filter(identity -> combinePortioned(shell, identity.species().counts(), content.portions()).equals(total));
    }

    public static Optional<BindingIdentity> frozenBaseIdentity(ResourceLocation target, ContainerView.Content content,
                                                                 BindingView view) {
        var aggregate = frozenIdentity(target, content, view);
        if (aggregate.isEmpty() || content.additives().isEmpty()) {
            return aggregate;
        }
        var remaining = aggregate.orElseThrow().species().counts();
        for (var additive : content.additives()) {
            var identity = content.contentOnlyAdditives().contains(additive)
                    ? frozenIdentity(additive, ContainerView.of(additive), view) : view.bindingIdentity(additive);
            if (identity.isEmpty()) {
                return Optional.empty();
            }
            remaining = subtract(remaining, identity.get().species().counts()).orElse(List.of());
            if (remaining.isEmpty()) {
                return Optional.empty();
            }
        }
        var spec = explicit(content.content());
        if (spec != null && spec.bodySpecies() != null) {
            var counts = remaining;
            return bodyIdentity(ElementTableHolder.get(), spec).filter(value -> value.species().counts().equals(counts));
        }
        if (spec != null && spec.sourceItem() != null) {
            var counts = remaining;
            return view.bindingIdentity(spec.sourceItem()).filter(value -> value.species().counts().equals(counts));
        }
        return Optional.of(new BindingIdentity(new SpeciesIdentity(remaining, Optional.empty())));
    }

    public static SolubleExtraction.Solution frozenSolution(ResourceLocation target, ContainerView.Content content,
                                                           BindingView view) {
        var spec = explicit(content.content());
        if (spec == null || !content.additives().isEmpty()) {
            return null;
        }
        var solution = SolubleExtraction.solution(spec.id());
        var aggregate = frozenIdentity(target, content, view);
        return solution != null && aggregate.isPresent() && aggregate.get().species().counts().equals(solution.aggregate())
                ? solution : null;
    }

    public static Optional<List<ElementCount>> declaredComposition(ElementTable table, ResourceLocation id) {
        return composition(table, Holder.get(id), new HashSet<>());
    }

    public static Phase phaseOfContent(ContainerView.Content content) {
        var spec = explicit(content.content());
        return spec == null ? null : spec.phase();
    }

    public static StructureKind structureOfContent(ContainerView.Content content) {
        var spec = explicit(content.content());
        return spec == null ? null : spec.contentStructure();
    }

    private static Optional<BindingIdentity> bodyIdentity(ElementTable table, ContainerContentSpec spec) {
        if (table == null || spec.bodySpecies() == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(spec.bodySpecies())) {
            return Optional.empty();
        }
        var type = BuiltInRegistries.ENTITY_TYPE.get(spec.bodySpecies());
        double bulk = (double) type.getWidth() * type.getWidth() * type.getHeight();
        var bio = Biomass.of(table, spec.id(), Set.of(), type.getCategory().getName(), null, bulk, BiologyRulesHolder.get());
        if (!bio.resolved()) {
            return Optional.empty();
        }
        var traits = new TreeMap<ResourceLocation, TraitValue>();
        traits.put(ResourceLocation.parse("elesora:biological_species"), new TraitValue.Symbol(spec.bodySpecies()));
        traits.put(ResourceLocation.parse("elesora:biological_organ"), new TraitValue.Symbol(bio.organ()));
        if (bio.environment() != null) {
            traits.put(ResourceLocation.parse("elesora:biological_environment"), new TraitValue.Symbol(bio.environment()));
        }
        traits.put(ResourceLocation.parse("elesora:processing_state"), new TraitValue.Symbol(ResourceLocation.parse("elesora:living")));
        return Optional.of(new BindingIdentity(new SpeciesIdentity(bio.counts(), Optional.empty()), new TraitSet(traits)));
    }

    public static Optional<List<ElementCount>> composition(ElementTable table, String content) {
        ContainerContentSpec spec = null;
        try {
            spec = Holder.get(ResourceLocation.parse("elesora:content/" + content));
        } catch (RuntimeException ignored) {
            spec = null;
        }
        if (spec == null) {
            spec = Holder.get(DEFAULT);
        }
        if (spec == null) {
            Holder.missing(content);
            return Optional.empty();
        }
        return composition(table, spec, new HashSet<>());
    }

    private static Optional<List<ElementCount>> composition(ElementTable table, ContainerContentSpec spec,
                                                            Set<ResourceLocation> visited) {
        if (spec == null || spec.uncharacterized() || !visited.add(spec.id())) {
            return Optional.empty();
        }
        if (spec.speciesReference() != null) {
            return composition(table, Holder.get(spec.speciesReference()), visited);
        }
        if (spec.bodySpecies() != null) {
            return bodyIdentity(table, spec).map(identity -> identity.species().counts());
        }
        if (spec.sourceItem() != null) {
            return CompositionStore.identityOf(spec.sourceItem()).map(identity -> identity.species().counts());
        }
        var constrained = SolubleExtraction.content(spec.id());
        return constrained.isEmpty() ? CompositionSolver.solve(table, spec.id().toString(), spec.profile(), spec.phase())
                : Optional.of(constrained);
    }

    public static int freezePhaseMembers(ElementTable table) {
        if (!BindingCompile.active()) {
            throw new IllegalStateException("Outside binding compilation");
        }
        int changed = 0;
        for (var spec : Holder.specs.values()) {
            if (spec.phaseMembers().isEmpty()) {
                continue;
            }
            var counts = composition(table, spec, new HashSet<>());
            if (counts.isEmpty()) {
                continue;
            }
            for (var member : spec.phaseMembers()) {
                if (!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(member)
                        || BindingSolver.ignored(member)) {
                    continue;
                }
                if (!CompositionStore.get(member).equals(counts.get())) {
                    changed++;
                }
                CompositionSolver.force(member, counts.get());
                CompositionStore.put(member, counts.get());
                PartLedger.remove(member);
            }
        }
        return changed;
    }

    public static Phase declaredMemberPhase(ElementTable table, ResourceLocation member, List<ElementCount> counts) {
        for (var spec : Holder.specs.values()) {
            if (spec.phaseMembers().contains(member)
                    && composition(table, spec, new HashSet<>()).filter(counts::equals).isPresent()) {
                if (spec.phase() == Phase.SOLID) {
                    double melting = CompositionSolver.meltingPoint(table, counts);
                    if (Double.isFinite(melting) && melting > 0.0
                            && CompositionSolver.phaseAt(table, counts, melting * 0.5) == Phase.SOLID) {
                        return Phase.SOLID;
                    }
                }
            }
        }
        return null;
    }

    public static final class Holder {
        private static final Set<String> missing = ConcurrentHashMap.newKeySet();
        private static volatile Map<ResourceLocation, ContainerContentSpec> specs = Map.of();

        private Holder() {
        }

        public static void set(List<ContainerContentSpec> value) {
            Map<ResourceLocation, ContainerContentSpec> map = new LinkedHashMap<>();
            if (value != null) {
                for (ContainerContentSpec spec : value) {
                    map.put(spec.id(), spec);
                }
            }
            specs = Collections.unmodifiableMap(new TreeMap<>(map));
            SolubleExtraction.clear();
        }

        public static ContainerContentSpec get(ResourceLocation id) {
            return specs.get(id);
        }

        public static List<ContainerContentSpec> all() {
            return List.copyOf(specs.values());
        }

        public static int size() {
            return specs.size();
        }

        static void missing(String content) {
            missing.add(content);
        }

        public static Set<String> missingNames() {
            return Set.copyOf(missing);
        }
    }
}

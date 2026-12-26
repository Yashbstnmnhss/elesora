package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Config;
import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.container.HeatSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

public final class BindingSolver {
    private static final TagKey<Item> IGNORED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("elesora", "binding_ignored"));
    private static final Map<String, Integer> SOURCES = new ConcurrentHashMap<>();
    private static final Map<String, Function<ResourceLocation, Optional<Binding>>> STAGES = Map.of(
            "direct", BindingSolver::directStage,
            "tag", BindingSolver::tagStage,
            "bundle", BindingSolver::bundleStage,
            "root", BindingSolver::rootStage,
            "feature", BindingSolver::featureStage,
            "property", BindingSolver::propertyStage,
            "entity", BindingSolver::entityStage,
            "world", BindingSolver::worldStage);

    private BindingSolver() {
    }

    public static Binding resolve(ResourceLocation target) {
        if (ignoredByTag(target)) {
            count("ignored");
            return opaque(target);
        }
        Optional<Binding> container = containerStage(target);
        if (container.isPresent()) {
            count("container");
            return container.get();
        }
        if (ignored(target)) {
            count("ignored");
            return opaque(target);
        }
        for (String stage : SolverStages.order()) {
            Function<ResourceLocation, Optional<Binding>> resolver = STAGES.get(stage);
            if (resolver == null) {
                continue;
            }
            Optional<Binding> binding = resolver.apply(target);
            if (binding.isPresent()) {
                count(stage);
                return binding.get();
            }
        }
        count("none");
        return opaque(target);
    }

    private static Binding opaque(ResourceLocation target) {
        return new Binding(target, target.toString(), Bundle.EMPTY, "", 0.0, 0.0, true,
                List.of(), null, 0.0, 0.0);
    }

    private static Optional<Binding> directStage(ResourceLocation target) {
        ItemBindingSpec direct = BindingRulesHolder.get().items().get(target);
        if (direct != null) {
            String family = direct.family().isBlank() ? target.toString() : direct.family();
            return Optional.of(compose(target, family, direct.profile(), List.of(), observedPhase(target)));
        }
        Biomass.Composition generated = Biomass.generated(target);
        if (generated != null && generated.resolved()) {
            return Optional.of(compose(target, target.toString(), Map.of(),
                    List.of("elesora:biomass"), observedPhase(target), generated.counts()));
        }
        return Optional.empty();
    }

    private static Optional<Binding> tagStage(ResourceLocation target) {
        String family = projectionFamily(target);
        if (family == null) {
            return Optional.empty();
        }
        return Optional.of(compose(target, family, mergeTargets(targetsOf(target), profileOf(family)),
                List.of(family), observedPhase(target)));
    }

    private static Optional<Binding> bundleStage(ResourceLocation target) {
        Bundle bundle = BundleHolder.bundleOf(target);
        if (bundle == null || bundle.fractions().isEmpty()) {
            return Optional.empty();
        }
        Phase phase = observedPhase(target);
        String family = bundle.single() ? bundle.dominant() : target.toString();
        Map<String, Double> targets = phase == Phase.SOLID ? targetsOf(target) : Map.of();
        return Optional.of(compose(target, family, targets, List.of(), phase));
    }

    private static Optional<Binding> rootStage(ResourceLocation target) {
        ResourceLocation root = FamilyGraphHolder.rootOf(target);
        if (root == null) {
            return Optional.empty();
        }
        String fromRoot = projectionFamily(root);
        String family = fromRoot == null ? root.toString() : fromRoot;
        Map<String, Double> targets = mergeTargets(targetsOf(target), profileOf(family));
        return Optional.of(compose(target, family, targets,
                fromRoot == null ? List.of() : List.of(fromRoot), observedPhase(target)));
    }

    private static Optional<Binding> featureStage(ResourceLocation target) {
        Map<String, Double> features = targetsOf(target);
        if (features.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(compose(target, target.toString(), features,
                List.of("elesora:features"), observedPhase(target)));
    }

    private static Optional<Binding> propertyStage(ResourceLocation target) {
        Map<String, Double> profile = propertyProfile(target);
        if (profile == null) {
            return Optional.empty();
        }
        return Optional.of(compose(target, target.toString(), profile,
                List.of("elesora:block_property"), observedPhase(target)));
    }

    private static Optional<Binding> entityStage(ResourceLocation target) {
        if (!LootSourceHolder.isEntityDrop(target)) {
            return Optional.empty();
        }
        return Optional.of(lootBinding(target, "elesora:entity_drop"));
    }

    private static Optional<Binding> worldStage(ResourceLocation target) {
        if (!worldSource(target)) {
            return Optional.empty();
        }
        return Optional.of(lootBinding(target, "elesora:world_loot"));
    }

    static boolean worldSource(ResourceLocation target) {
        return LootSourceHolder.isWorldObtainable(target) || SourceHolder.has(target);
    }

    static Binding lootBinding(ResourceLocation target, String source) {
        List<ElementCount> derived = DropBiologySource.composition(target);
        if (derived == null) {
            return compose(target, target.toString(), ProfileHolder.profileOf(target.toString()),
                    List.of(source), observedPhase(target));
        }
        return compose(target, target.toString(), Map.of(), List.of(source),
                observedPhase(target), derived);
    }

    private static Optional<Binding> containerStage(ResourceLocation target) {
        ContainerView.Content content;
        try {
            content = ContainerView.of(target);
        } catch (RuntimeException | LinkageError error) {
            return Optional.empty();
        }
        if (!content.present() || content.shellId() == null || content.shellId().equals(target)) {
            return Optional.empty();
        }
        if (ContainerContentSpec.uncharacterized(content)) return Optional.of(opaque(target));
        Binding shell = resolve(content.shellId());
        List<ElementCount> base = CompositionStore.get(content.shellId());
        if (base.isEmpty()) {
            base = CompositionSolver.forced(content.shellId());
        }
        if (base == null || base.isEmpty()) {
            return Optional.empty();
        }
        ElementTable table = ElementTableHolder.get();
        List<ElementCount> contentBase = ContainerContentSpec.resolve(table, target, content, id -> {
            var counts = CompositionStore.get(id);
            return counts.isEmpty() ? CompositionSolver.forced(id) : counts;
        }).orElse(List.of());
        var stored = CompositionStore.get(target);
        if (contentBase.isEmpty() && (BindingCompile.active() || stored.isEmpty())) {
            return Optional.empty();
        }
        List<ElementCount> merged = !BindingCompile.active() && !stored.isEmpty() ? stored : ContainerContentSpec.combinePortioned(base, contentBase, content.portions());
        double contentMass = CompositionSolver.molarMass(table, contentBase) / content.portions();
        if (BindingCompile.active()) {
            CompositionStore.put(target, merged);
        }
        return Optional.of(Binding.of(target, target.toString(), Bundle.EMPTY,
                CompositionSolver.formula(table, merged),
                MassAudit.resolveMass(target, shell.mass() + contentMass),
                List.of("elesora:container"), shell.phase(), shell.melting(), shell.boiling()));
    }


    private static List<ElementCount> normalizeParts(List<ElementCount> counts, int budget) {
        Map<ElementVariantKey, Integer> map = new TreeMap<>();
        for (ElementCount count : counts) {
            map.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
        }
        List<ElementCount> reducedCounts = Conservation.reduceVariants(map);
        map.clear();
        for (ElementCount count : reducedCounts) {
            map.put(ElementVariantKey.of(count), count.count());
        }
        int total = 0;
        for (int value : map.values()) {
            total += value;
        }
        while (total > budget) {
            boolean reduced = false;
            for (Map.Entry<ElementVariantKey, Integer> entry : map.entrySet()) {
                if (total <= budget) {
                    break;
                }
                if (entry.getValue() > 1) {
                    entry.setValue(entry.getValue() - 1);
                    total--;
                    reduced = true;
                }
            }
            if (!reduced) {
                break;
            }
        }
        List<ElementCount> result = new ArrayList<>();
        for (Map.Entry<ElementVariantKey, Integer> entry : map.entrySet()) {
            result.add(entry.getKey().withCount(entry.getValue()));
        }
        return List.copyOf(result);
    }


    public static List<ElementCount> merge(List<ElementCount> left, List<ElementCount> right) {
        if (right.isEmpty()) {
            return left;
        }
        Map<ElementVariantKey, Integer> counts = new TreeMap<>();
        for (ElementCount count : left) {
            counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
        }
        for (ElementCount count : right) {
            counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
        }
        List<ElementCount> merged = new ArrayList<>();
        counts.forEach((element, count) -> merged.add(element.withCount(count)));
        return List.copyOf(merged);
    }

    public static String substanceFormula(String substance) {
        ElementTable table = ElementTableHolder.get();
        return CompositionSolver.solve(table, substance, profileOf(substance))
                .map(composition -> CompositionSolver.formula(table, composition))
                .orElse(substance);
    }

    private static Optional<List<ElementCount>> foodComposition(ElementTable table,
                                                                ResourceLocation target,
                                                                Phase phase) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(target)) {
                return Optional.empty();
            }
            Item item = BuiltInRegistries.ITEM.get(target);
            FoodSystem.Nutrients nutrients = FoodSystem.nutrients(item.getDefaultInstance());
            if (nutrients == null) {
                return Optional.empty();
            }
            return FoodSystem.compose(table, nutrients, MaterialKey.variantOf(item))
                    .filter(composition -> phase == null
                            || CompositionSolver.phaseOf(table, composition) == phase);
        } catch (RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    public static Map<String, Double> normalizedFeatures(ResourceLocation id) {
        Map<String, Double> normalized = FeatureRangesHolder.get().normalize(ItemFeatures.of(id));
        Map<String, Double> quantized = new HashMap<>();
        for (Map.Entry<String, Double> entry : normalized.entrySet()) {
            quantized.put(entry.getKey(), BindingDetailHolder.quantize(entry.getValue()));
        }
        return Map.copyOf(quantized);
    }

    public static Map<String, Double> targetsOf(ResourceLocation id) {
        try {
            Map<String, Double> projected = AxisMapHolder.get()
                    .project(normalizedFeatures(id), ElementTableHolder.get());
            ClassSpec classSpec = ClassSpec.Holder.match(id);
            if (classSpec != null && !classSpec.profile().isEmpty()) {
                Map<String, Double> biased = new HashMap<>(projected);
                classSpec.profile().forEach((axis, value) -> biased.merge(axis, value,
                        (left, right) -> Math.max(0.0, Math.min(1.0, left + right))));
                projected = Map.copyOf(biased);
            }
            double yield = SourceBlocks.yieldOf(id);
            if (yield > 0.0 && !projected.isEmpty()) {
                Map<String, Double> adjusted = new HashMap<>(projected);
                double shift = Math.max(-0.3, Math.min(0.6, 0.22 * (yield - 1.0)));
                for (Map.Entry<String, Double> entry : adjusted.entrySet()) {
                    if (entry.getKey().equals("energy") || entry.getKey().equals("affinity")) {
                        entry.setValue(Math.max(0.0, Math.min(1.0, entry.getValue() + shift)));
                    }
                }
                return Map.copyOf(adjusted);
            }
            return projected;
        } catch (RuntimeException | LinkageError e) {
            return Map.of();
        }
    }

    public static FeatureRanges computeFeatureRanges() {
        Map<String, List<Double>> collected = new HashMap<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (ignored(id)) {
                continue;
            }
            Map<String, Double> features;
            try {
                features = ItemFeatures.of(id);
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            for (Map.Entry<String, Double> entry : features.entrySet()) {
                collected.computeIfAbsent(entry.getKey(), key -> new ArrayList<>()).add(entry.getValue());
            }
        }
        Map<String, double[]> sorted = new HashMap<>();
        for (Map.Entry<String, List<Double>> entry : collected.entrySet()) {
            List<Double> values = entry.getValue();
            values.sort(Double::compareTo);
            double[] array = new double[values.size()];
            for (int i = 0; i < array.length; i++) {
                array[i] = values.get(i);
            }
            sorted.put(entry.getKey(), array);
        }
        return new FeatureRanges(Map.copyOf(sorted));
    }

    private static Map<String, Double> mergeTargets(Map<String, Double> features,
                                                    Map<String, Double> prior) {
        if (features.isEmpty()) {
            return prior;
        }
        if (prior.isEmpty()) {
            return features;
        }
        Map<String, Double> merged = new HashMap<>(prior);
        for (Map.Entry<String, Double> entry : features.entrySet()) {
            merged.merge(entry.getKey(), entry.getValue(), (left, right) -> (left + right) / 2.0);
        }
        return Map.copyOf(merged);
    }

    private static void count(String source) {
        SOURCES.merge(source, 1, Integer::sum);
    }

    public static Map<String, Integer> sources() {
        return Map.copyOf(SOURCES);
    }

    public static void resetSources() {
        SOURCES.clear();
    }

    public static Phase observedPhase(ResourceLocation id) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                return null;
            }
            Block block = Block.byItem(BuiltInRegistries.ITEM.get(id));
            return block == Blocks.AIR ? null : Phase.SOLID;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static boolean ignoreTagBound() {
        return BuiltInRegistries.ITEM.getTag(IGNORED).isPresent();
    }

    public static boolean ignored(ResourceLocation id) {
        return !ignoredReason(id).isEmpty();
    }

    public static boolean ignoredByTag(ResourceLocation id) {
        try {
            return BuiltInRegistries.ITEM.containsKey(id)
                    && BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(IGNORED);
        } catch (RuntimeException | LinkageError error) {
            return false;
        }
    }

    public static String ignoredReason(ResourceLocation id) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                return "unknown";
            }
            if (ignoredByTag(id)) {
                return "tag";
            }
            return unobtainable(id) ? "unobtainable" : "";
        } catch (RuntimeException | LinkageError e) {
            return "";
        }
    }

    private static boolean unobtainable(ResourceLocation id) {
        if (RecipeIndexHolder.isOutput(id) || RecipeIndexHolder.isInput(id)) {
            return false;
        }
        if (worldSource(id)) {
            return false;
        }
        return Block.byItem(BuiltInRegistries.ITEM.get(id)) == Blocks.AIR;
    }

    private static Map<String, Double> propertyProfile(ResourceLocation id) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                return null;
            }
            Block block = Block.byItem(BuiltInRegistries.ITEM.get(id));
            if (block == Blocks.AIR) {
                return null;
            }
            BlockState state = block.defaultBlockState();
            PropertyRules rules = PropertyRulesHolder.get();
            double hardness = block.defaultDestroyTime();
            double light = state.getLightEmission();
            return Map.of(
                    "cohesion", rules.cohesionOf(hardness),
                    "energy", rules.energyOf(light),
                    "reactivity", rules.baseReactivity()
            );
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static String projectionFamilyOf(ResourceLocation target) {
        return projectionFamily(target);
    }

    public static Map<String, Double> propertyProfileOf(ResourceLocation target) {
        return propertyProfile(target);
    }

    private static String projectionFamily(ResourceLocation target) {
        for (ProjectionSpec projection : BindingRulesHolder.get().projections()) {
            if (matches(projection, target)) {
                return projection.id();
            }
        }
        return null;
    }

    static Map<String, Double> declaredProfile(ResourceLocation id) {
        String family = projectionFamily(id);
        return family == null ? Map.of() : profileOf(family);
    }

    private static Map<String, Double> profileOf(String family) {
        for (ProjectionSpec projection : BindingRulesHolder.get().projections()) {
            if (projection.id().equals(family)) {
                return projection.profile();
            }
        }
        return ProfileHolder.profileOf(family);
    }

    private static Binding compose(ResourceLocation target, String family, Map<String, Double> targets,
                                   List<String> matched, Phase phase) {
        return compose(target, family, targets, matched, phase, null);
    }

    private static Binding compose(ResourceLocation target, String family, Map<String, Double> targets,
                                   List<String> matched, Phase phase, List<ElementCount> derived) {
        ElementTable table = ElementTableHolder.get();
        Bundle bundle = BundleHolder.bundleOf(target);
        String label = family;
        if (projectionFamilyOf(target) == null) {
            ResourceLocation root = RootHolder.rootOf(target);
            if (root != null && !root.equals(target)) {
                label = "elesora:root/" + root.getPath();
            }
        }
        String matrixName;
        Map<String, Double> matrixTargets;
        if (bundle == null || bundle.fractions().isEmpty()) {
            matrixName = family;
            matrixTargets = targets;
            bundle = Bundle.of(family, 1.0);
        } else {
            matrixName = bundle.dominant();
            matrixTargets = profileOf(matrixName);
            if (matrixTargets.isEmpty()) {
                matrixTargets = targets;
            }
        }
        List<ElementCount> matrixComposition = CompositionStore.get(target);
        if (BindingCompile.active() || matrixComposition.isEmpty()) {
            Optional<List<ElementCount>> matrix;
            List<ElementCount> forced = CompositionSolver.forced(target);
            Phase substancePhase = SubstancePhase.get(matrixName);
            Phase solvePhase = substancePhase != null ? substancePhase : phase;
            List<ElementCount> allocated = null;
            if (forced == null && (derived == null || derived.isEmpty())) {
                allocated = foodComposition(table, target, solvePhase)
                        .or(() -> FeatureAllocator.allocate(table, FeatureStore.get(matrixName))
                                .filter(composition -> solvePhase == null
                                        || CompositionSolver.phaseOf(table, composition) == solvePhase))
                        .orElse(null);
            }
            if (derived != null && !derived.isEmpty()) {
                matrix = Optional.of(List.copyOf(derived));
            } else if (forced != null) {
                matrix = Optional.of(forced);
            } else if (allocated != null) {
                matrix = Optional.of(allocated);
                CompositionSolver.record(matrixName + "|alloc", allocated);
            } else {
                matrix = CompositionSolver.solve(table, matrixName, matrixTargets, solvePhase,
                        FormulaBias.of(ClassSpec.Holder.match(target)));
            }
            if (matrix.isEmpty()) {
                return new Binding(target, label, Bundle.EMPTY, "", 0.0, 0.0, true,
                        List.copyOf(matched), null, 0.0, 0.0);
            }
            matrixComposition = matrix.get();
            boolean materialBlend = bundle.fractions().size() > 1 && bundle.fractions().keySet().stream()
                    .map(ResourceLocation::tryParse).anyMatch(id -> id != null && !CompositionStore.get(id).isEmpty());
            if (materialBlend && forced == null) {
                List<ElementCount> blended = blend(table, bundle, true);
                if (!blended.isEmpty()) {
                    matrixComposition = blended;
                }
            } else if (bundle.fractions().size() > 1 && forced == null) {
                Bundle adjusted = bundle;
                for (int attempt = 0; attempt < 6; attempt++) {
                    List<ElementCount> blended = blend(table, adjusted, false);
                    if (blended.isEmpty()) {
                        break;
                    }
                    if (solvePhase == null
                            || CompositionSolver.phaseOf(table, blended) == solvePhase) {
                        matrixComposition = blended;
                        break;
                    }
                    adjusted = shrinkGuest(adjusted);
                }
            }
            boolean alloy = forced != null && AlloyHolder.byResult(target) != null;
            if (!alloy && !materialBlend && (derived == null || derived.isEmpty())) {
                matrixComposition = shapeComposition(table, target, matrixComposition);
            }
            Primitive.Choice primitive = Primitive.of(target, 3);
            if (primitive.kind() == Primitive.Kind.VARIANT && primitive.source() != null
                    && !primitive.source().equals(target)) {
                List<ElementCount> alias = CompositionStore.get(primitive.source());
                if (!alias.isEmpty()) {
                    matrixComposition = alias;
                }
            }
            List<ResourceLocation> partSlots =
                    PartLedger.slotsOf(target);
            if (!alloy && partSlots.size() >= 2) {
                List<ElementCount> summed = List.of();
                boolean complete = true;
                for (ResourceLocation part : partSlots) {
                    List<ElementCount> composition = CompositionStore.get(part);
                    if (composition.isEmpty()) {
                        composition = CompositionSolver.forced(part);
                    }
                    if (composition == null || composition.isEmpty()) {
                        complete = false;
                        break;
                    }
                    summed = merge(summed, composition);
                }
                if (complete && !summed.isEmpty()) {
                    matrixComposition = normalizeParts(summed,
                            Coefficients.count("composite_atom_budget", null, 8));
                }
            }
            if (CompositionSolver.formula(table, matrixComposition).isEmpty()) {
                return new Binding(target, label, Bundle.EMPTY, "", 0.0, 0.0, true,
                        List.copyOf(matched), null, 0.0, 0.0);
            }
            if (BindingCompile.active()) {
                CompositionStore.put(target, matrixComposition);
            }
        }
        AlloySpec spec = AlloyHolder.byResult(SubstanceGroups.canonical(target));
        if (spec != null) {
            bundle = spec.bundle();
        }
        double unitMass = weightedMass(table, bundle, matrixName, matrixComposition);
        double mass = MassAudit.resolveMass(target, unitMass
                * MassFactorHolder.factorOf(target) * VolumeModel.volumeOf(target));
        Phase resolved = ContainerContentSpec.declaredMemberPhase(table, target, matrixComposition);
        if (resolved == null) {
            resolved = CompositionSolver.phaseOf(table, matrixComposition);
        }
        double melting = CompositionSolver.meltingPoint(table, matrixComposition);
        double boiling = CompositionSolver.boilingPoint(table, matrixComposition);
        return Binding.of(target, label, bundle, CompositionSolver.formula(table, matrixComposition), mass, matched, resolved, melting, boiling);
    }

    private static List<ElementCount> shapeComposition(ElementTable table, ResourceLocation target,
                                                       List<ElementCount> composition) {
        if (composition == null || composition.isEmpty()) {
            return composition;
        }
        int baseCap = capBase();
        Primitive.Choice choice = Primitive.of(target, baseCap);
        if (choice.kind() == Primitive.Kind.VARIANT && choice.source() != null
                && !choice.source().equals(target)) {
            return composition;
        }
        if (InheritedHolder.inherited(target) && choice.kind() != Primitive.Kind.SUBSTANCE) {
            return composition;
        }
        List<ElementCount> reshaped = composition;
        int cap = Primitive.capOf(choice, target, baseCap);
        ClassSpec classSpec = ClassSpec.Holder.match(target);
        if (classSpec != null && classSpec.elementsMax() > 0) {
            cap = cap <= 0 ? classSpec.elementsMax() : Math.min(cap, classSpec.elementsMax());
        }
        if (cap <= 0 || reshaped.size() <= cap) {
            return reshaped;
        }
        List<ElementCount> ranked = new ArrayList<>(reshaped);
        ranked.sort((left, right) -> Integer.compare(right.count(), left.count()));
        List<ElementCount> shaped = new ArrayList<>(ranked.subList(0, cap));
        shaped.sort(Comparator.comparingInt(ElementCount::elementIndex));
        return List.copyOf(shaped);
    }

    private static int capBase() {
        int cap;
        try {
            cap = Config.FORMULA_ELEMENT_CAP.get();
        } catch (RuntimeException error) {
            cap = 3;
        }
        return cap <= 0 ? 3 : cap;
    }

    private static Bundle shrinkGuest(Bundle bundle) {
        String guest = null;
        double guestFraction = Double.MAX_VALUE;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            if (entry.getValue() < guestFraction) {
                guestFraction = entry.getValue();
                guest = entry.getKey();
            }
        }
        if (guest == null) {
            return bundle;
        }
        Map<String, Double> fractions = new HashMap<>();
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            double value = entry.getKey().equals(guest)
                    ? entry.getValue() * 0.6 : entry.getValue();
            fractions.put(entry.getKey(), value);
        }
        return Bundle.normalize(fractions);
    }

    private static List<ElementCount> blend(ElementTable table, Bundle bundle, boolean preserveSupport) {
        Map<Integer, Double> accumulator = new HashMap<>();
        int target = 10;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            List<ElementCount> source = componentCounts(table, entry.getKey());
            if (source == null || source.isEmpty()) {
                continue;
            }
            int atoms = 0;
            for (ElementCount count : source) {
                atoms += count.count();
            }
            if (atoms <= 0) {
                continue;
            }
            double scale = entry.getValue() * target / atoms;
            for (ElementCount count : source) {
                accumulator.merge(count.elementIndex(), count.count() * scale, Double::sum);
            }
        }
        if (accumulator.isEmpty()) {
            return List.of();
        }
        if (preserveSupport) {
            Map<Integer, Integer> counts = new TreeMap<>();
            accumulator.forEach((index, value) -> counts.put(index, Math.max(1, (int) Math.round(value))));
            return Conservation.normalise(counts, target);
        }
        List<ElementCount> blended = new ArrayList<>();
        int total = 0;
        List<Map.Entry<Integer, Double>> entries = new ArrayList<>(accumulator.entrySet());
        entries.sort(Map.Entry.comparingByKey());
        for (Map.Entry<Integer, Double> entry : entries) {
            int count = (int) Math.round(entry.getValue());
            if (count <= 0 || total >= target) {
                continue;
            }
            count = Math.min(count, target - total);
            blended.add(new ElementCount(entry.getKey(), count));
            total += count;
        }
        return List.copyOf(blended);
    }

    public static int freezeBundleComponents(ElementTable table) {
        var components = new TreeMap<String, List<ElementCount>>();
        for (var bundle : BundleHolder.all().values()) {
            if (bundle.single()) {
                continue;
            }
            for (var name : bundle.fractions().keySet()) {
                ResourceLocation key = ResourceLocation.tryParse(name);
                if (key != null && !CompositionStore.get(key).isEmpty()) {
                    continue;
                }
                components.computeIfAbsent(name, part -> componentCounts(table, part));
            }
        }
        BundleComponentStore.install(components);
        return components.size();
    }

    static List<ElementCount> componentCounts(ElementTable table, String name) {
        ResourceLocation key = ResourceLocation.tryParse(name);
        if (key != null) {
            List<ElementCount> stored = CompositionStore.get(key);
            if (!stored.isEmpty()) {
                return stored;
            }
            List<ElementCount> forced = CompositionSolver.forced(key);
            if (forced != null && !forced.isEmpty()) {
                return forced;
            }
        }
        if (BundleComponentStore.frozen()) {
            return BundleComponentStore.get(name).orElse(List.of());
        }
        return CompositionSolver.solve(table, name, profileOf(name)).orElse(List.of());
    }

    private static double weightedMass(ElementTable table, Bundle bundle, String matrixName,
                                       List<ElementCount> matrixComposition) {
        double total = 0.0;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            if (bundle.single() && entry.getKey().equals(matrixName)) {
                total += entry.getValue() * CompositionSolver.molarMass(table, matrixComposition);
                continue;
            }
            List<ElementCount> composition = componentCounts(table, entry.getKey());
            if (!composition.isEmpty()) {
                total += entry.getValue() * CompositionSolver.molarMass(table, composition);
            }
        }
        return total;
    }

    public static boolean known(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.BLOCK.containsKey(id);
    }

    public static HeatSpec heatOf(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return heatFrom(BindingRulesHolder.get().contributions(), id.toString(),
                tag -> BuiltInRegistries.BLOCK.containsKey(id)
                        && BuiltInRegistries.BLOCK.get(id).builtInRegistryHolder()
                        .is(TagKey.create(Registries.BLOCK, ResourceLocation.parse(tag))),
                name -> propertyValue(state, name));
    }

    public static boolean plasmaAnchorOf(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        for (ContributionSpec contribution : BindingRulesHolder.get().contributions()) {
            if (!"elesora:heat".equals(contribution.type()) || contribution.blocks().isEmpty()
                    && contribution.tag().isBlank() || matchesTarget(contribution, id.toString(),
                    tag -> state.is(TagKey.create(Registries.BLOCK, ResourceLocation.parse(tag))))
                    || matchesState(contribution, name -> propertyValue(state, name))) {
                continue;
            }
            if (contribution.output("plasma_anchor", id) > 0.0) {
                return true;
            }
        }
        return false;
    }

    public static boolean plasmaAnchorOfEntity(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        for (ContributionSpec contribution : BindingRulesHolder.get().contributions()) {
            if ("elesora:heat".equals(contribution.type()) && contribution.entities().contains(id.toString())
                    && contribution.output("plasma_anchor", id) > 0.0) {
                return true;
            }
        }
        return false;
    }

    public static HeatSpec heatFrom(List<ContributionSpec> contributions, String blockId,
                                    Predicate<String> tagMatcher,
                                    Function<String, String> stateLookup) {
        double power = 0.0;
        double falloff = 0.0;
        ResourceLocation context = ResourceLocation.tryParse(blockId);
        for (ContributionSpec contribution : contributions) {
            if (!"elesora:heat".equals(contribution.type())) {
                continue;
            }
            if (contribution.blocks().isEmpty() && contribution.tag().isBlank()
                    && !contribution.entities().isEmpty()) {
                continue;
            }
            if (matchesTarget(contribution, blockId, tagMatcher)) {
                continue;
            }
            if (matchesState(contribution, stateLookup)) {
                continue;
            }
            power = Math.max(power, contribution.output("power", context));
            falloff = Math.max(falloff, contribution.output("falloff", context));
        }
        if (power <= 0.0) {
            return null;
        }
        return new HeatSpec(power, Math.max(0.5, falloff));
    }

    public static double acousticOf(ResourceLocation id) {
        return contributionValue(id, "elesora:acoustic", "insulation");
    }

    public static double electricalOf(ResourceLocation id) {
        return contributionValue(id, "elesora:electrical", "signal");
    }

    private static double contributionValue(ResourceLocation id, String type, String key) {
        String blockId = id.toString();
        Predicate<String> tagMatcher = tag -> itemTag(id, tag);
        Function<String, String> stateLookup = ignored -> null;
        double value = 0.0;
        for (ContributionSpec contribution : BindingRulesHolder.get().contributions()) {
            if (!type.equals(contribution.type())) {
                continue;
            }
            if (matchesTarget(contribution, blockId, tagMatcher)) {
                continue;
            }
            if (matchesState(contribution, stateLookup)) {
                continue;
            }
            value = Math.max(value, contribution.output(key, id));
        }
        return value;
    }

    private static boolean itemTag(ResourceLocation id, String tag) {
        ResourceLocation tagId = ResourceLocation.tryParse(tag);
        Item item = BuiltInRegistries.ITEM.get(id);
        return tagId != null && item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tagId));
    }

    private static boolean matchesTarget(ContributionSpec contribution, String blockId,
                                         Predicate<String> tagMatcher) {
        for (String block : contribution.blocks()) {
            if (blockId.equals(block)) {
                return false;
            }
        }
        String tag = contribution.tagId();
        if (tag.isBlank()) {
            return !contribution.blocks().isEmpty() || !contribution.state().isEmpty();
        }
        return !tagMatcher.test(tag);
    }

    private static boolean matchesState(ContributionSpec contribution,
                                        Function<String, String> stateLookup) {
        if (contribution.alwaysActive()) {
            return false;
        }
        if (contribution.state().isEmpty()) {
            return false;
        }
        for (Map.Entry<String, String> entry : contribution.state().entrySet()) {
            if (!entry.getValue().equals(stateLookup.apply(entry.getKey()))) {
                return true;
            }
        }
        return false;
    }

    private static String propertyValue(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) {
                return readProperty(state, property);
            }
        }
        return null;
    }

    private static <T extends Comparable<T>> String readProperty(BlockState state, Property<T> property) {
        return state.getValue(property).toString();
    }

    private static boolean matches(ProjectionSpec projection, ResourceLocation target) {
        if (!projection.allows(target)) {
            return false;
        }
        String tag = projection.tagId();
        if (tag.isBlank()) {
            return false;
        }
        ResourceLocation tagId = ResourceLocation.tryParse(tag);
        if (tagId == null) {
            return false;
        }
        if (projection.type().endsWith("block_tag")) {
            if (!BuiltInRegistries.BLOCK.containsKey(target)) {
                return false;
            }
            Block block = BuiltInRegistries.BLOCK.get(target);
            return block.builtInRegistryHolder().is(TagKey.create(Registries.BLOCK, tagId));
        }
        if (!BuiltInRegistries.ITEM.containsKey(target)) {
            return false;
        }
        Item item = BuiltInRegistries.ITEM.get(target);
        return item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tagId));
    }
}

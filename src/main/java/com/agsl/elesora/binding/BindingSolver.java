package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import com.agsl.elesora.compound.ElementCount;import com.agsl.elesora.container.HeatSpec;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;

public final class BindingSolver {
    private static final TagKey<Item> IGNORED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("elesora", "binding_ignored"));
    private static final Map<String, Integer> SOURCES = new ConcurrentHashMap<>();

    private BindingSolver() {
    }

    public static Binding resolve(ResourceLocation target) {
        BindingRules rules = BindingRulesHolder.get();
        if (ignored(target)) {
            count("ignored");
            return new Binding(target, target.toString(), Bundle.EMPTY, "", 0.0, 0.0, true,
                    List.of(), null);
        }
        Phase phase = observedPhase(target);
        Map<String, Double> features = targetsOf(target);
        ItemBindingSpec direct = rules.items().get(target);
        if (direct != null) {
            count("direct");
            String family = direct.family().isBlank() ? target.toString() : direct.family();
            return compose(target, family, direct.profile(), List.of(), phase);
        }
        String tagged = projectionFamily(target);
        if (tagged != null) {
            count("tag");
            return compose(target, tagged, mergeTargets(features, profileOf(tagged)),
                    List.of(tagged), phase);
        }
        Bundle bundle = BundleHolder.bundleOf(target);
        if (bundle != null && !bundle.fractions().isEmpty()) {
            count("bundle");
            String family = bundle.single() ? bundle.dominant() : target.toString();
            boolean block = phase == Phase.SOLID;
            return compose(target, family, block ? features : Map.of(), List.of(), phase);
        }
        ResourceLocation root = FamilyGraphHolder.rootOf(target);
        if (root != null) {
            count("root");
            String fromRoot = projectionFamily(root);
            String family = fromRoot == null ? root.toString() : fromRoot;
            Map<String, Double> targets = mergeTargets(features, profileOf(family));
            return compose(target, family, targets, fromRoot == null ? List.of() : List.of(fromRoot), phase);
        }
        if (!features.isEmpty()) {
            count("feature");
            return compose(target, target.toString(), features,
                    List.of("elesora:features"), phase);
        }
        Map<String, Double> propertyProfile = propertyProfile(target);
        if (propertyProfile != null) {
            count("property");
            return compose(target, target.toString(), propertyProfile,
                    List.of("elesora:block_property"), phase);
        }
        if (LootSourceHolder.isEntityDrop(target)) {
            count("entity");
            return compose(target, target.toString(), ProfileHolder.profileOf(target.toString()),
                    List.of("elesora:entity_drop"), phase);
        }
        if (LootSourceHolder.isWorldObtainable(target)) {
            count("world");
            return compose(target, target.toString(), ProfileHolder.profileOf(target.toString()),
                    List.of("elesora:world_loot"), phase);
        }
        count("none");
        return new Binding(target, target.toString(), Bundle.EMPTY, "", 0.0, 0.0, true,
                List.of(), null);
    }

    public static Map<String, Double> targetsOf(ResourceLocation id) {
        try {
            Map<String, Double> normalized = FeatureRangesHolder.get().normalize(ItemFeatures.of(id));
            Map<String, Double> quantized = new HashMap<>();
            for (Map.Entry<String, Double> entry : normalized.entrySet()) {
                quantized.put(entry.getKey(), BindingDetailHolder.quantize(entry.getValue()));
            }
            return AxisMapHolder.get().project(quantized, ElementTableHolder.get());
        } catch (RuntimeException | LinkageError e) {
            return Map.of();
        }
    }

    public static FeatureRanges computeFeatureRanges() {
        Map<String, java.util.List<Double>> collected = new HashMap<>();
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
        for (Map.Entry<String, java.util.List<Double>> entry : collected.entrySet()) {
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

    public static String ignoredReason(ResourceLocation id) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                return "unknown";
            }
            if (BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(IGNORED)) {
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
        if (LootSourceHolder.isWorldObtainable(id)) {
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
        ElementTable table = ElementTableHolder.get();
        Bundle bundle = BundleHolder.bundleOf(target);
        String matrixName;
        Map<String, Double> matrixTargets;
        if (bundle == null || bundle.fractions().isEmpty()) {
            matrixName = family;
            matrixTargets = targets;
            bundle = Bundle.of(family, 1.0);
        } else {
            matrixName = bundle.dominant();
            matrixTargets = mergeTargets(targets, profileOf(matrixName));
        }
        Optional<List<ElementCount>> matrix;
        List<ElementCount> forced = CompositionSolver.forced(target);
        if (forced != null) {
            matrix = Optional.of(forced);
        } else {
            matrix = CompositionSolver.solve(table, matrixName, matrixTargets, phase);
        }
        if (matrix.isEmpty()) {
            return new Binding(target, family, Bundle.EMPTY, "", 0.0, 0.0, true,
                    List.copyOf(matched), null);
        }
        List<ElementCount> matrixComposition = matrix.get();
        String base = CompositionSolver.formula(table, matrixComposition);
        String formula = bundle.single() ? base : base + "+" + (bundle.fractions().size() - 1);
        if (formula.isEmpty()) {
            return new Binding(target, family, Bundle.EMPTY, "", 0.0, 0.0, true,
                    List.copyOf(matched), null);
        }
        double unitMass = weightedMass(table, bundle, matrixName, matrixComposition);
        double mass = Math.round(unitMass * MassFactorHolder.factorOf(target)
                * VolumeModel.volumeOf(target) * 100.0) / 100.0;
        Phase resolved = CompositionSolver.phaseOf(table, matrixComposition);
        return Binding.of(target, family, bundle, formula, mass, matched, resolved);
    }

    private static double weightedMass(ElementTable table, Bundle bundle, String matrixName,
                                       List<ElementCount> matrixComposition) {
        double total = 0.0;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            if (entry.getKey().equals(matrixName)) {
                total += entry.getValue() * CompositionSolver.mass(table, matrixComposition);
                continue;
            }
            Optional<List<ElementCount>> composition =
                    CompositionSolver.solve(table, entry.getKey(), profileOf(entry.getKey()));
            if (composition.isPresent()) {
                total += entry.getValue() * CompositionSolver.mass(table, composition.get());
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

    static HeatSpec heatFrom(List<ContributionSpec> contributions, String blockId,
                             Predicate<String> tagMatcher,
                             Function<String, String> stateLookup) {
        double power = 0.0;
        double falloff = 0.0;
        for (ContributionSpec contribution : contributions) {
            if (!"elesora:heat".equals(contribution.type())) {
                continue;
            }
            if (!matchesTarget(contribution, blockId, tagMatcher)) {
                continue;
            }
            if (!matchesState(contribution, stateLookup)) {
                continue;
            }
            power = Math.max(power, contribution.output("power"));
            falloff = Math.max(falloff, contribution.output("falloff"));
        }
        if (power <= 0.0) {
            return null;
        }
        return new HeatSpec(power, Math.max(0.5, falloff));
    }

    private static boolean matchesTarget(ContributionSpec contribution, String blockId,
                                         Predicate<String> tagMatcher) {
        for (String block : contribution.blocks()) {
            if (blockId.equals(block)) {
                return true;
            }
        }
        String tag = contribution.tagId();
        if (tag.isBlank()) {
            return contribution.blocks().isEmpty() && contribution.state().isEmpty();
        }
        return tagMatcher.test(tag);
    }

    private static boolean matchesState(ContributionSpec contribution,
                                        Function<String, String> stateLookup) {
        if (contribution.alwaysActive()) {
            return true;
        }
        if (contribution.state().isEmpty()) {
            return true;
        }
        for (Map.Entry<String, String> entry : contribution.state().entrySet()) {
            if (!entry.getValue().equals(stateLookup.apply(entry.getKey()))) {
                return false;
            }
        }
        return true;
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

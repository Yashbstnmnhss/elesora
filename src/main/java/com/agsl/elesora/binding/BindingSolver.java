package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

public final class BindingSolver {
    private static final TagKey<Item> IGNORED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("elesora", "binding_ignored"));

    private BindingSolver() {
    }

    public static Binding resolve(ResourceLocation target) {
        BindingRules rules = BindingRulesHolder.get();
        if (ignored(target)) {
            return new Binding(target, target.toString(), Bundle.EMPTY, "", 0.0, 0.0, true, List.of());
        }
        ItemBindingSpec direct = rules.items().get(target);
        if (direct != null) {
            String family = direct.family().isBlank() ? target.toString() : direct.family();
            return compose(target, family, direct.profile(), List.of());
        }
        String tagged = projectionFamily(target);
        if (tagged != null) {
            return compose(target, tagged, profileOf(tagged), List.of(tagged));
        }
        Bundle bundle = BundleHolder.bundleOf(target);
        if (bundle != null && !bundle.fractions().isEmpty()) {
            String family = bundle.single() ? bundle.dominant() : target.toString();
            return compose(target, family, Map.of(), List.of());
        }
        ResourceLocation root = FamilyGraphHolder.rootOf(target);
        if (root != null) {
            String fromRoot = projectionFamily(root);
            String family = fromRoot == null ? root.toString() : fromRoot;
            Map<String, Double> targets = profileOf(family);
            return compose(target, family, targets, fromRoot == null ? List.of() : List.of(fromRoot));
        }
        Map<String, Double> propertyProfile = propertyProfile(target);
        if (propertyProfile != null) {
            return compose(target, target.toString(), propertyProfile,
                    List.of("elesora:block_property"));
        }
        if (LootSourceHolder.isEntityDrop(target)) {
            return compose(target, target.toString(), ProfileHolder.profileOf(target),
                    List.of("elesora:entity_drop"));
        }
        if (LootSourceHolder.isWorldObtainable(target)) {
            return compose(target, target.toString(), ProfileHolder.profileOf(target),
                    List.of("elesora:world_loot"));
        }
        return new Binding(target, target.toString(), Bundle.EMPTY, "", 0.0, 0.0, true, List.of());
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
        } catch (RuntimeException | ExceptionInInitializerError e) {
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
        } catch (RuntimeException | ExceptionInInitializerError e) {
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
        ResourceLocation id = ResourceLocation.tryParse(family);
        if (id != null) {
            Map<String, Double> synthetic = ProfileHolder.profileOf(id);
            if (!synthetic.isEmpty()) {
                return synthetic;
            }
        }
        return Map.of();
    }

    private static Binding compose(ResourceLocation target, String family, Map<String, Double> targets,
                                   List<String> matched) {
        ElementTable table = ElementTableHolder.get();
        Bundle bundle = BundleHolder.bundleOf(target);
        if (bundle == null || bundle.fractions().isEmpty()) {
            Optional<List<ElementCount>> single = CompositionSolver.solve(table, family, targets);
            if (single.isEmpty()) {
                return new Binding(target, family, Bundle.EMPTY, "", 0.0, 0.0, true, List.copyOf(matched));
            }
            bundle = Bundle.of(family, 1.0);
        }
        String formula = formulaFor(table, bundle);
        if (formula.isEmpty()) {
            return new Binding(target, family, Bundle.EMPTY, "", 0.0, 0.0, true, List.copyOf(matched));
        }
        double mass = Math.round(weightedMass(table, bundle)
                * MassFactorHolder.factorOf(target) * 100.0) / 100.0;
        return Binding.of(target, family, bundle, formula, mass, matched);
    }

    private static double weightedMass(ElementTable table, Bundle bundle) {
        double total = 0.0;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            Optional<List<ElementCount>> composition =
                    CompositionSolver.solve(table, entry.getKey(), profileOf(entry.getKey()));
            if (composition.isPresent()) {
                total += entry.getValue() * CompositionSolver.mass(table, composition.get());
            }
        }
        return total;
    }

    private static String formulaFor(ElementTable table, Bundle bundle) {
        if (bundle.fractions().isEmpty()) {
            return "";
        }
        String dominant = bundle.dominant();
        Optional<List<ElementCount>> composition =
                CompositionSolver.solve(table, dominant, profileOf(dominant));
        String base = composition.map(value -> CompositionSolver.formula(table, value)).orElse(dominant);
        return bundle.single() ? base : base + "+" + (bundle.fractions().size() - 1);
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

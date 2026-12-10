package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import com.agsl.elesora.container.HeatSpec;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.element.ElementTableHolder;

public final class BindingSolver {
    private BindingSolver() {
    }

    public static Binding resolve(ResourceLocation target) {
        BindingRules rules = BindingRulesHolder.get();
        ItemBindingSpec direct = rules.items().get(target);
        if (direct != null) {
            String family = direct.family().isBlank() ? target.toString() : direct.family();
            return compose(target, family, direct.profile(), List.of());
        }
        List<String> matched = new ArrayList<>();
        for (ProjectionSpec projection : rules.projections()) {
            if (matches(projection, target)) {
                matched.add(projection.id());
            }
        }
        String family = matched.isEmpty() ? target.toString() : matched.get(0);
        if (matched.isEmpty()) {
            return new Binding(target, family, "", 0.0, 0.0, true, List.of());
        }
        Map<String, Double> targets = Map.of();
        for (ProjectionSpec projection : rules.projections()) {
            if (projection.id().equals(family)) {
                targets = projection.profile();
                break;
            }
        }
        return compose(target, family, targets, matched);
    }

    private static Binding compose(ResourceLocation target, String family, Map<String, Double> targets,
                                   List<String> matched) {
        ElementTable table = ElementTableHolder.get();
        java.util.Optional<List<com.agsl.elesora.compound.ElementCount>> composition =
                CompositionSolver.solve(table, family, targets);
        if (composition.isEmpty()) {
            return new Binding(target, family, "", 0.0, 0.0, true, List.copyOf(matched));
        }
        return Binding.of(target, family,
                CompositionSolver.formula(table, composition.get()),
                CompositionSolver.mass(table, composition.get()),
                matched);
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
                             java.util.function.Predicate<String> tagMatcher,
                             java.util.function.Function<String, String> stateLookup) {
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
                                         java.util.function.Predicate<String> tagMatcher) {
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
                                        java.util.function.Function<String, String> stateLookup) {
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

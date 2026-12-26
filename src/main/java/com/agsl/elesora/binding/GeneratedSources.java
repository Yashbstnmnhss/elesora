package com.agsl.elesora.binding;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.domain.food.FoodObservable;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

public final class GeneratedSources {
    private GeneratedSources() {
    }

    public static Map<ResourceLocation, BlockProperties> blockProperties() {
        Map<ResourceLocation, BlockProperties> result = new LinkedHashMap<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            Block block = BuiltInRegistries.BLOCK.get(id);
            BlockState state = block.defaultBlockState();
            result.put(id, new BlockProperties(
                    block.defaultDestroyTime(),
                    block.getExplosionResistance(),
                    block.getFriction(),
                    block instanceof FallingBlock,
                    block instanceof SimpleWaterloggedBlock,
                    state.canOcclude() ? 1.0 : 0.0,
                    state.getSoundType().getVolume(),
                    state.getSoundType().getPitch()));
        }
        return Map.copyOf(result);
    }

    public static List<ResourceLocation> edibleItems() {
        List<ResourceLocation> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item.getDefaultInstance().get(DataComponents.FOOD) == null) {
                continue;
            }
            if (Block.byItem(item) != Blocks.AIR) {
                continue;
            }
            result.add(id);
        }
        result.sort(Comparator.comparing(ResourceLocation::toString));
        return List.copyOf(result);
    }

    public static Map<ResourceLocation, FoodObservable> foods(List<GeneratedSpec> generated) {
        boolean enabled = false;
        for (GeneratedSpec spec : generated) {
            if ("item/food".equals(spec.source()) && "elesora:food".equals(spec.type())) {
                enabled = true;
            }
        }
        if (!enabled) {
            return Map.of();
        }
        Map<ResourceLocation, FoodObservable> result = new TreeMap<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            FoodProperties food = item.getDefaultInstance().get(DataComponents.FOOD);
            if (food == null) {
                continue;
            }
            List<String> effectIds = new ArrayList<>();
            List<Float> weights = new ArrayList<>();
            for (FoodProperties.PossibleEffect possible : food.effects()) {
                ResourceLocation effect = possible.effect().getEffect().unwrapKey()
                        .map(key -> key.location()).orElse(null);
                if (effect == null) {
                    continue;
                }
                effectIds.add(effect.toString());
                weights.add(possible.probability());
            }
            ResourceLocation container = food.usingConvertsTo()
                    .filter(remainder -> !remainder.isEmpty())
                    .map(remainder -> BuiltInRegistries.ITEM.getKey(remainder.getItem()))
                    .orElse(null);
            boolean blockItem = Block.byItem(item) != Blocks.AIR;
            FoodObservable.of(food.nutrition(), food.saturation(), effectIds, weights, container, blockItem)
                    .ifPresent(observable -> result.put(id, observable));
        }
        return Map.copyOf(result);
    }

    public static Map<ResourceLocation, NumberProvider> foodValues(
            Map<ResourceLocation, FoodObservable> foods, Map<ResourceLocation, NumberProvider> json) {
        Map<ResourceLocation, NumberProvider> result = new TreeMap<>();
        for (Map.Entry<ResourceLocation, FoodObservable> entry : foods.entrySet()) {
            String path = entry.getKey().getNamespace() + "/" + entry.getKey().getPath();
            ResourceLocation nutrition = ResourceLocation.fromNamespaceAndPath("elesora",
                    "values/food_nutrition/" + path);
            ResourceLocation saturation = ResourceLocation.fromNamespaceAndPath("elesora",
                    "values/food_saturation/" + path);
            if (!json.containsKey(nutrition)) {
                result.put(nutrition, NumberProvider.of(new JsonPrimitive(entry.getValue().nutrition())));
            }
            if (!json.containsKey(saturation)) {
                result.put(saturation, NumberProvider.of(new JsonPrimitive(entry.getValue().saturation())));
            }
        }
        return Map.copyOf(result);
    }

    public record SourceEntity(String category, ResourceLocation dimension, Set<String> traits) {
        public SourceEntity {
            traits = traits == null ? Set.of() : Set.copyOf(traits);
        }
    }

    public record BiomassInput(ResourceLocation item, Set<String> tags, SourceEntity entity, double bulk) {
        public BiomassInput {
            tags = tags == null ? Set.of() : Set.copyOf(tags);
        }
    }

    public static boolean biomassEnabled(List<GeneratedSpec> generated) {
        if (generated == null) {
            return false;
        }
        for (GeneratedSpec spec : generated) {
            if ("item/biomass".equals(spec.source()) && "elesora:source".equals(spec.type())) {
                return true;
            }
        }
        return false;
    }

    public static Map<ResourceLocation, Biomass.Composition> biomass(List<GeneratedSpec> generated,
                                                                     ElementTable table,
                                                                     BiologyRules rules,
                                                                     List<BiomassInput> inputs) {
        if (!biomassEnabled(generated)) {
            return Map.of();
        }
        return biomassCompositions(table, rules, inputs);
    }

    public static Map<ResourceLocation, Biomass.Composition> biomass(ElementTable table,
                                                                     BiologyRules rules) {
        if (!Biomass.generatedEnabled()) {
            return Map.of();
        }
        List<BiomassInput> inputs = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            TreeSet<String> tags = new TreeSet<>();
            item.builtInRegistryHolder().tags().forEach(tag -> tags.add(tag.location().toString()));
            double bulk;
            try {
                bulk = VolumeModel.volumeOf(id);
            } catch (RuntimeException | LinkageError error) {
                bulk = VolumeHolder.get().fallback();
            }
            inputs.add(new BiomassInput(id, Set.copyOf(tags), sourceEntity(id), bulk));
        }
        return biomassCompositions(table, rules, inputs);
    }

    private static Map<ResourceLocation, Biomass.Composition> biomassCompositions(
            ElementTable table, BiologyRules rules, List<BiomassInput> inputs) {
        if (table == null || rules == null || inputs == null || inputs.isEmpty()) {
            return Map.of();
        }
        List<BiomassInput> ordered = new ArrayList<>(inputs);
        ordered.sort(Comparator.comparing(input -> input.item() == null ? "" : input.item().toString()));
        Map<ResourceLocation, Biomass.Composition> result = new TreeMap<>();
        for (BiomassInput input : ordered) {
            if (input == null || input.item() == null) {
                continue;
            }
            List<OrganSpec> matches = OrganHolder.matches(input.item(), input.tags());
            if (matches.size() != 1) {
                continue;
            }
            String origin = SourceHolder.originOf(input.item());
            SourceEntity entity = input.entity();
            String category = entity == null ? origin : entity.category();
            ResourceLocation dimension = entity == null ? null : entity.dimension();
            Set<String> traits = entity != null && !entity.traits().isEmpty()
                    ? entity.traits() : origin == null ? Set.of() : Set.of(origin);
            Biomass.Composition composition = Biomass.of(table, input.item(), input.tags(),
                    category, dimension, traits, input.bulk(), rules);
            if (composition.resolved()) {
                result.put(input.item(), composition);
            }
        }
        return Map.copyOf(result);
    }

    private static SourceEntity sourceEntity(ResourceLocation item) {
        var categories = new TreeSet<String>();
        for (ResourceLocation entityId : LootSourceHolder.sourceEntitiesOf(item)) {
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(entityId)) {
                return null;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entityId);
            categories.add(type.getCategory().getName());
        }
        return categories.size() == 1 ? new SourceEntity(categories.first(), null, Set.of()) : null;
    }

    public static List<ContributionSpec> contributions(List<GeneratedSpec> generated,
                                                       List<ContributionSpec> json) {
        List<ContributionSpec> result = new ArrayList<>();
        for (GeneratedSpec spec : generated) {
            if ("block/light".equals(spec.source()) && "elesora:light".equals(spec.type())) {
                result.addAll(light(json));
            } else if ("block/acoustic".equals(spec.source()) && "elesora:acoustic".equals(spec.type())) {
                result.addAll(acoustic(json));
            } else if ("block/electrical".equals(spec.source()) && "elesora:electrical".equals(spec.type())) {
                result.addAll(electrical(json));
            }
        }
        return List.copyOf(result);
    }

    private static List<ContributionSpec> light(List<ContributionSpec> json) {
        Set<ResourceLocation> overridden = overridden(json, "elesora:light");
        List<ContributionSpec> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (overridden.contains(id)) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            int level = 0;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                level = Math.max(level, state.getLightEmission());
            }
            if (level == 0) {
                continue;
            }
            result.add(contribution("light", id, Map.of(
                    "level", new JsonPrimitive(level),
                    "falloff", new JsonPrimitive(1.0))));
        }
        return result;
    }

    private static List<ContributionSpec> acoustic(List<ContributionSpec> json) {
        Set<ResourceLocation> overridden = overridden(json, "elesora:acoustic");
        List<ContributionSpec> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (overridden.contains(id)) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            double volume = block.defaultBlockState().getSoundType().getVolume();
            if (volume >= 0.8) {
                continue;
            }
            double insulation = round(Math.max(0.0, Math.min(1.0, 1.0 - volume)));
            result.add(contribution("acoustic", id, Map.of(
                    "insulation", new JsonPrimitive(insulation))));
        }
        return result;
    }

    private static List<ContributionSpec> electrical(List<ContributionSpec> json) {
        Set<ResourceLocation> overridden = overridden(json, "elesora:electrical");
        List<ContributionSpec> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (overridden.contains(id)) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            BlockState state = block.defaultBlockState();
            if (!state.isSignalSource()) {
                continue;
            }
            result.add(contribution("electrical", id, Map.of(
                    "signal", new JsonPrimitive(15),
                    "conductive", new JsonPrimitive(1.0))));
        }
        return result;
    }

    private static ContributionSpec contribution(String type, ResourceLocation id,
                                                 Map<String, com.google.gson.JsonElement> outputs) {
        return new ContributionSpec("elesora:" + type + "_" + id.getPath(), "elesora:" + type,
                "", List.of(id.toString()), Map.of(), "reservoir", false, outputs);
    }

    private static Set<ResourceLocation> overridden(List<ContributionSpec> json, String type) {
        Set<ResourceLocation> result = new HashSet<>();
        for (ContributionSpec contribution : json) {
            if (!type.equals(contribution.type())) {
                continue;
            }
            for (String block : contribution.blocks()) {
                addBlock(result, block);
            }
            if (!contribution.tag().isBlank()) {
                addTag(result, contribution.tag());
            }
        }
        return result;
    }

    private static void addBlock(Set<ResourceLocation> result, String raw) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id != null) {
            result.add(id);
        }
    }

    private static void addTag(Set<ResourceLocation> result, String raw) {
        String tag = raw.startsWith("#") ? raw.substring(1) : raw;
        ResourceLocation id = ResourceLocation.tryParse(tag);
        if (id == null) {
            return;
        }
        BuiltInRegistries.ITEM.getTag(TagKey.create(
                        Registries.ITEM, id))
                .ifPresent(holders -> holders.forEach(holder -> {
                    ResourceLocation key = BuiltInRegistries.ITEM.getKey(holder.value());
                    result.add(key);
                }));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.MineralHolder;
import com.agsl.elesora.binding.RecipeIndexHolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;

public final class OreView {
    private static final int SAMPLES = 16;

    public record OreSpec(ResourceLocation ore, ResourceLocation mineral, double grade,
                          double dropCount) {
    }

    private record Drop(double mass, double count) {
    }

    private OreView() {
    }

    private static final List<String> REJECTIONS = new ArrayList<>();

    public static List<String> rejections() {
        return List.copyOf(REJECTIONS);
    }

    public static Map<ResourceLocation, OreSpec> collect(MinecraftServer server) {
        Map<ResourceLocation, OreSpec> specs = new LinkedHashMap<>();
        REJECTIONS.clear();
        Set<ResourceLocation> smeltsToMineral = smeltsToMineral(server);
        for (var holder : server.getRecipeManager().getRecipes()) {
            if (!(holder.value() instanceof AbstractCookingRecipe recipe)) {
                continue;
            }
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            var ingredients = recipe.getIngredients();
            if (ingredients.isEmpty()) {
                continue;
            }
            var stacks = ingredients.getFirst().getItems();
            if (stacks.length == 0) {
                continue;
            }
            Item input = stacks[0].getItem();
            ResourceLocation inputId = BuiltInRegistries.ITEM.getKey(input);
            ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(result.getItem());
            if (!isOreCandidate(input, outputId, smeltsToMineral)) {
                String reason = rejection(input, outputId, smeltsToMineral);
                if (REJECTIONS.size() < 40) {
                    REJECTIONS.add(inputId.getPath() + "->" + outputId.getPath() + " " + reason);
                }
                continue;
            }
            double oreMass = BindingSolver.resolve(inputId).mass();
            if (oreMass <= 0.0) {
                continue;
            }
            Drop drop = expectedDrop(server, inputId);
            if (drop.count() <= 0.0) {
                continue;
            }
            double atomShare = mineralFraction(ElementTableHolder.get(), inputId, outputId);
            double massShare = Math.min(0.95, drop.mass() / oreMass);
            double grade = atomShare > 0.0 ? 0.5 * atomShare + 0.5 * massShare : massShare;
            specs.putIfAbsent(inputId, new OreSpec(inputId, outputId,
                    Math.max(0.02, Math.min(0.98, grade)), drop.count()));
        }
        return Map.copyOf(specs);
    }

    private static Drop expectedDrop(MinecraftServer server, ResourceLocation oreId) {
        ServerLevel level = server.getLevel(ServerLevel.OVERWORLD);
        if (level == null) {
            return new Drop(0.0, 0.0);
        }
        ResourceLocation tableId = ResourceLocation.fromNamespaceAndPath(oreId.getNamespace(),
                "blocks/" + oreId.getPath());
        LootTable table = server.reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, tableId));
        if (table == LootTable.EMPTY) {
            return new Drop(0.0, 0.0);
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(level.getSharedSpawnPos()))
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withParameter(LootContextParams.BLOCK_STATE,
                        Block.byItem(BuiltInRegistries.ITEM.get(oreId)).defaultBlockState())
                .create(LootContextParamSets.BLOCK);
        double mass = 0.0;
        double count = 0.0;
        for (int i = 0; i < SAMPLES; i++) {
            for (ItemStack drop : table.getRandomItems(params)) {
                mass += BindingSolver.resolve(BuiltInRegistries.ITEM.getKey(drop.getItem())).mass()
                        * drop.getCount();
                count += drop.getCount();
            }
        }
        return new Drop(mass / SAMPLES, count / SAMPLES);
    }

    private static Set<ResourceLocation> smeltsToMineral(MinecraftServer server) {
        Set<ResourceLocation> inputs = new HashSet<>();
        for (var holder : server.getRecipeManager().getRecipes()) {
            ItemStack result = holder.value().getResultItem(server.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            if (!isMineral(BuiltInRegistries.ITEM.getKey(result.getItem()))) {
                continue;
            }
            for (var ingredient : holder.value().getIngredients()) {
                for (var stack : ingredient.getItems()) {
                    inputs.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                }
            }
        }
        return Set.copyOf(inputs);
    }

    public static double mineralFraction(ElementTable table, ResourceLocation oreId,
                                         ResourceLocation mineralId) {
        List<ElementCount> composition = CompositionStore.get(oreId);
        List<ElementCount> mineral = CompositionStore.get(mineralId);
        if (table == null || composition.isEmpty()) {
            return 0.0;
        }
        if (!mineral.isEmpty()) {
            double[] centroid = centroid(table, mineral);
            double[] span = axisSpan(table);
            double weighted = 0.0;
            double total = 0.0;
            for (ElementCount entry : composition) {
                double similarity = similarity(table, entry.elementIndex(), centroid, span);
                weighted += entry.count() * similarity;
                total += entry.count();
            }
            if (total > 0.0) {
                return weighted / total;
            }
        }
        return metalShare(table, composition);
    }

    private static double[] centroid(ElementTable table, List<ElementCount> composition) {
        double[] sum = new double[5];
        double total = 0.0;
        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            sum[0] += entry.count() * element.cohesion();
            sum[1] += entry.count() * element.reactivity();
            sum[2] += entry.count() * element.energy();
            sum[3] += entry.count() * element.affinity();
            sum[4] += entry.count() * element.valence();
            total += entry.count();
        }
        if (total <= 0.0) {
            return sum;
        }
        for (int i = 0; i < sum.length; i++) {
            sum[i] /= total;
        }
        return sum;
    }

    private static double[] axisSpan(ElementTable table) {
        double[] low = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                Double.MAX_VALUE, Double.MAX_VALUE};
        double[] high = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE,
                -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Element element : table.elements()) {
            double[] values = {element.cohesion(), element.reactivity(), element.energy(),
                    element.affinity(), element.valence()};
            for (int i = 0; i < values.length; i++) {
                low[i] = Math.min(low[i], values[i]);
                high[i] = Math.max(high[i], values[i]);
            }
        }
        double[] span = new double[low.length];
        for (int i = 0; i < low.length; i++) {
            span[i] = Math.max(1.0e-6, high[i] - low[i]);
        }
        return span;
    }

    private static double similarity(ElementTable table, int index, double[] centroid,
                                     double[] span) {
        Element element = table.at(index);
        double[] values = {element.cohesion(), element.reactivity(), element.energy(),
                element.affinity(), element.valence()};
        double distance = 0.0;
        for (int i = 0; i < values.length; i++) {
            double diff = (values[i] - centroid[i]) / span[i];
            distance += diff * diff;
        }
        return Math.max(0.0, 1.0 - Math.sqrt(distance));
    }

    private static double metalShare(ElementTable table, List<ElementCount> composition) {
        double[] score = new double[table.elements().size()];
        for (Element element : table.elements()) {
            score[element.index()] = element.cohesion() - element.affinity();
        }
        double[] sorted = score.clone();
        Arrays.sort(sorted);
        double cutoff = sorted[Math.max(0, (int) Math.floor(sorted.length * 0.66))];
        int mineralAtoms = 0;
        int totalAtoms = 0;
        for (ElementCount entry : composition) {
            totalAtoms += entry.count();
            if (score[entry.elementIndex()] >= cutoff) {
                mineralAtoms += entry.count();
            }
        }
        return totalAtoms == 0 ? 0.0 : (double) mineralAtoms / totalAtoms;
    }

    private static boolean isBlockMaterial(Item item) {
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            return false;
        }
        if (block.defaultDestroyTime() > 0.0F) {
            return true;
        }
        var holder = block.builtInRegistryHolder();
        return holder.is(BlockTags.MINEABLE_WITH_PICKAXE) || holder.is(BlockTags.MINEABLE_WITH_AXE)
                || holder.is(BlockTags.MINEABLE_WITH_SHOVEL) || holder.is(BlockTags.MINEABLE_WITH_HOE);
    }

    private static String rejection(Item input, ResourceLocation outputId,
                                    Set<ResourceLocation> smeltsToMineral) {
        Block block = Block.byItem(input);
        if (block == Blocks.AIR) {
            return "not-block";
        }
        if (isBlockMaterial(BuiltInRegistries.ITEM.get(outputId))) {
            return "output-is-block";
        }
        if (!block.builtInRegistryHolder().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return "not-pickaxe";
        }
        if (RecipeIndexHolder.isOutput(BuiltInRegistries.ITEM.getKey(input))) {
            return "craftable-input";
        }
        if (!isMineral(outputId) && !smeltsToMineral.contains(outputId)) {
            return "not-mineral";
        }
        return "unknown";
    }

    private static boolean isOreCandidate(Item input, ResourceLocation outputId,
                                          Set<ResourceLocation> smeltsToMineral) {
        Block block = Block.byItem(input);
        if (block == Blocks.AIR) {
            return false;
        }
        if (isBlockMaterial(BuiltInRegistries.ITEM.get(outputId))) {
            return false;
        }
        if (!block.builtInRegistryHolder().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return false;
        }
        if (RecipeIndexHolder.isOutput(BuiltInRegistries.ITEM.getKey(input))) {
            return false;
        }
        return isMineral(outputId) || smeltsToMineral.contains(outputId);
    }

    public static boolean isMineral(ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return false;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        for (String tag : MineralHolder.get().outputTags()) {
            ResourceLocation tagId = ResourceLocation.tryParse(
                    tag.startsWith("#") ? tag.substring(1) : tag);
            if (tagId == null) {
                continue;
            }
            if (item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tagId))) {
                return true;
            }
        }
        return false;
    }

    public static List<String> summary(Map<ResourceLocation, OreSpec> specs) {
        List<String> samples = new ArrayList<>();
        specs.values().stream()
                .sorted((left, right) -> Double.compare(right.grade(), left.grade()))
                .limit(10)
                .forEach(spec -> samples.add(spec.ore().getPath()
                        + "->" + spec.mineral().getPath()
                        + " g=" + Math.round(spec.grade() * 100) / 100.0));
        return samples;
    }
}

package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class RecipeGraph {
    public record Slot(List<ResourceLocation> candidates) {
    }

    public record Edge(ResourceLocation output, String type, int count, List<Slot> slots,
                       boolean selfReferential, String witness) {
        public double weight() {
            return Math.max(1, count);
        }

        public boolean secondary() {
            return witness != null;
        }
    }

    private static final int MAX_CANDIDATES = 64;

    private static volatile Map<ResourceLocation, List<Edge>> edges = Map.of();
    private static volatile Set<ResourceLocation> sources = Set.of();
    private static final Map<ResourceLocation, Boolean> MULTI_KIND = new java.util.concurrent.ConcurrentHashMap<>();

    private RecipeGraph() {
    }

    public static void build(MinecraftServer server) {
        Map<ResourceLocation, List<Edge>> collected = new TreeMap<>();
        for (var holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            ResourceLocation output = BuiltInRegistries.ITEM.getKey(result.getItem());
            if (output == null) {
                continue;
            }
            List<Slot> slots = new ArrayList<>();
            boolean selfReferential = false;
            if (recipe instanceof SmithingRecipe smithing) {
                for (int kind = 0; kind < 3; kind++) {
                    LinkedHashSet<ResourceLocation> ids = new LinkedHashSet<>();
                    for (Item item : BuiltInRegistries.ITEM) {
                        ItemStack candidate = item.getDefaultInstance();
                        boolean match = kind == 0 ? smithing.isTemplateIngredient(candidate)
                                : kind == 1 ? smithing.isBaseIngredient(candidate)
                                        : smithing.isAdditionIngredient(candidate);
                        if (!match) {
                            continue;
                        }
                        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                        if (id != null) {
                            ids.add(id);
                        }
                        if (ids.size() >= MAX_CANDIDATES) {
                            break;
                        }
                    }
                    if (ids.isEmpty()) {
                        continue;
                    }
                    if (ids.contains(output)) {
                        selfReferential = true;
                    }
                    slots.add(new Slot(List.copyOf(ids)));
                }
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.test(result)) {
                    selfReferential = true;
                }
                ItemStack[] stacks = ingredient.getItems();
                if (stacks.length == 0) {
                    continue;
                }
                LinkedHashSet<ResourceLocation> ids = new LinkedHashSet<>();
                for (ItemStack stack : stacks) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    if (id != null) {
                        ids.add(id);
                    }
                    if (ids.size() >= MAX_CANDIDATES) {
                        break;
                    }
                }
                if (!ids.isEmpty()) {
                    slots.add(new Slot(List.copyOf(ids)));
                }
            }
            if (slots.isEmpty()) {
                continue;
            }
            ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
            collected.computeIfAbsent(output, key -> new ArrayList<>())
                    .add(new Edge(output, typeId == null ? "unknown" : typeId.toString(),
                            Math.max(1, result.getCount()), List.copyOf(slots), selfReferential,
                            witness(output, Math.max(1, result.getCount()), slots)));
        }
        Map<ResourceLocation, List<Edge>> frozen = new LinkedHashMap<>();
        collected.forEach((key, value) -> frozen.put(key, List.copyOf(value)));
        Set<ResourceLocation> used = new LinkedHashSet<>();
        for (List<Edge> list : frozen.values()) {
            for (Edge edge : list) {
                for (Slot slot : edge.slots()) {
                    used.addAll(slot.candidates());
                }
            }
        }
        edges = Collections.unmodifiableMap(new LinkedHashMap<>(frozen));
        sources = Collections.unmodifiableSet(new LinkedHashSet<>(used));
    }

    public static List<Edge> edgesOf(ResourceLocation id) {
        return edges.getOrDefault(id, List.of());
    }

    public static boolean derived(ResourceLocation id) {
        return edges.containsKey(id);
    }

    public static boolean multiKind(ResourceLocation id) {
        return MULTI_KIND.computeIfAbsent(id, RecipeGraph::computeMultiKind);
    }

    private static boolean computeMultiKind(ResourceLocation id) {
        for (Edge edge : edgesOf(id)) {
            if (edge.selfReferential()) {
                continue;
            }
            Set<String> kinds = new HashSet<>();
            for (Slot slot : edge.slots()) {
                for (ResourceLocation candidate : slot.candidates()) {
                    try {
                        kinds.add(MaterialKey.of(candidate).id());
                        break;
                    } catch (RuntimeException | LinkageError ignored) {
                        // candidate without a material key cannot contribute a kind
                    }
                }
                if (kinds.size() > 1) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean ingredient(ResourceLocation id) {
        return sources.contains(id);
    }

    public static int outputCount() {
        return edges.size();
    }

    public static long fingerprint() {
        long hash = 17L;
        for (Map.Entry<ResourceLocation, List<Edge>> entry : edges.entrySet()) {
            hash = hash * 31L + entry.getKey().toString().hashCode();
            for (Edge edge : entry.getValue()) {
                hash = hash * 31L + (edge.witness() == null ? 0L : edge.witness().hashCode());
                for (Slot slot : edge.slots()) {
                    hash = hash * 31L + slot.candidates().size();
                    for (ResourceLocation candidate : slot.candidates()) {
                        hash = hash * 31L + candidate.toString().hashCode();
                    }
                }
            }
        }
        return hash;
    }

    public static Map<ResourceLocation, List<Edge>> edges() {
        return edges;
    }

    private static String witness(ResourceLocation output, int count, List<Slot> slots) {
        String outputClass = blockClass(BuiltInRegistries.ITEM.get(output));
        String outputMaterial = materialSignature(BuiltInRegistries.ITEM.get(output));
        String kind = null;
        try {
            kind = MaterialKey.of(output).id();
        } catch (RuntimeException | LinkageError ignored) {
            kind = null;
        }
        boolean pure = count == 1 && slots.size() == 1;
        List<List<String>> slotKinds = new ArrayList<>();
        List<List<String>> slotClasses = new ArrayList<>();
        List<List<String>> slotMaterials = new ArrayList<>();
        List<List<String>> slotPaths = new ArrayList<>();
        for (Slot slot : slots) {
            List<String> kinds = new ArrayList<>();
            List<String> classes = new ArrayList<>();
            List<String> materials = new ArrayList<>();
            List<String> paths = new ArrayList<>();
            for (ResourceLocation candidate : slot.candidates()) {
                Item item = BuiltInRegistries.ITEM.get(candidate);
                try {
                    kinds.add(MaterialKey.of(candidate).id());
                } catch (RuntimeException | LinkageError error) {
                    kinds.add("");
                }
                classes.add(blockClass(item));
                materials.add(materialSignature(item));
                paths.add(candidate.toString());
            }
            slotKinds.add(kinds);
            slotClasses.add(classes);
            slotMaterials.add(materials);
            slotPaths.add(paths);
        }
        for (int slot = 0; slot < slotPaths.size(); slot++) {
            List<String> paths = slotPaths.get(slot);
            for (int i = 0; i < paths.size(); i++) {
                if (pure && kind != null && kind.equals(slotKinds.get(slot).get(i))) {
                    return paths.get(i);
                }
                if (outputClass != null && outputClass.equals(slotClasses.get(slot).get(i))) {
                    return paths.get(i);
                }
                if (outputMaterial != null && outputMaterial.equals(slotMaterials.get(slot).get(i))) {
                    return paths.get(i);
                }
            }
        }
        return null;
    }

    static String materialSignature(Item item) {
        if (item == null) {
            return null;
        }
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            return null;
        }
        var sound = block.defaultBlockState().getSoundType().getBreakSound();
        ResourceLocation soundId = BuiltInRegistries.SOUND_EVENT.getKey(sound);
        return block.defaultDestroyTime() + "|" + (soundId == null ? "?" : soundId);
    }

    public static String blockClass(Item item) {
        if (item == null) {
            return null;
        }
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            return null;
        }
        return block.getClass().getName();
    }

    static String witnessOf(String outputKind, String outputClass, boolean pure,
                            List<List<String>> slotKinds, List<List<String>> slotClasses,
                            List<List<String>> slotPaths) {
        for (int slot = 0; slot < slotKinds.size(); slot++) {
            List<String> kinds = slotKinds.get(slot);
            List<String> classes = slotClasses.get(slot);
            List<String> paths = slotPaths.get(slot);
            for (int i = 0; i < paths.size(); i++) {
                if (pure && outputKind != null && outputKind.equals(kinds.get(i))) {
                    return paths.get(i);
                }
                if (outputClass != null && outputClass.equals(classes.get(i))) {
                    return paths.get(i);
                }
            }
        }
        return null;
    }

    public static boolean hasSingleCraftingSlot(ResourceLocation id) {
        for (Edge edge : edgesOf(id)) {
            if (edge.selfReferential()) {
                continue;
            }
            if (edge.type().contains("crafting") && edge.slots().size() == 1) {
                return true;
            }
        }
        return false;
    }

    public static List<Edge> primaryEdges(ResourceLocation id) {
        List<Edge> primary = new ArrayList<>();
        for (Edge edge : edgesOf(id)) {
            if (!edge.selfReferential() && !edge.secondary()) {
                primary.add(edge);
            }
        }
        return primary;
    }

    public static void clear() {
        edges = Map.of();
        sources = Set.of();
        MULTI_KIND.clear();
    }
}

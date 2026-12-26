package com.agsl.elesora.binding;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class RecipeGraph {
    public static final int MAX_CANDIDATES = 64;
    private static final Map<ResourceLocation, Boolean> MULTI_KIND = new ConcurrentHashMap<>();
    private static volatile Map<ResourceLocation, List<Edge>> edges = Map.of();
    private static volatile Set<ResourceLocation> sources = Set.of();
    private static volatile List<DynamicRecipe> dynamic = List.of();
    private static volatile Map<ResourceLocation, Replica> replicas = Map.of();

    private RecipeGraph() {
    }

    public static void clearCompiled() {
        edges = Map.of();
        sources = Set.of();
        dynamic = List.of();
        replicas = Map.of();
        MULTI_KIND.clear();
        SubstanceGroups.clear();
    }

    public static void build(MinecraftServer server) {
        Map<ResourceLocation, List<Edge>> collected = new TreeMap<>();
        var deferred = new ArrayList<DynamicRecipe>();
        var copyCandidates = new TreeMap<ResourceLocation,List<Replica>>();
        List<RecipeHolder<?>> ordered = new ArrayList<>(server.getRecipeManager().getRecipes());
        ordered.sort(Comparator.comparing(holder -> holder.id().toString()));
        for (var holder : ordered) {
            Recipe<?> recipe = holder.value();
            if (recipe.isSpecial()) {
                ItemStack advertised = recipe.getResultItem(server.registryAccess());
                deferred.add(new DynamicRecipe(holder.id(), BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()),
                        advertised.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(advertised.getItem())));
                continue;
            }
            ItemStack result = staticResult(recipe, server.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            ResourceLocation output = BuiltInRegistries.ITEM.getKey(result.getItem());
            List<Slot> slots = new ArrayList<>();
            boolean selfReferential = false;
            if (recipe instanceof SmithingRecipe smithing) {
                for (int kind = 1; kind <= 2; kind++) {
                    LinkedHashSet<ResourceLocation> ids = new LinkedHashSet<>();
                    for (Item item : BuiltInRegistries.ITEM) {
                        ItemStack candidate = item.getDefaultInstance();
                        boolean match = kind == 1 ? smithing.isBaseIngredient(candidate)
                                : smithing.isAdditionIngredient(candidate);
                        if (!match) {
                            continue;
                        }
                        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                        ids.add(id);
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
            } else {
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
                        ids.add(id);
                        if (ids.size() >= MAX_CANDIDATES) {
                            break;
                        }
                    }
                    slots.add(new Slot(List.copyOf(ids)));
                }
            }
            if (selfReferential && result.getItem() instanceof SmithingTemplateItem
                    && (recipe.getClass() == ShapedRecipe.class || recipe.getClass() == ShapelessRecipe.class)
                    && !slots.isEmpty() && slots.stream().flatMap(slot -> slot.candidates().stream())
                    .noneMatch(id -> BuiltInRegistries.ITEM.get(id).hasCraftingRemainingItem())) {
                replica(holder.id(),output,result.getCount(),slots).ifPresent(copy ->
                        copyCandidates.computeIfAbsent(output,key->new ArrayList<>()).add(copy));
            }
            if (slots.isEmpty() || selfReferential) {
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
        dynamic = List.copyOf(deferred);
        var accepted = new TreeMap<ResourceLocation,Replica>();
        copyCandidates.forEach((id,candidates) -> {
            if (candidates.size()==1) accepted.put(id,candidates.getFirst());
        });
        replicas = Collections.unmodifiableMap(accepted);
        sources = Collections.unmodifiableSet(new LinkedHashSet<>(used));
        MULTI_KIND.clear();
        SubstanceGroups.clear();
    }

    public static ItemStack staticResult(Recipe<?> recipe, HolderLookup.Provider access) {
        return staticEvidence(recipe.isSpecial(), () -> recipe.getResultItem(access)).orElse(ItemStack.EMPTY);
    }

    static <T> Optional<T> staticEvidence(boolean dynamic, java.util.function.Supplier<T> advertised) {
        return dynamic ? Optional.empty() : Optional.ofNullable(advertised.get());
    }

    public record Replica(ResourceLocation recipe, ResourceLocation target, List<Slot> netSlots) {
        public Replica {
            netSlots = List.copyOf(netSlots);
        }
        public List<ResourceLocation> netInputs() {
            return netSlots.stream().filter(slot -> slot.candidates().size()==1)
                    .map(slot -> slot.candidates().getFirst()).sorted().toList();
        }
        public boolean exactInputs() {
            return netSlots.stream().allMatch(slot -> slot.candidates().size()==1);
        }
    }

    static Optional<Replica> replica(ResourceLocation recipe, ResourceLocation target, int count, List<Slot> slots) {
        if (recipe == null || target == null || count != 2 || slots == null || slots.size() < 2
                || slots.size() > 9 || slots.stream().anyMatch(slot -> slot.candidates().isEmpty()
                || slot.candidates().size()>MAX_CANDIDATES)) return Optional.empty();
        var originals=slots.stream().filter(slot -> slot.candidates().contains(target)).toList();
        if (originals.size()!=1 || originals.getFirst().candidates().size()!=1) return Optional.empty();
        var net = slots.stream().filter(slot -> !slot.candidates().contains(target))
                .map(slot -> new Slot(slot.candidates().stream().distinct().sorted().toList()))
                .sorted(Comparator.comparing(slot -> slot.candidates().toString())).toList();
        return net.isEmpty() ? Optional.empty() : Optional.of(new Replica(recipe,target,net));
    }

    public static Map<ResourceLocation,Replica> replicas() { return replicas; }

    public record DynamicRecipe(ResourceLocation id, ResourceLocation serializer, ResourceLocation advertised) {}

    public static List<DynamicRecipe> dynamicRecipes() {
        return dynamic;
    }

    public static Map<ResourceLocation, ResourceLocation> reversiblePacking() {
        Map<ResourceLocation, ResourceLocation> packed = new TreeMap<>();
        for (var entry : edges.entrySet()) {
            ResourceLocation output = entry.getKey();
            Set<ResourceLocation> inputs = new TreeSet<>();
            for (Edge edge : entry.getValue()) {
                int units = edge.slots().size();
                if (edge.selfReferential() || edge.count() != 1 || units < 2) {
                    continue;
                }
                Slot first = edge.slots().getFirst();
                if (first.candidates().size() != 1 || !edge.slots().stream().allMatch(first::equals)) {
                    continue;
                }
                ResourceLocation input = first.candidates().getFirst();
                if (!input.equals(output) && edgesOf(input).stream()
                        .anyMatch(reverse -> !reverse.selfReferential() && reverse.type().equals(edge.type())
                                && reverse.count() == units && reverse.slots().size() == 1
                                && reverse.slots().getFirst().candidates().equals(List.of(output)))) {
                    inputs.add(input);
                }
            }
            if (inputs.size() == 1) {
                packed.put(output, inputs.iterator().next());
            }
        }
        return Collections.unmodifiableMap(packed);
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
                        kinds.add(MaterialIdentity.of(candidate));
                        break;
                    } catch (RuntimeException | LinkageError ignored) {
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
                hash = hash * 31L + (edge.type() == null ? 0 : edge.type().hashCode());
                hash = hash * 31L + edge.count();
                hash = hash * 31L + (edge.selfReferential() ? 1L : 0L);
                for (Slot slot : edge.slots()) {
                    hash = hash * 31L + slot.candidates().size();
                    for (ResourceLocation candidate : slot.candidates()) {
                        hash = hash * 31L + candidate.toString().hashCode();
                    }
                }
            }
        }
        for (var recipe : dynamic) {
            hash = hash * 31L + recipe.id().toString().hashCode();
            hash = hash * 31L + (recipe.serializer() == null ? 0 : recipe.serializer().toString().hashCode());
            hash = hash * 31L + (recipe.advertised() == null ? 0 : recipe.advertised().toString().hashCode());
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
            kind = MaterialIdentity.of(output);
        } catch (RuntimeException | LinkageError ignored) {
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
                    kinds.add(MaterialIdentity.of(candidate));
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
        String matched = witnessOf(kind, outputClass, pure, slotKinds, slotClasses, slotPaths);
        if (matched != null) {
            return matched;
        }
        for (int slot = 0; slot < slotPaths.size(); slot++) {
            List<String> paths = slotPaths.get(slot);
            for (int i = 0; i < paths.size(); i++) {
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
}

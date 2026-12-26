package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.MaterialClasses;
import com.agsl.elesora.binding.MaterialClassesHolder;
import com.agsl.elesora.binding.MineralHolder;
import com.agsl.elesora.binding.RecipeIndexHolder;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.util.RandomSource;

import java.util.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public final class OreView {
    private static final int SAMPLES = 16;
    private static final List<String> REJECTIONS = new ArrayList<>();

    private OreView() {
    }

    public static List<String> rejections() {
        return List.copyOf(REJECTIONS);
    }

    private record OreCand(ResourceLocation ore, ResourceLocation mineral) {
    }

    private static List<OreCand> candidates(MinecraftServer server, List<String> rejections) {
        Map<ResourceLocation, Set<ResourceLocation>> results = new TreeMap<>();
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
            ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(result.getItem());
            for (var stack : stacks) {
                Item input = stack.getItem();
                ResourceLocation inputId = BuiltInRegistries.ITEM.getKey(input);
                String reason = rejection(input, outputId, smeltsToMineral);
                if (reason != null) {
                    if (rejections.size() < 40) {
                        rejections.add(inputId.getPath() + "->" + outputId.getPath() + " " + reason);
                    }
                    continue;
                }
                results.computeIfAbsent(inputId, key -> new TreeSet<>()).add(outputId);
            }
        }
        List<OreCand> agreed = new ArrayList<>();
        for (var entry : results.entrySet()) {
            if (entry.getValue().size() == 1) {
                agreed.add(new OreCand(entry.getKey(), entry.getValue().iterator().next()));
            } else if (rejections.size() < 40) {
                rejections.add(entry.getKey() + " incompatible mineral outputs " + entry.getValue());
            }
        }
        return List.copyOf(agreed);
    }

    public static Set<ResourceLocation> oreIds(MinecraftServer server) {
        var result = new TreeSet<ResourceLocation>();
        for (var cand : candidates(server, new ArrayList<>())) {
            result.add(cand.ore());
        }
        return Collections.unmodifiableSet(result);
    }

    public static Map<ResourceLocation, OreSpec> collect(MinecraftServer server) {
        Map<ResourceLocation, OreSpec> specs = new LinkedHashMap<>();
        REJECTIONS.clear();
        for (var cand : candidates(server, REJECTIONS)) {
            var inputId = cand.ore();
            var outputId = cand.mineral();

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
                    Math.max(0.02, Math.min(0.98, grade)), drop.count(), drop.item()));
        }
        return Map.copyOf(specs);
    }

    public record FrozenObservation(ResourceLocation ore, ResourceLocation refined, ResourceLocation drop,
                                    double expectedDropCount, OptionalDouble modeledDropMassRatio,
                                    Optional<String> deposit, OptionalDouble frozenGrade, String status) {}

    public static List<FrozenObservation> frozenObservations(MinecraftServer server) {
        var rows = new ArrayList<FrozenObservation>();
        for (var cand : candidates(server, new ArrayList<>())) {
            var drop = expectedDrop(server, cand.ore());
            var bundle = BundleHolder.bundleOf(cand.ore());
            String refined = SubstanceGroups.canonical(cand.mineral()).toString();
            String deposit = drop.item() == null || drop.item().equals(cand.ore()) ? refined
                    : SubstanceGroups.canonical(drop.item()).toString();
            var grade = drop.count() > 0 && drop.item() != null ? frozenGrade(bundle, deposit) : OptionalDouble.empty();
            if (grade.isEmpty() && !deposit.equals(refined) && drop.count() > 0 && drop.item() != null) {
                var refinedGrade = frozenGrade(bundle, refined);
                if (refinedGrade.isPresent()) {
                    deposit = refined;
                    grade = refinedGrade;
                }
            }
            double oreMass = BindingSolver.resolve(cand.ore()).mass();
            double ratio = oreMass > 0 && drop.count() > 0 ? drop.mass() / oreMass : Double.NaN;
            var massRatio = Double.isFinite(ratio) && ratio > 0 ? OptionalDouble.of(ratio) : OptionalDouble.empty();
            String status = grade.isEmpty() ? "UNVERIFIED_FROZEN_DEPOSIT"
                    : !deposit.equals(refined) ? "FROZEN_RAW_DEPOSIT" : "FROZEN_REFINED_REFERENCE";
            rows.add(new FrozenObservation(cand.ore(), cand.mineral(), drop.item(), drop.count(), massRatio,
                    grade.isPresent() ? Optional.of(deposit) : Optional.empty(), grade, status));
        }
        return List.copyOf(rows);
    }

    static OptionalDouble frozenGrade(Bundle bundle, String deposit) {
        if (bundle == null || bundle.single() || deposit == null || !bundle.fractions().containsKey(deposit)) {
            return OptionalDouble.empty();
        }
        double fraction = bundle.fractionOf(deposit);
        double total = bundle.fractions().values().stream().mapToDouble(Double::doubleValue).sum();
        return Double.isFinite(fraction) && fraction > 0 && fraction < 1
                && bundle.fractions().values().stream().allMatch(value -> Double.isFinite(value) && value > 0)
                && Math.abs(total - 1.0) < 1.0e-9 ? OptionalDouble.of(fraction) : OptionalDouble.empty();
    }

    public static Map<ResourceLocation, OreSpec> collectFrozen(MinecraftServer server) {
        var result = new TreeMap<ResourceLocation, OreSpec>();
        for (var row : frozenObservations(server)) {
            if (row.frozenGrade().isPresent()) {
                result.put(row.ore(), new OreSpec(row.ore(), row.refined(), row.frozenGrade().getAsDouble(),
                        row.expectedDropCount(), row.drop()));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public static void writeFrozenObservations(MinecraftServer server, Path directory) throws IOException {
        var rows = new ArrayList<String>();
        rows.add("ore\trefined\tdrop\tstatus\tdeposit_component\tfrozen_bundle_fraction\tmodel_drop_count\tmodel_drop_mass_ratio");
        for (var row : frozenObservations(server)) {
            rows.add(String.join("\t", row.ore().toString(), row.refined().toString(),
                    row.drop() == null ? "" : row.drop().toString(), row.status(), row.deposit().orElse(""),
                    row.frozenGrade().isPresent() ? Double.toString(row.frozenGrade().getAsDouble()) : "",
                    Double.toString(row.expectedDropCount()),
                    row.modeledDropMassRatio().isPresent() ? Double.toString(row.modeledDropMassRatio().getAsDouble()) : ""));
        }
        Files.write(directory.resolve("bind_ore_reference.tsv"), rows);
    }

    private static Drop expectedDrop(MinecraftServer server, ResourceLocation oreId) {
        ServerLevel level = server.getLevel(ServerLevel.OVERWORLD);
        if (level == null) {
            return new Drop(0.0, 0.0, null);
        }
        ResourceLocation tableId = ResourceLocation.fromNamespaceAndPath(oreId.getNamespace(),
                "blocks/" + oreId.getPath());
        LootTable table = server.reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, tableId));
        if (table == LootTable.EMPTY) {
            return new Drop(0.0, 0.0, null);
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withParameter(LootContextParams.BLOCK_STATE,
                        Block.byItem(BuiltInRegistries.ITEM.get(oreId)).defaultBlockState())
                .create(LootContextParamSets.BLOCK);
        double mass = 0.0;
        double count = 0.0;
        var items = new TreeSet<ResourceLocation>();
        var random = RandomSource.create(sampleSeed(level.getSeed(), oreId));
        for (int i = 0; i < SAMPLES; i++) {
            for (ItemStack drop : table.getRandomItems(params, random)) {
                if (!drop.isEmpty()) {
                    items.add(BuiltInRegistries.ITEM.getKey(drop.getItem()));
                }
                mass += BindingSolver.resolve(BuiltInRegistries.ITEM.getKey(drop.getItem())).mass()
                        * drop.getCount();
                count += drop.getCount();
            }
        }
        return new Drop(mass / SAMPLES, count / SAMPLES, items.size() == 1 ? items.iterator().next() : null);
    }

    public static long sampleSeed(long worldSeed, ResourceLocation ore) {
        long seed = 0xcbf29ce484222325L ^ worldSeed;
        for (byte value : ore.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            seed = (seed ^ (value & 0xffL)) * 0x100000001b3L;
        }
        return seed;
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
        double[] low = { Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                Double.MAX_VALUE, Double.MAX_VALUE };
        double[] high = { -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE,
                -Double.MAX_VALUE, -Double.MAX_VALUE };
        for (Element element : table.elements()) {
            double[] values = { element.cohesion(), element.reactivity(), element.energy(),
                    element.affinity(), element.valence() };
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
        double[] values = { element.cohesion(), element.reactivity(), element.energy(),
                element.affinity(), element.valence() };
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
        MaterialClasses classes = MaterialClassesHolder.get();
        return !"none".equals(classes.blockTool(block));
    }

    private static boolean mineableWithPickaxe(Block block) {
        return "pickaxe".equals(MaterialClassesHolder.get().blockTool(block));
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
        if (!mineableWithPickaxe(block)) {
            return "not-pickaxe";
        }
        if (RecipeIndexHolder.isOutput(BuiltInRegistries.ITEM.getKey(input))) {
            return "craftable-input";
        }
        if (!isMineral(outputId) && !smeltsToMineral.contains(outputId)) {
            return "not-mineral";
        }
        return null;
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

    public record OreSpec(ResourceLocation ore, ResourceLocation mineral, double grade,
            double dropCount, ResourceLocation drop) {
        public OreSpec(ResourceLocation ore, ResourceLocation mineral, double grade, double dropCount) {
            this(ore, mineral, grade, dropCount, null);
        }
    }

    private record Drop(double mass, double count, ResourceLocation item) {
    }
}

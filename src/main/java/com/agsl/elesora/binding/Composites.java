package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.compile.BindingSolver;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

public final class Composites {
    private static final int MAX_ATOMS = 8;
    private static final Set<ResourceLocation> APPLIED = ConcurrentHashMap.newKeySet();

    public static boolean applied(ResourceLocation id) {
        return APPLIED.contains(id);
    }

    public record Report(int blocks, int applied, List<String> samples) {
    }

    private Composites() {
    }

    public static Report solve(MinecraftServer server, ElementTable table) {
        APPLIED.clear();
        ServerLevel level = server.getLevel(ServerLevel.OVERWORLD);
        if (level == null) {
            return new Report(0, 0, List.of());
        }
        Map<ResourceLocation, List<ElementCount>> resolved = new LinkedHashMap<>();
        List<String> samples = new ArrayList<>();
        int checked = 0;
        int applied = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id) || RecipeGraph.derived(id)
                    || CompositionSolver.forced(id) != null) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            Block block;
            try {
                block = Block.byItem(item);
            } catch (RuntimeException | LinkageError error) {
                continue;
            }
            if (block == Blocks.AIR) {
                continue;
            }
            Bundle bundle = BundleHolder.bundleOf(id);
            if (bundle != null && bundle.fractions().size() > 1) {
                continue;
            }
            List<ElementCount> own = CompositionStore.get(id);
            if (own.isEmpty()) {
                continue;
            }
            checked++;
            ResourceLocation host = host(server, level, id, block);
            if (host == null) {
                continue;
            }
            List<ElementCount> hostComposition = CompositionStore.get(host);
            if (hostComposition.isEmpty()) {
                hostComposition = resolved.get(host);
            }
            if (hostComposition.isEmpty()) {
                continue;
            }
            if (!covers(own, hostComposition)) {
                continue;
            }
            List<ElementCount> merged = overlay(table, id, host, own, hostComposition);
            if (merged.isEmpty()) {
                continue;
            }
            resolved.put(id, merged);
            APPLIED.add(id);
            applied++;
            if (samples.size() < 6) {
                samples.add(id.getPath() + " " + CompositionSolver.formula(table, merged)
                        + " of " + host.getPath());
            }
        }
        resolved.forEach(CompositionSolver::force);
        return new Report(checked, applied, List.copyOf(samples));
    }

    static ResourceLocation host(MinecraftServer server, ServerLevel level, ResourceLocation id, Block block) {
        Map<ResourceLocation, Double> drops = drops(server, level, id, block);
        if (drops.size() != 1) {
            return null;
        }
        ResourceLocation host = drops.keySet().iterator().next();
        return host.equals(id) ? null : host;
    }

    static Map<ResourceLocation, Double> drops(MinecraftServer server, ServerLevel level,
                                               ResourceLocation id, Block block) {
        ResourceLocation tableId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                "blocks/" + id.getPath());
        LootTable table = server.reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, tableId));
        if (table == LootTable.EMPTY) {
            return Map.of();
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(level.getSharedSpawnPos()))
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.NETHERITE_PICKAXE))
                .withParameter(LootContextParams.BLOCK_STATE, block.defaultBlockState())
                .create(LootContextParamSets.BLOCK);
        Map<ResourceLocation, Double> counts = new LinkedHashMap<>();
        int samples = 0;
        for (int attempt = 0; attempt < 4; attempt++) {
            samples++;
            for (ItemStack stack : table.getRandomItems(params)) {
                if (stack.isEmpty()) {
                    continue;
                }
                ResourceLocation dropId = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (dropId != null) {
                    counts.merge(dropId, (double) stack.getCount(), Double::sum);
                }
            }
        }
        if (samples <= 0) {
            return Map.of();
        }
        Map<ResourceLocation, Double> average = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Double> entry : counts.entrySet()) {
            average.put(entry.getKey(), entry.getValue() / samples);
        }
        return average;
    }

    private static List<ElementCount> overlay(ElementTable table, ResourceLocation id, ResourceLocation hostId,
                                              List<ElementCount> own, List<ElementCount> host) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (ElementCount count : host) {
            counts.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        int overlay = signature(table, id, hostId, own);
        if (overlay < 0) {
            return List.of();
        }
        counts.merge(overlay, 1, Integer::sum);
        return normalise(counts);
    }

    private static int signature(ElementTable table, ResourceLocation id, ResourceLocation hostId,
                                 List<ElementCount> own) {
        List<Integer> candidates = new ArrayList<>();
        for (var element : table.elements()) {
            boolean inHost = false;
            for (ElementCount count : own) {
                if (count.elementIndex() == element.index()) {
                    inHost = true;
                    break;
                }
            }
            if (!inHost) {
                candidates.add(element.index());
            }
        }
        if (candidates.isEmpty()) {
            return -1;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            ResourceLocation source = SourceBlocks.blockOf(id);
            if (source != null) {
                block = BuiltInRegistries.BLOCK.get(source);
            }
        }
        int colour = 0;
        if (block != Blocks.AIR) {
            colour = block.defaultMapColor()
                    .calculateRGBColor(MapColor.Brightness.NORMAL);
        }
        int mix = Math.floorMod(MaterialKey.tagHash(item) * 31
                + (colour & 0xFF) * 7 + ((colour >> 8) & 0xFF) * 3 + ((colour >> 16) & 0xFF),
                candidates.size());
        return candidates.get(mix);
    }

    private static boolean covers(List<ElementCount> own, List<ElementCount> host) {
        for (ElementCount count : host) {
            if (!contains(own, count.elementIndex())) {
                return false;
            }
        }
        return true;
    }

    private static boolean contains(List<ElementCount> composition, int element) {
        for (ElementCount count : composition) {
            if (count.elementIndex() == element) {
                return true;
            }
        }
        return false;
    }

    private static List<ElementCount> normalise(Map<Integer, Integer> counts) {
        int total = 0;
        for (int value : counts.values()) {
            total += value;
        }
        Map<Integer, Integer> scaled = counts;
        if (total > MAX_ATOMS) {
            scaled = new TreeMap<>();
            double scale = (double) MAX_ATOMS / total;
            for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
                scaled.put(entry.getKey(), Math.max(1, (int) Math.round(entry.getValue() * scale)));
            }
        }
        List<ElementCount> result = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : scaled.entrySet()) {
            result.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(result);
    }
}

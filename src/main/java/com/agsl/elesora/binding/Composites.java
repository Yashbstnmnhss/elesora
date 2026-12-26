package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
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
import net.minecraft.util.RandomSource;
import com.agsl.elesora.binding.compile.MineralLineage;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class Composites {
    private static final Set<ResourceLocation> APPLIED = ConcurrentHashMap.newKeySet();

    private Composites() {
    }

    public static boolean applied(ResourceLocation id) {
        return APPLIED.contains(id);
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
            if (!MineralLineage.contains(own, hostComposition)) {
                continue;
            }
            List<ElementCount> merged = retainedAssembly(own, hostComposition);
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
        ItemStack tool = MaterialClassesHolder.get().bestTool("pickaxe");
        if (tool.isEmpty()) {
            return Map.of();
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(level.getSharedSpawnPos()))
                .withParameter(LootContextParams.TOOL, tool)
                .withParameter(LootContextParams.BLOCK_STATE, block.defaultBlockState())
                .create(LootContextParamSets.BLOCK);
        Map<ResourceLocation, Double> counts = new LinkedHashMap<>();
        int samples = 0;
        var random = RandomSource.create(level.getSeed() ^ (long) id.toString().hashCode() * 0x9E3779B97F4A7C15L);
        for (int attempt = 0; attempt < 4; attempt++) {
            samples++;
            for (ItemStack stack : table.getRandomItems(params, random)) {
                if (stack.isEmpty()) {
                    continue;
                }
                ResourceLocation dropId = BuiltInRegistries.ITEM.getKey(stack.getItem());
                counts.merge(dropId, (double) stack.getCount(), Double::sum);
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

    static List<ElementCount> retainedAssembly(List<ElementCount> own, List<ElementCount> host) {
        if (!MineralLineage.contains(own, host) || own.equals(host)) {
            return List.of();
        }
        return new com.agsl.elesora.substance.compound.SpeciesIdentity(own, Optional.empty()).counts();
    }

    public record Report(int blocks, int applied, List<String> samples) {
    }
}

package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.StructureSpec;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.GraphDescriptors;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Porosity {
    private static final Map<String, Double> CACHE = new ConcurrentHashMap<>();

    private Porosity() {
    }

    public static double of(BlockState state) {
        if (state == null || state.isAir()) {
            return 0.0;
        }
        Block block = state.getBlock();
        String key = BuiltInRegistries.BLOCK.getKey(block)
                + ":composition=" + CompositionStore.revision()
                + ":elements=" + ElementTableHolder.revision()
                + ":structure=" + StructureSpec.Holder.revision()
                + ":rules=" + PorosityRules.Holder.revision();
        return CACHE.computeIfAbsent(key, ignored -> compute(block));
    }

    public static void clear() {
        CACHE.clear();
    }

    static int cachedEntries() {
        return CACHE.size();
    }

    private static double compute(Block block) {
        PorosityRules rules = PorosityRules.Holder.get();
        Item item = block.asItem();
        if (item == Items.AIR) {
            return rules.opaque();
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        Binding binding = BindingSolver.resolve(id);
        if (binding.opaque() || binding.formula().isEmpty()) {
            return rules.opaque();
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return rules.opaque();
        }
        List<ElementCount> counts = CompositionStore.get(id);
        if (counts.isEmpty()) {
            return rules.opaque();
        }
        Compound compound = CompoundGenerator.create(table, counts);
        if (compound == null) {
            return rules.opaque();
        }
        MoleculeGraph graph = compound.graph();
        int atoms = Math.max(1, graph.size());
        GraphDescriptors descriptors = GraphDescriptors.of(graph,
                Collections.nCopies(atoms, 1.0));
        double ring = descriptors.ringCount() / (double) atoms;
        double branch = descriptors.branchAtoms() / (double) atoms;
        double packing = Math.max(0.0, Math.min(1.0, descriptors.crowding()));
        StructureKind kind = StructureSpec.Holder.match(id);
        double base = rules.base().getOrDefault(
                kind == null ? StructureKind.AMORPHOUS.name() : kind.name(), 0.0);
        double phi = base + rules.ring() * ring - rules.branch() * branch
                - rules.packing() * packing;
        return Math.max(rules.min(), Math.min(rules.max(), phi));
    }
}

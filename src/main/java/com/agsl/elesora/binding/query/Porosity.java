package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.StructureSpec;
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
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class Porosity {
    private static final Map<String, Double> CACHE = new ConcurrentHashMap<>();
    private static volatile BindingView activeView = BindingView.EMPTY;

    private Porosity() {
    }

    public static double of(BlockState state) {
        if (state == null || state.isAir()) {
            return 0.0;
        }
        BindingView view = activeView();
        Block block = state.getBlock();
        String key = BuiltInRegistries.BLOCK.getKey(block)
                + ":view=" + view.version()
                + ":elements=" + ElementTableHolder.revision()
                + ":structure=" + StructureSpec.Holder.revision()
                + ":rules=" + PorosityRules.Holder.revision();
        return CACHE.computeIfAbsent(key, ignored -> compute(block, view));
    }

    public static void clear() {
        synchronized (Porosity.class) {
            CACHE.clear();
            activeView = BindingView.EMPTY;
        }
    }

    static int cachedEntries() {
        return CACHE.size();
    }

    private static BindingView activeView() {
        long revision = CompositionStore.revision();
        BindingView view = activeView;
        if (view.version() != revision) {
            synchronized (Porosity.class) {
                view = activeView;
                if (view.version() != revision) {
                    view = BindingView.capture(revision);
                    activeView = view;
                }
            }
        }
        return view;
    }

    private static double compute(Block block, BindingView view) {
        PorosityRules rules = PorosityRules.Holder.get();
        Item item = block.asItem();
        if (item == Items.AIR) {
            return rules.opaque();
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        Optional<List<ElementCount>> identity = view.identity(id);
        if (identity.isEmpty() || identity.get().isEmpty()) {
            return rules.opaque();
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return rules.opaque();
        }
        List<ElementCount> counts = identity.get();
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

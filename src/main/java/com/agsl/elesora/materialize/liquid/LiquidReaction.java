package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.Map;

public final class LiquidReaction {
    private LiquidReaction() {
    }

    public static LiquidCell react(ServerLevel level, BlockPos pos, LiquidCell cell,
                                   ElementTable table) {
        if (level == null || table == null || cell.moles().size() < 2) {
            return cell;
        }
        for (FluidRules.ReactionAnchor anchor : FluidRules.get().reactions()) {
            CompositionData left = speciesOf(anchor.a());
            CompositionData right = speciesOf(anchor.b());
            if (left == null || right == null) {
                continue;
            }
            Map.Entry<CompositionData, Double> first = find(cell, left);
            Map.Entry<CompositionData, Double> second = find(cell, right);
            if (first == null || second == null) {
                continue;
            }
            double moles = Math.min(first.getValue(), second.getValue()) * 0.5;
            if (moles <= 1.0e-9) {
                continue;
            }
            inject(level, pos, table, first.getKey(), moles);
            inject(level, pos, table, second.getKey(), moles);
            return cell.remove(first.getKey(), moles).remove(second.getKey(), moles);
        }
        return cell;
    }

    private static void inject(ServerLevel level, BlockPos pos, ElementTable table,
                               CompositionData species, double moles) {
        List<ElementCount> counts = species.counts();
        int atoms = 0;
        for (ElementCount count : counts) {
            atoms += count.count();
        }
        String formula = GasSubstance.of(table, counts).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                formula, moles * Math.max(1, atoms), 400.0);
    }

    private static CompositionData speciesOf(String item) {
        ResourceLocation id = ResourceLocation.tryParse(item);
        if (id == null) {
            return null;
        }
        List<ElementCount> counts = CompositionStore.get(id);
        return counts.isEmpty() ? null : new CompositionData("", counts);
    }

    private static Map.Entry<CompositionData, Double> find(LiquidCell cell, CompositionData species) {
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (entry.getKey().counts().equals(species.counts())) {
                return entry;
            }
        }
        return null;
    }
}

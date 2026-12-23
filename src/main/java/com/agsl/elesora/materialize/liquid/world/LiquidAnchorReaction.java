package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class LiquidAnchorReaction {
    private LiquidAnchorReaction() {
    }

    private record AnchorSpecies(CompositionData volatileSpecies, CompositionData partnerSpecies,
                                 FluidRules.ReactionAnchor anchor) {
    }

    public static Set<BlockPos> tick(ServerLevel level, ElementTable table, FluidWorldSavedData data) {
        TreeSet<BlockPos> changed = new TreeSet<>();
        if (level == null || table == null || data == null) {
            return changed;
        }
        LiquidWorld world = data.world();
        Map<BlockPos, FluidContent> snapshot = world.snapshot();
        if (snapshot.isEmpty()) {
            return changed;
        }
        List<AnchorSpecies> anchors = resolve(table);
        if (anchors.isEmpty()) {
            return changed;
        }
        for (BlockPos pos : snapshot.keySet()) {
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                continue;
            }
            FluidContent current = world.cell(pos);
            if (current.empty()) {
                continue;
            }
            for (AnchorSpecies resolved : anchors) {
                double volatileAvailable = current.amounts()
                        .getOrDefault(resolved.volatileSpecies(), 0.0);
                if (!(volatileAvailable > 0.0)) {
                    continue;
                }
                double partnerAvailable = current.amounts()
                        .getOrDefault(resolved.partnerSpecies(), 0.0);
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = pos.relative(direction);
                    if (!level.hasChunkAt(neighbor)) {
                        continue;
                    }
                    partnerAvailable += world.cell(neighbor).amounts()
                            .getOrDefault(resolved.partnerSpecies(), 0.0);
                }
                if (!(partnerAvailable > 0.0)) {
                    continue;
                }
                double fraction = fraction(resolved.anchor(), current.temperature());
                if (!Double.isFinite(fraction) || fraction <= 0.0) {
                    continue;
                }
                double extent = Math.min(volatileAvailable, partnerAvailable) * fraction;
                if (!(extent > 0.0) || !Double.isFinite(extent)) {
                    continue;
                }
                if (!FieldManager.state(level).gasPassage(pos, pos.above())) {
                    continue;
                }
                FluidContent next = current.withAmount(resolved.volatileSpecies(),
                        Math.max(0.0, volatileAvailable - extent));
                GasSubstance gas = GasSubstance.of(table, resolved.volatileSpecies().identity());
                boolean deposited = FieldManager.state(level).gasGrid().tryDeposit(
                        pos.getX(), pos.getY() + 1, pos.getZ(), Map.of(gas, extent),
                        current.temperature(), () -> {
                            data.commit(Map.of(pos, next));
                            return true;
                        });
                if (!deposited) {
                    continue;
                }
                current = world.cell(pos);
                changed.add(pos.immutable());
            }
        }
        return changed;
    }

    private static List<AnchorSpecies> resolve(ElementTable table) {
        List<FluidRules.ReactionAnchor> sorted = new ArrayList<>(FluidRules.get().reactions());
        sorted.sort(Comparator.comparing(FluidRules.ReactionAnchor::a)
                .thenComparing(FluidRules.ReactionAnchor::b)
                .thenComparing(FluidRules.ReactionAnchor::vapor)
                .thenComparingDouble(FluidRules.ReactionAnchor::activationEnergy)
                .thenComparingDouble(FluidRules.ReactionAnchor::rateScale)
                .thenComparingDouble(FluidRules.ReactionAnchor::maxFraction));
        List<AnchorSpecies> resolved = new ArrayList<>();
        for (FluidRules.ReactionAnchor anchor : sorted) {
            if (anchor.reservoirOnly() || anchor.retain() || anchor.vapor() == null) {
                continue;
            }
            boolean vaporB = "b".equalsIgnoreCase(anchor.vapor());
            if (!vaporB && !"a".equalsIgnoreCase(anchor.vapor())) {
                continue;
            }
            ResourceLocation aId = ResourceLocation.tryParse(anchor.a());
            ResourceLocation bId = ResourceLocation.tryParse(anchor.b());
            if (aId == null || bId == null) {
                continue;
            }
            CompositionData first = WaterSpecies.fromItem(aId, table);
            CompositionData second = WaterSpecies.fromItem(bId, table);
            if (first.empty() || second.empty()) {
                continue;
            }
            resolved.add(new AnchorSpecies(vaporB ? second : first, vaporB ? first : second, anchor));
        }
        return resolved;
    }

    private static double fraction(FluidRules.ReactionAnchor anchor, double temperature) {
        double rate = FreeEnergy.rate(anchor.activationEnergy(), Math.max(1.0, temperature),
                ThermoHolder.get());
        return Math.clamp(rate * anchor.rateScale(), 0.0,
                Math.clamp(anchor.maxFraction(), 0.0, 1.0));
    }
}

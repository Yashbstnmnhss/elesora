package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ExtractionRules;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class LiquidAnchorReaction {
    private LiquidAnchorReaction() {
    }

    private record AnchorSpecies(CompositionData volatileSpecies, CompositionData partnerSpecies,
                                 FluidRules.ReactionAnchor anchor, ResourceLocation partnerFluid) {
    }

    private record SynthesisAnchor(CompositionData first, CompositionData second,
                                   CompositionData product, FluidRules.ReactionAnchor anchor) {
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
        List<SynthesisAnchor> syntheses = resolveSynthesis(table);
        if (anchors.isEmpty() && syntheses.isEmpty()) {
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
                double partnerAvailable = resolved.anchor().reservoirOnly() ? 0.0
                        : current.amounts().getOrDefault(resolved.partnerSpecies(), 0.0);
                boolean boundary = false;
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = pos.relative(direction);
                    if (!level.hasChunkAt(neighbor) || level.isOutsideBuildHeight(neighbor)) {
                        continue;
                    }
                    FluidContent neighborCell = world.cell(neighbor);
                    if (!neighborCell.empty()) {
                        if (!resolved.anchor().reservoirOnly()) {
                            partnerAvailable += neighborCell.amounts()
                                    .getOrDefault(resolved.partnerSpecies(), 0.0);
                        }
                    } else if (resolved.partnerFluid() != null
                            && hasFluid(level, neighbor, resolved.partnerFluid())) {
                        boundary = true;
                    }
                }
                if (boundary) {
                    partnerAvailable = Math.max(partnerAvailable, volatileAvailable);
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
                BlockPos vent = LiquidGasAccess.vent(level, pos);
                if (vent == null) {
                    continue;
                }
                FluidContent next = current.withAmount(resolved.volatileSpecies(),
                        Math.max(0.0, volatileAvailable - extent));
                GasSubstance gas = GasSubstance.of(table, resolved.volatileSpecies().identity());
                boolean deposited = FieldManager.state(level).gasGrid().tryDeposit(
                        vent.getX(), vent.getY(), vent.getZ(), Map.of(gas, extent),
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
            for (SynthesisAnchor synth : syntheses) {
                current = world.cell(pos);
                if (current.empty()) {
                    break;
                }
                double firstAvailable = current.amounts()
                        .getOrDefault(synth.first(), 0.0);
                double secondAvailable = current.amounts()
                        .getOrDefault(synth.second(), 0.0);
                if (!(firstAvailable > 0.0) || !(secondAvailable > 0.0)) {
                    continue;
                }
                double fraction = fraction(synth.anchor(), current.temperature());
                if (!Double.isFinite(fraction) || fraction <= 0.0) {
                    continue;
                }
                double productAvailable = current.amounts()
                        .getOrDefault(synth.product(), 0.0);
                double denominator = Math.max(1.0e-9, firstAvailable
                        + (synth.first().equals(synth.second()) ? 0.0 : secondAvailable));
                double load = productAvailable / denominator;
                double equilibrium = ExtractionRules.Holder.get().equilibriumRatio();
                if (equilibrium > 0.0) {
                    fraction *= Math.max(0.0, 1.0 - load / equilibrium);
                }
                if (!Double.isFinite(fraction) || fraction <= 0.0) {
                    continue;
                }
                double limit = synth.first().equals(synth.second())
                        ? firstAvailable / 2.0 : Math.min(firstAvailable, secondAvailable);
                double extent = limit * fraction;
                if (!(extent > 0.0) || !Double.isFinite(extent)) {
                    continue;
                }
                FluidContent next = current.withAmount(synth.first(),
                        Math.max(0.0, firstAvailable - extent));
                double secondLeft = next.amounts().getOrDefault(synth.second(), 0.0);
                next = next.withAmount(synth.second(), Math.max(0.0, secondLeft - extent));
                double productLeft = next.amounts().getOrDefault(synth.product(), 0.0);
                next = next.withAmount(synth.product(), productLeft + extent);
                data.commit(Map.of(pos, next));
                changed.add(pos.immutable());
            }
        }
        return changed;
    }

    private static List<AnchorSpecies> resolve(ElementTable table) {
        FluidRules rules = FluidRules.get();
        Map<String, ResourceLocation> fluidByItem = new LinkedHashMap<>();
        for (FluidRules.Anchor anchor : rules.anchors().values()) {
            ResourceLocation fluid = ResourceLocation.tryParse(anchor.fluid());
            if (anchor.item() != null && fluid != null) {
                fluidByItem.putIfAbsent(anchor.item(), fluid);
            }
        }
        List<FluidRules.ReactionAnchor> sorted = new ArrayList<>(rules.reactions());
        sorted.sort(Comparator.comparing(FluidRules.ReactionAnchor::a)
                .thenComparing(FluidRules.ReactionAnchor::b)
                .thenComparing(FluidRules.ReactionAnchor::vapor)
                .thenComparingDouble(FluidRules.ReactionAnchor::activationEnergy)
                .thenComparingDouble(FluidRules.ReactionAnchor::rateScale)
                .thenComparingDouble(FluidRules.ReactionAnchor::maxFraction));
        List<AnchorSpecies> resolved = new ArrayList<>();
        for (FluidRules.ReactionAnchor anchor : sorted) {
            if (anchor.retain() || anchor.vapor() == null) {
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
            String partnerItem = vaporB ? anchor.a() : anchor.b();
            resolved.add(new AnchorSpecies(vaporB ? second : first, vaporB ? first : second,
                    anchor, fluidByItem.get(partnerItem)));
        }
        return resolved;
    }

    private static List<SynthesisAnchor> resolveSynthesis(ElementTable table) {
        List<FluidRules.ReactionAnchor> sorted = new ArrayList<>(FluidRules.get().reactions());
        sorted.sort(Comparator.comparing(FluidRules.ReactionAnchor::a)
                .thenComparing(FluidRules.ReactionAnchor::b)
                .thenComparing(FluidRules.ReactionAnchor::vapor)
                .thenComparingDouble(FluidRules.ReactionAnchor::activationEnergy)
                .thenComparingDouble(FluidRules.ReactionAnchor::rateScale)
                .thenComparingDouble(FluidRules.ReactionAnchor::maxFraction));
        List<SynthesisAnchor> resolved = new ArrayList<>();
        for (FluidRules.ReactionAnchor anchor : sorted) {
            if (!anchor.retain() || anchor.reservoirOnly()) {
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
            List<ElementCount> counts = new ArrayList<>(first.counts());
            counts.addAll(second.counts());
            GasSubstance substance = GasSubstance.of(table, counts);
            CompositionData product = new CompositionData(substance.formula(), substance.counts());
            resolved.add(new SynthesisAnchor(first, second, product, anchor));
        }
        return resolved;
    }

    private static boolean hasFluid(ServerLevel level, BlockPos pos, ResourceLocation fluidId) {
        FluidState state = level.getBlockState(pos).getFluidState();
        if (state.isEmpty()) {
            return false;
        }
        Fluid expected = BuiltInRegistries.FLUID.getOptional(fluidId).orElse(null);
        if (expected == null) {
            return false;
        }
        Fluid type = state.getType();
        if (type == expected) {
            return true;
        }
        return expected instanceof FlowingFluid flowing
                && (type == flowing.getSource() || type == flowing.getFlowing());
    }

    private static double fraction(FluidRules.ReactionAnchor anchor, double temperature) {
        double rate = FreeEnergy.rate(anchor.activationEnergy(), Math.max(1.0, temperature),
                ThermoHolder.get());
        return Math.clamp(rate * anchor.rateScale(), 0.0,
                Math.clamp(anchor.maxFraction(), 0.0, 1.0));
    }
}

package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import net.minecraft.core.registries.BuiltInRegistries;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Reservoir {
    public record Sample(CompositionData composition, double temperature, double capacity) {
    }

    public static boolean inject(ServerLevel level, BlockPos pos, ContentCell cell) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || cell.empty()) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        ReservoirHeat.State next = ReservoirHeat.state(level, entry, pos);
        for (var species : cell.moles().entrySet()) {
            double concentration = ContentCell.molesPerVolume(table, species.getKey());
            if (concentration <= 0.0) {
                return false;
            }
            next = next.inject(species.getKey(), species.getValue() / concentration, cell.temperature());
        }
        ReservoirHeat.set(level, entry, pos, next);
        return true;
    }

    record Exchange(ContentCell field, ReservoirHeat.State reservoir) {}

    static Exchange planGravity(ElementTable table, ContentCell cell, ReservoirHeat.State state, boolean intoReservoir) {
        if (cell.empty() || cell.moles().size() != 1 || state.species().size() != 1
                || !(state.volume() > 0.0) || !(state.baseVolume() > 0.0)) {
            return null;
        }
        var species = state.dominant();
        if (!cell.moles().containsKey(species)) {
            return null;
        }
        double concentration = ContentCell.molesPerVolume(table, species);
        if (!(concentration > 0.0) || !Double.isFinite(concentration)) {
            return null;
        }
        double requested = intoReservoir ? cell.totalMoles() / concentration
                : Math.min(state.volume() - state.baseVolume(), LiquidVolume.FULL - cell.volume());
        if (!(requested > 0.0) || !Double.isFinite(requested)) {
            return null;
        }
        double volume = state.volume() + (intoReservoir ? requested : -requested);
        double moved = Math.abs(volume - state.volume()) * concentration;
        if (!(moved > 0.0) || Math.abs(moved - requested * concentration) > moved * 1.0e-9) {
            return null;
        }
        ContentCell next = ContentCell.EMPTY;
        if (!intoReservoir) {
            double capacity = state.heatCapacity() * volume / state.baseVolume()
                    + moved * HeatCapacity.of(table, species);
            double temperature = state.heat() / capacity;
            if (!Double.isFinite(temperature) || HeatRules.Holder.get().clamp(temperature) != temperature) {
                return null;
            }
            next = LiquidTransfer.credit(table, cell,
                    ContentCell.of(species, moved, state.volume() - volume, temperature));
        }
        if (next == null) {
            return null;
        }
        double heat = HeatCapacity.of(table, cell) * cell.temperature()
                - HeatCapacity.of(table, next) * next.temperature();
        var updated = new ReservoirHeat.State(state.heat() + heat, volume, state.baseVolume(),
                state.baseTemperature(), state.heatCapacity(), state.recharge(), state.species());
        if (!Double.isFinite(updated.temperature()) || HeatRules.Holder.get().clamp(updated.temperature()) != updated.temperature()
                || Math.abs((updated.heat() - state.heat()) - heat) > Math.abs(heat) * 1.0e-9) {
            return null;
        }
        return new Exchange(next, updated);
    }

    static boolean gravity(ServerLevel level, ContentField field, BlockPos pos, ContentCell cell,
                           boolean intoReservoir) {
        BlockPos other = intoReservoir ? pos.below() : pos.above();
        if (!level.hasChunkAt(other) || level.getFluidState(other).isEmpty()
                || !level.getBlockState(other).getCollisionShape(level, other).isEmpty()) {
            return false;
        }
        var rule = entryAt(level, other);
        if (rule == null) {
            return false;
        }
        var current = ReservoirHeat.state(level, rule, other);
        var plan = planGravity(ElementTableHolder.get(), cell, current, intoReservoir);
        if (plan == null || field.cell(pos) != cell || ReservoirHeat.state(level, rule, other) != current) {
            return false;
        }
        ReservoirHeat.set(level, rule, other, plan.reservoir());
        field.put(pos, plan.field());
        return true;
    }

    public record Extraction(Sample sample, double volume) {
        public ContentCell cell() {
            return ContentCell.fromVolume(ElementTableHolder.get(), sample.composition(), volume,
                    sample.temperature());
        }
    }

    private Reservoir() {
    }

    public static ReservoirRules.Entry entryAt(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return null;
        }
        if (!ContentField.get(level).cell(pos).empty()) {
            return null;
        }
        FluidState state = level.getFluidState(pos);
        if (state.isEmpty()) {
            return null;
        }
        for (ReservoirRules.Entry entry : ReservoirRules.Holder.get().reservoirs()) {
            if (matches(state, entry.fluid())) {
                return entry;
            }
        }
        return null;
    }

    public static Sample at(ServerLevel level, BlockPos pos) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null) {
            return null;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null || state.volume() <= 1.0e-9) {
            return null;
        }
        return sample(entry, state, state.composition());
    }

    public static boolean inject(ServerLevel level, BlockPos pos, CompositionData composition,
                                 double volume, double temperature) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || composition == null || composition.empty() || volume <= 0.0) {
            return false;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null) {
            return false;
        }
        ReservoirHeat.set(level, entry, pos,
                state.inject(composition, volume, temperature));
        return true;
    }

    public static boolean dissolve(ServerLevel level, BlockPos pos, CompositionData species,
                                   double volume, double temperature) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || volume <= 0.0) {
            return false;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null || state.volume() <= 0.0) {
            return false;
        }
        ReservoirHeat.State next = state.inject(species, volume, temperature);
        ElementTable table = ElementTableHolder.get();
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        next.species().forEach((key, share) -> amounts.put(key,
                ContentCell.molesPerVolume(table, key) * share * next.volume()));
        if (!Solubility.accepts(table, amounts, species, next.temperature())) {
            return false;
        }
        ReservoirHeat.set(level, entry, pos, next);
        return true;
    }

    public static Extraction extract(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT);
    }

    public static Extraction extractLiquid(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT,
                ReservoirHeat.PhaseFilter.LIQUID);
    }

    public static Extraction extractGas(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT,
                ReservoirHeat.PhaseFilter.GAS);
    }

    public static Extraction extractSolid(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT,
                ReservoirHeat.PhaseFilter.SOLID);
    }

    public static Extraction extract(ServerLevel level, BlockPos pos, double volume,
                                     ReservoirHeat.Selector selector) {
        return extract(level, pos, volume, selector, ReservoirHeat.PhaseFilter.ANY);
    }

    public static Extraction extract(ServerLevel level, BlockPos pos, double volume,
                                     ReservoirHeat.Selector selector,
                                     ReservoirHeat.PhaseFilter phaseFilter) {
        var plan = preview(level, pos, volume, selector, phaseFilter);
        return plan != null && plan.commit(level, pos) ? plan.result() : null;
    }

    record Withdrawal(ReservoirRules.Entry entry, ReservoirHeat.State before,
                      ReservoirHeat.State after, Extraction result) {
        boolean commit(ServerLevel level, BlockPos pos) {
            if (!level.hasChunkAt(pos) || entryAt(level, pos) != entry
                    || ReservoirHeat.state(level, entry, pos) != before) {
                return false;
            }
            ReservoirHeat.set(level, entry, pos, after);
            return true;
        }
    }

    static Withdrawal preview(ServerLevel level, BlockPos pos, double volume,
                              ReservoirHeat.Selector selector, ReservoirHeat.PhaseFilter phaseFilter) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || ElementTableHolder.get() == null) {
            return null;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null) {
            return null;
        }
        ReservoirBody.Body body = ReservoirBody.body(level, pos, entry);
        double pressure = ReservoirBody.averagePressure(level, entry, body);
        ReservoirHeat.Extraction extraction = state.extract(volume, selector, phaseFilter,
                pressure);
        if (extraction.volume() <= 1.0e-9) {
            return null;
        }
        Sample sample = sample(entry, state, extraction.composition());
        if (sample == null) {
            return null;
        }
        return new Withdrawal(entry, state, extraction.state(), new Extraction(sample, extraction.volume()));
    }

    private static Sample sample(ReservoirRules.Entry entry, ReservoirHeat.State state,
                                 CompositionData requested) {
        ElementTable table = ElementTableHolder.get();
        CompositionData composition = requested;
        if (composition == null || composition.empty()) {
            composition = state.composition();
        }
        if (composition == null || composition.empty()) {
            composition = ReservoirHeat.compositionOf(entry);
        }
        List<ElementCount> counts = composition.counts();
        if (counts.isEmpty()) {
            return null;
        }
        String formula = composition.formula();
        if (table != null && formula.isEmpty()) {
            formula = GasSubstance.of(table, counts).formula();
        }
        return new Sample(new CompositionData(formula, composition.identity()), state.temperature(),
                state.effectiveCapacity());
    }

    static boolean matches(FluidState state, String fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        ResourceLocation id = ResourceLocation.tryParse(
                fluid.startsWith("#") ? fluid.substring(1) : fluid);
        if (id == null) {
            return false;
        }
        if (fluid.startsWith("#")) {
            TagKey<Fluid> tag = TagKey.create(Registries.FLUID, id);
            return state.is(tag);
        }
        return state.getType() == BuiltInRegistries.FLUID.get(id);
    }
}

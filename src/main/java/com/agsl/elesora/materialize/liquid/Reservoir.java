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
        ReservoirHeat.set(level, entry, pos, extraction.state());
        return new Extraction(sample, extraction.volume());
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
        return state.getType() == net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id);
    }
}

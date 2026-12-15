package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.LatentHeat;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.materialize.liquid.LiquidPhaseChange;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class FormThermal {
    private FormThermal() {
    }

    public record State(Phase phase, double meltingPoint, double boilingPoint,
                        double heatCapacity, double latentEnergy) {
    }

    public static State state(ElementTable table, CompositionData material,
                              double temperature, double pressure) {
        if (table == null || material == null || material.empty()) {
            return new State(Phase.SOLID, 0.0, 0.0, 0.0, 0.0);
        }
        Compound compound = CompoundGenerator.create(table, material.counts());
        var thermo = ThermoHolder.get();
        Phase phase = PhaseResolver.resolve(compound, temperature, pressure, thermo);
        int atoms = LiquidPhaseChange.atoms(material.counts());
        return new State(phase,
                PhaseResolver.meltingPoint(compound, thermo),
                PhaseResolver.boilingPoint(compound, thermo),
                HeatCapacity.of(table, material.counts(), "solid"),
                LatentHeat.energy(atoms));
    }

    public static boolean tryTransition(ServerLevel level, BlockPos pos, ElementTable table) {
        if (level == null || pos == null || table == null) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)
                || entity.composition().empty()) {
            return false;
        }
        double ambient = FieldManager.temperatureAt(level, pos);
        double temperature = Math.max(entity.temperature(), ambient);
        double pressure = FieldManager.state(level).gasPressureAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        State state = state(table, entity.composition(), temperature, pressure);
        if (state.phase() == Phase.SOLID) {
            return false;
        }
        CompositionData material = entity.composition();
        double moleAmount = FormKineticsRules.Holder.get().reactionMoles();
        HeatLedger.Report before = HeatLedger.report(level);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        if (state.phase() == Phase.LIQUID) {
            LiquidFieldManager.add(level, pos, material, moleAmount, LiquidVolume.FULL, temperature);
        } else {
            String formula = GasSubstance.of(table, material.counts()).formula();
            FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    formula, moleAmount, temperature);
        }
        HeatLedger.balanceSensible(level, before);
        HeatLedger.addLatent(level, state.latentEnergy());
        HeatLedger.addEnvironment(level, -state.latentEnergy());
        return true;
    }

    public static void tick(ServerLevel level, BlockPos pos, BlockState state, FormBlockEntity entity) {
        if (level == null || entity == null || entity.composition().empty()) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            return;
        }
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        if (rules.relaxIntervalTicks() > 0
                && level.getGameTime() % rules.relaxIntervalTicks() == 0) {
            double ambient = FieldManager.temperatureAt(level, pos);
            double relaxed = HeatCapacity.relax(entity.temperature(), ambient,
                    HeatRules.Holder.get().ambientRelax());
            if (Math.abs(relaxed - entity.temperature()) > 1.0e-9) {
                FormHeat.exchange(level, table, entity, relaxed);
            }
            tryTransition(level, pos, table);
        }
        if (rules.reactionIntervalTicks() > 0
                && level.getGameTime() % rules.reactionIntervalTicks() == 0) {
            FormReaction.reactAt(level, pos, table, entity);
        }
    }
}

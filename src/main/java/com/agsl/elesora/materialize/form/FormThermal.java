package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.container.EnclosureScanner;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.LatentHeat;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.world.level.block.LiquidBlock;
import com.agsl.elesora.materialize.liquid.LiquidPhaseChange;
import com.agsl.elesora.materialize.liquid.LiquidVapour;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.GraphDescriptors;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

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
            if (entity.phaseChangeProgress() > 0.0 || entity.phaseChangeTarget() > 0.0) {
                entity.setPhaseChangeState(0.0, 0.0);
            }
            return false;
        }
        if (saturationLimited(level, pos, table, entity.composition(), state, temperature)) {
            return false;
        }
        double threshold = state.phase() == Phase.LIQUID
                ? state.meltingPoint() : state.boilingPoint();
        double capacity = state.heatCapacity();
        double excess = capacity * Math.max(0.0, temperature - threshold);
        double required = state.latentEnergy();
        double added = required <= 1.0e-9 ? 1.0 : excess / required;
        double accumulated = entity.phaseChangeProgress();
        if (entity.phaseChangeTarget() > 0.0
                && Math.abs(entity.phaseChangeTarget() - threshold) > 1.0e-6) {
            accumulated = 0.0;
        }
        double progress = accumulated + added;
        if (progress < 1.0) {
            double beforeHeat = capacity * entity.temperature();
            FormHeat.exchange(level, table, entity, threshold);
            double delta = capacity * entity.temperature() - beforeHeat;
            if (Math.abs(delta) > 1.0e-9) {
                HeatLedger.addLatent(level, -delta);
                HeatLedger.addEnvironment(level, delta);
            }
            entity.setPhaseChangeState(progress, threshold);
            return false;
        }
        temperature = threshold;
        CompositionData material = entity.composition();
        double moleAmount = FormKineticsRules.Holder.get().reactionMoles();
        HeatLedger.Report before = HeatLedger.report(level);
        if (state.phase() == Phase.LIQUID) {
            if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) {
                return false;
            }
            LiquidAccess.add(level, pos, material, moleAmount, LiquidVolume.FULL, temperature);
        } else if (!FieldManager.state(level).gasGrid().tryDeposit(pos.getX(), pos.getY(), pos.getZ(),
                Map.of(GasSubstance.of(table, material.identity()), moleAmount), temperature,
                () -> level.getBlockEntity(pos) == entity && level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3))) {
            return false;
        }
        HeatLedger.balanceSensible(level, before);
        HeatLedger.addLatent(level, state.latentEnergy());
        HeatLedger.addEnvironment(level, -state.latentEnergy());
        return true;
    }

    public static boolean overheatItem(ServerLevel level, ElementTable table, ItemStack stack,
                                       BlockPos pos, double ambient) {
        if (level == null || table == null || stack == null || stack.isEmpty() || pos == null) {
            return false;
        }
        if (stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return false;
        }
        CompositionData material = stack.get(ElesoraComponents.COMPOSITION.get());
        if (material == null || material.empty()) {
            return false;
        }
        Double stored = FormHeat.temperatureOf(stack);
        double temperature = stored == null ? ambient : stored;
        double pressure = ThermoHolder.get().standardPressure();
        State state = state(table, material, Math.max(temperature, ambient), pressure);
        if (state.phase() == Phase.SOLID) {
            return false;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        double moleAmount = FormKineticsRules.Holder.get().reactionMoles();
        if (state.phase() == Phase.LIQUID) {
            var content = ContentCell.of(material, moleAmount, LiquidVolume.FULL, temperature);
            if (!LiquidAccess.insertExact(level, pos, content, () -> {
                if (stack.isEmpty() || !material.equals(stack.get(ElesoraComponents.COMPOSITION.get()))) {
                    return false;
                }
                stack.shrink(1);
                return true;
            })) {
                return false;
            }
        } else if (!FieldManager.state(level).gasGrid().tryDeposit(pos.getX(), pos.getY(), pos.getZ(),
                Map.of(GasSubstance.of(table, material.identity()), moleAmount), temperature, () -> {
                    if (stack.isEmpty() || !material.equals(stack.get(ElesoraComponents.COMPOSITION.get()))) {
                        return false;
                    }
                    stack.shrink(1);
                    return true;
                })) {
            return false;
        }
        HeatLedger.Report after = HeatLedger.report(level);
        HeatLedger.addEnvironment(level, before.total() - after.total());
        return true;
    }

    public static boolean saturationLimited(ServerLevel level, BlockPos pos, ElementTable table,
                                            CompositionData material, State state,
                                            double temperature) {
        if (state.phase() != Phase.GAS && state.phase() != Phase.PLASMA) {
            return false;
        }
        EnclosureScanner.Probe probe = EnclosureScanner.probe(
                cell -> !cell.equals(pos) && level.getBlockState(cell).isSolidRender(level, cell),
                pos, 4096, 16);
        if (!probe.enclosure().sealed()) {
            return false;
        }
        String formula = GasSubstance.of(table, material.counts()).formula();
        double partial = FieldManager.neutralGasPartialPressure(level, pos, 2.0, formula);
        double saturation = LiquidVapour.saturationPressure(table, formula, temperature);
        return saturation > 0.0 && partial >= saturation;
    }

    public static void tickWorld(ServerLevel level) {
        if (level == null) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            return;
        }
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        if (rules.solidifyIntervalTicks() <= 0
                || level.getGameTime() % rules.solidifyIntervalTicks() != 0) {
            return;
        }
        tickWorldNow(level, table, rules);
    }

    public static void tickWorldNow(ServerLevel level, ElementTable table, FormKineticsRules rules) {
        if (level == null || table == null || rules == null) {
            return;
        }
        int budget = Math.max(0, rules.solidifyBudget());
        for (Map.Entry<BlockPos, ContentCell> entry : LiquidAccess.snapshot(level).entrySet()) {
            if (budget-- <= 0) {
                return;
            }
            BlockPos pos = entry.getKey();
            BlockState blockState = level.getBlockState(pos);
            if (!blockState.isAir() && !(blockState.getBlock() instanceof SubstanceLiquidBlock)
                    && !(FluidServerRuntime.active(level)
                    && blockState.getBlock() instanceof LiquidBlock)) {
                continue;
            }
            if (solidifyLiquid(level, pos, table)) {
                continue;
            }
        }
        List<GasGrid.Node> nodes = new ArrayList<>(FieldManager.state(level).gasNodes());
        nodes.sort(Comparator.comparingInt(GasGrid.Node::x)
                .thenComparingInt(GasGrid.Node::y)
                .thenComparingInt(GasGrid.Node::z));
        for (GasGrid.Node node : nodes) {
            if (budget-- <= 0) {
                return;
            }
            BlockPos pos = new BlockPos(node.x(), node.y(), node.z());
            if (!level.getBlockState(pos).isAir()) {
                continue;
            }
            String formula = null;
            double available = 0.0;
            for (Map.Entry<GasSubstance, GasParcel> part : node.parts().entrySet()) {
                GasSubstance substance = part.getKey();
                if (substance.counts().isEmpty() || substance.formula().isEmpty()) {
                    continue;
                }
                double moles = part.getValue().moles();
                if (formula == null || moles > available
                        || (Math.abs(moles - available) <= 1.0e-9
                        && substance.formula().compareTo(formula) < 0)) {
                    formula = substance.formula();
                    available = moles;
                }
            }
            if (formula == null || available <= 1.0e-9) {
                continue;
            }
            depositGas(level, pos, table, formula, available, node.temperature());
        }
    }

    public static boolean solidifyLiquid(ServerLevel level, BlockPos pos, ElementTable table) {
        if (level == null || pos == null || table == null) {
            return false;
        }
        ContentCell cell = LiquidAccess.cell(level, pos);
        if (cell.empty()) {
            return false;
        }
        BlockState current = level.getBlockState(pos);
        if (!current.isAir() && !(current.getBlock() instanceof SubstanceLiquidBlock)
                && !(FluidServerRuntime.active(level) && current.getBlock() instanceof LiquidBlock)) {
            return false;
        }
        if (cell.moles().size() != 1) {
            return false;
        }
        CompositionData material = cell.moles().keySet().iterator().next();
        double amount = cell.moles().get(material);
        if (Math.abs(amount - FormKineticsRules.Holder.get().reactionMoles()) > 1.0e-9) {
            return false;
        }
        double pressure = FieldManager.state(level).gasPressureAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        double ambient = FieldManager.temperatureAt(level, pos);
        double temperature = Math.max(cell.temperature(), ambient);
        State state = state(table, material, temperature, pressure);
        if (state.phase() != Phase.SOLID) {
            return false;
        }
        FormRules.Rule rule = solidForm(table, material);
        if (rule == null) {
            return false;
        }
        Block block = ModBlocks.formBlock(rule.id());
        if (block == null) {
            return false;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        LiquidAccess.put(level, pos, ContentCell.EMPTY);
        placeSolid(level, pos, block, material, temperature);
        HeatLedger.balanceSensible(level, before);
        HeatLedger.addLatent(level, -state.latentEnergy());
        HeatLedger.addEnvironment(level, state.latentEnergy());
        return true;
    }

    public static boolean depositGas(ServerLevel level, BlockPos pos, ElementTable table,
                                     String formula, double available, double temperature) {
        if (level == null || pos == null || table == null || formula == null
                || formula.isEmpty() || available <= 1.0e-9) {
            return false;
        }
        BlockState current = level.getBlockState(pos);
        if (!current.isAir() && !current.canBeReplaced()) {
            return false;
        }
        List<ElementCount> counts;
        try {
            counts = GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return false;
        }
        CompositionData material = new CompositionData(GasSubstance.of(table, counts).formula(), counts);
        if (material.empty()) {
            return false;
        }
        double pressure = FieldManager.state(level).gasPressureAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        double ambient = FieldManager.temperatureAt(level, pos);
        double sampleTemperature = Math.max(temperature, ambient);
        State state = state(table, material, sampleTemperature, pressure);
        if (state.phase() != Phase.SOLID) {
            return false;
        }
        FormRules.Rule rule = solidForm(table, material);
        if (rule == null) {
            return false;
        }
        Block block = ModBlocks.formBlock(rule.id());
        if (block == null) {
            return false;
        }
        FormKineticsRules kinetics = FormKineticsRules.Holder.get();
        double requested = kinetics.reactionMoles();
        double radius = Math.max(0.5, kinetics.reactionRadius());
        if (requested <= 0.0 || available + 1.0e-9 < requested
                || FieldManager.gasSpeciesAt(level, pos, radius)
                .getOrDefault(material.formula(), 0.0) + 1.0e-9 < requested) {
            return false;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        double absorbed = FieldManager.state(level).absorbGasIdentityExact(pos.getX() + 0.5,
                pos.getY() + 0.5, pos.getZ() + 0.5, radius, material.identity(), requested);
        if (absorbed + 1.0e-9 < requested) {
            return false;
        }
        double atoms = LiquidPhaseChange.atoms(counts) * absorbed;
        double capacity = HeatCapacity.of(table, counts, "solid");
        double rise = LatentHeat.delta(atoms, capacity);
        double solidTemperature = HeatRules.Holder.get().clamp(sampleTemperature + rise);
        placeSolid(level, pos, block, material, solidTemperature);
        HeatLedger.balanceSensible(level, before);
        HeatLedger.addLatent(level, -state.latentEnergy());
        HeatLedger.addEnvironment(level, state.latentEnergy());
        return true;
    }

    private static FormRules.Rule solidForm(ElementTable table, CompositionData material) {
        FormRules.Rule best = null;
        int bestUnits = -1;
        for (FormRules.Rule rule : FormRulesHolder.get().rules()) {
            if (rule.placement() != FormRules.Placement.BLOCK
                    || ModBlocks.formBlock(rule.id()) == null) {
                continue;
            }
            FormProperties properties = FormProperties.of(rule.id(), material, table,
                    FormPropertiesRules.Holder.get());
            if (!properties.formValid()) {
                continue;
            }
            int units = FormConversion.units(rule.id());
            if (units > bestUnits || (units == bestUnits && (best == null
                    || rule.id().toString().compareTo(best.id().toString()) < 0))) {
                best = rule;
                bestUnits = units;
            }
        }
        return best;
    }

    private static void placeSolid(ServerLevel level, BlockPos pos, Block block,
                                   CompositionData material, double temperature) {
        level.setBlock(pos, block.defaultBlockState(), 3);
        if (level.getBlockEntity(pos) instanceof FormBlockEntity entity) {
            entity.setComposition(material);
            entity.setTemperature(temperature);
        }
    }

    public static StructureKind classifyStructure(double da) {
        HeatRules.Nucleation rules = HeatRules.Holder.get().nucleation();
        if (da >= rules.amorphousDa()) {
            return StructureKind.AMORPHOUS;
        }
        if (da >= rules.polycrystalDa()) {
            return StructureKind.POLYCRYSTAL;
        }
        return StructureKind.SINGLE_CRYSTAL;
    }

    public static void updateStructure(ElementTable table, FormBlockEntity entity,
                                       double beforeTemperature, double afterTemperature,
                                       int ticks) {
        if (table == null || entity == null || entity.composition().empty()) {
            return;
        }
        double pressure = ThermoHolder.get().standardPressure();
        State state = state(table, entity.composition(), entity.temperature(), pressure);
        if (state.meltingPoint() <= 0.0 || entity.temperature() > state.meltingPoint()
                || state.phase() != Phase.SOLID) {
            if (entity.structure() != null) {
                entity.setStructure(null);
            }
            return;
        }
        if (entity.structure() != null) {
            return;
        }
        double nose = state.meltingPoint() / 3.0;
        if (!(beforeTemperature > nose && afterTemperature <= nose)) {
            return;
        }
        double deltaT = Math.max(1.0e-6, state.meltingPoint() - nose);
        double rate = Math.abs(beforeTemperature - afterTemperature) / Math.max(1, ticks);
        double barrier = nucleationBarrier(table, entity.composition());
        double prefactor = HeatRules.Holder.get().nucleation().prefactor();
        double nucleation = prefactor * Math.exp(
                -barrier / (deltaT * deltaT * Math.max(1.0, nose)));
        double da = rate / Math.max(1.0e-12, nucleation);
        entity.setStructure(classifyStructure(da));
    }

    private static double nucleationBarrier(ElementTable table, CompositionData material) {
        Compound compound = CompoundGenerator.create(table, material.counts());
        if (compound == null) {
            return 0.0;
        }
        int atoms = Math.max(1, compound.graph().size());
        GraphDescriptors descriptors = GraphDescriptors.of(compound.graph(),
                Collections.nCopies(atoms, 1.0));
        double scale = HeatRules.Holder.get().nucleation().barrierScale();
        return scale * (1.0 + descriptors.ringCount() * 2.0
                + descriptors.branchAtoms() * 0.5 + descriptors.crowding());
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
            double beforeTemperature = entity.temperature();
            double ambient = FieldManager.temperatureAt(level, pos);
            double relaxed = HeatCapacity.relax(entity.temperature(), ambient,
                    HeatRules.Holder.get().ambientRelax());
            if (Math.abs(relaxed - entity.temperature()) > 1.0e-9) {
                FormHeat.exchange(level, table, entity, relaxed);
            }
            updateStructure(table, entity, beforeTemperature, entity.temperature(),
                    rules.relaxIntervalTicks());
            tryTransition(level, pos, table);
        }
        if (rules.reactionIntervalTicks() > 0
                && level.getGameTime() % rules.reactionIntervalTicks() == 0) {
            FormReaction.reactAt(level, pos, table, entity);
        }
    }
}

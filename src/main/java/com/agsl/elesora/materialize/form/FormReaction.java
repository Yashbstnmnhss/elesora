package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.Boundary;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class FormReaction {
    public record Candidate(ReactionChannel channel, CompositionData partner, String partnerFormula) {
    }

    private FormReaction() {
    }

    public static List<ReactionChannel> evaluate(ElementTable table, CompositionData material,
                                                CompositionData partner,
                                                ReactionEnvironment environment) {
        return evaluate(table, material, partner, environment, null);
    }

    public static List<ReactionChannel> evaluate(ElementTable table, CompositionData material,
                                                CompositionData partner,
                                                ReactionEnvironment environment,
                                                CompositionData catalyst) {
        if (table == null || material == null || material.empty()) {
            return List.of();
        }
        Compound first = CompoundGenerator.create(table, material.counts());
        Compound second = partner == null || partner.empty()
                ? null
                : CompoundGenerator.create(table, partner.counts());
        Compound surface = catalyst == null || catalyst.empty()
                ? null
                : CompoundGenerator.create(table, catalyst.counts());
        return ReactionEngine.evaluate(
                new ReactionContext(table, first, second, surface, environment));
    }

    public static Optional<Candidate> find(ElementTable table, CompositionData material,
                                           CompositionData partner,
                                           ReactionEnvironment environment) {
        return find(table, material, partner, environment, null);
    }

    public static Optional<Candidate> find(ElementTable table, CompositionData material,
                                           CompositionData partner,
                                           ReactionEnvironment environment,
                                           CompositionData catalyst) {
        ReactionChannel best = null;
        double score = Double.NEGATIVE_INFINITY;
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        for (ReactionChannel channel : evaluate(table, material, partner, environment, catalyst)) {
            if ("phase".equals(channel.kind())
                    || channel.rate() <= 0.0 || channel.productAtoms().isEmpty()) {
                continue;
            }
            int reactants = atoms(channel.reactantAtoms());
            int products = atoms(channel.productAtoms());
            if (reactants != products || sameCounts(material.counts(), channel.productAtoms())) {
                continue;
            }
            double direction = channel.spontaneous() ? 1.0 : rules.reverseRateScale();
            double value = channel.rate() * Math.abs(channel.deltaG())
                    * direction * equilibriumFactor(channel);
            if (value > score) {
                score = value;
                best = channel;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        return Optional.of(new Candidate(best, partner,
                partner == null ? "" : partner.formula()));
    }

    public static double specificSurface(double porosity) {
        double phi = Math.max(0.0, Math.min(0.99, porosity));
        return FormKineticsRules.Holder.get().specificSurfaceScale() * phi / Math.max(1.0e-6, 1.0 - phi);
    }

    public static double diffusionFactor(double porosity) {
        double phi = Math.max(0.0, Math.min(1.0, porosity));
        return Math.exp(-FormKineticsRules.Holder.get().diffusionPenalty() * phi);
    }

    public static double equilibriumFactor(ReactionChannel channel) {
        if (channel == null) {
            return 0.0;
        }
        double equilibrium = channel.equilibrium();
        if (!Double.isFinite(equilibrium)) {
            return 1.0;
        }
        if (equilibrium <= 0.0) {
            return 0.0;
        }
        return equilibrium / (1.0 + equilibrium);
    }

    public static double progressStep(ReactionChannel channel, double porosity) {
        if (channel == null || channel.rate() <= 0.0) {
            return 0.0;
        }
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        double surface = 1.0 + specificSurface(porosity) * 0.1;
        double diffusion = Math.max(0.05, diffusionFactor(porosity));
        double saturation = channel.rate() / (channel.rate() + 1.0);
        return Math.max(0.0, Math.min(1.0,
                rules.reactionProgressRate() * surface * diffusion * saturation
                        * equilibriumFactor(channel)));
    }

    private static boolean advanceProgress(FormBlockEntity entity, ReactionChannel channel,
                                           double porosity) {
        double next = entity.reactionProgress() + progressStep(channel, porosity);
        if (next < 1.0) {
            entity.setReactionProgress(next);
            return false;
        }
        entity.setReactionProgress(0.0);
        return true;
    }

    public static Optional<CompositionData> productComposition(ElementTable table,
                                                               ReactionChannel channel) {
        if (table == null || channel == null || channel.productAtoms().isEmpty()) {
            return Optional.empty();
        }
        if (atoms(channel.reactantAtoms()) != atoms(channel.productAtoms())) {
            return Optional.empty();
        }
        List<ElementCount> counts = channel.productAtoms();
        return Optional.of(new CompositionData(GasSubstance.of(table, counts).formula(), counts));
    }

    public static boolean reactAt(ServerLevel level, BlockPos pos, ElementTable table,
                                  FormBlockEntity entity) {
        if (level == null || pos == null || table == null || entity == null
                || entity.composition().empty()) {
            return false;
        }
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        String formula = FieldManager.gasFormulaAt(level, pos, rules.reactionRadius());
        if (formula == null || formula.isEmpty()) {
            return reactSolidNeighbour(level, pos, table, entity)
                    || reactLiquidNeighbour(level, pos, table, entity);
        }
        double available = FieldManager.state(level).gasSpeciesAt(pos.getX() + 0.5,
                pos.getY() + 0.5, pos.getZ() + 0.5, rules.reactionRadius())
                .getOrDefault(formula, 0.0);
        if (available + 1.0e-9 < rules.reactionMoles()) {
            return reactSolidNeighbour(level, pos, table, entity)
                    || reactLiquidNeighbour(level, pos, table, entity);
        }
        List<ElementCount> partnerCounts;
        try {
            partnerCounts = GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return reactSolidNeighbour(level, pos, table, entity)
                    || reactLiquidNeighbour(level, pos, table, entity);
        }
        CompositionData partner = new CompositionData(formula, partnerCounts);
        double temperature = Math.max(entity.temperature(), FieldManager.temperatureAt(level, pos));
        double pressure = FieldManager.state(level).gasPressureAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        CompositionData catalyst = catalystAt(level, pos, table, entity, null);
        Candidate candidate = find(table, entity.composition(), partner,
                environment(level, pos, table, entity, null, temperature, pressure),
                catalyst).orElse(null);
        if (candidate == null) {
            return false;
        }
        CompositionData product = productComposition(table, candidate.channel()).orElse(null);
        if (product == null) {
            return false;
        }
        if (!advanceProgress(entity, candidate.channel(), porosityAt(level, pos, table, entity))) {
            return true;
        }
        double absorbed = FieldManager.absorbGas(level, pos, rules.reactionRadius(),
                formula, rules.reactionMoles());
        if (absorbed + 1.0e-9 < rules.reactionMoles()) {
            return false;
        }
        applyComposition(level, table, entity, product, candidate.channel());
        return true;
    }

    private static ReactionEnvironment environment(ServerLevel level, BlockPos pos,
                                                   ElementTable table, FormBlockEntity entity,
                                                   CompositionData partner,
                                                   double temperature, double pressure) {
        Map<String, Integer> contents = new LinkedHashMap<>();
        Map<String, Double> gas = FieldManager.state(level).gasSpeciesAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                FormKineticsRules.Holder.get().reactionRadius());
        for (Map.Entry<String, Double> entry : gas.entrySet()) {
            int amount = (int) Math.round(entry.getValue());
            if (amount > 0) {
                contents.put(entry.getKey(), amount);
            }
        }
        double porosity = porosityAt(level, pos, table, entity);
        String wall = partner == null ? entity.composition().formula() : partner.formula();
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        String catalyst = porosity >= rules.catalystMinPorosity()
                ? "porous:" + entity.composition().formula() : "";
        return ReactionEnvironment.fixed(temperature, pressure, 1.0, contents,
                Boundary.OPEN, wall, catalyst);
    }

    private static double porosityAt(ServerLevel level, BlockPos pos, ElementTable table,
                                     FormBlockEntity entity) {
        if (level.getBlockState(pos).getBlock() instanceof FormBlock form) {
            return FormProperties.of(form.formId(), entity.composition(),
                    entity.structure()).porosity();
        }
        return 0.0;
    }

    private static CompositionData catalystAt(ServerLevel level, BlockPos pos, ElementTable table,
                                              FormBlockEntity entity, BlockPos excluded) {
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        int budget = Math.max(0, rules.reactionBudget());
        int checked = 0;
        for (Direction direction : Direction.values()) {
            if (checked++ >= budget) {
                break;
            }
            BlockPos other = pos.relative(direction);
            if (other.equals(excluded) || other.equals(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(other) instanceof FormBlockEntity candidate)
                    || candidate.composition().empty()) {
                continue;
            }
            double porosity = porosityAt(level, other, table, candidate);
            if (porosity >= rules.catalystMinPorosity()) {
                return candidate.composition();
            }
        }
        return null;
    }

    private static boolean reactSolidNeighbour(ServerLevel level, BlockPos pos, ElementTable table,
                                               FormBlockEntity entity) {
        int budget = Math.max(0, FormKineticsRules.Holder.get().reactionBudget());
        int checked = 0;
        for (Direction direction : Direction.values()) {
            if (checked++ >= budget) {
                break;
            }
            BlockPos other = pos.relative(direction);
            if (!(level.getBlockEntity(other) instanceof FormBlockEntity partner)
                    || partner.composition().empty()) {
                continue;
            }
            double temperature = Math.max(entity.temperature(), partner.temperature());
            double pressure = FieldManager.state(level).gasPressureAt(
                    other.getX() + 0.5, other.getY() + 0.5, other.getZ() + 0.5);
            Candidate candidate = find(table, entity.composition(), partner.composition(),
                    environment(level, pos, table, entity, partner.composition(),
                            temperature, pressure),
                    catalystAt(level, pos, table, entity, other)).orElse(null);
            if (candidate == null) {
                continue;
            }
            CompositionData product = productComposition(table, candidate.channel()).orElse(null);
            if (product == null) {
                continue;
            }
            if (!advanceProgress(entity, candidate.channel(), porosityAt(level, pos, table, entity))) {
                return true;
            }
            HeatLedger.Report before = HeatLedger.report(level);
            level.setBlock(other, Blocks.AIR.defaultBlockState(), 3);
            HeatLedger.balanceSensible(level, before);
            applyComposition(level, table, entity, product, candidate.channel());
            return true;
        }
        return false;
    }

    private static boolean reactLiquidNeighbour(ServerLevel level, BlockPos pos, ElementTable table,
                                                FormBlockEntity entity) {
        ContentField field = ContentField.get(level);
        int budget = Math.max(0, FormKineticsRules.Holder.get().reactionBudget());
        int checked = 0;
        for (Direction direction : Direction.values()) {
            if (checked++ >= budget) {
                break;
            }
            BlockPos other = pos.relative(direction);
            if (level.getBlockEntity(other) instanceof FormBlockEntity) {
                continue;
            }
            ContentCell cell = field.cell(other);
            if (cell.empty()) {
                continue;
            }
            CompositionData partner = dominantSpecies(cell);
            if (partner == null || partner.empty()) {
                continue;
            }
            double temperature = Math.max(entity.temperature(), cell.temperature());
            double pressure = FieldManager.state(level).gasPressureAt(
                    other.getX() + 0.5, other.getY() + 0.5, other.getZ() + 0.5);
            Candidate candidate = find(table, entity.composition(), partner,
                    environment(level, pos, table, entity, partner, temperature, pressure),
                    catalystAt(level, pos, table, entity, other)).orElse(null);
            if (candidate == null) {
                continue;
            }
            CompositionData product = productComposition(table, candidate.channel()).orElse(null);
            if (product == null) {
                continue;
            }
            if (!advanceProgress(entity, candidate.channel(), porosityAt(level, pos, table, entity))) {
                return true;
            }
            double amount = cell.moles().getOrDefault(partner, 0.0);
            HeatLedger.Report before = HeatLedger.report(level);
            field.put(other, cell.remove(partner, amount));
            HeatLedger.balanceSensible(level, before);
            applyComposition(level, table, entity, product, candidate.channel());
            return true;
        }
        return false;
    }

    private static CompositionData dominantSpecies(ContentCell cell) {
        CompositionData best = null;
        double most = -1.0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            CompositionData species = entry.getKey();
            if (species == null || species.empty() || entry.getValue() <= 0.0) {
                continue;
            }
            if (best == null || entry.getValue() > most + 1.0e-12
                    || (Math.abs(entry.getValue() - most) <= 1.0e-12
                    && species.canonicalKey().compareTo(best.canonicalKey()) < 0)) {
                best = species;
                most = entry.getValue();
            }
        }
        return best;
    }

    public static void applyComposition(ServerLevel level, ElementTable table,
                                        FormBlockEntity entity, CompositionData product,
                                        ReactionChannel channel) {
        double delta = -channel.deltaG() * FormKineticsRules.Holder.get().reactionHeatScale();
        double capacity = FormHeat.capacity(table, entity);
        if (capacity > 1.0e-9 && Math.abs(delta) > 1.0e-9) {
            FormHeat.exchange(level, table, entity, entity.temperature()
                    + delta / capacity);
        }
        double before = FormHeat.capacity(table, entity) * entity.temperature();
        entity.setComposition(product);
        double after = FormHeat.capacity(table, entity) * entity.temperature();
        HeatLedger.addEnvironment(level, before - after);
    }

    private static int atoms(List<ElementCount> counts) {
        int total = 0;
        for (ElementCount count : counts) {
            total += count.count();
        }
        return total;
    }

    private static boolean sameCounts(List<ElementCount> first, List<ElementCount> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (ElementCount count : first) {
            boolean found = false;
            for (ElementCount other : second) {
                if (other.elementIndex() == count.elementIndex()
                        && other.variantId() == count.variantId()
                        && other.count() == count.count()) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }
}

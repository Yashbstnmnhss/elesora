package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.Optional;

public final class FormReaction {
    public record Candidate(ReactionChannel channel, CompositionData partner, String partnerFormula) {
    }

    private FormReaction() {
    }

    public static List<ReactionChannel> evaluate(ElementTable table, CompositionData material,
                                                CompositionData partner,
                                                ReactionEnvironment environment) {
        if (table == null || material == null || material.empty()) {
            return List.of();
        }
        Compound first = CompoundGenerator.create(table, material.counts());
        Compound second = partner == null || partner.empty()
                ? null
                : CompoundGenerator.create(table, partner.counts());
        return ReactionEngine.evaluate(
                new ReactionContext(table, first, second, null, environment));
    }

    public static Optional<Candidate> find(ElementTable table, CompositionData material,
                                           CompositionData partner,
                                           ReactionEnvironment environment) {
        ReactionChannel best = null;
        double score = Double.NEGATIVE_INFINITY;
        for (ReactionChannel channel : evaluate(table, material, partner, environment)) {
            if ("phase".equals(channel.kind())
                    || channel.rate() <= 0.0 || channel.productAtoms().isEmpty()) {
                continue;
            }
            int reactants = atoms(channel.reactantAtoms());
            int products = atoms(channel.productAtoms());
            if (reactants != products || sameCounts(material.counts(), channel.productAtoms())) {
                continue;
            }
            double value = channel.rate() * Math.abs(channel.deltaG());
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
            return false;
        }
        double available = FieldManager.state(level).gasSpeciesAt(pos.getX() + 0.5,
                pos.getY() + 0.5, pos.getZ() + 0.5, rules.reactionRadius())
                .getOrDefault(formula, 0.0);
        if (available + 1.0e-9 < rules.reactionMoles()) {
            return false;
        }
        List<ElementCount> partnerCounts;
        try {
            partnerCounts = GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return false;
        }
        CompositionData partner = new CompositionData(formula, partnerCounts);
        double temperature = Math.max(entity.temperature(), FieldManager.temperatureAt(level, pos));
        double pressure = FieldManager.state(level).gasPressureAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        Candidate candidate = find(table, entity.composition(), partner,
                ReactionEnvironment.fixed(temperature, pressure)).orElse(null);
        if (candidate == null) {
            return false;
        }
        CompositionData product = productComposition(table, candidate.channel()).orElse(null);
        if (product == null) {
            return false;
        }
        double absorbed = FieldManager.absorbGas(level, pos, rules.reactionRadius(),
                formula, rules.reactionMoles());
        if (absorbed + 1.0e-9 < rules.reactionMoles()) {
            return false;
        }
        applyComposition(level, table, entity, product, candidate.channel());
        return true;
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

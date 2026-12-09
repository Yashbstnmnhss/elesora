package com.agsl.elesora.reaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.ElementCount;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;

public final class ReactionEngine {
    private ReactionEngine() {
    }

    public static List<ReactionChannel> evaluate(ReactionContext context) {
        List<ReactionChannel> channels = new ArrayList<>();
        for (TransformDefinition transform : TransformRegistry.get().transforms()) {
            if (!transform.when().test(context)) {
                continue;
            }
            List<Operand> reactants = transform.operator().reactants(context);
            List<Operand> products = transform.operator().products(context);
            if (products.isEmpty() || !conserved(reactants, products)) {
                continue;
            }

            double reactantG = 0.0;
            for (Operand operand : reactants) {
                reactantG += operand.coefficient() * gibbs(operand.compound(), context);
            }
            double productG = 0.0;
            for (Operand operand : products) {
                productG += operand.coefficient() * gibbs(operand.compound(), context);
            }
            double deltaG = round(productG - reactantG);
            double activation = Math.max(0.0, transform.eaBase()
                    + Math.max(0.0, deltaG) * 0.3
                    - (context.catalyst() ? transform.catalystReduction() : 0.0));

            channels.add(new ReactionChannel(
                    transform.operator().type(),
                    stoich(reactants),
                    stoich(products),
                    deltaG,
                    round(activation),
                    FreeEnergy.rate(activation, context.temperature(), ThermoHolder.get()),
                    FreeEnergy.equilibriumConstant(deltaG, context.temperature(), ThermoHolder.get()),
                    deltaG < 0.0,
                    transform.observables()
            ));
        }
        return channels;
    }

    private static boolean conserved(List<Operand> reactants, List<Operand> products) {
        return Objects.equals(atoms(reactants), atoms(products));
    }

    private static Map<Integer, Integer> atoms(List<Operand> operands) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (Operand operand : operands) {
            for (ElementCount entry : operand.compound().composition()) {
                counts.merge(entry.elementIndex(), entry.count() * operand.coefficient(), Integer::sum);
            }
        }
        return counts;
    }

    private static List<StoichEntry> stoich(List<Operand> operands) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Operand operand : operands) {
            counts.merge(operand.compound().formula(), operand.coefficient(), Integer::sum);
        }
        List<StoichEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            entries.add(new StoichEntry(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(entries);
    }

    private static double gibbs(Compound compound, ReactionContext context) {
        var phase = PhaseResolver.resolve(compound, context.temperature(), context.pressure(), ThermoHolder.get());
        return FreeEnergy.gibbs(compound, phase, context.temperature(), ThermoHolder.get());
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

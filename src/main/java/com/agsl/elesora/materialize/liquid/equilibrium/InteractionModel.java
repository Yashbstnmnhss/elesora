package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

public final class InteractionModel {
    private InteractionModel() {
    }

    public static double chi(ElementTable table, CompositionData first, CompositionData second,
                             double temperature, FluidRules.Interaction rules) {
        if (table == null || first == null || first.empty() || second == null || second.empty()) {
            return 0.0;
        }
        FluidRules.Interaction current = rules == null ? FluidRules.Interaction.DEFAULT : rules;
        for (FluidRules.Interaction.Override override : current.overrides()) {
            if (matches(override, first, second)) {
                return override.chi();
            }
        }
        if (current.molarVolume() <= 0.0 || current.gasConstant() <= 0.0) {
            return 0.0;
        }
        double difference = delta(table, first) - delta(table, second);
        return current.molarVolume() * difference * difference
                / (current.gasConstant() * Math.max(1.0, temperature));
    }

    public static double delta(ElementTable table, CompositionData species) {
        if (table == null || species == null || species.empty()) {
            return 0.0;
        }
        double weighted = 0.0;
        int total = 0;
        for (ElementCount count : species.counts()) {
            if (count.elementIndex() < 0 || count.elementIndex() >= table.elements().size()) {
                throw new IllegalArgumentException("Unknown element in interaction species");
            }
            weighted += count.count() * delta(table.at(count.elementIndex()));
            total += count.count();
        }
        return total <= 0 ? 0.0 : weighted / total;
    }

    private static double delta(Element element) {
        double cohesion = Math.max(0.0, element.cohesion());
        double energy = Math.max(0.0, element.energy());
        double molarMass = 10.0 + 2.0 * cohesion;
        return Math.sqrt(cohesion * energy / Math.max(1.0e-9, molarMass));
    }

    private static boolean matches(FluidRules.Interaction.Override override,
                                   CompositionData first, CompositionData second) {
        return matches(override.first(), first) && matches(override.second(), second)
                || matches(override.first(), second) && matches(override.second(), first);
    }

    private static boolean matches(String key, CompositionData species) {
        return key != null && (key.equals(species.formula()) || key.equals(species.canonicalKey()));
    }
}

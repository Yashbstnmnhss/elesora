package com.agsl.elesora.substance.compound;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementMass;

import java.util.List;

public record CompoundMetrics(
        String formula,
        double mass,
        double cohesion,
        double valence,
        double energy,
        double polarity
) {
    public static CompoundMetrics of(ElementTable table, List<ElementCount> composition) {
        StringBuilder formula = new StringBuilder();
        double mass = 0.0;
        double cohesion = 0.0;
        double valence = 0.0;
        double energy = 0.0;
        double polarity = 0.0;
        int total = 0;

        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            formula.append(element.symbol());
            if (entry.count() > 1) {
                formula.append(entry.count());
            }
            mass += entry.count() * ElementMass.mass(table, entry.elementIndex(), entry.variantId());
            cohesion += entry.count() * element.cohesion();
            valence += entry.count() * element.valence();
            energy += entry.count() * element.energy();
            total += entry.count();
        }
        if (composition.size() == 2) {
            Element first = table.at(composition.get(0).elementIndex());
            Element second = table.at(composition.get(1).elementIndex());
            polarity = Math.abs(first.affinity() - second.affinity())
                    * Math.min(composition.get(0).count(), composition.get(1).count());
        } else if (composition.size() > 2) {
            double low = Double.MAX_VALUE;
            double high = Double.MIN_VALUE;
            for (ElementCount entry : composition) {
                double affinity = table.at(entry.elementIndex()).affinity();
                low = Math.min(low, affinity);
                high = Math.max(high, affinity);
            }
            polarity = high - low;
        }
        int atoms = Math.max(1, total);
        return new CompoundMetrics(formula.toString(), mass,
                cohesion / atoms, valence / atoms, energy, polarity);
    }
}

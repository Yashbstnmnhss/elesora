package com.agsl.elesora.reaction;

import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MechanismReportTest {
    private static double minFormationBarrier(ElementTable table, Compound first,
                                              Compound second, Compound catalyst) {
        ReactionContext context = new ReactionContext(table, first, second, catalyst,
                ReactionEnvironment.fixed(600.0, 1.0));
        return ReactionEngine.evaluate(context).stream()
                .filter(channel -> channel.kind().equals("formation"))
                .mapToDouble(ReactionChannel::activationEnergy)
                .min().orElse(Double.MAX_VALUE);
    }

    @Test
    void reportMechanismAndCatalysis() {
        ElementTable table = ElementTableGenerator.generate(123L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        Compound first = CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(0, 1), new ElementCount(1, 1)),
                new MoleculeGraph(List.of(
                        new com.agsl.elesora.substance.compound.Atom(0, 0, -2, 0, 0),
                        new com.agsl.elesora.substance.compound.Atom(1, 1, 2, 0, 0)),
                        List.of(new com.agsl.elesora.substance.compound.Bond(0, 1, 1.0))));
        Compound second = CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(2, 1), new ElementCount(3, 1), new ElementCount(4, 1)),
                new MoleculeGraph(List.of(
                        new com.agsl.elesora.substance.compound.Atom(0, 2, 0, 0, 0),
                        new com.agsl.elesora.substance.compound.Atom(1, 3, -2, 1, 0),
                        new com.agsl.elesora.substance.compound.Atom(2, 4, 2, 1, 0)),
                        List.of(new com.agsl.elesora.substance.compound.Bond(0, 1, 1.0),
                                new com.agsl.elesora.substance.compound.Bond(0, 2, 1.0))));
        Compound catalyst = CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(5, 2)),
                new MoleculeGraph(List.of(
                        new com.agsl.elesora.substance.compound.Atom(0, 5, -2, 0, 0),
                        new com.agsl.elesora.substance.compound.Atom(1, 5, 2, 0, 0)),
                        List.of(new com.agsl.elesora.substance.compound.Bond(0, 1, 1.0))));

        System.out.println("mode | kind | dG | Ea | steps | rate | K | spontaneous");
        for (String mode : new String[]{"direct", "catalyzed"}) {
            Compound cat = mode.equals("catalyzed") ? catalyst : null;
            ReactionContext context = new ReactionContext(table, first, second, cat,
                    ReactionEnvironment.fixed(600.0, 1.0));
            for (ReactionChannel channel : ReactionEngine.evaluate(context)) {
                StringBuilder steps = new StringBuilder();
                for (ElementaryStep step : channel.steps()) {
                    steps.append(step.kind()).append('(').append(step.activationEnergy()).append(") ");
                }
                System.out.println(mode + " | " + channel.kind() + " | " + channel.deltaG()
                        + " | " + channel.activationEnergy() + " | " + steps.toString().trim()
                        + " | " + channel.rate() + " | " + channel.equilibrium()
                        + " | " + channel.spontaneous());
            }
        }

        double direct = minFormationBarrier(table, first, second, null);
        double catalyzed = minFormationBarrier(table, first, second, catalyst);
        System.out.println("formation barrier direct=" + direct + " catalyzed=" + catalyzed);
        assertTrue(catalyzed < direct, "mechanism path must beat direct path");
    }
}

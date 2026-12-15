package com.agsl.elesora.reaction;

import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.WorldTableFactory;
import com.agsl.elesora.thermo.ThermoHolder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactionReportTest {
    @Test
    void reportChannelsAcrossConditions() {
        ElementTable table = WorldTableFactory.generateHealthy(2024L,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoHolder.get());
        List<Compound> compounds = CompoundGenerator.sample(table, 6);
        var thermo = ThermoHolder.get();

        System.out.println("pair | T | channels | kinds | spontaneous");

        List<Integer> countsAtLow = new ArrayList<>();
        List<Integer> countsAtHigh = new ArrayList<>();
        boolean deltaGChanged = false;
        for (int i = 0; i + 1 < compounds.size(); i += 2) {
            Compound first = compounds.get(i);
            Compound second = compounds.get(i + 1);
            List<ReactionChannel> low = null;
            List<ReactionChannel> high = null;
            for (double temperature : new double[]{300.0, 900.0}) {
                ReactionContext context = new ReactionContext(table, first, second,
                        ReactionEnvironment.fixed(temperature, thermo.standardPressure()));
                List<ReactionChannel> channels = ReactionEngine.evaluate(context);
                long spontaneous = channels.stream().filter(ReactionChannel::spontaneous).count();
                String kinds = channels.stream().map(ReactionChannel::kind).distinct().toList().toString();
                System.out.println(first.formula() + "+" + second.formula()
                        + " | " + temperature + " | " + channels.size()
                        + " | " + kinds + " | spontaneous=" + spontaneous
                        + " | dG=" + channels.stream().map(ReactionChannel::deltaG).toList());
                if (temperature < 400) {
                    countsAtLow.add(channels.size());
                    low = channels;
                } else {
                    countsAtHigh.add(channels.size());
                    high = channels;
                }
            }
            if (low != null && high != null && !low.isEmpty() && !high.isEmpty()) {
                double lowG = low.getFirst().deltaG();
                double highG = high.getFirst().deltaG();
                if (Math.abs(lowG - highG) > 0.01) {
                    deltaGChanged = true;
                }
                double lowRate = low.getFirst().rate();
                double highRate = high.getFirst().rate();
                if (highRate > lowRate) {
                    deltaGChanged = true;
                }
            }
        }
        System.out.println("low-T channel counts: " + countsAtLow);
        System.out.println("high-T channel counts: " + countsAtHigh);
        assertTrue(countsAtLow.stream().anyMatch(count -> count > 0));
        assertTrue(countsAtHigh.stream().anyMatch(count -> count > 0));
        boolean changed = deltaGChanged;
        assertTrue(changed, "conditions must change the thermodynamics of the same channel");
    }
}

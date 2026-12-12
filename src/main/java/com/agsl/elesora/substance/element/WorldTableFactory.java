package com.agsl.elesora.substance.element;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoRules;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;

public final class WorldTableFactory {
    private static final int MAX_ATTEMPTS = 64;

    private WorldTableFactory() {

    }

    public static ElementTable generateHealthy(long seed, PeriodicLaw law, MarkovNames names, ThermoRules rules) {
        ElementTable last = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long sample = attempt == 0 ? seed : reroll(seed, attempt);
            ElementTable table = ElementTableGenerator.generate(sample, law, names);
            last = table;
            if (isHealthy(table, CompoundGenerator.sample(table, 200), rules)) {
                return table;
            }
        }
        return last;
    }

    public static boolean isHealthy(ElementTable table, List<Compound> compounds, ThermoRules rules) {
        Set<Integer> valences = new HashSet<>();
        Set<String> tags = new HashSet<>();
        for (Element element : table.elements()) {
            valences.add(element.valence());
            tags.addAll(element.tags());
        }
        Set<Phase> phases = new HashSet<>();
        double low = Double.MAX_VALUE;
        double high = Double.MIN_VALUE;
        int checked = Math.min(200, compounds.size());
        for (int i = 0; i < checked; i++) {
            Compound compound = compounds.get(i);
            phases.add(PhaseResolver.resolve(compound, rules.standardTemperature(),
                    rules.standardPressure(), rules));
            low = Math.min(low, compound.stability());
            high = Math.max(high, compound.stability());
        }
        return valences.size() >= 3 && tags.size() >= 3 && phases.size() >= 2 && high - low >= 3.0;
    }

    private static long reroll(long seed, int attempt) {
        return seed ^ Long.rotateLeft((long) attempt * 0x9E3779B9L, 21);
    }
}

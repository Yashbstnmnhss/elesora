package com.agsl.elesora.substance.element;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.util.RandomSource;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;

public final class ElementTableGenerator {
    private ElementTableGenerator() {
    }

    public static ElementTable generate(long seed, PeriodicLaw law, MarkovNames nameData) {
        List<Element> elements = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        Set<String> usedSymbols = new HashSet<>();
        int index = 0;

        for (int p = 0; p < law.rowLengths().size(); p++) {
            int length = law.rowLengths().get(p);
            if (law.rowJitter() > 0) {
                length += RandomSource.create(salted(seed, "row_length:" + p)).nextInt(law.rowJitter() * 2 + 1) - law.rowJitter();
            }
            length = Math.max(4, Math.min(20, length));

            for (int g = 0; g < length; g++) {
                int period = p + 1;
                int group = g + 1;
                int baseValence = law.valenceSequence().get(g % law.valenceSequence().size());
                RandomSource valenceRandom = RandomSource.create(salted(seed, "valence:" + index));
                int valence = baseValence;
                if (valenceRandom.nextDouble() > law.valenceMatchChance()) {
                    valence = clamp(baseValence + (valenceRandom.nextBoolean() ? 1 : -1));
                }

                double affinity = trend(law.affinity(), seed, "affinity", period, group);
                double cohesion = trend(law.cohesion(), seed, "cohesion", period, group);
                double reactivity = trend(law.reactivity(), seed, "reactivity", period, group);
                double energy = trend(law.energy(), seed, "energy", period, group);

                String name = MarkovNameGenerator.generate(nameData, seed, "element:" + index, usedNames);
                String symbol = symbol(name, usedSymbols);
                boolean anomalous = RandomSource.create(salted(seed, "anomaly:" + index)).nextDouble() < law.exceptionRate();

                List<String> tags = TagRegistry.sampleTags(seed, index, group, law);
                if (anomalous) {
                    boolean up = RandomSource.create(salted(seed, "anomaly_shift:" + index)).nextBoolean();
                    valence = clamp(valence + (up ? 1 : -1));
                }

                Element element = new Element(index, period, group, symbol, name, valence,
                        affinity, cohesion, reactivity, energy, List.copyOf(tags), anomalous);
                List<com.agsl.elesora.binding.isotope.IsotopeVariants.Variant> variants =
                        com.agsl.elesora.binding.isotope.IsotopeVariants.of(seed, element);
                if (!variants.isEmpty()) {
                    com.agsl.elesora.binding.isotope.IsotopeVariants.Variant main = variants.get(0);
                    element = element.withVariant(main.coreCount(), main.abundance(), main.stable());
                }
                elements.add(element);
                index++;
            }
        }
        return decorate(new ElementTable(seed, List.copyOf(elements)), nameData);
    }

    private static ElementTable decorate(ElementTable table, MarkovNames names) {
        if (names.phaseSuffixes().isEmpty()) {
            return table;
        }
        ThermoRules rules = ThermoHolder.get();
        List<Element> decorated = new ArrayList<>(table.elements().size());
        for (Element element : table.elements()) {
            Compound substance = CompoundGenerator.simpleSubstance(table, element);
            Phase phase = PhaseResolver.resolve(substance,
                    rules.standardTemperature(), rules.standardPressure(), rules);
            String suffix = names.suffixFor(phase.name().toLowerCase(Locale.ROOT));
            decorated.add(new Element(element.index(), element.period(), element.group(), element.symbol(),
                    element.key() + suffix, element.valence(), element.affinity(), element.cohesion(),
                    element.reactivity(), element.energy(), element.tags(), element.anomalous(),
                    element.coreCount(), element.abundance(), element.stable()));
        }
        return new ElementTable(table.seed(), List.copyOf(decorated));
    }

    private static double trend(Trend trend, long seed, String key, int period, int group) {
        double phase = RandomSource.create(salted(seed, key + ":phase")).nextDouble() * Math.PI * 2.0;
        double jitter = (RandomSource.create(salted(seed, key + ":noise:" + period + ":" + group)).nextDouble() - 0.5) * 2.0 * trend.noise();
        double value = trend.base() + trend.perGroup() * group + trend.perPeriod() * period
                + trend.waveAmp() * Math.sin(Math.PI * 2.0 * group / 8.0 + phase) + jitter;
        return Math.round(value * 100.0) / 100.0;
    }

    private static String symbol(String name, Set<String> used) {
        String normalized = name.toLowerCase();
        String single = capitalize(normalized.substring(0, Math.min(1, normalized.length())));
        if (used.add(single)) {
            return single;
        }
        if (normalized.length() >= 2) {
            String pair = capitalize(normalized.substring(0, 2));
            if (used.add(pair)) {
                return pair;
            }
        }
        if (normalized.length() >= 3) {
            String split = capitalize("" + normalized.charAt(0) + normalized.charAt(2));
            if (used.add(split)) {
                return split;
            }
            String middle = capitalize("" + normalized.charAt(1) + normalized.charAt(2));
            if (used.add(middle)) {
                return middle;
            }
            String triple = capitalize(normalized.substring(0, 3));
            if (used.add(triple)) {
                return triple;
            }
        }
        for (char first = 'A'; first <= 'Z'; first++) {
            for (char second = 'A'; second <= 'Z'; second++) {
                String candidate = "" + first + second;
                if (used.add(candidate)) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("symbol space exhausted");
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase() + value.substring(1).toLowerCase();
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(4, value));
    }

    private static long salted(long seed, String key) {
        return seed ^ Long.rotateLeft(key.hashCode() * 0x9E3779B9L, 21);
    }
}

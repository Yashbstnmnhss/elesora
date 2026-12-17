package com.agsl.elesora.refactor;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.thermo.EnergyTerm;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.PropertyCalculator;
import com.agsl.elesora.thermo.TermContext;
import com.agsl.elesora.thermo.TermRegistry;
import com.agsl.elesora.thermo.ThermoRules;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorThermoSeparationTest {
    private static final String TERM_ID = "r23_r24_constant";

    static {
        TermRegistry.register(TERM_ID, context -> 2.0);
    }

    private static final ThermoRules MIX_RULES = new ThermoRules(293.0, 1.0, 0.012, 1000.0,
            List.of(), List.of(new EnergyTerm("mix", 1.0)), Map.of(), Map.of());
    private static final ThermoRules NO_MIX_RULES = new ThermoRules(293.0, 1.0, 0.012, 1000.0,
            List.of(), List.of(), Map.of(), Map.of());
    private static final ThermoRules GIBBS_RULES = new ThermoRules(293.0, 1.0, 0.012, 1000.0,
            List.of(new EnergyTerm(TERM_ID, 5.0)), List.of(new EnergyTerm(TERM_ID, 3.0)),
            Map.of(), Map.of("entropy_scale", 1.0));
    private static final ThermoRules PHASE_RULES = new ThermoRules(293.0, 1.0, 8.314, 1000.0,
            List.of(), List.of(), Map.of(), Map.of(
                    "melt_base", 100.0, "boil_base", 200.0, "plasma_base", 300.0,
                    "entropy_scale", 1.0, "boil_pressure", 0.0));

    private static Compound compound(List<ElementCount> composition) {
        return new Compound("test", "X", composition, new MoleculeGraph(List.of(), List.of()),
                0L, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }

    private static double round100(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static double goldenMixingEntropy(Map<String, Double> fractions, ThermoRules rules) {
        if (fractions == null || fractions.size() < 2) {
            return 0.0;
        }
        double total = 0.0;
        for (double fraction : fractions.values()) {
            if (fraction > 0.0) {
                total += fraction;
            }
        }
        if (total <= 0.0) {
            return 0.0;
        }
        double terms = 0.0;
        for (double fraction : fractions.values()) {
            double share = fraction / total;
            if (share > 0.0) {
                terms -= share * Math.log(share);
            }
        }
        double mix = 0.0;
        for (EnergyTerm term : rules.entropyTerms()) {
            if ("mix".equals(term.id())) {
                mix = term.weight();
                break;
            }
        }
        return round100(terms * rules.gasConstant() * mix);
    }

    private static double goldenWeightedSum(List<EnergyTerm> terms, ToDoubleFunction<String> values) {
        double total = 0.0;
        for (EnergyTerm term : terms) {
            total += term.weight() * values.applyAsDouble(term.id());
        }
        return round100(total);
    }

    private static double goldenGibbs(double enthalpy, double entropy, double temperature,
                                      ThermoRules rules) {
        double ratio = temperature / Math.max(1.0, rules.standardTemperature());
        return round100(enthalpy - ratio * entropy * rules.weight("entropy_scale"));
    }

    private static double goldenRate(double activationEnergy, double temperature, ThermoRules rules) {
        return rules.ratePrefactor()
                * Math.exp(-activationEnergy / (rules.gasConstant() * Math.max(1.0, temperature)));
    }

    private static Phase goldenPhase(double cohesion, double polarity, double valence, double mass,
                                     double energy, double temperature, double pressure,
                                     ThermoRules rules) {
        double melting = rules.weight("melt_base")
                + cohesion * rules.weight("melt_cohesion")
                + valence * rules.weight("melt_valence")
                + polarity * rules.weight("melt_polarity");
        double boiling = rules.weight("boil_base")
                + cohesion * rules.weight("boil_cohesion")
                + valence * rules.weight("boil_valence")
                + mass * rules.weight("boil_mass")
                + (pressure - rules.standardPressure()) * rules.weight("boil_pressure");
        double plasma = rules.weight("plasma_base") + energy * rules.weight("plasma_energy");
        if (temperature >= plasma) {
            return Phase.PLASMA;
        }
        if (temperature >= boiling) {
            return Phase.GAS;
        }
        if (temperature >= melting) {
            return Phase.LIQUID;
        }
        return Phase.SOLID;
    }

    @Test
    void mixingEntropyKeepsEmptyAndSingleComponentResults() {
        assertEquals(0.0, FreeEnergy.mixingEntropy(null, MIX_RULES), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of(), MIX_RULES), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 1.0), MIX_RULES), 0.0);
        assertEquals(goldenMixingEntropy(Map.of(), MIX_RULES),
                FreeEnergy.mixingEntropy(Map.of(), MIX_RULES), 0.0);
        assertEquals(goldenMixingEntropy(Map.of("a", 1.0), MIX_RULES),
                FreeEnergy.mixingEntropy(Map.of("a", 1.0), MIX_RULES), 0.0);
    }

    @Test
    void mixingEntropyKeepsOriginalSummationAndRounding() {
        Map<String, Double> fractions = Map.of("a", 0.25, "b", 0.25, "c", 0.5);
        assertEquals(goldenMixingEntropy(fractions, MIX_RULES),
                FreeEnergy.mixingEntropy(fractions, MIX_RULES), 0.0);
        assertEquals(goldenMixingEntropy(Map.of("a", 0.5, "b", 0.5), MIX_RULES),
                FreeEnergy.mixingEntropy(Map.of("a", 0.5, "b", 0.5), MIX_RULES), 0.0);
        assertEquals(goldenMixingEntropy(Map.of("a", 0.1, "b", 0.9), MIX_RULES),
                FreeEnergy.mixingEntropy(Map.of("a", 0.1, "b", 0.9), MIX_RULES), 0.0);
        assertEquals(0.01, FreeEnergy.mixingEntropy(Map.of("a", 0.5, "b", 0.5), MIX_RULES), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 0.5, "b", 0.5), NO_MIX_RULES), 0.0);
    }

    @Test
    void rateKeepsRawFormulaAtBoundaryAndOriginalFloatError() {
        assertEquals(goldenRate(50.0, 300.0, MIX_RULES), FreeEnergy.rate(50.0, 300.0, MIX_RULES), 0.0);
        assertEquals(goldenRate(0.0, 0.0, MIX_RULES), FreeEnergy.rate(0.0, 0.0, MIX_RULES), 0.0);
        assertEquals(1000.0, FreeEnergy.rate(0.0, 0.0, MIX_RULES), 0.0);
        assertEquals(goldenRate(1.0e-12, 273.15, MIX_RULES),
                FreeEnergy.rate(1.0e-12, 273.15, MIX_RULES), 0.0);
        assertTrue(FreeEnergy.rate(50.0, 600.0, MIX_RULES) > FreeEnergy.rate(50.0, 300.0, MIX_RULES));
    }

    @Test
    void gibbsNumericCoreMatchesCompoundAdapterPath() {
        Compound empty = compound(List.of());
        double enthalpy = FreeEnergy.enthalpy(empty, Phase.SOLID, GIBBS_RULES);
        double entropy = FreeEnergy.entropy(empty, Phase.SOLID, GIBBS_RULES);
        assertEquals(goldenWeightedSum(GIBBS_RULES.enthalpyTerms(),
                id -> TermRegistry.evaluate(id, new TermContext(empty, Phase.SOLID, GIBBS_RULES))),
                enthalpy, 0.0);
        assertEquals(goldenWeightedSum(GIBBS_RULES.entropyTerms(),
                id -> TermRegistry.evaluate(id, new TermContext(empty, Phase.SOLID, GIBBS_RULES))),
                entropy, 0.0);
        assertEquals(10.0, enthalpy, 0.0);
        assertEquals(6.0, entropy, 0.0);
        assertEquals(goldenGibbs(enthalpy, entropy, 300.0, GIBBS_RULES),
                FreeEnergy.gibbs(empty, Phase.SOLID, 300.0, GIBBS_RULES), 0.0);
        assertEquals(FreeEnergy.gibbs(empty, Phase.SOLID, 300.0, GIBBS_RULES),
                FreeEnergy.gibbsFrom(enthalpy, entropy, 300.0, GIBBS_RULES), 0.0);
        assertEquals(3.86, FreeEnergy.gibbsFrom(enthalpy, entropy, 300.0, GIBBS_RULES), 0.0);
        assertTrue(FreeEnergy.gibbsFrom(enthalpy, entropy, 600.0, GIBBS_RULES)
                < FreeEnergy.gibbsFrom(enthalpy, entropy, 300.0, GIBBS_RULES));
    }

    @Test
    void atomCountKeepsEmptySingleAndMultiComponentResults() {
        Compound empty = compound(List.of());
        Compound single = compound(List.of(ElementCount.of(0, 3)));
        Compound multi = compound(List.of(ElementCount.of(0, 2), ElementCount.of(1, 5)));
        assertEquals(0, new TermContext(empty, Phase.SOLID, PHASE_RULES).atomCount());
        assertEquals(3, new TermContext(single, Phase.SOLID, PHASE_RULES).atomCount());
        assertEquals(7, new TermContext(multi, Phase.SOLID, PHASE_RULES).atomCount());
        assertEquals(multi.atomCount(), new TermContext(multi, Phase.SOLID, PHASE_RULES).atomCount());
        assertEquals(7, TermContext.sumCounts(multi.composition().stream().mapToInt(c -> c.count())));
    }

    @Test
    void phaseResolutionKeepsCriticalBoundariesAtExactThreshold() {
        Compound neutral = compound(List.of());
        assertEquals(Phase.SOLID, PhaseResolver.resolve(neutral, 99.999, 1.0, PHASE_RULES));
        assertEquals(Phase.LIQUID, PhaseResolver.resolve(neutral, 100.0, 1.0, PHASE_RULES));
        assertEquals(Phase.GAS, PhaseResolver.resolve(neutral, 200.0, 1.0, PHASE_RULES));
        assertEquals(Phase.PLASMA, PhaseResolver.resolve(neutral, 300.0, 1.0, PHASE_RULES));
        assertEquals(Phase.LIQUID, PhaseResolver.resolve(neutral, 199.999, 1.0, PHASE_RULES));
        assertEquals(Phase.GAS, PhaseResolver.resolve(neutral, 299.999, 1.0, PHASE_RULES));
    }

    @Test
    void phaseResolutionAdapterMatchesRawNumericCore() {
        Compound compound = new Compound("test", "X", List.of(ElementCount.of(0, 2)),
                new MoleculeGraph(List.of(), List.of()), 0L,
                1.5, 2.5, 3.5, 4.5, 5.5, 0.0, 0.0);
        double temperature = 137.0;
        double pressure = 3.0;
        Phase expected = goldenPhase(compound.cohesion(), compound.polarity(), compound.valence(),
                compound.mass(), compound.energy(), temperature, pressure, PHASE_RULES);
        assertEquals(expected, PhaseResolver.resolve(compound.cohesion(), compound.polarity(),
                compound.valence(), compound.mass(), compound.energy(), temperature, pressure, PHASE_RULES));
        assertEquals(expected, PhaseResolver.resolve(compound, temperature, pressure, PHASE_RULES));
        assertEquals(expected, compound.phase(temperature, pressure, PHASE_RULES));
        assertEquals(PhaseResolver.meltingPoint(compound, PHASE_RULES),
                PhaseResolver.meltingPoint(compound.cohesion(), compound.valence(), compound.polarity(),
                        PHASE_RULES), 0.0);
        assertEquals(PhaseResolver.boilingPoint(compound, PHASE_RULES),
                PhaseResolver.boilingPoint(compound.cohesion(), compound.valence(), compound.mass(),
                        PHASE_RULES), 0.0);
    }

    @Test
    void propertyAdapterKeepsPropertyListAndRounding() {
        Compound empty = compound(List.of());
        Map<String, Double> properties = PropertyCalculator.all(empty, null, Phase.SOLID, GIBBS_RULES);
        assertEquals(PropertyCalculator.PROPERTIES.stream().sorted().toList(),
                List.copyOf(properties.keySet()));
        for (String property : PropertyCalculator.PROPERTIES) {
            double base = TermRegistry.evaluate(property, new TermContext(empty, Phase.SOLID, GIBBS_RULES));
            assertEquals(round100(base), properties.get(property), 0.0);
            assertEquals(PropertyCalculator.get(property, empty, null, Phase.SOLID, GIBBS_RULES),
                    properties.get(property), 0.0);
        }
    }
}

package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.isotope.IsotopeRules;
import com.agsl.elesora.binding.isotope.IsotopeVariants;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.isotope.IsotopeGenerator;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorIsotopeMovementTest {
    private static final IsotopeParameters CUSTOM =
            new IsotopeParameters(1, 4, 0.5, 0.9, 0.02, 0.3, 0.25, 0.35);

    private static final Set<String> BASELINE = Set.of(
            "DEFAULT|1|0|6:0.6117771146686559:true;6:0.3882228853313441:false",
            "DEFAULT|1|1|7:0.9060880817357548:true;9:0.09391191826424516:true",
            "DEFAULT|1|2|11:0.6231401805794582:true;11:0.3768598194205418:true",
            "DEFAULT|1234|0|6:0.6114029657911026:true;6:0.38859703420889735:false",
            "DEFAULT|1234|1|7:0.9057139328582013:true;9:0.09428606714179866:true",
            "DEFAULT|1234|2|11:0.6227639317082049:true;11:0.3772360682917951:true",
            "DEFAULT|9876|0|6:0.6086904739285782:true;6:0.16335353993938018:false;8:0.2279559861320416:true",
            "DEFAULT|9876|1|7:0.903001440995677:true;9:0.09699855900432297:true;8:0.0:false",
            "DEFAULT|9876|2|10:0.6200528398414804:true;10:0.1711448765653703:true;9:0.20880228359314928:true",
            "CUSTOM|1|0|6:1.0:true",
            "CUSTOM|1|1|6:1.0:true",
            "CUSTOM|1|2|12:1.0:true",
            "CUSTOM|1234|0|6:0.5130319609041173:true;5:0.2010824567526297:false;9:0.09304254087237739:true;8:0.1928430414708756:true",
            "CUSTOM|1234|1|6:0.8493873518379444:true;10:0.15061264816205555:true;9:0.0:false;8:0.0:true",
            "CUSTOM|1234|2|12:0.5260159219522341:true;11:0.2101712294863115:false;11:0.10213131360605918:true;10:0.1616815349553952:true",
            "CUSTOM|9876|0|6:0.5099319702040894:true;5:0.4900680297959106:false",
            "CUSTOM|9876|1|6:0.8462873611379167:true;10:0.1537126388620833:true",
            "CUSTOM|9876|2|11:0.5229175312474063:true;10:0.47708246875259375:false"
    );

    @AfterEach
    void resetRules() {
        IsotopeRules.set(null);
    }

    @Test
    void pureGeneratorMatchesPreMoveAlgorithmAndFrozenBaseline() {
        for (IsotopeParameters parameters : List.of(IsotopeParameters.DEFAULT, CUSTOM)) {
            String tag = parameters == IsotopeParameters.DEFAULT ? "DEFAULT" : "CUSTOM";
            IsotopeParameters.set(parameters);
            for (long seed : new long[]{1L, 1234L, 9876L}) {
                ElementTable table = ElementTableGenerator.generate(seed,
                        PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
                for (int i = 0; i < 3; i++) {
                    Element element = table.elements().get(i);
                    List<IsotopeGenerator.Variant> fresh =
                            IsotopeGenerator.generate(seed, element, parameters);
                    assertEquals(legacyGenerate(seed, element, parameters), fresh,
                            "pure generator diverged from pre-move algorithm");
                    assertTrue(BASELINE.contains(tag + "|" + seed + "|" + i + "|" + format(fresh)),
                            "pure generator diverged from frozen baseline: "
                                    + tag + "|" + seed + "|" + i + "|" + format(fresh));
                }
            }
        }
    }

    @Test
    void bindingFacadeMatchesPureGeneratorWithExplicitRules() {
        IsotopeRules rules = new IsotopeRules(2, 5, 0.4, 0.8, 0.05, 0.4, 0.3, 0.6);
        IsotopeRules.set(rules);
        assertEquals(rules, IsotopeRules.get());
        ElementTable table = ElementTableGenerator.generate(4321L,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        for (Element element : table.elements()) {
            assertEquals(IsotopeGenerator.generate(table.seed(), element, IsotopeParameters.get()),
                    IsotopeVariants.of(table, element));
        }
    }

    @Test
    void variantViewMatchesPureGeneratorOrderAndValues() {
        IsotopeParameters.set(CUSTOM);
        ElementTable table = ElementTableGenerator.generate(1234L,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        for (int i = 0; i < table.elements().size(); i++) {
            List<IsotopeGenerator.Variant> expected = IsotopeGenerator.generate(
                    table.seed(), table.elements().get(i), CUSTOM);
            for (int v = -1; v <= expected.size(); v++) {
                IsotopeGenerator.Variant wanted = v >= 0 && v < expected.size() ? expected.get(v) : null;
                assertEquals(wanted, table.variantView(i, v));
            }
        }
    }

    @Test
    void generatedElementKeepsMainVariantFromPureGenerator() {
        for (IsotopeParameters parameters : List.of(IsotopeParameters.DEFAULT, CUSTOM)) {
            IsotopeParameters.set(parameters);
            for (long seed : new long[]{1L, 1234L}) {
                ElementTable table = ElementTableGenerator.generate(seed,
                        PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
                for (Element element : table.elements()) {
                    IsotopeGenerator.Variant main =
                            IsotopeGenerator.generate(seed, element, parameters).get(0);
                    assertEquals(main.coreCount(), element.coreCount());
                    assertEquals(main.abundance(), element.abundance());
                    assertEquals(main.stable(), element.stable());
                }
            }
        }
    }

    private static List<IsotopeGenerator.Variant> legacyGenerate(
            long seed, Element element, IsotopeParameters rules) {
        int count = rules.minVariants() + Math.floorMod(
                hash(seed, "isotope:count:" + element.index()),
                Math.max(1, rules.maxVariants() - rules.minVariants() + 1));
        List<IsotopeGenerator.Variant> variants = new ArrayList<>();
        double remaining = 1.0;
        for (int i = 0; i < count; i++) {
            long variantSeed = hash(seed, "isotope:" + element.index() + ":" + i);
            boolean main = i == 0;
            double share = main
                    ? lerp(rules.mainMin(), rules.mainMax(), unit(variantSeed))
                    : lerp(rules.rareMin(), rules.rareMax(), unit(variantSeed));
            if (i == count - 1) {
                share = Math.max(0.0, remaining);
            } else {
                share = Math.min(share, Math.max(0.0, remaining));
            }
            remaining -= share;
            int base = element.period() * 4 + element.group() + (int) Math.round(element.cohesion());
            int core = base + (int) Math.round((unit(variantSeed >> 17) - 0.5) * 2.0
                    * Math.max(0.0, rules.coreJitter()) * 10.0);
            boolean stable = main || unit(variantSeed >> 33) >= rules.unstableBelow();
            variants.add(new IsotopeGenerator.Variant(core, share, stable));
        }
        return List.copyOf(variants);
    }

    private static long hash(long seed, String key) {
        return seed ^ Long.rotateLeft(key.hashCode() * 0x9E3779B9L, 21);
    }

    private static double unit(long seed) {
        return Math.floorMod(seed, 1_000_003L) / 1_000_003.0;
    }

    private static double lerp(double min, double max, double t) {
        return min + (max - min) * t;
    }

    private static String format(List<IsotopeGenerator.Variant> variants) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < variants.size(); i++) {
            IsotopeGenerator.Variant variant = variants.get(i);
            if (i > 0) {
                builder.append(';');
            }
            builder.append(variant.coreCount()).append(':')
                    .append(Double.toString(variant.abundance())).append(':')
                    .append(variant.stable());
        }
        return builder.toString();
    }
}

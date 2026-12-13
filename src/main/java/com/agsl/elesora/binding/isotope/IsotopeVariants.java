package com.agsl.elesora.binding.isotope;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.List;

public final class IsotopeVariants {
    private IsotopeVariants() {
    }

    public static List<Variant> of(long seed, Element element) {
        IsotopeRules rules = IsotopeRules.get();
        int count = rules.minVariants() + (int) Math.floorMod(
                hash(seed, "isotope:count:" + element.index()),
                Math.max(1, rules.maxVariants() - rules.minVariants() + 1));
        List<Variant> variants = new ArrayList<>();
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
            variants.add(new Variant(core, share, stable));
        }
        return List.copyOf(variants);
    }

    public static List<Variant> of(ElementTable table, Element element) {
        return of(table.seed(), element);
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

    public record Variant(int coreCount, double abundance, boolean stable) {
    }
}

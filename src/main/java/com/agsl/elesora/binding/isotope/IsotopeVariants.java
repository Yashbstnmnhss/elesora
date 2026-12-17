package com.agsl.elesora.binding.isotope;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.isotope.IsotopeGenerator;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;

import java.util.List;

public final class IsotopeVariants extends IsotopeGenerator {
    private IsotopeVariants() {
    }

    public static List<Variant> of(long seed, Element element) {
        IsotopeRules rules = IsotopeRules.get();
        IsotopeParameters parameters = new IsotopeParameters(
                rules.minVariants(), rules.maxVariants(), rules.mainMin(), rules.mainMax(),
                rules.rareMin(), rules.rareMax(), rules.coreJitter(), rules.unstableBelow());
        return IsotopeGenerator.generate(seed, element, parameters);
    }

    public static List<Variant> of(ElementTable table, Element element) {
        return of(table.seed(), element);
    }
}

package com.agsl.elesora.substance.compound;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.binding.isotope.IsotopeVariants;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class RareVariantStabilityTest {
    @Test
    void unstableVariantLowersStability() {
        for (long seed = 1; seed <= 200; seed++) {
            ElementTable table = ElementTableGenerator.generate(seed,
                    PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
            for (int index = 0; index < table.elements().size(); index++) {
                IsotopeVariants.Variant rare = null;
                int variantId = -1;
                for (int candidate = 1; candidate < 4; candidate++) {
                    IsotopeVariants.Variant variant = table.variantView(index, candidate);
                    if (variant != null && !variant.stable()) {
                        rare = variant;
                        variantId = candidate;
                        break;
                    }
                }
                if (rare == null) {
                    continue;
                }
                Compound main = CompoundGenerator.create(table,
                        List.of(new ElementCount(index, 2)));
                Compound unstable = CompoundGenerator.create(table,
                        List.of(new ElementCount(index, variantId, 2)));
                assertNotNull(main);
                assertNotNull(unstable);
                assertTrue(unstable.stability() < main.stability(),
                        "unstable variant must lower stability: "
                                + main.stability() + " -> " + unstable.stability());
                return;
            }
        }
        assertTrue(false, "no unstable variant found in seed range; check IsotopeRules");
    }
}

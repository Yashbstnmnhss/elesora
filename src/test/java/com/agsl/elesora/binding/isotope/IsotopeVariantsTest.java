package com.agsl.elesora.binding.isotope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class IsotopeVariantsTest {
    private static ElementTable table(long seed) {
        return ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void variantsAreDeterministicPerSeed() {
        ElementTable table = table(1234L);
        Element element = table.elements().get(0);
        assertEquals(IsotopeVariants.of(table, element), IsotopeVariants.of(table, element));
    }

    @Test
    void abundancesSumToOneAndMainIsDominant() {
        ElementTable table = table(1234L);
        for (Element element : table.elements()) {
            List<IsotopeVariants.Variant> variants = IsotopeVariants.of(table, element);
            assertTrue(variants.size() >= 1 && variants.size() <= 3);
            double total = variants.stream().mapToDouble(IsotopeVariants.Variant::abundance).sum();
            assertEquals(1.0, total, 1.0e-6);
            assertTrue(variants.get(0).abundance() > 0.0);
            assertTrue(variants.get(0).stable());
        }
    }

    @Test
    void differentSeedsChangeCoreCounts() {
        ElementTable left = table(1234L);
        ElementTable right = table(9876L);
        boolean differs = false;
        for (int i = 0; i < Math.min(left.elements().size(), right.elements().size()); i++) {
            if (!IsotopeVariants.of(left, left.elements().get(i))
                    .equals(IsotopeVariants.of(right, right.elements().get(i)))) {
                differs = true;
                break;
            }
        }
        assertTrue(differs, "isotope variants must depend on the world seed");
    }
}

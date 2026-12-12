package com.agsl.elesora.substance.compound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class CompoundGeneratorTest {
    private static ElementTable table(long seed) {
        return ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void deterministicForSameSeed() {
        List<Compound> first = CompoundGenerator.sample(table(55L), 200);
        List<Compound> second = CompoundGenerator.sample(table(55L), 200);
        assertEquals(first, second);
    }

    @Test
    void compoundKeysAreUnique() {
        List<Compound> compounds = CompoundGenerator.sample(table(77L), 200);
        Set<String> keys = new HashSet<>();
        for (Compound compound : compounds) {
            assertTrue(keys.add(compound.key()), () -> "duplicate key: " + compound.key());
        }
    }

    @Test
    void compositionCountsArePositive() {
        List<Compound> compounds = CompoundGenerator.sample(table(88L), 200);
        for (Compound compound : compounds) {
            assertTrue(!compound.composition().isEmpty());
            for (ElementCount entry : compound.composition()) {
                assertTrue(entry.count() > 0);
                assertTrue(entry.elementIndex() >= 0);
            }
            assertTrue(compound.mass() > 0);
        }
    }

    @Test
    void compoundCountIsBounded() {
        List<Compound> compounds = CompoundGenerator.sample(table(99L), 200);
        assertEquals(200, compounds.size(), () -> "count=" + compounds.size());
    }
}

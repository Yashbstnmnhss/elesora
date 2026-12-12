package com.agsl.elesora.substance.compound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class SaturationTest {
    @Test
    void saturatedSizeNeedsValencePlusOneAtoms() {
        assertEquals(1, CompoundGenerator.saturatedSize(0));
        assertEquals(2, CompoundGenerator.saturatedSize(1));
        assertEquals(3, CompoundGenerator.saturatedSize(2));
        assertEquals(4, CompoundGenerator.saturatedSize(3));
        assertEquals(5, CompoundGenerator.saturatedSize(4));
    }

    @Test
    void simpleSubstancesAreConnectedNotJustPairs() {
        ElementTable table = ElementTableGenerator.generate(21L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        for (com.agsl.elesora.substance.element.Element element : table.elements()) {
            Compound simple = CompoundGenerator.simpleSubstance(table, element);
            int atoms = simple.graph().size();
            if (element.valence() <= 0 || atoms <= 1) {
                continue;
            }
            assertTrue(simple.graph().bonds().size() >= atoms - 1,
                    () -> "disconnected simple substance: " + element.key()
                            + " atoms=" + atoms + " bonds=" + simple.graph().bonds().size());
        }
    }

    @Test
    void crystallineCellCoversMolecule() {
        ElementTable table = ElementTableGenerator.generate(33L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        for (Compound compound : CompoundGenerator.sample(table, 50)) {
            if (!compound.crystalline()) {
                continue;
            }
            double extent = 0.0;
            for (Atom atom : compound.graph().atoms()) {
                extent = Math.max(extent, Math.abs(atom.x()));
                extent = Math.max(extent, Math.abs(atom.y()));
                extent = Math.max(extent, Math.abs(atom.z()));
            }
            double measured = extent;
            assertTrue(compound.cellSize() > measured * 2.0 - 0.001,
                    () -> "cell too small: cell=" + compound.cellSize() + " extent=" + measured);
        }
    }

    @Test
    void crystalRepeatMultipliesAtoms() {
        ElementTable table = ElementTableGenerator.generate(44L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        MoleculeGraph ring = new MoleculeGraph(List.of(
                new Atom(0, 0, -2, 0, 0), new Atom(1, 1, 2, 0, 0),
                new Atom(2, 2, 0, 2, 0), new Atom(3, 3, 0, -2, 0)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                        new Bond(2, 3, 1.0), new Bond(3, 0, 1.0)));
        Compound compound = CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(0, 1), new ElementCount(1, 1),
                        new ElementCount(2, 1), new ElementCount(3, 1)), ring);
        assertTrue(compound.crystalline(), () -> "ring should be crystalline, cell=" + compound.cellSize());
        MoleculeGraph repeated = CrystalRepeat.repeat(compound.graph(), compound.cellSize());
        assertEquals(compound.graph().size() * 8, repeated.size());
        assertEquals(compound.graph().bonds().size() * 8, repeated.bonds().size());
    }
}

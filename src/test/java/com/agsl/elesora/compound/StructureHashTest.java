package com.agsl.elesora.substance.compound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class StructureHashTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(9L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void builderIsDeterministic() {
        List<ElementCount> composition = List.of(
                new ElementCount(0, 2), new ElementCount(1, 1), new ElementCount(2, 1));
        MoleculeGraph first = MoleculeGraphBuilder.build(table(), composition, table().seed());
        MoleculeGraph second = MoleculeGraphBuilder.build(table(), composition, table().seed());
        assertEquals(first, second);
        assertEquals(StructureHash.hash(first), StructureHash.hash(second));
    }

    @Test
    void differentCompositionsProduceDifferentHashes() {
        MoleculeGraph first = MoleculeGraphBuilder.build(table(), List.of(new ElementCount(0, 2)), table().seed());
        MoleculeGraph second = MoleculeGraphBuilder.build(table(), List.of(new ElementCount(1, 2)), table().seed());
        assertNotEquals(StructureHash.hash(first), StructureHash.hash(second));
    }

    @Test
    void bondOrderChangesHash() {
        Atom a = new Atom(0, 0, 0, 0, 0);
        Atom b = new Atom(1, 1, 16, 0, 0);
        MoleculeGraph single = new MoleculeGraph(List.of(a, b), List.of(new Bond(0, 1, 1.0)));
        MoleculeGraph doubleBond = new MoleculeGraph(List.of(a, b), List.of(new Bond(0, 1, 2.0)));
        assertNotEquals(StructureHash.hash(single), StructureHash.hash(doubleBond));
    }
}

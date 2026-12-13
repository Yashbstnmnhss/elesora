package com.agsl.elesora.substance.compound;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoleculeLayout3DTest {
    @Test
    void layoutIsDeterministic() {
        List<Atom> atoms = List.of(
                new Atom(0, 0, 0, 0, 0), new Atom(1, 1, 0, 0, 0),
                new Atom(2, 2, 0, 0, 0), new Atom(3, 3, 0, 0, 0));
        List<Bond> bonds = List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 2.0), new Bond(2, 3, 1.0));
        assertEquals(MoleculeLayout3D.layout(atoms, bonds), MoleculeLayout3D.layout(atoms, bonds));
    }

    @Test
    void layoutStaysInBoundsAndDistinct() {
        List<Atom> atoms = List.of(
                new Atom(0, 0, 0, 0, 0), new Atom(1, 1, 0, 0, 0), new Atom(2, 2, 0, 0, 0));
        List<Bond> bonds = List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0));
        List<Atom> laid = MoleculeLayout3D.layout(atoms, bonds);
        assertEquals(3, laid.size());
        for (Atom atom : laid) {
            assertTrue(Math.abs(atom.x()) <= 8.01);
            assertTrue(Math.abs(atom.y()) <= 8.01);
            assertTrue(Math.abs(atom.z()) <= 8.01);
        }
        assertEquals(3, laid.stream().map(a -> List.of(a.x(), a.y(), a.z())).distinct().count());
    }
}

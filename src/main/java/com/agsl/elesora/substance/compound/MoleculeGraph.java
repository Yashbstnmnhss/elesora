package com.agsl.elesora.substance.compound;

import java.util.List;

public record MoleculeGraph(List<Atom> atoms, List<Bond> bonds) {
    public int size() {
        return atoms.size();
    }

    public Atom atom(int index) {
        return atoms.get(index);
    }

    public List<Bond> bondsOf(int index) {
        return bonds.stream().filter(b -> b.a() == index || b.b() == index).toList();
    }
}

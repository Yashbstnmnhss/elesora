package com.agsl.elesora.substance.compound.motif;

import java.util.List;

public record Motif(List<MotifAtom> atoms, List<MotifBond> bonds, boolean induced) {
    public Motif {
        atoms = List.copyOf(atoms);
        bonds = List.copyOf(bonds);
    }
}

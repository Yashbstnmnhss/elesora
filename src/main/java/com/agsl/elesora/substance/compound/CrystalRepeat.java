package com.agsl.elesora.substance.compound;

import java.util.ArrayList;
import java.util.List;

public final class CrystalRepeat {
    private CrystalRepeat() {
    }

    public static MoleculeGraph repeat(MoleculeGraph graph, double cellSize) {
        if (cellSize <= 0.0 || graph.size() == 0) {
            return graph;
        }
        List<Atom> atoms = new ArrayList<>();
        List<Bond> bonds = new ArrayList<>();
        double[] offsets = {-cellSize / 2.0, cellSize / 2.0};
        for (double ox : offsets) {
            for (double oy : offsets) {
                for (double oz : offsets) {
                    int base = atoms.size();
                    for (Atom atom : graph.atoms()) {
                        atoms.add(new Atom(base + atom.index(), atom.elementIndex(),
                                (float) (atom.x() + ox), (float) (atom.y() + oy), (float) (atom.z() + oz)));
                    }
                    for (Bond bond : graph.bonds()) {
                        bonds.add(new Bond(base + bond.a(), base + bond.b(), bond.order()));
                    }
                }
            }
        }
        return new MoleculeGraph(List.copyOf(atoms), List.copyOf(bonds));
    }
}

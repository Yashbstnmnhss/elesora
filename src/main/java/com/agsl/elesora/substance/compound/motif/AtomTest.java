package com.agsl.elesora.substance.compound.motif;

import com.agsl.elesora.substance.compound.MoleculeGraph;

@FunctionalInterface
public interface AtomTest {
    boolean test(MoleculeGraph graph, int hostIndex);
}

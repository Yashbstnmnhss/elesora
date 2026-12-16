package com.agsl.elesora.substance.compound.motif;

import com.agsl.elesora.substance.compound.MoleculeGraph;

@FunctionalInterface
public interface BondTest {
    boolean test(MoleculeGraph graph, int hostA, int hostB);
}

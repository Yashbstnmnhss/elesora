package com.agsl.elesora.substance.compound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class EmergentStructureTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(123L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void sameCompositionDifferentStructureDifferentProperties() {
        ElementTable table = table();
        List<ElementCount> composition = List.of(
                new ElementCount(0, 1), new ElementCount(1, 1),
                new ElementCount(2, 1), new ElementCount(3, 1));

        MoleculeGraph chain = new MoleculeGraph(List.of(
                new Atom(0, 0, -3, 0, 0), new Atom(1, 1, -1, 0, 0),
                new Atom(2, 2, 1, 0, 0), new Atom(3, 3, 3, 0, 0)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 3, 1.0)));

        MoleculeGraph ring = new MoleculeGraph(List.of(
                new Atom(0, 0, -2, -2, 0), new Atom(1, 1, 2, -2, 0),
                new Atom(2, 2, 2, 2, 0), new Atom(3, 3, -2, 2, 0)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                        new Bond(2, 3, 1.0), new Bond(3, 0, 1.0)));

        Compound chainCompound = CompoundGenerator.createWithGraph(table, composition, chain);
        Compound ringCompound = CompoundGenerator.createWithGraph(table, composition, ring);

        assertNotEquals(chainCompound.structureHash(), ringCompound.structureHash());
        assertNotEquals(chainCompound.key(), ringCompound.key());
        assertNotEquals(chainCompound.stability(), ringCompound.stability(),
                "isomers must differ in stability");
        assertTrue(ringCompound.crystalline(), "ring must be crystalline");
        assertTrue(!chainCompound.crystalline(), "open chain must not be crystalline");
    }

    @Test
    void graphDescriptorsReadTopology() {
        ElementTable table = table();
        List<Double> radius = new ArrayList<>(List.of(1.0, 1.0, 1.0, 1.0));
        MoleculeGraph ring = new MoleculeGraph(List.of(
                new Atom(0, 0, -2, -2, 0), new Atom(1, 1, 2, -2, 0),
                new Atom(2, 2, 2, 2, 0), new Atom(3, 3, -2, 2, 0)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                        new Bond(2, 3, 1.0), new Bond(3, 0, 1.0)));
        GraphDescriptors descriptors = GraphDescriptors.of(ring, radius);
        assertEquals(1, descriptors.ringCount());
        assertEquals(4, descriptors.smallestRing());
        assertEquals(3, descriptors.longestChain());

        MoleculeGraph chain = new MoleculeGraph(List.of(
                new Atom(0, 0, -3, 0, 0), new Atom(1, 1, -1, 0, 0),
                new Atom(2, 2, 1, 0, 0), new Atom(3, 3, 3, 0, 0)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 3, 1.0)));
        assertEquals(0, GraphDescriptors.of(chain, radius).ringCount());
    }

    @Test
    void generatedGraphsAreAlwaysConnected() {
        ElementTable table = table();
        for (Compound compound : CompoundGenerator.sample(table, 120)) {
            assertEquals(1, components(compound.graph()),
                    () -> "disconnected graph: " + compound.key());
        }
    }

    @Test
    void bondOrdersRespectValenceCapacity() {
        ElementTable table = table();
        for (Compound compound : CompoundGenerator.sample(table, 120)) {
            for (Atom atom : compound.graph().atoms()) {
                double used = 0.0;
                for (Bond bond : compound.graph().bondsOf(atom.index())) {
                    used += bond.order();
                }
                Element element = table.at(atom.elementIndex());
                assertTrue(used <= Math.max(1, element.valence()) + 1.0,
                        () -> "valence overflow " + compound.key() + " atom " + atom.index());
            }
        }
    }

    @Test
    void crowdingGrowsWithBigAtoms() {
        List<Atom> atoms = List.of(new Atom(0, 0, -1, 0, 0), new Atom(1, 1, 1, 0, 0));
        List<Bond> bonds = List.of(new Bond(0, 1, 1.0));
        MoleculeGraph graph = new MoleculeGraph(atoms, bonds);
        double small = GraphDescriptors.of(graph, List.of(0.2, 0.2)).crowding();
        double large = GraphDescriptors.of(graph, List.of(1.4, 1.4)).crowding();
        assertTrue(large > small, () -> "crowding should grow: " + small + " -> " + large);
    }

    private static int components(MoleculeGraph graph) {
        int n = graph.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (Bond bond : graph.bonds()) {
            int a = find(parent, bond.a());
            int b = find(parent, bond.b());
            if (a != b) {
                parent[a] = b;
            }
        }
        Set<Integer> roots = new HashSet<>();
        for (int i = 0; i < n; i++) {
            roots.add(find(parent, i));
        }
        return roots.size();
    }

    private static int find(int[] parent, int value) {
        while (parent[value] != value) {
            parent[value] = parent[parent[value]];
            value = parent[value];
        }
        return value;
    }
}

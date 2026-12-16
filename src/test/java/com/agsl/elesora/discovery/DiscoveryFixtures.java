package com.agsl.elesora.discovery;

import com.agsl.elesora.binding.MotifSpec;
import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.StructureHash;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class DiscoveryFixtures {
    private DiscoveryFixtures() {
    }

    static Atom atom(int index) {
        return new Atom(index, index + 1, 0.0F, 0.0F, 0.0F);
    }

    static Compound compound(int size, Bond... bonds) {
        List<Atom> atoms = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            atoms.add(atom(i));
        }
        MoleculeGraph graph = new MoleculeGraph(atoms, List.of(bonds));
        long hash = StructureHash.hash(graph);
        List<ElementCount> composition = List.of(new ElementCount(3, size));
        return new Compound("key@" + hash, "formula", composition, graph, hash,
                0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.0);
    }

    static void loadMotifs() throws Exception {
        List<MotifSpec> specs = new ArrayList<>();
        for (String name : List.of("m1_bond_pair", "m2_angle", "m3_ring4", "m4_composite")) {
            try (InputStream stream = DiscoveryFixtures.class
                    .getResourceAsStream("/data/elesora/binding/motif/" + name + ".json")) {
                if (stream == null) {
                    throw new IllegalStateException(name + " motif must ship");
                }
                var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                specs.add(MotifSpec.decode(json).result().orElseThrow());
            }
        }
        MotifSpec.Holder.set(specs);
    }

    static void resetMotifs() {
        MotifSpec.Holder.set(List.of());
    }
}

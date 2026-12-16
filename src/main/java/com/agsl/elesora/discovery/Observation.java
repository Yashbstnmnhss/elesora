package com.agsl.elesora.discovery;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.MoleculeGraph;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public record Observation(CompoundIdentity identity, MoleculeGraph graph, Map<String, Double> readouts) {
    public Observation {
        readouts = Collections.unmodifiableMap(new TreeMap<>(readouts));
    }

    public static Observation of(Compound compound) {
        Map<String, Double> readouts = new TreeMap<>();
        readouts.put("atoms", (double) compound.graph().size());
        readouts.put("bonds", (double) compound.graph().bonds().size());
        readouts.put("polarity", compound.polarity());
        readouts.put("valence", compound.valence());
        readouts.put("cohesion", compound.cohesion());
        readouts.put("energy", compound.energy());
        readouts.put("mass", compound.mass());
        readouts.put("stability", compound.stability());
        readouts.put("cell_size", compound.cellSize());
        return new Observation(CompoundIdentity.of(compound), compound.graph(), readouts);
    }
}

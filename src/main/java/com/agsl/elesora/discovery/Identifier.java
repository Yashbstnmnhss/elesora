package com.agsl.elesora.discovery;

import com.agsl.elesora.binding.MotifSpec;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.motif.MatchKind;
import com.agsl.elesora.substance.compound.motif.MatchResult;
import com.agsl.elesora.substance.compound.motif.MotifMatcher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Identifier {
    private Identifier() {
    }

    public static Identification identify(MoleculeGraph graph) {
        List<MotifSpec> specs = new ArrayList<>(MotifSpec.Holder.all());
        specs.sort(Comparator.comparing(MotifSpec::id));
        List<MotifLabel> labels = new ArrayList<>();
        for (MotifSpec spec : specs) {
            MatchResult result = MotifMatcher.match(graph, spec.toMotif());
            if (result.kind() == MatchKind.MATCH) {
                labels.add(new MotifLabel(spec.id(), spec.kind()));
            }
        }
        return new Identification(labels);
    }
}

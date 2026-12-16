package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.motif.MatchKind;
import com.agsl.elesora.substance.compound.motif.MotifMatcher;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MotifSpecBindingTest {
    private static MotifSpec load(String name) throws Exception {
        try (InputStream stream = MotifSpecBindingTest.class
                .getResourceAsStream("/data/elesora/binding/motif/" + name + ".json")) {
            assertNotNull(stream, name + " motif must ship");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return MotifSpec.decode(json).result().orElseThrow();
        }
    }

    private static Atom atom(int index) {
        return new Atom(index, 0, 0f, 0f, 0f);
    }

    @AfterEach
    void reset() {
        MotifSpec.Holder.set(List.of());
    }

    @Test
    void bondPairMatchesSingleBond() throws Exception {
        var motif = load("m1_bond_pair").toMotif();
        var graph = new MoleculeGraph(
                List.of(atom(0), atom(1)),
                List.of(new Bond(0, 1, 1.0)));
        assertEquals(MatchKind.MATCH, MotifMatcher.match(graph, motif).kind());
    }

    @Test
    void bondPairRejectsWrongOrder() throws Exception {
        var motif = load("m1_bond_pair").toMotif();
        var graph = new MoleculeGraph(
                List.of(atom(0), atom(1)),
                List.of(new Bond(0, 1, 2.0)));
        assertEquals(MatchKind.NO_MATCH, MotifMatcher.match(graph, motif).kind());
    }

    @Test
    void angleMatchesPathWithCenterDegreeTwo() throws Exception {
        var motif = load("m2_angle").toMotif();
        var graph = new MoleculeGraph(
                List.of(atom(0), atom(1), atom(2)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0)));
        assertEquals(MatchKind.MATCH, MotifMatcher.match(graph, motif).kind());
    }

    @Test
    void angleRejectsCenterBelowMinDegree() throws Exception {
        var motif = load("m2_angle").toMotif();
        var graph = new MoleculeGraph(
                List.of(atom(0), atom(1)),
                List.of(new Bond(0, 1, 1.0)));
        assertEquals(MatchKind.NO_MATCH, MotifMatcher.match(graph, motif).kind());
    }

    @Test
    void ring4MatchesInducedCycleOfSingleBonds() throws Exception {
        var motif = load("m3_ring4").toMotif();
        var graph = new MoleculeGraph(
                List.of(atom(0), atom(1), atom(2), atom(3)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                        new Bond(2, 3, 1.0), new Bond(0, 3, 1.0)));
        assertEquals(MatchKind.MATCH, MotifMatcher.match(graph, motif).kind());
    }

    @Test
    void compositeMatchesCycleWithPendant() throws Exception {
        var motif = load("m4_composite").toMotif();
        var graph = new MoleculeGraph(
                List.of(atom(0), atom(1), atom(2), atom(3), atom(4)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                        new Bond(2, 3, 1.0), new Bond(0, 3, 1.0),
                        new Bond(0, 4, 1.0)));
        assertEquals(MatchKind.MATCH, MotifMatcher.match(graph, motif).kind());
    }

    @Test
    void holderStoresAllShippedSpecs() throws Exception {
        MotifSpec.Holder.set(List.of(
                load("m1_bond_pair"), load("m2_angle"),
                load("m3_ring4"), load("m4_composite")));
        assertEquals(4, MotifSpec.Holder.size());
        for (MotifSpec spec : MotifSpec.Holder.all()) {
            assertNotNull(spec);
            assertNotNull(spec.id());
            assertEquals(false, spec.id().isBlank());
        }
    }
}

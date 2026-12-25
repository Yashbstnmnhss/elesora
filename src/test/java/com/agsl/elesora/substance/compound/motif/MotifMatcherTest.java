package com.agsl.elesora.substance.compound.motif;

import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotifMatcherTest {
    private static Atom atom(int index) {
        return new Atom(index, 0, 0.0F, 0.0F, 0.0F);
    }

    private static MoleculeGraph graph(int size, Bond... bonds) {
        List<Atom> atoms = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            atoms.add(atom(i));
        }
        return new MoleculeGraph(atoms, List.of(bonds));
    }

    private static Motif crossTerm() {
        return Motifs.composite(
                List.of(new MotifAtom(0, Motifs.any()),
                        new MotifAtom(1, Motifs.any()),
                        new MotifAtom(2, Motifs.any())),
                List.of(new MotifBond(0, 1, Motifs.order(1.0)),
                        new MotifBond(0, 2, Motifs.order(2.0))));
    }

    @Test
    void m1FullMatch() {
        MoleculeGraph host = graph(2, new Bond(0, 1, 1.0));
        Motif pattern = Motifs.bondPair(Motifs.any(), Motifs.any(), Motifs.order(1.0));
        MatchResult result = MotifMatcher.match(host, pattern);
        assertEquals(MatchKind.MATCH, result.kind());
        assertArrayEquals(new int[]{0, 1}, result.patternToHost());
        assertTrue(result.unmatchedAtoms().isEmpty());
    }

    @Test
    void m1NoMatchByOrder() {
        MoleculeGraph host = graph(2, new Bond(0, 1, 2.0));
        Motif pattern = Motifs.bondPair(Motifs.any(), Motifs.any(), Motifs.order(1.0));
        MatchResult result = MotifMatcher.match(host, pattern);
        assertEquals(MatchKind.NO_MATCH, result.kind());
        assertArrayEquals(new int[]{-1, -1}, result.patternToHost());
        assertEquals(List.of(0, 1), result.unmatchedAtoms());
    }

    @Test
    void m1LexicographicMinimumInChain() {
        MoleculeGraph host = graph(4, new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 3, 1.0));
        Motif pattern = Motifs.bondPair(Motifs.any(), Motifs.any(), Motifs.anyOrder());
        MatchResult result = MotifMatcher.match(host, pattern);
        assertEquals(MatchKind.MATCH, result.kind());
        assertArrayEquals(new int[]{0, 1}, result.patternToHost());
    }

    @Test
    void m2FullMatch() {
        MoleculeGraph host = graph(3, new Bond(0, 1, 1.0), new Bond(1, 2, 1.0));
        MatchResult result = MotifMatcher.match(host, Motifs.angle());
        assertEquals(MatchKind.MATCH, result.kind());
        assertArrayEquals(new int[]{0, 1, 2}, result.patternToHost());
        assertTrue(result.unmatchedAtoms().isEmpty());
    }

    @Test
    void m2PartialOnSingleBond() {
        MoleculeGraph host = graph(2, new Bond(0, 1, 1.0));
        MatchResult result = MotifMatcher.match(host, Motifs.angle());
        assertEquals(MatchKind.PARTIAL_MATCH, result.kind());
        assertArrayEquals(new int[]{-1, 0, 1}, result.patternToHost());
        assertEquals(List.of(0), result.unmatchedAtoms());
    }

    @Test
    void m3InducedCycleMatch() {
        MoleculeGraph host = graph(4,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(3, 0, 1.0));
        MatchResult result = MotifMatcher.match(host, Motifs.ring4());
        assertEquals(MatchKind.MATCH, result.kind());
        assertArrayEquals(new int[]{0, 1, 2, 3}, result.patternToHost());
    }

    @Test
    void m3ChordedCycleOnlyMatchesWhenNotInduced() {
        MoleculeGraph host = graph(4,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(3, 0, 1.0), new Bond(0, 2, 1.0));
        assertEquals(MatchKind.MATCH, MotifMatcher.match(host, Motifs.ring4(false)).kind());
        assertEquals(MatchKind.NO_MATCH, MotifMatcher.match(host, Motifs.ring4(true)).kind());
    }

    @Test
    void crossTermBindingMatch() {
        MoleculeGraph host = graph(6,
                new Bond(0, 1, 1.0), new Bond(0, 2, 2.0),
                new Bond(3, 4, 1.0), new Bond(3, 5, 1.0));
        MatchResult result = MotifMatcher.match(host, crossTerm());
        assertEquals(MatchKind.MATCH, result.kind());
        assertEquals(0, result.patternToHost()[0]);
        assertTrue(result.unmatchedAtoms().isEmpty());
    }

    @Test
    void crossTermBindingNoMatch() {
        MoleculeGraph host = graph(6,
                new Bond(0, 1, 1.0), new Bond(0, 2, 1.0),
                new Bond(3, 4, 2.0), new Bond(3, 5, 2.0));
        MatchResult result = MotifMatcher.match(host, crossTerm());
        assertEquals(MatchKind.NO_MATCH, result.kind());
        assertArrayEquals(new int[]{-1, -1, -1}, result.patternToHost());
        assertEquals(List.of(0, 1, 2), result.unmatchedAtoms());
    }

    @Test
    void crossTermBindingWithCustomBondTests() {
        BondTest single = (graph, a, b) -> graph.bondsOf(a).stream()
                .anyMatch(bond -> bond.a() == b && Math.abs(bond.order() - 1.0) < 1.0e-9
                        || bond.b() == b && Math.abs(bond.order() - 1.0) < 1.0e-9);
        BondTest doubleBond = (graph, a, b) -> graph.bondsOf(a).stream()
                .anyMatch(bond -> bond.a() == b && Math.abs(bond.order() - 2.0) < 1.0e-9
                        || bond.b() == b && Math.abs(bond.order() - 2.0) < 1.0e-9);
        Motif pattern = Motifs.composite(
                List.of(new MotifAtom(0, Motifs.any()),
                        new MotifAtom(1, Motifs.any()),
                        new MotifAtom(2, Motifs.any())),
                List.of(new MotifBond(0, 1, single),
                        new MotifBond(0, 2, doubleBond)));
        MoleculeGraph split = graph(6,
                new Bond(0, 1, 1.0), new Bond(0, 2, 1.0),
                new Bond(3, 4, 2.0), new Bond(3, 5, 2.0));
        assertEquals(MatchKind.NO_MATCH, MotifMatcher.match(split, pattern).kind());
        MoleculeGraph joined = graph(3, new Bond(0, 1, 1.0), new Bond(0, 2, 2.0));
        assertEquals(MatchKind.MATCH, MotifMatcher.match(joined, pattern).kind());
    }

    @Test
    void compositeMatchIsDeterministic() {
        MoleculeGraph host = graph(5,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(1, 3, 1.0),
                new Bond(4, 0, 1.0));
        Motif pattern = Motifs.composite(
                List.of(new MotifAtom(0, Motifs.any()),
                        new MotifAtom(1, Motifs.any()),
                        new MotifAtom(2, Motifs.any()),
                        new MotifAtom(3, Motifs.any())),
                List.of(new MotifBond(0, 1, Motifs.anyOrder()),
                        new MotifBond(1, 2, Motifs.anyOrder()),
                        new MotifBond(1, 3, Motifs.anyOrder())));
        MatchResult first = MotifMatcher.match(host, pattern);
        MatchResult second = MotifMatcher.match(host, pattern);
        assertEquals(MatchKind.MATCH, first.kind());
        assertArrayEquals(new int[]{0, 1, 2, 3}, first.patternToHost());
        assertEquals(first, second);
    }

    @Test
    void budgetExhaustionIsDeterministic() {
        MoleculeGraph host = graph(6,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 3, 1.0),
                new Bond(3, 4, 1.0), new Bond(4, 5, 1.0));
        MatchResult first = MotifMatcher.match(host, Motifs.angle(), 2);
        MatchResult second = MotifMatcher.match(host, Motifs.angle(), 2);
        assertNotEquals(MatchKind.MATCH, first.kind());
        assertEquals(first, second);
        assertEquals(MatchKind.MATCH, MotifMatcher.match(host, Motifs.angle()).kind());
    }

    @Test
    void resultDefensivelyCopiesArray() {
        MoleculeGraph host = graph(2, new Bond(0, 1, 1.0));
        Motif pattern = Motifs.bondPair(Motifs.any(), Motifs.any(), Motifs.order(1.0));
        MatchResult result = MotifMatcher.match(host, pattern);
        int[] exposed = result.patternToHost();
        exposed[0] = 99;
        assertArrayEquals(new int[]{0, 1}, result.patternToHost());
    }
}

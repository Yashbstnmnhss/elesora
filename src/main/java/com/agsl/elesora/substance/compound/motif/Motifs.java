package com.agsl.elesora.substance.compound.motif;

import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.MoleculeGraph;

import java.util.List;

public final class Motifs {
    private static final double EPSILON = 1.0e-9;
    private static final BondTest ANY_ORDER = (graph, a, b) -> true;

    private Motifs() {
    }

    public static AtomTest any() {
        return (graph, index) -> true;
    }

    public static AtomTest degree(int degree) {
        return (graph, index) -> graph.bondsOf(index).size() == degree;
    }

    public static AtomTest minDegree(int min) {
        return (graph, index) -> graph.bondsOf(index).size() >= min;
    }

    public static AtomTest degreeBetween(int min, int max) {
        return (graph, index) -> {
            int degree = graph.bondsOf(index).size();
            return degree >= min && degree <= max;
        };
    }

    public static AtomTest orderSum(int sum) {
        return (graph, index) -> {
            double total = 0.0;
            for (Bond bond : graph.bondsOf(index)) {
                total += bond.order();
            }
            return Math.abs(total - sum) <= EPSILON;
        };
    }

    public static BondTest anyOrder() {
        return ANY_ORDER;
    }

    public static BondTest order(double order) {
        return new FixedOrder(order);
    }

    interface FixedOrderBondTest extends BondTest {
        double requiredOrder();
    }

    private record FixedOrder(double order) implements FixedOrderBondTest {
        @Override
        public boolean test(MoleculeGraph graph, int a, int b) {
            return Math.abs(bondOrder(graph, a, b) - order) <= EPSILON;
        }

        @Override
        public double requiredOrder() {
            return order;
        }
    }

    public static BondTest delocalized() {
        return (graph, a, b) -> {
            double value = bondOrder(graph, a, b);
            return Double.isFinite(value) && Math.abs(value - Math.rint(value)) > EPSILON;
        };
    }

    public static Motif bondPair(AtomTest first, AtomTest second, BondTest bond) {
        return new Motif(
                List.of(new MotifAtom(0, first), new MotifAtom(1, second)),
                List.of(new MotifBond(0, 1, bond)),
                false);
    }

    public static Motif angle() {
        return path3(false);
    }

    public static Motif angleOpen() {
        return path3(true);
    }

    private static Motif path3(boolean induced) {
        List<MotifAtom> atoms = List.of(
                new MotifAtom(0, any()),
                new MotifAtom(1, any()),
                new MotifAtom(2, any()));
        List<MotifBond> bonds = List.of(
                new MotifBond(0, 1, anyOrder()),
                new MotifBond(1, 2, anyOrder()));
        return new Motif(atoms, bonds, induced);
    }

    public static Motif ring4() {
        return ring4(true);
    }

    public static Motif ring4(boolean induced) {
        List<MotifAtom> atoms = List.of(
                new MotifAtom(0, any()),
                new MotifAtom(1, any()),
                new MotifAtom(2, any()),
                new MotifAtom(3, any()));
        List<MotifBond> bonds = List.of(
                new MotifBond(0, 1, anyOrder()),
                new MotifBond(1, 2, anyOrder()),
                new MotifBond(2, 3, anyOrder()),
                new MotifBond(3, 0, anyOrder()));
        return new Motif(atoms, bonds, induced);
    }

    public static Motif composite(List<MotifAtom> atoms, List<MotifBond> bonds) {
        return new Motif(atoms, bonds, false);
    }

    public static Motif composite(List<MotifAtom> atoms, List<MotifBond> bonds, boolean induced) {
        return new Motif(atoms, bonds, induced);
    }

    private static double bondOrder(MoleculeGraph graph, int a, int b) {
        for (Bond bond : graph.bondsOf(a)) {
            int other = bond.a() == a ? bond.b() : bond.a();
            if (other == b) {
                return bond.order();
            }
        }
        return Double.NaN;
    }
}

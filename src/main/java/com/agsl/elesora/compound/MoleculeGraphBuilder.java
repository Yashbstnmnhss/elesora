package com.agsl.elesora.compound;

import java.util.ArrayList;
import java.util.List;

import com.agsl.elesora.element.Element;
import com.agsl.elesora.element.ElementTable;

public final class MoleculeGraphBuilder {
    private static final int MAX_BOND_ORDER = 3;
    private static final double RADIUS_BASE = 0.55;
    private static final double RADIUS_SPAN = 0.90;
    private static final double MAX_STRETCH = 1.05;
    private static final double CLASH_LIMIT = 0.30;
    private static final double COVALENT_BASE = 0.55;
    private static final double ANGLE_TOLERANCE = 0.80;
    private static final double COORDINATION_COST = 0.85;
    private static final int MAX_FRUSTRATION_PASSES = 16;

    private MoleculeGraphBuilder() {
    }

    public static MoleculeGraph build(ElementTable table, List<ElementCount> composition, long seed) {
        List<Integer> elementOf = new ArrayList<>();
        List<Integer> capacity = new ArrayList<>();
        List<Double> affinity = new ArrayList<>();
        List<Double> radius = new ArrayList<>();
        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            for (int i = 0; i < entry.count(); i++) {
                elementOf.add(entry.elementIndex());
                capacity.add(Math.max(0, element.valence()));
                affinity.add(element.affinity());
                radius.add(radiusOf(element));
            }
        }
        int n = elementOf.size();
        if (n == 0) {
            return new MoleculeGraph(List.of(), List.of());
        }

        List<Bond> bonds = connectAll(affinity, capacity);
        saturate(bonds, affinity, capacity);
        List<Atom> atoms = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            atoms.add(new Atom(i, elementOf.get(i), 0.0F, 0.0F, 0.0F));
        }

        List<Atom> laidOut = MoleculeLayout3D.relax(atoms, bonds, radius);

        for (int pass = 0; pass < MAX_FRUSTRATION_PASSES; pass++) {
            pruneUnstretched(laidOut, bonds, radius);
            laidOut = MoleculeLayout3D.relax(atoms, bonds, radius);
            if (clashScore(laidOut, bonds, radius) <= CLASH_LIMIT) {
                break;
            }
            if (!pruneWeakestBond(laidOut, bonds, affinity, radius)) {
                break;
            }
            laidOut = MoleculeLayout3D.relax(atoms, bonds, radius);
        }

        List<Bond> bondList = List.copyOf(bonds);
        return new MoleculeGraph(laidOut, bondList);
    }

    private static double clashScore(List<Atom> atoms, List<Bond> bonds, List<Double> radius) {
        int n = atoms.size();
        boolean[][] bonded = new boolean[n][n];
        boolean[][] shareNeighbor = new boolean[n][n];
        List<List<Integer>> neighbors = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            neighbors.add(new ArrayList<>());
        }
        for (Bond bond : bonds) {
            bonded[bond.a()][bond.b()] = true;
            bonded[bond.b()][bond.a()] = true;
            neighbors.get(bond.a()).add(bond.b());
            neighbors.get(bond.b()).add(bond.a());
        }
        for (int center = 0; center < n; center++) {
            List<Integer> around = neighbors.get(center);
            for (int i = 0; i < around.size(); i++) {
                for (int j = i + 1; j < around.size(); j++) {
                    shareNeighbor[around.get(i)][around.get(j)] = true;
                    shareNeighbor[around.get(j)][around.get(i)] = true;
                }
            }
        }

        double total = 0.0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (bonded[i][j]) {
                    continue;
                }
                double distance = distance(atoms, i, j);
                double contact = radius.get(i) + radius.get(j);
                if (shareNeighbor[i][j]) {
                    contact *= ANGLE_TOLERANCE;
                }
                double overlap = contact - distance;
                if (overlap > 0) {
                    total += overlap;
                }
            }
        }
        return total;
    }

    private static boolean pruneWeakestBond(List<Atom> atoms, List<Bond> bonds,
                                            List<Double> affinity, List<Double> radius) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < bonds.size(); i++) {
            order.add(i);
        }
        order.sort((first, second) -> {
            Bond a = bonds.get(first);
            Bond b = bonds.get(second);
            double gapA = Math.abs(affinity.get(a.a()) - affinity.get(a.b())) + a.order();
            double gapB = Math.abs(affinity.get(b.a()) - affinity.get(b.b())) + b.order();
            return Double.compare(gapA, gapB);
        });
        for (int index : order) {
            Bond bond = bonds.get(index);
            bonds.remove(index);
            if (connected(atoms.size(), bonds)) {
                return true;
            }
            bonds.add(index, bond);
        }
        return false;
    }

    private static boolean connected(int n, List<Bond> bonds) {
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (Bond bond : bonds) {
            int a = root(parent, bond.a());
            int b = root(parent, bond.b());
            if (a != b) {
                parent[a] = b;
            }
        }
        int first = root(parent, 0);
        for (int i = 1; i < n; i++) {
            if (root(parent, i) != first) {
                return false;
            }
        }
        return true;
    }

    private static int root(int[] parent, int value) {
        while (parent[value] != value) {
            parent[value] = parent[parent[value]];
            value = parent[value];
        }
        return value;
    }

    private static void pruneUnstretched(List<Atom> laidOut, List<Bond> bonds, List<Double> radius) {
        for (int index = bonds.size() - 1; index >= 0; index--) {
            Bond bond = bonds.get(index);
            Atom first = laidOut.get(bond.a());
            Atom second = laidOut.get(bond.b());
            double dx = first.x() - second.x();
            double dy = first.y() - second.y();
            double dz = first.z() - second.z();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double limit = radius.get(bond.a()) + radius.get(bond.b()) + MAX_STRETCH;
            if (distance > limit) {
                bonds.remove(index);
            }
        }
    }

    public static double radiusOf(Element element) {
        double density = Math.min(1.0, Math.max(0.0, element.cohesion() / 10.0));
        double valenceLift = Math.min(0.20, element.valence() * 0.05);
        return RADIUS_BASE + RADIUS_SPAN * (1.0 - density) + valenceLift;
    }

    private static List<Bond> connectAll(List<Double> affinity, List<Integer> capacity) {
        List<Bond> bonds = new ArrayList<>();
        int n = affinity.size();
        if (n <= 1) {
            return bonds;
        }
        boolean[] linked = new boolean[n];
        linked[0] = true;
        int linkedCount = 1;
        while (linkedCount < n) {
            int bestA = -1;
            int bestB = -1;
            double bestGap = -1.0;
            for (int i = 0; i < n; i++) {
                if (!linked[i]) {
                    continue;
                }
                for (int j = 0; j < n; j++) {
                    if (linked[j]) {
                        continue;
                    }
                    double gap = Math.abs(affinity.get(i) - affinity.get(j));
                    if (gap > bestGap) {
                        bestGap = gap;
                        bestA = i;
                        bestB = j;
                    }
                }
            }
            if (bestA < 0) {
                break;
            }
            bonds.add(new Bond(Math.min(bestA, bestB), Math.max(bestA, bestB), 1.0));
            if (capacity.get(bestA) > 0) {
                capacity.set(bestA, capacity.get(bestA) - 1);
            }
            if (capacity.get(bestB) > 0) {
                capacity.set(bestB, capacity.get(bestB) - 1);
            }
            linked[bestB] = true;
            linkedCount++;
        }
        return bonds;
    }

    private static void saturate(List<Bond> bonds, List<Double> affinity, List<Integer> capacity) {
        int n = affinity.size();
        int[] neighbors = new int[n];
        for (Bond bond : bonds) {
            neighbors[bond.a()]++;
            neighbors[bond.b()]++;
        }
        while (true) {
            int bestA = -1;
            int bestB = -1;
            double bestScore = -1.0;
            for (int i = 0; i < n; i++) {
                if (capacity.get(i) <= 0) {
                    continue;
                }
                for (int j = i + 1; j < n; j++) {
                    if (capacity.get(j) <= 0) {
                        continue;
                    }
                    int index = findBond(bonds, i, j);
                    double order = index < 0 ? 0.0 : bonds.get(index).order();
                    if (order >= MAX_BOND_ORDER) {
                        continue;
                    }
                    double gap = Math.abs(affinity.get(i) - affinity.get(j));
                    double driving = COVALENT_BASE + gap;
                    double unsaturation = 1.0 + capacity.get(i) + capacity.get(j);
                    double coordination = index < 0 ? COORDINATION_COST * (neighbors[i] + neighbors[j]) : 0.0;
                    double score = driving * unsaturation / (1.0 + order) - coordination;
                    if (score > bestScore) {
                        bestScore = score;
                        bestA = i;
                        bestB = j;
                    }
                }
            }
            if (bestA < 0) {
                break;
            }
            int existing = findBond(bonds, bestA, bestB);
            if (existing < 0) {
                bonds.add(new Bond(bestA, bestB, 1.0));
                neighbors[bestA]++;
                neighbors[bestB]++;
            } else {
                Bond bond = bonds.get(existing);
                bonds.set(existing, new Bond(bond.a(), bond.b(), bond.order() + 1));
            }
            capacity.set(bestA, capacity.get(bestA) - 1);
            capacity.set(bestB, capacity.get(bestB) - 1);
        }
    }
        List<Bond> bonds = new ArrayList<>();
        int n = affinity.size();
        int[] neighbors = new int[n];
        while (true) {
            int bestA = -1;
            int bestB = -1;
            double bestScore = -1.0;
            for (int i = 0; i < n; i++) {
                if (capacity.get(i) <= 0) {
                    continue;
                }
                for (int j = i + 1; j < n; j++) {
                    if (capacity.get(j) <= 0) {
                        continue;
                    }
                    int index = findBond(bonds, i, j);
                    double order = index < 0 ? 0.0 : bonds.get(index).order();
                    if (order >= MAX_BOND_ORDER) {
                        continue;
                    }
                    double gap = Math.abs(affinity.get(i) - affinity.get(j));
                    double driving = COVALENT_BASE + gap;
                    double unsaturation = 1.0 + capacity.get(i) + capacity.get(j);
                    double coordination = index < 0 ? COORDINATION_COST * (neighbors[i] + neighbors[j]) : 0.0;
                    double score = driving * unsaturation / (1.0 + order) - coordination;
                    if (score > bestScore) {
                        bestScore = score;
                        bestA = i;
                        bestB = j;
                    }
                }
            }
            if (bestA < 0) {
                break;
            }
            int existing = findBond(bonds, bestA, bestB);
            if (existing < 0) {
                bonds.add(new Bond(bestA, bestB, 1.0));
                neighbors[bestA]++;
                neighbors[bestB]++;
            } else {
                Bond bond = bonds.get(existing);
                bonds.set(existing, new Bond(bond.a(), bond.b(), bond.order() + 1));
            }
            capacity.set(bestA, capacity.get(bestA) - 1);
            capacity.set(bestB, capacity.get(bestB) - 1);
        }
    }

    private static int findBond(List<Bond> bonds, int a, int b) {
        for (int i = 0; i < bonds.size(); i++) {
            Bond bond = bonds.get(i);
            if ((bond.a() == a && bond.b() == b) || (bond.a() == b && bond.b() == a)) {
                return i;
            }
        }
        return -1;
    }

    private static double distance(List<Atom> atoms, int i, int j) {
        Atom first = atoms.get(i);
        Atom second = atoms.get(j);
        double dx = first.x() - second.x();
        double dy = first.y() - second.y();
        double dz = first.z() - second.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}

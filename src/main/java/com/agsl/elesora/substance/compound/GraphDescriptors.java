package com.agsl.elesora.substance.compound;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class GraphDescriptors {
    private final int ringCount;
    private final int smallestRing;
    private final int delocalizedRings;
    private final int branchAtoms;
    private final int longestChain;
    private final double crowding;
    private final double averageBondOrder;

    private GraphDescriptors(int ringCount, int smallestRing, int delocalizedRings,
                             int branchAtoms, int longestChain, double crowding, double averageBondOrder) {
        this.ringCount = ringCount;
        this.smallestRing = smallestRing;
        this.delocalizedRings = delocalizedRings;
        this.branchAtoms = branchAtoms;
        this.longestChain = longestChain;
        this.crowding = crowding;
        this.averageBondOrder = averageBondOrder;
    }

    public static GraphDescriptors of(MoleculeGraph graph, List<Double> radius) {
        int n = graph.size();
        if (n == 0) {
            return new GraphDescriptors(0, 0, 0, 0, 0, 0.0, 0.0);
        }

        int branchAtoms = 0;
        double bondSum = 0.0;
        for (Atom atom : graph.atoms()) {
            List<Bond> bonds = graph.bondsOf(atom.index());
            if (bonds.size() >= 3) {
                branchAtoms++;
            }
            for (Bond bond : bonds) {
                bondSum += bond.order();
            }
        }
        double averageBondOrder = graph.bonds().isEmpty() ? 0.0 : bondSum / graph.bonds().size();

        int[] cycleRank = {0};
        int[] smallest = {Integer.MAX_VALUE};
        int[] delocalized = {0};
        findRings(graph, cycleRank, smallest, delocalized);

        int longest = longestChain(graph);
        double crowding = crowding(graph, radius);

        return new GraphDescriptors(cycleRank[0],
                smallest[0] == Integer.MAX_VALUE ? 0 : smallest[0],
                delocalized[0], branchAtoms, longest, crowding, averageBondOrder);
    }

    private static void findRings(MoleculeGraph graph, int[] cycleRank, int[] smallest, int[] delocalized) {
        int n = graph.size();
        int edges = graph.bonds().size();
        int components = components(graph);
        cycleRank[0] = Math.max(0, edges - n + components);

        for (Bond removed : graph.bonds()) {
            List<Bond> rest = new ArrayList<>();
            for (Bond bond : graph.bonds()) {
                if (bond != removed) {
                    rest.add(bond);
                }
            }
            if (connectedWithout(graph, rest, removed.a(), removed.b())) {
                int size = shortPath(graph, rest, removed.a(), removed.b());
                if (size > 0) {
                    smallest[0] = Math.min(smallest[0], size);
                    if (hasAlternating(graph, removed, rest)) {
                        delocalized[0]++;
                    }
                }
            }
        }
        delocalized[0] = delocalized[0] / 2;
    }

    private static boolean hasAlternating(MoleculeGraph graph, Bond removedBond, List<Bond> rest) {
        int order = (int) Math.round(removedBond.order());
        for (Bond bond : rest) {
            int other = (int) Math.round(bond.order());
            if (other != order) {
                return true;
            }
        }
        return false;
    }

    private static int components(MoleculeGraph graph) {
        int n = graph.size();
        if (n == 0) {
            return 0;
        }
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (Bond bond : graph.bonds()) {
            int a = root(parent, bond.a());
            int b = root(parent, bond.b());
            if (a != b) {
                parent[a] = b;
            }
        }
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (root(parent, i) == i) {
                count++;
            }
        }
        return count;
    }

    private static boolean connectedWithout(MoleculeGraph graph, List<Bond> rest, int from, int to) {
        return shortPath(graph, rest, from, to) > 0 || from == to;
    }

    private static int shortPath(MoleculeGraph graph, List<Bond> rest, int from, int to) {
        int n = graph.size();
        int[] distance = new int[n];
        for (int i = 0; i < n; i++) {
            distance[i] = -1;
        }
        Deque<Integer> queue = new ArrayDeque<>();
        distance[from] = 0;
        queue.add(from);
        while (!queue.isEmpty()) {
            int current = queue.poll();
            if (current == to) {
                return distance[current] + 1;
            }
            for (Bond bond : rest) {
                int next = -1;
                if (bond.a() == current) {
                    next = bond.b();
                } else if (bond.b() == current) {
                    next = bond.a();
                }
                if (next >= 0 && distance[next] < 0) {
                    distance[next] = distance[current] + 1;
                    queue.add(next);
                }
            }
        }
        return distance[to] < 0 ? 0 : distance[to] + 1;
    }

    private static int longestChain(MoleculeGraph graph) {
        int best = 0;
        for (Atom atom : graph.atoms()) {
            int[] distance = bfs(graph, atom.index());
            for (int value : distance) {
                best = Math.max(best, value);
            }
        }
        return best + 1;
    }

    private static int[] bfs(MoleculeGraph graph, int start) {
        int n = graph.size();
        int[] distance = new int[n];
        for (int i = 0; i < n; i++) {
            distance[i] = -1;
        }
        Deque<Integer> queue = new ArrayDeque<>();
        distance[start] = 0;
        queue.add(start);
        while (!queue.isEmpty()) {
            int current = queue.poll();
            for (Bond bond : graph.bondsOf(current)) {
                int next = bond.a() == current ? bond.b() : bond.a();
                if (distance[next] < 0) {
                    distance[next] = distance[current] + 1;
                    queue.add(next);
                }
            }
        }
        int max = 0;
        for (int value : distance) {
            max = Math.max(max, value);
        }
        return distance;
    }

    private static double crowding(MoleculeGraph graph, List<Double> radius) {
        double total = 0.0;
        int count = 0;
        for (Bond bond : graph.bonds()) {
            Atom first = graph.atom(bond.a());
            Atom second = graph.atom(bond.b());
            double dx = first.x() - second.x();
            double dy = first.y() - second.y();
            double dz = first.z() - second.z();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.001;
            double needed = radius.get(bond.a()) + radius.get(bond.b());
            if (distance < needed) {
                total += (needed - distance) / needed;
            }
            count++;
        }
        return count == 0 ? 0.0 : total / count;
    }

    private static int root(int[] parent, int value) {
        while (parent[value] != value) {
            parent[value] = parent[parent[value]];
            value = parent[value];
        }
        return value;
    }

    public int ringCount() {
        return ringCount;
    }

    public int smallestRing() {
        return smallestRing;
    }

    public int delocalizedRings() {
        return delocalizedRings;
    }

    public int branchAtoms() {
        return branchAtoms;
    }

    public int longestChain() {
        return longestChain;
    }

    public double crowding() {
        return crowding;
    }

    public double averageBondOrder() {
        return averageBondOrder;
    }

    public double ringStrain() {
        if (ringCount == 0 || smallestRing == 0) {
            return 0.0;
        }
        return Math.max(0.0, 6.0 - smallestRing) / 6.0;
    }
}

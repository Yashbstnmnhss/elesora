package com.agsl.elesora.substance.compound.motif;

import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.MoleculeGraph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MotifMatcher {
    public static final int DEFAULT_BUDGET = 200000;

    private MotifMatcher() {
    }

    public static MatchResult match(MoleculeGraph graph, Motif pattern) {
        return match(graph, pattern, DEFAULT_BUDGET);
    }

    public static MatchResult match(MoleculeGraph graph, Motif pattern, int budget) {
        return new Search(graph, pattern, Math.max(0, budget)).run();
    }

    private record Edge(int u, int v, BondTest test) {
    }

    private static final class Search {
        private final MoleculeGraph graph;
        private final Motif pattern;
        private final int n;
        private final int hostSize;
        private final int[] idOf;
        private final AtomTest[] atomTests;
        private final List<Edge> edges;
        private final List<List<Edge>> adjacency;
        private final boolean[][] patternAdjacent;
        private final boolean[][] hostBonded;
        private final List<int[]> hostEdges;
        private final boolean induced;
        private final boolean edgeless;
        private final boolean[] multiConstraint;
        private final int[] nodes;

        private int[] assign;
        private boolean[] usedHost;
        private boolean[] assigned;
        private int[] bestPartialAssign;
        private int bestPartialEdges;
        private int bestPartialVertices;
        private int[] bestFullAssign;
        private boolean fullFound;
        private boolean fullPlainFound;

        private Search(MoleculeGraph graph, Motif pattern, int budget) {
            this.graph = graph;
            this.pattern = pattern;
            this.nodes = new int[]{budget};

            List<MotifAtom> sorted = new ArrayList<>(pattern.atoms());
            sorted.sort(Comparator.comparingInt(MotifAtom::id));
            this.n = sorted.size();
            this.idOf = new int[n];
            this.atomTests = new AtomTest[n];
            Map<Integer, Integer> positionById = new HashMap<>();
            for (int i = 0; i < n; i++) {
                MotifAtom atom = sorted.get(i);
                idOf[i] = atom.id();
                atomTests[i] = atom.test();
                positionById.put(atom.id(), i);
            }

            this.edges = new ArrayList<>();
            for (MotifBond bond : pattern.bonds()) {
                Integer u = positionById.get(bond.a());
                Integer v = positionById.get(bond.b());
                if (u == null || v == null || u.equals(v)) {
                    continue;
                }
                int low = Math.min(u, v);
                int high = Math.max(u, v);
                edges.add(new Edge(low, high, bond.test()));
            }
            edges.sort(Comparator.<Edge>comparingInt(Edge::u).thenComparingInt(Edge::v));

            this.adjacency = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                adjacency.add(new ArrayList<>());
            }
            for (Edge edge : edges) {
                adjacency.get(edge.u()).add(edge);
                adjacency.get(edge.v()).add(edge);
            }

            this.patternAdjacent = new boolean[n][n];
            for (Edge edge : edges) {
                patternAdjacent[edge.u()][edge.v()] = true;
                patternAdjacent[edge.v()][edge.u()] = true;
            }

            this.multiConstraint = new boolean[n];
            for (int vertex = 0; vertex < n; vertex++) {
                List<BondTest> distinct = new ArrayList<>();
                for (Edge edge : adjacency.get(vertex)) {
                    boolean seen = false;
                    for (BondTest existing : distinct) {
                        if (existing == edge.test()) {
                            seen = true;
                            break;
                        }
                    }
                    if (!seen) {
                        distinct.add(edge.test());
                    }
                }
                multiConstraint[vertex] = distinct.size() >= 2;
            }

            this.hostSize = graph.size();
            this.hostBonded = new boolean[hostSize][hostSize];
            for (Bond bond : graph.bonds()) {
                int a = bond.a();
                int b = bond.b();
                if (a < 0 || b < 0 || a >= hostSize || b >= hostSize || a == b) {
                    continue;
                }
                int low = Math.min(a, b);
                int high = Math.max(a, b);
                hostBonded[low][high] = true;
                hostBonded[high][low] = true;
            }
            this.hostEdges = new ArrayList<>();
            for (int a = 0; a < hostSize; a++) {
                for (int b = a + 1; b < hostSize; b++) {
                    if (hostBonded[a][b]) {
                        hostEdges.add(new int[]{a, b});
                    }
                }
            }

            this.induced = pattern.induced();
            this.edgeless = edges.isEmpty();
        }

        private MatchResult run() {
            if (n == 0) {
                return new MatchResult(MatchKind.MATCH, new int[0], List.of());
            }
            freshState();
            if (edgeless) {
                runEdgeless();
            } else {
                runConnected();
            }
            return buildResult();
        }

        private void runConnected() {
            for (Edge seed : edges) {
                if (nodes[0] <= 0) {
                    return;
                }
                for (int[] hostEdge : hostEdges) {
                    if (nodes[0] <= 0) {
                        return;
                    }
                    for (int orientation = 0; orientation < 2; orientation++) {
                        if (nodes[0] <= 0) {
                            return;
                        }
                        int ha = orientation == 0 ? hostEdge[0] : hostEdge[1];
                        int hb = orientation == 0 ? hostEdge[1] : hostEdge[0];
                        if (!atomTests[seed.u()].test(graph, ha) || !atomTests[seed.v()].test(graph, hb)) {
                            continue;
                        }
                        int seedEdgeCount = 0;
                        boolean seedValid = true;
                        for (Edge candidate : edges) {
                            if ((candidate.u() == seed.u() && candidate.v() == seed.v())
                                    || (candidate.u() == seed.v() && candidate.v() == seed.u())) {
                                seedEdgeCount++;
                                if (!bondOk(candidate, ha, hb)) {
                                    seedValid = false;
                                    break;
                                }
                            }
                        }
                        if (!seedValid) {
                            continue;
                        }
                        nodes[0]--;
                        freshState();
                        assign[seed.u()] = ha;
                        assign[seed.v()] = hb;
                        usedHost[ha] = true;
                        usedHost[hb] = true;
                        assigned[seed.u()] = true;
                        assigned[seed.v()] = true;
                        grow(seedEdgeCount, 2);
                    }
                }
            }
        }

        private void runEdgeless() {
            for (int host = 0; host < hostSize; host++) {
                if (nodes[0] <= 0) {
                    return;
                }
                if (!atomTests[0].test(graph, host)) {
                    continue;
                }
                nodes[0]--;
                freshState();
                assign[0] = host;
                usedHost[host] = true;
                assigned[0] = true;
                grow(0, 1);
            }
        }

        private void freshState() {
            assign = new int[n];
            Arrays.fill(assign, -1);
            usedHost = new boolean[hostSize];
            assigned = new boolean[n];
        }

        private void grow(int matchedEdges, int assignedCount) {
            if (nodes[0] <= 0) {
                return;
            }
            nodes[0]--;
            recordState(matchedEdges, assignedCount);
            if (assignedCount == n) {
                fullPlainFound = true;
                if (!induced || inducedValid()) {
                    fullFound = true;
                    if (bestFullAssign == null || lexLess(assign, bestFullAssign)) {
                        bestFullAssign = assign.clone();
                    }
                }
                return;
            }

            int bestVertex = -1;
            List<Integer> bestCandidates = null;
            for (int v = 0; v < n; v++) {
                if (assigned[v] || !adjacentToAssigned(v)) {
                    continue;
                }
                List<Integer> candidates = candidatesFor(v);
                if (bestCandidates == null || candidates.size() < bestCandidates.size()) {
                    bestVertex = v;
                    bestCandidates = candidates;
                    if (candidates.isEmpty()) {
                        break;
                    }
                }
            }
            if (bestCandidates == null || bestCandidates.isEmpty()) {
                return;
            }

            for (int host : bestCandidates) {
                if (nodes[0] <= 0) {
                    return;
                }
                assign[bestVertex] = host;
                usedHost[host] = true;
                assigned[bestVertex] = true;
                int added = 0;
                for (Edge edge : adjacency.get(bestVertex)) {
                    int other = edge.u() == bestVertex ? edge.v() : edge.u();
                    if (assigned[other]) {
                        added++;
                    }
                }
                grow(matchedEdges + added, assignedCount + 1);
                assigned[bestVertex] = false;
                usedHost[host] = false;
                assign[bestVertex] = -1;
            }
        }

        private boolean adjacentToAssigned(int vertex) {
            if (edgeless) {
                return true;
            }
            for (Edge edge : adjacency.get(vertex)) {
                int other = edge.u() == vertex ? edge.v() : edge.u();
                if (assigned[other]) {
                    return true;
                }
            }
            return false;
        }

        private List<Integer> candidatesFor(int vertex) {
            List<Integer> candidates = new ArrayList<>();
            for (int host = 0; host < hostSize; host++) {
                if (usedHost[host] || !atomTests[vertex].test(graph, host)) {
                    continue;
                }
                boolean valid = true;
                for (Edge edge : adjacency.get(vertex)) {
                    int other = edge.u() == vertex ? edge.v() : edge.u();
                    if (!assigned[other]) {
                        continue;
                    }
                    int otherHost = assign[other];
                    if (!hostBonded[Math.min(host, otherHost)][Math.max(host, otherHost)]
                            || !bondOk(edge, host, otherHost)) {
                        valid = false;
                        break;
                    }
                }
                if (valid) {
                    candidates.add(host);
                }
            }
            return candidates;
        }

        private boolean bondOk(Edge edge, int a, int b) {
            return edge.test().test(graph, Math.min(a, b), Math.max(a, b));
        }

        private boolean inducedValid() {
            for (int i = 0; i < n; i++) {
                if (!assigned[i]) {
                    continue;
                }
                for (int j = i + 1; j < n; j++) {
                    if (!assigned[j]) {
                        continue;
                    }
                    int a = assign[i];
                    int b = assign[j];
                    if (patternAdjacent[i][j] != hostBonded[Math.min(a, b)][Math.max(a, b)]) {
                        return false;
                    }
                }
            }
            return true;
        }

        private void recordState(int matchedEdges, int assignedCount) {
            if (matchedEdges < 1 || (induced && !inducedValid())) {
                return;
            }
            for (int vertex = 0; vertex < n; vertex++) {
                if (!assigned[vertex] || !multiConstraint[vertex]) {
                    continue;
                }
                for (Edge edge : adjacency.get(vertex)) {
                    int other = edge.u() == vertex ? edge.v() : edge.u();
                    if (!assigned[other]) {
                        return;
                    }
                }
            }
            if (bestPartialAssign == null
                    || matchedEdges > bestPartialEdges
                    || (matchedEdges == bestPartialEdges && assignedCount > bestPartialVertices)
                    || (matchedEdges == bestPartialEdges && assignedCount == bestPartialVertices
                        && lexLess(assign, bestPartialAssign))) {
                bestPartialAssign = assign.clone();
                bestPartialEdges = matchedEdges;
                bestPartialVertices = assignedCount;
            }
        }

        private boolean lexLess(int[] left, int[] right) {
            for (int i = 0; i < left.length; i++) {
                if (left[i] != right[i]) {
                    return left[i] < right[i];
                }
            }
            return false;
        }

        private MatchResult buildResult() {
            if (fullFound && bestFullAssign != null) {
                return new MatchResult(MatchKind.MATCH, bestFullAssign, List.of());
            }
            if (induced && fullPlainFound) {
                return noMatch();
            }
            if (bestPartialAssign != null) {
                List<Integer> unmatched = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    if (bestPartialAssign[i] < 0) {
                        unmatched.add(idOf[i]);
                    }
                }
                unmatched.sort(Integer::compareTo);
                return new MatchResult(MatchKind.PARTIAL_MATCH, bestPartialAssign, unmatched);
            }
            return noMatch();
        }

        private MatchResult noMatch() {
            int[] empty = new int[n];
            Arrays.fill(empty, -1);
            List<Integer> unmatched = new ArrayList<>();
            for (int id : idOf) {
                unmatched.add(id);
            }
            unmatched.sort(Integer::compareTo);
            return new MatchResult(MatchKind.NO_MATCH, empty, unmatched);
        }
    }
}

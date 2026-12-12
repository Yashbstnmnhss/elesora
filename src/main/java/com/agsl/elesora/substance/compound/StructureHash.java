package com.agsl.elesora.substance.compound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class StructureHash {
    private static final int MAX_PERMUTATIONS = 200000;

    private StructureHash() {
    }

    public static long hash(MoleculeGraph graph) {
        int size = graph.size();
        if (size == 0) {
            return 0L;
        }
        int[] colors = initialColors(graph);
        refine(graph, colors);

        Map<Integer, List<Integer>> groups = new HashMap<>();
        int[] colorOf = new int[size];
        for (int i = 0; i < size; i++) {
            colorOf[i] = colors[i];
            groups.computeIfAbsent(colors[i], key -> new ArrayList<>()).add(i);
        }
        if (groups.size() == size) {
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                order.add(i);
            }
            order.sort(Comparator.comparingInt(i -> colors[i]));
            int[] canonical = order.stream().mapToInt(Integer::intValue).toArray();
            return fingerprint(signature(graph, canonical));
        }

        List<Integer> sequence = new ArrayList<>();
        groups.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> sequence.addAll(entry.getValue()));

        int[] best = sequence.stream().mapToInt(Integer::intValue).toArray();
        String[] bestSignature = {signature(graph, best)};
        int[] work = best.clone();
        int[] used = new int[size];
        int[] permutations = {0};
        search(graph, sequence, groups, colorOf, work, used, 0, permutations, current -> {
            String candidate = signature(graph, current);
            if (candidate.compareTo(bestSignature[0]) < 0) {
                bestSignature[0] = candidate;
                System.arraycopy(current, 0, best, 0, size);
            }
        });
        return fingerprint(bestSignature[0]);
    }

    private static int[] initialColors(MoleculeGraph graph) {
        int size = graph.size();
        int[] colors = new int[size];
        for (int i = 0; i < size; i++) {
            double sum = 0.0;
            for (Bond bond : graph.bondsOf(i)) {
                sum += bond.order();
            }
            colors[i] = graph.atom(i).elementIndex() * 1000 + graph.bondsOf(i).size() * 100 + (int) sum;
        }
        return colors;
    }

    private static void refine(MoleculeGraph graph, int[] colors) {
        int size = graph.size();
        for (int iteration = 0; iteration < Math.min(size, 8); iteration++) {
            Map<String, Integer> ranks = new HashMap<>();
            String[] keys = new String[size];
            for (int i = 0; i < size; i++) {
                List<String> neighbors = new ArrayList<>();
                for (Bond bond : graph.bondsOf(i)) {
                    int other = bond.a() == i ? bond.b() : bond.a();
                    neighbors.add(bond.order() + ":" + colors[other]);
                }
                neighbors.sort(Comparator.naturalOrder());
                keys[i] = colors[i] + "[" + String.join(",", neighbors) + "]";
            }
            int[] next = new int[size];
            for (int i = 0; i < size; i++) {
                next[i] = ranks.computeIfAbsent(keys[i], key -> ranks.size());
            }
            boolean changed = false;
            for (int i = 0; i < size; i++) {
                if (next[i] != colors[i]) {
                    changed = true;
                    break;
                }
            }
            System.arraycopy(next, 0, colors, 0, size);
            if (!changed) {
                break;
            }
        }
    }

    private interface Acceptor {
        void accept(int[] order);
    }

    private static void search(MoleculeGraph graph, List<Integer> sequence, Map<Integer, List<Integer>> groups,
                               int[] colorOf, int[] work, int[] used, int depth, int[] permutations, Acceptor acceptor) {
        if (permutations[0] >= MAX_PERMUTATIONS) {
            return;
        }
        if (depth == sequence.size()) {
            permutations[0]++;
            acceptor.accept(work);
            return;
        }
        int node = sequence.get(depth);
        List<Integer> candidates = groups.get(colorOf[node]);
        if (candidates == null) {
            return;
        }
        for (int candidate : candidates) {
            if (used[candidate] != 0) {
                continue;
            }
            used[candidate] = 1;
            work[depth] = candidate;
            search(graph, sequence, groups, colorOf, work, used, depth + 1, permutations, acceptor);
            used[candidate] = 0;
            if (permutations[0] >= MAX_PERMUTATIONS) {
                return;
            }
        }
    }

    private static String signature(MoleculeGraph graph, int[] order) {
        int size = order.length;
        int[] position = new int[size];
        for (int i = 0; i < size; i++) {
            position[order[i]] = i;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < size; i++) {
            int atom = order[i];
            builder.append(graph.atom(atom).elementIndex()).append(':');
            List<String> edges = new ArrayList<>();
            for (Bond bond : graph.bondsOf(atom)) {
                int other = bond.a() == atom ? bond.b() : bond.a();
                edges.add(position[other] + "=" + (int) bond.order());
            }
            edges.sort(Comparator.naturalOrder());
            builder.append(String.join(",", edges)).append(';');
        }
        return builder.toString();
    }

    private static long fingerprint(String value) {
        long hash = 0xCBF29CE484222325L;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x100000001B3L;
        }
        return hash;
    }
}

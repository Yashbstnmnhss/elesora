package com.agsl.elesora.materialize.liquid;

import java.util.HashMap;
import java.util.Map;

public final class SectionUnionFind {
    private final Map<Long, Long> parent = new HashMap<>();

    public long find(long node) {
        Long current = parent.get(node);
        if (current == null) {
            parent.put(node, node);
            return node;
        }
        long root = node;
        long next = current;
        while (next != root) {
            root = next;
            Long up = parent.get(root);
            if (up == null) {
                parent.put(root, root);
                break;
            }
            next = up;
        }
        long walk = node;
        while (walk != root) {
            Long up = parent.get(walk);
            parent.put(walk, root);
            if (up == null) {
                break;
            }
            walk = up;
        }
        return root;
    }

    public long union(long first, long second) {
        long left = find(first);
        long right = find(second);
        if (left == right) {
            return left;
        }
        long root = Math.min(left, right);
        parent.put(left, root);
        parent.put(right, root);
        return root;
    }

    public int size() {
        return parent.size();
    }

    public void clear() {
        parent.clear();
    }

    public long[] roots() {
        return parent.values().stream().mapToLong(Long::longValue).distinct().sorted()
                .toArray();
    }
}

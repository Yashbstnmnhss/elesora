package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.motif.AtomTest;
import com.agsl.elesora.substance.compound.motif.BondTest;
import com.agsl.elesora.substance.compound.motif.Motif;
import com.agsl.elesora.substance.compound.motif.MotifAtom;
import com.agsl.elesora.substance.compound.motif.MotifBond;
import com.agsl.elesora.substance.compound.motif.Motifs;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record MotifSpec(String id, String kind, boolean induced, Double order,
                        int centerMinDegree, List<Atom> atoms, List<Bond> bonds) {
    private static final Set<String> KINDS = Set.of("bond_pair", "angle", "ring4", "composite");

    public static DataResult<MotifSpec> decode(JsonElement element) {
        try {
            JsonObject object = element.getAsJsonObject();
            String id = string(object, "id");
            if (id.isBlank()) {
                return error("motif id must be nonblank");
            }
            String kind = string(object, "kind");
            if (!KINDS.contains(kind)) {
                return error("unknown motif kind: " + kind);
            }
            boolean induced = object.has("induced") ? bool(object, "induced") : "ring4".equals(kind);
            Double order = null;
            if (object.has("order")) {
                order = number(object, "order");
                if (!Double.isFinite(order) || order < 0.0) {
                    return error("motif order must be finite and non-negative");
                }
            }
            if ("composite".equals(kind) && order != null) {
                return error("composite motifs use per-bond order, not a top-level order");
            }
            int centerMinDegree = object.has("center_min_degree")
                    ? integer(object, "center_min_degree") : 0;
            List<Atom> atoms = readAtoms(object);
            List<Bond> bonds = readBonds(object);
            if ("composite".equals(kind)) {
                String problem = validateGraph(atoms, bonds);
                if (problem != null) {
                    return error(problem);
                }
            }
            return DataResult.success(new MotifSpec(id, kind, induced, order, centerMinDegree,
                    atoms, bonds));
        } catch (RuntimeException failure) {
            return DataResult.error(() -> "bad motif: " + failure.getMessage());
        }
    }

    public Motif toMotif() {
        return switch (kind) {
            case "bond_pair" -> Motifs.bondPair(Motifs.any(), Motifs.any(), bondTest(order()));
            case "angle" -> new Motif(
                    List.of(
                            new MotifAtom(0, Motifs.any()),
                            new MotifAtom(1, centerMinDegree() > 0
                                    ? Motifs.minDegree(centerMinDegree()) : Motifs.any()),
                            new MotifAtom(2, Motifs.any())),
                    List.of(
                            new MotifBond(0, 1, bondTest(order())),
                            new MotifBond(1, 2, bondTest(order()))),
                    induced());
            case "ring4" -> Motifs.composite(
                    List.of(
                            new MotifAtom(0, Motifs.any()),
                            new MotifAtom(1, Motifs.any()),
                            new MotifAtom(2, Motifs.any()),
                            new MotifAtom(3, Motifs.any())),
                    List.of(
                            new MotifBond(0, 1, bondTest(order())),
                            new MotifBond(1, 2, bondTest(order())),
                            new MotifBond(2, 3, bondTest(order())),
                            new MotifBond(3, 0, bondTest(order()))),
                    induced());
            case "composite" -> {
                List<MotifAtom> patternAtoms = new ArrayList<>();
                for (Atom atom : atoms()) {
                    Integer min = atom.minDegree();
                    Integer max = atom.maxDegree();
                    AtomTest test = min == null && max == null ? Motifs.any()
                            : Motifs.degreeBetween(
                                    min == null ? Integer.MIN_VALUE : min,
                                    max == null ? Integer.MAX_VALUE : max);
                    patternAtoms.add(new MotifAtom(atom.id(), test));
                }
                List<MotifBond> patternBonds = new ArrayList<>();
                for (Bond bond : bonds()) {
                    patternBonds.add(new MotifBond(bond.a(), bond.b(), bondTest(bond.order())));
                }
                yield Motifs.composite(patternAtoms, patternBonds, induced());
            }
            default -> throw new IllegalStateException("unknown motif kind: " + kind);
        };
    }

    private static BondTest bondTest(Double order) {
        return order == null ? Motifs.anyOrder() : Motifs.order(order);
    }

    private static <T> DataResult<T> error(String message) {
        return DataResult.error(() -> message);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalStateException("expected string for " + key);
        }
        return value.getAsString();
    }

    private static boolean bool(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalStateException("expected boolean for " + key);
        }
        return value.getAsBoolean();
    }

    private static double number(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalStateException("expected number for " + key);
        }
        return value.getAsDouble();
    }

    private static int integer(JsonObject object, String key) {
        double value = number(object, key);
        if (!Double.isFinite(value) || value != Math.rint(value)
                || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new IllegalStateException("expected integer for " + key);
        }
        return (int) value;
    }

    private static List<Atom> readAtoms(JsonObject object) {
        if (!object.has("atoms")) {
            return List.of();
        }
        JsonArray array = object.getAsJsonArray("atoms");
        List<Atom> atoms = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        for (JsonElement entry : array) {
            JsonObject node = entry.getAsJsonObject();
            int id = integer(node, "id");
            if (id < 0) {
                throw new IllegalStateException("atom id must be non-negative");
            }
            if (!ids.add(id)) {
                throw new IllegalStateException("duplicate atom id: " + id);
            }
            Integer min = node.has("min_degree") ? integer(node, "min_degree") : null;
            Integer max = node.has("max_degree") ? integer(node, "max_degree") : null;
            if (min != null && max != null && min > max) {
                throw new IllegalStateException("atom degree range is inverted: " + id);
            }
            atoms.add(new Atom(id, min, max));
        }
        return List.copyOf(atoms);
    }

    private static List<Bond> readBonds(JsonObject object) {
        if (!object.has("bonds")) {
            return List.of();
        }
        JsonArray array = object.getAsJsonArray("bonds");
        List<Bond> bonds = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (JsonElement entry : array) {
            JsonObject edge = entry.getAsJsonObject();
            int a = integer(edge, "a");
            int b = integer(edge, "b");
            if (a >= b) {
                throw new IllegalStateException("bond requires a < b");
            }
            long key = ((long) a << 32) | (b & 0xffffffffL);
            if (!seen.add(key)) {
                throw new IllegalStateException("duplicate bond: " + a + "-" + b);
            }
            Double order = edge.has("order") ? number(edge, "order") : null;
            if (order != null && (!Double.isFinite(order) || order < 0.0)) {
                throw new IllegalStateException("bond order must be finite and non-negative");
            }
            bonds.add(new Bond(a, b, order));
        }
        return List.copyOf(bonds);
    }

    private static String validateGraph(List<Atom> atoms, List<Bond> bonds) {
        if (atoms.isEmpty()) {
            return "composite motifs require atoms";
        }
        Set<Integer> ids = new HashSet<>();
        for (Atom atom : atoms) {
            ids.add(atom.id());
        }
        Map<Integer, Integer> parent = new HashMap<>();
        for (int id : ids) {
            parent.put(id, id);
        }
        for (Bond bond : bonds) {
            if (!ids.contains(bond.a()) || !ids.contains(bond.b())) {
                return "bond endpoint not declared: " + bond.a() + ", " + bond.b();
            }
            parent.put(find(parent, bond.a()), find(parent, bond.b()));
        }
        int root = -1;
        for (int id : ids) {
            int current = find(parent, id);
            if (root == -1) {
                root = current;
            } else if (root != current) {
                return "composite graph must be connected";
            }
        }
        return null;
    }

    private static int find(Map<Integer, Integer> parent, int id) {
        int root = id;
        while (parent.get(root) != root) {
            root = parent.get(root);
        }
        while (parent.get(id) != root) {
            int next = parent.get(id);
            parent.put(id, root);
            id = next;
        }
        return root;
    }

    public record Atom(int id, Integer minDegree, Integer maxDegree) {
    }

    public record Bond(int a, int b, Double order) {
    }

    public static final class Holder {
        private static volatile List<MotifSpec> specs = List.of();

        private Holder() {
        }

        public static void set(List<MotifSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
        }

        public static List<MotifSpec> all() {
            return specs;
        }

        public static int size() {
            return specs.size();
        }
    }
}

package com.agsl.elesora.notation;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.notation.Token.Kind;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.motif.AtomTest;
import com.agsl.elesora.substance.compound.motif.BondTest;
import com.agsl.elesora.substance.compound.motif.MatchKind;
import com.agsl.elesora.substance.compound.motif.MatchResult;
import com.agsl.elesora.substance.compound.motif.Motif;
import com.agsl.elesora.substance.compound.motif.MotifAtom;
import com.agsl.elesora.substance.compound.motif.MotifBond;
import com.agsl.elesora.substance.compound.motif.MotifMatcher;
import com.agsl.elesora.substance.compound.motif.Motifs;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class NotationBinding {
    public static final int MAX_VARIABLE = 64;

    private static final BondTest SINGLE = Motifs.order(1.0);
    private static final BondTest DOUBLE = Motifs.order(2.0);
    private static final BondTest TRIPLE = Motifs.order(3.0);

    private NotationBinding() {
    }

    public record Group(int index, Motif motif, JsonObject spec) {
    }

    public record Compilation(List<Group> groups, NotationError error) {
        public Compilation {
            groups = List.copyOf(groups);
        }

        public boolean ok() {
            return error == null;
        }
    }

    private record Occurrence(String key, int variableNumber, List<Token> classes) {
    }

    private record Term(List<Occurrence> atoms, List<Token> bonds) {
    }

    private record Bounds(int min, int max) {
        static final Bounds ANY = new Bounds(Integer.MIN_VALUE, Integer.MAX_VALUE);

        Bounds intersect(Bounds other) {
            return new Bounds(Math.max(min, other.min), Math.min(max, other.max));
        }
    }

    public static NotationError validate(List<Token> tokens) {
        return compileOrError(tokens).error();
    }

    public static List<Group> compile(List<Token> tokens) {
        Compilation compilation = compileOrError(tokens);
        if (!compilation.ok()) {
            Elesora.LOGGER.warn("notation rejected binding {}: {}", compilation.error().code(),
                    NotationCanonical.of(tokens == null ? List.of() : tokens));
            throw new IllegalArgumentException(compilation.error().code());
        }
        return compilation.groups();
    }

    public static List<MatchResult> match(MoleculeGraph graph, List<Token> tokens) {
        List<MatchResult> results = new ArrayList<>();
        for (Group group : compile(tokens)) {
            results.add(MotifMatcher.match(graph, group.motif()));
        }
        return List.copyOf(results);
    }

    public static MatchKind evaluate(MoleculeGraph graph, List<Token> tokens) {
        boolean partial = false;
        for (MatchResult result : match(graph, tokens)) {
            if (result.kind() == MatchKind.NO_MATCH) {
                return MatchKind.NO_MATCH;
            }
            if (result.kind() == MatchKind.PARTIAL_MATCH) {
                partial = true;
            }
        }
        return partial ? MatchKind.PARTIAL_MATCH : MatchKind.MATCH;
    }

    public static Compilation compileOrError(List<Token> tokens) {
        List<Token> safe = tokens == null ? List.of() : tokens;
        boolean bound = false;
        boolean arrow = false;
        for (Token token : safe) {
            if (token.kind() == Kind.VARIABLE) {
                if (token.number() < 1 || token.number() > MAX_VARIABLE) {
                    return new Compilation(List.of(), NotationError.E_INVALID_VARIABLE);
                }
                bound = true;
            }
            if (token.kind() == Kind.ARROW) {
                arrow = true;
            }
        }
        if (!bound) {
            return new Compilation(List.of(), null);
        }
        if (arrow) {
            return new Compilation(List.of(), NotationError.E_INVALID_BINDING);
        }

        List<Term> parsed = new ArrayList<>();
        for (List<Token> termTokens : NotationCompiler.terms(safe)) {
            if (isEnvironment(termTokens)) {
                continue;
            }
            Term term = parseTerm(termTokens, parsed.size());
            if (term == null) {
                return new Compilation(List.of(), NotationError.E_INVALID_BINDING);
            }
            parsed.add(term);
        }

        Map<String, Integer> firstTerm = new HashMap<>();
        int[] parent = new int[parsed.size()];
        for (int i = 0; i < parent.length; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < parsed.size(); i++) {
            for (Occurrence atom : parsed.get(i).atoms()) {
                if (atom.variableNumber() == 0) {
                    continue;
                }
                Integer previous = firstTerm.putIfAbsent(atom.key(), i);
                if (previous != null) {
                    union(parent, previous, i);
                }
            }
        }

        Map<Integer, Integer> rootToGroup = new LinkedHashMap<>();
        List<List<Integer>> grouped = new ArrayList<>();
        for (int i = 0; i < parent.length; i++) {
            int root = find(parent, i);
            Integer group = rootToGroup.get(root);
            if (group == null) {
                group = grouped.size();
                rootToGroup.put(root, group);
                grouped.add(new ArrayList<>());
            }
            grouped.get(group).add(i);
        }

        List<Group> groups = new ArrayList<>();
        for (int i = 0; i < grouped.size(); i++) {
            Group group = buildGroup(i, grouped.get(i), parsed);
            if (group == null) {
                return new Compilation(List.of(), NotationError.E_INVALID_BINDING);
            }
            groups.add(group);
        }
        return new Compilation(groups, null);
    }

    private static boolean isEnvironment(List<Token> tokens) {
        return tokens.isEmpty() || (tokens.size() == 1 && tokens.get(0).kind() == Kind.CONDITION);
    }

    private static Term parseTerm(List<Token> tokens, int termIndex) {
        List<Occurrence> atoms = new ArrayList<>();
        List<Token> bonds = new ArrayList<>();
        List<Token> current = new ArrayList<>();
        int counter = 0;
        for (Token token : tokens) {
            Kind kind = token.kind();
            if (kind == Kind.VALENCE || kind == Kind.POLARITY || kind == Kind.TAG
                    || kind == Kind.UNKNOWN || kind == Kind.ANY || kind == Kind.VARIABLE) {
                current.add(token);
            } else if (kind == Kind.BOND) {
                Occurrence atom = occurrence(current, termIndex, counter++);
                if (atom == null) {
                    return null;
                }
                atoms.add(atom);
                current.clear();
                bonds.add(token);
            } else {
                return null;
            }
        }
        Occurrence last = occurrence(current, termIndex, counter);
        if (last == null || bonds.size() != atoms.size()) {
            return null;
        }
        atoms.add(last);
        return new Term(List.copyOf(atoms), List.copyOf(bonds));
    }

    private static Occurrence occurrence(List<Token> classes, int termIndex, int counter) {
        if (classes.isEmpty()) {
            return null;
        }
        int variable = 0;
        int variables = 0;
        for (Token token : classes) {
            if (token.kind() == Kind.VARIABLE) {
                variables++;
                variable = token.number();
            }
        }
        if (variables > 1) {
            return null;
        }
        String key = variables == 1 ? "v" + variable : "t" + termIndex + "a" + counter;
        return new Occurrence(key, variables, List.copyOf(classes));
    }

    private static Group buildGroup(int groupIndex, List<Integer> termIndexes, List<Term> parsed) {
        Map<String, Integer> ids = new LinkedHashMap<>();
        List<AtomTest> tests = new ArrayList<>();
        List<Bounds> bounds = new ArrayList<>();
        List<MotifBond> motifBonds = new ArrayList<>();
        List<JsonObject> bondSpecs = new ArrayList<>();
        List<Integer> endpoints = new ArrayList<>();
        Set<Long> seenBonds = new HashSet<>();
        for (int index : termIndexes) {
            Term term = parsed.get(index);
            for (Occurrence atom : term.atoms()) {
                Integer id = ids.get(atom.key());
                if (id == null) {
                    id = ids.size();
                    ids.put(atom.key(), id);
                    tests.add(null);
                    bounds.add(Bounds.ANY);
                }
                AtomTest test = atomTest(atom.classes());
                AtomTest previous = tests.get(id);
                tests.set(id, previous == null ? test : and(previous, test));
                Bounds merged = bounds.get(id).intersect(bounds(atom.classes()));
                if (merged.min() > merged.max()) {
                    return null;
                }
                bounds.set(id, merged);
            }
            for (int edge = 0; edge < term.bonds().size(); edge++) {
                int a = ids.get(term.atoms().get(edge).key());
                int b = ids.get(term.atoms().get(edge + 1).key());
                if (a == b) {
                    return null;
                }
                int low = Math.min(a, b);
                int high = Math.max(a, b);
                long key = ((long) low << 32) | (high & 0xffffffffL);
                if (!seenBonds.add(key)) {
                    return null;
                }
                Token bond = term.bonds().get(edge);
                motifBonds.add(new MotifBond(low, high, bondTest(bond)));
                JsonObject bondSpec = new JsonObject();
                bondSpec.addProperty("a", low);
                bondSpec.addProperty("b", high);
                bondSpec.addProperty("order", Token.bondOrder(bond.value()));
                bondSpecs.add(bondSpec);
                endpoints.add(low);
                endpoints.add(high);
            }
        }
        if (tests.isEmpty() || !connected(tests.size(), endpoints)) {
            return null;
        }
        List<MotifAtom> motifAtoms = new ArrayList<>();
        JsonArray atomSpecs = new JsonArray();
        for (int i = 0; i < tests.size(); i++) {
            AtomTest test = tests.get(i);
            motifAtoms.add(new MotifAtom(i, test == null ? Motifs.any() : test));
            Bounds atomBounds = bounds.get(i);
            JsonObject atomSpec = new JsonObject();
            atomSpec.addProperty("id", i);
            if (atomBounds.min() != Integer.MIN_VALUE) {
                atomSpec.addProperty("min_degree", atomBounds.min());
            }
            if (atomBounds.max() != Integer.MAX_VALUE) {
                atomSpec.addProperty("max_degree", atomBounds.max());
            }
            atomSpecs.add(atomSpec);
        }
        JsonArray bonds = new JsonArray();
        for (JsonObject bondSpec : bondSpecs) {
            bonds.add(bondSpec);
        }
        JsonObject spec = new JsonObject();
        spec.addProperty("id", "notation:" + groupIndex);
        spec.addProperty("kind", "composite");
        spec.addProperty("induced", false);
        spec.add("atoms", atomSpecs);
        spec.add("bonds", bonds);
        return new Group(groupIndex, Motifs.composite(motifAtoms, motifBonds, false), spec);
    }

    private static AtomTest atomTest(List<Token> classes) {
        AtomTest test = Motifs.any();
        for (Token token : classes) {
            if (token.kind() == Kind.VALENCE) {
                test = and(test, Motifs.degree(token.number()));
            }
        }
        return test;
    }

    private static Bounds bounds(List<Token> classes) {
        int min = Integer.MIN_VALUE;
        int max = Integer.MAX_VALUE;
        for (Token token : classes) {
            if (token.kind() == Kind.VALENCE) {
                min = token.number();
                max = token.number();
            }
        }
        return new Bounds(min, max);
    }

    private static BondTest bondTest(Token bond) {
        return switch (bond.value()) {
            case "-" -> SINGLE;
            case "=" -> DOUBLE;
            case "#" -> TRIPLE;
            case ":" -> Motifs.delocalized();
            default -> Motifs.anyOrder();
        };
    }

    private static AtomTest and(AtomTest first, AtomTest second) {
        return (graph, index) -> first.test(graph, index) && second.test(graph, index);
    }

    private static boolean connected(int atomCount, List<Integer> endpoints) {
        if (atomCount <= 1) {
            return true;
        }
        int[] parent = new int[atomCount];
        for (int i = 0; i < atomCount; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < endpoints.size(); i += 2) {
            union(parent, endpoints.get(i), endpoints.get(i + 1));
        }
        int root = find(parent, 0);
        for (int i = 1; i < atomCount; i++) {
            if (find(parent, i) != root) {
                return false;
            }
        }
        return true;
    }

    private static void union(int[] parent, int a, int b) {
        int first = find(parent, a);
        int second = find(parent, b);
        if (first != second) {
            parent[second] = first;
        }
    }

    private static int find(int[] parent, int id) {
        while (parent[id] != id) {
            parent[id] = parent[parent[id]];
            id = parent[id];
        }
        return id;
    }
}

package com.agsl.elesora.reaction;

import com.agsl.elesora.substance.compound.*;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.*;

import java.util.*;

public final class ReactionEngine {
    private static final double MAX_BOND_ORDER = 3.0;
    private static final double CATALYST_STEP_PENALTY = 0.55;

    private ReactionEngine() {
    }

    public static List<ReactionChannel> evaluate(ReactionContext context) {
        KineticsRules kinetics = KineticsHolder.get();
        List<ReactionChannel> channels = new ArrayList<>();

        formation(context, kinetics, channels);
        saturation(context, kinetics, channels);
        cleavage(context, kinetics, channels);

        List<ReactionChannel> phase = new ArrayList<>();
        phaseChange(context, kinetics, phase);

        channels.sort((first, second) ->
                Double.compare(second.rate() * Math.abs(second.deltaG()), first.rate() * Math.abs(first.deltaG())));
        if (channels.size() > kinetics.maxChannels()) {
            channels = new ArrayList<>(channels.subList(0, kinetics.maxChannels()));
        }
        channels.addAll(phase);
        return List.copyOf(channels);
    }

    private static void formation(ReactionContext context, KineticsRules kinetics, List<ReactionChannel> out) {
        Compound first = context.a();
        Compound second = context.b();
        if (first == null || second == null) {
            return;
        }
        MoleculeGraph left = first.graph();
        MoleculeGraph right = second.graph();
        ElementTable table = context.table();

        for (Atom atomA : left.atoms()) {
            if (freeValence(table, left, atomA.index()) <= 0) {
                continue;
            }
            for (Atom atomB : right.atoms()) {
                if (freeValence(table, right, atomB.index()) <= 0) {
                    continue;
                }
                MoleculeGraph merged = merge(left, right, atomA.index(), left.size() + atomB.index());
                if (merged == null) {
                    continue;
                }
                Element elementA = table.at(atomA.elementIndex());
                Element elementB = table.at(atomB.elementIndex());
                double gap = Math.abs(elementA.affinity() - elementB.affinity());
                double steric = radius(table, atomA.elementIndex()) + radius(table, atomB.elementIndex());

                List<ElementaryStep> steps = new ArrayList<>();
                double approach = Math.max(1.0, kinetics.formationBase()
                        + kinetics.stericPenalty() * steric - gap * 0.6);
                steps.add(new ElementaryStep("approach", "frontier contact", round(approach)));
                double bond = Math.max(1.0, kinetics.formationBase() * 0.45
                        + 8.0 - gap * kinetics.bondEnergyScale());
                steps.add(new ElementaryStep("bond", "new sigma bond", round(bond)));

                if (context.hasCatalyst()) {
                    double withSite = Math.max(1.0, approach * CATALYST_STEP_PENALTY);
                    double release = Math.max(1.0, bond * CATALYST_STEP_PENALTY);
                    steps = List.of(
                            new ElementaryStep("adsorb", "catalyst binds " + context.catalyst().formula(), round(withSite)),
                            new ElementaryStep("transfer", "surface transfer, catalyst released", round(release))
                    );
                }

                emit(context, out, "formation", List.of(first, second),
                        List.of(describe(table, merged)), steps, List.of("color_shift"));
            }
        }
    }

    private static void saturation(ReactionContext context, KineticsRules kinetics, List<ReactionChannel> out) {
        Compound first = context.a();
        if (first == null) {
            return;
        }
        MoleculeGraph graph = first.graph();
        ElementTable table = context.table();
        List<Atom> free = new ArrayList<>();
        for (Atom atom : graph.atoms()) {
            if (freeValence(table, graph, atom.index()) > 0) {
                free.add(atom);
            }
        }
        for (int i = 0; i < free.size(); i++) {
            for (int j = i + 1; j < free.size(); j++) {
                int atomA = free.get(i).index();
                int atomB = free.get(j).index();
                int existing = findBond(graph, atomA, atomB);
                if (existing >= 0) {
                    if (graph.bonds().get(existing).order() >= MAX_BOND_ORDER) {
                        continue;
                    }
                    MoleculeGraph raised = raiseOrder(graph, atomA, atomB);
                    List<ElementaryStep> steps = List.of(
                            new ElementaryStep("approach", "pi overlap", round(kinetics.saturationBase() + 3.0)),
                            new ElementaryStep("order", "bond order +1", round(kinetics.saturationBase()))
                    );
                    emit(context, out, "saturation", List.of(first),
                            List.of(describe(table, raised)), steps, List.of("color_shift"));
                    continue;
                }
                if (graphDistance(graph, atomA, atomB) < 2) {
                    continue;
                }
                MoleculeGraph closed = addBond(graph, atomA, atomB);
                List<ElementaryStep> steps = List.of(
                        new ElementaryStep("approach", "chain ends align", round(kinetics.saturationBase() + 8.0)),
                        new ElementaryStep("close", "ring closure", round(kinetics.saturationBase() + 5.0))
                );
                emit(context, out, "saturation", List.of(first),
                        List.of(describe(table, closed)), steps, List.of("precipitation"));
            }
        }
    }

    private static void cleavage(ReactionContext context, KineticsRules kinetics, List<ReactionChannel> out) {
        Compound first = context.a();
        if (first == null) {
            return;
        }
        MoleculeGraph graph = first.graph();
        ElementTable table = context.table();
        for (Bond bond : graph.bonds()) {
            List<MoleculeGraph> fragments = split(graph, bond);
            if (fragments.size() != 2) {
                continue;
            }
            double gap = Math.abs(table.at(graph.atom(bond.a()).elementIndex()).affinity()
                    - table.at(graph.atom(bond.b()).elementIndex()).affinity());
            double thermal = Math.max(1.0, kinetics.cleavageBase() - kinetics.bondEnergyScale() * gap);
            List<ElementaryStep> steps = List.of(
                    new ElementaryStep("activate", "bond vibrates to limit", round(thermal + 6.0)),
                    new ElementaryStep("break", "bond cleavage", round(thermal))
            );
            List<Compound> products = new ArrayList<>();
            for (MoleculeGraph fragment : fragments) {
                products.add(describe(table, fragment));
            }
            emit(context, out, "cleavage", List.of(first), products, steps, List.of("gas_release"));
        }
    }

    private static void phaseChange(ReactionContext context, KineticsRules kinetics,
                                    List<ReactionChannel> out) {
        Compound compound = context.a();
        if (compound == null) {
            return;
        }
        ThermoRules rules = ThermoHolder.get();
        Phase standard = PhaseResolver.resolve(compound, rules.standardTemperature(),
                context.environment().pressure(), rules);
        Phase sampled = PhaseResolver.resolve(compound, context.environment().temperature(), context.environment().pressure(),
                rules);
        if (standard == sampled) {
            return;
        }
        double barrier = Math.max(1.0, Math.abs(
                PhaseResolver.boilingPoint(compound, rules) - context.environment().temperature()));
        List<ElementaryStep> steps = List.of(new ElementaryStep("phase",
                standard + " -> " + sampled, round(barrier)));
        emit(context, out, "phase", List.of(compound),
                List.of(describe(context.table(), compound.graph())), steps,
                List.of("phase_shift"));
    }

    private static void emit(ReactionContext context, List<ReactionChannel> out, String kind,
                             List<Compound> reactants, List<Compound> products,
                             List<ElementaryStep> steps, List<String> observables) {
        ThermoRules rules = ThermoHolder.get();
        double reactantG = 0.0;
        for (Compound compound : reactants) {
            reactantG += gibbs(compound, context);
        }
        double productG = 0.0;
        for (Compound compound : products) {
            productG += gibbs(compound, context);
        }
        double deltaG = round(productG - reactantG);

        double activation = 0.0;
        for (ElementaryStep step : steps) {
            activation = Math.max(activation, step.activationEnergy());
        }
        activation = round(activation);

        double temperature = Math.max(1.0, context.environment().temperature());
        double quotient = FreeEnergy.reactionQuotient(reactants.size(), products.size(),
                context.environment().pressure(), rules.standardPressure());
        out.add(new ReactionChannel(
                kind,
                stoich(reactants),
                stoich(products),
                atoms(reactants),
                atoms(products),
                List.copyOf(steps),
                deltaG,
                activation,
                round(FreeEnergy.rate(activation, temperature, rules) * context.barrierFactor()),
                round(FreeEnergy.equilibriumConstant(deltaG, temperature, rules, quotient)),
                deltaG < 0.0,
                observables
        ));
    }

    private static double gibbs(Compound compound, ReactionContext context) {
        ThermoRules rules = ThermoHolder.get();
        var phase = PhaseResolver.resolve(compound, context.environment().temperature(), context.environment().pressure(), rules);
        return FreeEnergy.gibbs(compound, phase, context.environment().temperature(), rules);
    }

    private static double radius(ElementTable table, int elementIndex) {
        return MoleculeGraphBuilder.radiusOf(table.at(elementIndex));
    }

    private static int freeValence(ElementTable table, MoleculeGraph graph, int atomIndex) {
        Element element = table.at(graph.atom(atomIndex).elementIndex());
        double used = 0.0;
        for (Bond bond : graph.bondsOf(atomIndex)) {
            used += bond.order();
        }
        return (int) Math.max(0, Math.round(element.valence() - used));
    }

    private static MoleculeGraph merge(MoleculeGraph left, MoleculeGraph right, int atomA, int atomB) {
        List<Atom> atoms = new ArrayList<>(left.atoms());
        for (Atom atom : right.atoms()) {
            atoms.add(new Atom(atom.index() + left.size(), atom.elementIndex(), atom.x(), atom.y(), atom.z()));
        }
        List<Bond> bonds = new ArrayList<>(left.bonds());
        for (Bond bond : right.bonds()) {
            bonds.add(new Bond(bond.a() + left.size(), bond.b() + left.size(), bond.order()));
        }
        if (findBond(atoms, bonds, atomA, atomB) >= 0) {
            return null;
        }
        bonds.add(new Bond(Math.min(atomA, atomB), Math.max(atomA, atomB), 1.0));
        return new MoleculeGraph(List.copyOf(atoms), List.copyOf(bonds));
    }

    private static MoleculeGraph raiseOrder(MoleculeGraph graph, int atomA, int atomB) {
        List<Bond> bonds = new ArrayList<>();
        for (Bond bond : graph.bonds()) {
            if ((bond.a() == atomA && bond.b() == atomB) || (bond.a() == atomB && bond.b() == atomA)) {
                bonds.add(new Bond(bond.a(), bond.b(), Math.min(MAX_BOND_ORDER, bond.order() + 1)));
            } else {
                bonds.add(bond);
            }
        }
        return new MoleculeGraph(graph.atoms(), List.copyOf(bonds));
    }

    private static MoleculeGraph addBond(MoleculeGraph graph, int atomA, int atomB) {
        List<Bond> bonds = new ArrayList<>(graph.bonds());
        bonds.add(new Bond(Math.min(atomA, atomB), Math.max(atomA, atomB), 1.0));
        return new MoleculeGraph(graph.atoms(), List.copyOf(bonds));
    }

    private static List<MoleculeGraph> split(MoleculeGraph graph, Bond cut) {
        List<List<Integer>> components = components(graph, cut);
        List<MoleculeGraph> fragments = new ArrayList<>();
        for (List<Integer> component : components) {
            List<Atom> atoms = new ArrayList<>();
            int[] remap = new int[graph.size()];
            for (int index = 0; index < component.size(); index++) {
                int original = component.get(index);
                remap[original] = index;
                Atom atom = graph.atom(original);
                atoms.add(new Atom(index, atom.elementIndex(), atom.x(), atom.y(), atom.z()));
            }
            List<Bond> bonds = new ArrayList<>();
            for (Bond bond : graph.bonds()) {
                if (bond == cut) {
                    continue;
                }
                if (contains(component, bond.a()) && contains(component, bond.b())) {
                    bonds.add(new Bond(Math.min(remap[bond.a()], remap[bond.b()]),
                            Math.max(remap[bond.a()], remap[bond.b()]), bond.order()));
                }
            }
            fragments.add(new MoleculeGraph(List.copyOf(atoms), List.copyOf(bonds)));
        }
        return fragments;
    }

    private static List<List<Integer>> components(MoleculeGraph graph, Bond cut) {
        int n = graph.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (Bond bond : graph.bonds()) {
            if (bond == cut) {
                continue;
            }
            int a = root(parent, bond.a());
            int b = root(parent, bond.b());
            if (a != b) {
                parent[a] = b;
            }
        }
        List<List<Integer>> groups = new ArrayList<>();
        List<Integer> roots = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int rootId = root(parent, i);
            int slot = roots.indexOf(rootId);
            if (slot < 0) {
                slot = roots.size();
                roots.add(rootId);
                groups.add(new ArrayList<>());
            }
            groups.get(slot).add(i);
        }
        return groups;
    }

    private static int root(int[] parent, int value) {
        while (parent[value] != value) {
            parent[value] = parent[parent[value]];
            value = parent[value];
        }
        return value;
    }

    private static boolean contains(List<Integer> values, int target) {
        for (int value : values) {
            if (value == target) {
                return true;
            }
        }
        return false;
    }

    private static int findBond(MoleculeGraph graph, int a, int b) {
        return findBond(graph.atoms(), graph.bonds(), a, b);
    }

    private static int findBond(List<Atom> atoms, List<Bond> bonds, int a, int b) {
        for (int i = 0; i < bonds.size(); i++) {
            Bond bond = bonds.get(i);
            if ((bond.a() == a && bond.b() == b) || (bond.a() == b && bond.b() == a)) {
                return i;
            }
        }
        return -1;
    }

    private static int graphDistance(MoleculeGraph graph, int from, int to) {
        int n = graph.size();
        int[] distance = new int[n];
        Arrays.fill(distance, -1);
        Deque<Integer> queue = new ArrayDeque<>();
        distance[from] = 0;
        queue.add(from);
        while (!queue.isEmpty()) {
            int current = queue.poll();
            if (current == to) {
                return distance[current];
            }
            for (Bond bond : graph.bondsOf(current)) {
                int next = bond.a() == current ? bond.b() : bond.a();
                if (distance[next] < 0) {
                    distance[next] = distance[current] + 1;
                    queue.add(next);
                }
            }
        }
        return Integer.MAX_VALUE;
    }

    private static Compound describe(ElementTable table, MoleculeGraph graph) {
        return CompoundGenerator.createWithGraph(table, compositionOf(graph), graph);
    }

    private static List<ElementCount> compositionOf(MoleculeGraph graph) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (Atom atom : graph.atoms()) {
            counts.merge(atom.elementIndex(), 1, Integer::sum);
        }
        List<ElementCount> composition = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            composition.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(composition);
    }

    private static List<StoichEntry> stoich(List<Compound> compounds) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Compound compound : compounds) {
            counts.merge(compound.formula(), 1, Integer::sum);
        }
        List<StoichEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            entries.add(new StoichEntry(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(entries);
    }

    private static List<ElementCount> atoms(List<Compound> compounds) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (Compound compound : compounds) {
            for (ElementCount entry : compound.composition()) {
                counts.merge(entry.elementIndex(), entry.count(), Integer::sum);
            }
        }
        List<ElementCount> result = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            result.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(result);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

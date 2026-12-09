package com.agsl.elesora.compound;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.agsl.elesora.element.Element;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.thermo.ThermoHolder;

public final class CompoundGenerator {
    private CompoundGenerator() {
    }

    public static List<Compound> generate(ElementTable table) {
        Map<String, Compound> unique = new TreeMap<>();
        List<Element> elements = table.elements();

        for (Element element : elements) {
            if (element.valence() <= 0) {
                continue;
            }
            add(unique, create(table, List.of(new ElementCount(element.index(), saturatedSize(element.valence())))));
        }

        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                Element first = elements.get(i);
                Element second = elements.get(j);
                if (first.valence() <= 0 || second.valence() <= 0) {
                    continue;
                }
                int firstValence = Math.max(1, first.valence());
                int secondValence = Math.max(1, second.valence());
                int divisor = gcd(firstValence, secondValence);
                int firstCount = secondValence / divisor;
                int secondCount = firstValence / divisor;
                add(unique, create(table, List.of(
                        new ElementCount(first.index(), firstCount),
                        new ElementCount(second.index(), secondCount))));
            }
        }

        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                for (int k = j + 1; k < elements.size(); k++) {
                    Element first = elements.get(i);
                    Element second = elements.get(j);
                    Element third = elements.get(k);
                    int va = Math.max(1, first.valence());
                    int vb = Math.max(1, second.valence());
                    int vc = Math.max(1, third.valence());
                    int common = lcm(va, lcm(vb, vc));
                    int a = common / va;
                    int b = common / vb;
                    int c = common / vc;
                    if (a + b + c > 12) {
                        continue;
                    }
                    add(unique, create(table, List.of(
                            new ElementCount(first.index(), a),
                            new ElementCount(second.index(), b),
                            new ElementCount(third.index(), c))));
                }
            }
        }
        return List.copyOf(unique.values());
    }

    public static Compound simpleSubstance(ElementTable table, Element element) {
        return CompoundLibrary.get(table, List.of(new ElementCount(element.index(), saturatedSize(element.valence()))));
    }

    public static boolean validComposition(ElementTable table, List<ElementCount> composition) {
        int atoms = 0;
        int capacity = 0;
        int terminals = 0;
        for (ElementCount entry : composition) {
            int valence = Math.max(0, table.at(entry.elementIndex()).valence());
            atoms += entry.count();
            capacity += valence * entry.count();
            if (valence <= 1) {
                terminals += entry.count();
            }
        }
        if (atoms <= 1) {
            return true;
        }
        return capacity >= atoms - 1 && terminals <= 2;
    }

    public static List<Compound> sample(ElementTable table, int limit) {
        List<Compound> result = new ArrayList<>();
        List<Element> elements = table.elements();
        for (Element element : elements) {
            if (result.size() >= limit) {
                return List.copyOf(result);
            }
            result.add(CompoundLibrary.get(table, List.of(new ElementCount(element.index(), saturatedSize(element.valence())))));
        }
        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                if (result.size() >= limit) {
                    return List.copyOf(result);
                }
                Element first = elements.get(i);
                Element second = elements.get(j);
                if (first.valence() <= 0 || second.valence() <= 0) {
                    continue;
                }
                int a = Math.max(1, second.valence());
                int b = Math.max(1, first.valence());
                int divisor = gcd(a, b);
                List<ElementCount> composition = List.of(
                        new ElementCount(first.index(), a / divisor),
                        new ElementCount(second.index(), b / divisor));
                if (validComposition(table, composition)) {
                    result.add(CompoundLibrary.get(table, composition));
                }
            }
        }
        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                for (int k = j + 1; k < elements.size(); k++) {
                    if (result.size() >= limit) {
                        return List.copyOf(result);
                    }
                    Element first = elements.get(i);
                    Element second = elements.get(j);
                    Element third = elements.get(k);
                    int va = Math.max(1, first.valence());
                    int vb = Math.max(1, second.valence());
                    int vc = Math.max(1, third.valence());
                    int common = lcm(va, lcm(vb, vc));
                    int a = common / va;
                    int b = common / vb;
                    int c = common / vc;
                    if (a + b + c <= 12) {
                        List<ElementCount> composition = List.of(
                                new ElementCount(first.index(), a),
                                new ElementCount(second.index(), b),
                                new ElementCount(third.index(), c));
                        if (validComposition(table, composition)) {
                            result.add(CompoundLibrary.get(table, composition));
                        }
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private static void add(Map<String, Compound> unique, Compound compound) {
        unique.putIfAbsent(compound.key(), compound);
    }

    public static Compound create(ElementTable table, List<ElementCount> composition) {
        StringBuilder formula = new StringBuilder();
        double mass = 0.0;
        double cohesion = 0.0;
        double energy = 0.0;
        double polarity = 0.0;
        int total = 0;

        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            formula.append(element.symbol());
            if (entry.count() > 1) {
                formula.append(entry.count());
            }
            mass += entry.count() * (10.0 + element.cohesion() * 2.0);
            cohesion += entry.count() * element.cohesion();
            energy += entry.count() * element.energy();
            total += entry.count();
        }
        if (composition.size() == 2) {
            Element first = table.at(composition.get(0).elementIndex());
            Element second = table.at(composition.get(1).elementIndex());
            polarity = Math.abs(first.affinity() - second.affinity())
                    * Math.min(composition.get(0).count(), composition.get(1).count());
        } else if (composition.size() > 2) {
            double low = Double.MAX_VALUE;
            double high = Double.MIN_VALUE;
            for (ElementCount entry : composition) {
                double affinity = table.at(entry.elementIndex()).affinity();
                low = Math.min(low, affinity);
                high = Math.max(high, affinity);
            }
            polarity = high - low;
        }

        MoleculeGraph graph = MoleculeGraphBuilder.build(table, composition, table.seed());
        return createWithGraph(table, composition, graph);
    }

    public static Compound createWithGraph(ElementTable table, List<ElementCount> composition, MoleculeGraph graph) {
        StringBuilder formula = new StringBuilder();
        double mass = 0.0;
        double cohesion = 0.0;
        double energy = 0.0;
        double polarity = 0.0;
        int total = 0;
        List<Double> radius = new ArrayList<>();

        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            formula.append(element.symbol());
            if (entry.count() > 1) {
                formula.append(entry.count());
            }
            mass += entry.count() * (10.0 + element.cohesion() * 2.0);
            cohesion += entry.count() * element.cohesion();
            energy += entry.count() * element.energy();
            total += entry.count();
            for (int i = 0; i < entry.count(); i++) {
                radius.add(MoleculeGraphBuilder.radiusOf(element));
            }
        }
        if (composition.size() == 2) {
            Element first = table.at(composition.get(0).elementIndex());
            Element second = table.at(composition.get(1).elementIndex());
            polarity = Math.abs(first.affinity() - second.affinity())
                    * Math.min(composition.get(0).count(), composition.get(1).count());
        } else if (composition.size() > 2) {
            double low = Double.MAX_VALUE;
            double high = Double.MIN_VALUE;
            for (ElementCount entry : composition) {
                double affinity = table.at(entry.elementIndex()).affinity();
                low = Math.min(low, affinity);
                high = Math.max(high, affinity);
            }
            polarity = high - low;
        }

        GraphDescriptors shape = GraphDescriptors.of(graph, radius);
        long structureHash = StructureHash.hash(graph);

        double meanCohesion = cohesion / Math.max(1, total);
        double topologyPolarity = polarity * (1.0 - 0.18 * shape.delocalizedRings());
        double topologyEnergy = energy + shape.ringStrain() * 8.0 + shape.averageBondOrder() * 2.0;

        var weights = ThermoHolder.get();
        double stability = weights.weight("stability_base")
                - topologyPolarity * weights.weight("stability_polarity")
                - Math.abs(meanCohesion - 4.0) * weights.weight("stability_cohesion_dev")
                + Math.min(3, shape.ringCount()) * weights.weight("stability_ring")
                + shape.delocalizedRings() * weights.weight("stability_delocalized")
                + shape.ringStrain() * weights.weight("stability_strain")
                - shape.crowding() * weights.weight("stability_crowding")
                - shape.branchAtoms() * weights.weight("stability_branch")
                + shape.averageBondOrder() * weights.weight("stability_bond_energy");

        double extent = 0.0;
        for (Atom atom : graph.atoms()) {
            extent = Math.max(extent, Math.max(Math.abs(atom.x()), Math.max(Math.abs(atom.y()), Math.abs(atom.z()))));
        }
        double cellSize = shape.ringCount() > 0 ? round(2.0 * (extent + 1.5)) : 0.0;
        String key = formula + "@" + Long.toHexString(structureHash);
        return new Compound(key, formula.toString(), List.copyOf(composition), graph, structureHash,
                round(topologyPolarity), round(meanCohesion), round(topologyEnergy), round(mass),
                round(stability), cellSize);
    }

    private static boolean isRing(MoleculeGraph graph) {
        return graph.size() >= 3 && graph.bonds().size() >= graph.size();
    }

    private static boolean isNetwork(MoleculeGraph graph) {
        return graph.size() >= 4 && graph.bonds().size() > graph.size();
    }

    public static int saturatedSize(int valence) {
        if (valence <= 0) {
            return 1;
        }
        return valence + 1;
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.max(1, a);
    }

    private static int lcm(int a, int b) {
        return a / gcd(a, b) * b;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

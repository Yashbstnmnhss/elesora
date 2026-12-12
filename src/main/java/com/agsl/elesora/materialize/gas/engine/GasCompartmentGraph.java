package com.agsl.elesora.materialize.gas.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.agsl.elesora.container.Boundary;
import com.agsl.elesora.container.ThermalBoundary;
import com.agsl.elesora.container.ThermoSystem;

public final class GasCompartmentGraph {
    public interface Cells {
        boolean blocked(int x, int y, int z);

        double conductance(int fromX, int fromY, int fromZ, int toX, int toY, int toZ);

        String material(int x, int y, int z);
    }

    public record Compartment(int id, int volume, int minX, int minY, int minZ,
                              int maxX, int maxY, int maxZ, boolean touchesBorder,
                              Set<Long> cells) {
    }

    public record Wall(int a, int b, double area, String material) {
    }

    public record Graph(List<Compartment> compartments, List<Wall> walls) {
    }

    public record Thermo(int compartment, ThermoSystem system, double amount,
                         Map<GasSubstance, GasParcel> parts) {
    }

    public record Contact(int x, int y, int z, int direction, double area, double pressure,
                          double temperature, double flow, String surface,
                          Map<GasSubstance, GasParcel> parts) {
    }

    private static final int[][] DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };
    private static final double PRESSURE_SCALE = 1.0 / 300.0;

    private GasCompartmentGraph() {
    }

    public static Graph build(Cells cells, int minX, int minY, int minZ,
                              int maxX, int maxY, int maxZ) {
        Map<Long, Integer> ids = new HashMap<>();
        List<Compartment> compartments = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (cells.blocked(x, y, z) || ids.containsKey(key(x, y, z))) {
                        continue;
                    }
                    List<int[]> members = new ArrayList<>();
                    Deque<int[]> queue = new ArrayDeque<>();
                    queue.add(new int[]{x, y, z});
                    Set<Long> visited = new HashSet<>();
                    visited.add(key(x, y, z));
                    while (!queue.isEmpty()) {
                        int[] current = queue.poll();
                        members.add(current);
                        for (int[] direction : DIRECTIONS) {
                            int nx = current[0] + direction[0];
                            int ny = current[1] + direction[1];
                            int nz = current[2] + direction[2];
                            if (nx < minX || nx > maxX || ny < minY || ny > maxY
                                    || nz < minZ || nz > maxZ) {
                                continue;
                            }
                            if (cells.blocked(nx, ny, nz) || visited.contains(key(nx, ny, nz))) {
                                continue;
                            }
                            if (cells.conductance(current[0], current[1], current[2],
                                    nx, ny, nz) <= 0.0) {
                                continue;
                            }
                            visited.add(key(nx, ny, nz));
                            queue.add(new int[]{nx, ny, nz});
                        }
                    }
                    int id = compartments.size();
                    int idMinX = Integer.MAX_VALUE;
                    int idMinY = Integer.MAX_VALUE;
                    int idMinZ = Integer.MAX_VALUE;
                    int idMaxX = Integer.MIN_VALUE;
                    int idMaxY = Integer.MIN_VALUE;
                    int idMaxZ = Integer.MIN_VALUE;
                    boolean border = false;
                    for (int[] member : members) {
                        ids.put(key(member[0], member[1], member[2]), id);
                        idMinX = Math.min(idMinX, member[0]);
                        idMinY = Math.min(idMinY, member[1]);
                        idMinZ = Math.min(idMinZ, member[2]);
                        idMaxX = Math.max(idMaxX, member[0]);
                        idMaxY = Math.max(idMaxY, member[1]);
                        idMaxZ = Math.max(idMaxZ, member[2]);
                        border |= member[0] == minX || member[0] == maxX
                                || member[1] == minY || member[1] == maxY
                                || member[2] == minZ || member[2] == maxZ;
                    }
                    Set<Long> cellSet = new HashSet<>();
                    for (int[] member : members) {
                        cellSet.add(key(member[0], member[1], member[2]));
                    }
                    compartments.add(new Compartment(id, members.size(), idMinX, idMinY, idMinZ,
                            idMaxX, idMaxY, idMaxZ, border, Set.copyOf(cellSet)));
                }
            }
        }
        Map<String, double[]> wallAreas = new LinkedHashMap<>();
        Map<String, String> wallMaterials = new HashMap<>();
        for (Map.Entry<Long, Integer> entry : ids.entrySet()) {
            int x = unpackX(entry.getKey());
            int y = unpackY(entry.getKey());
            int z = unpackZ(entry.getKey());
            for (int[] direction : DIRECTIONS) {
                int nx = x + direction[0];
                int ny = y + direction[1];
                int nz = z + direction[2];
                if (nx < minX || nx > maxX || ny < minY || ny > maxY
                        || nz < minZ || nz > maxZ) {
                    continue;
                }
                long neighborKey = key(nx, ny, nz);
                if (!cells.blocked(nx, ny, nz)) {
                    Integer other = ids.get(neighborKey);
                    if (other != null && !other.equals(entry.getValue())
                            && cells.conductance(x, y, z, nx, ny, nz) <= 0.0) {
                        addWall(wallAreas, wallMaterials, entry.getValue(), other, 1.0,
                                cells.material(nx, ny, nz));
                    }
                    continue;
                }
                int farX = nx + direction[0];
                int farY = ny + direction[1];
                int farZ = nz + direction[2];
                if (farX < minX || farX > maxX || farY < minY || farY > maxY
                        || farZ < minZ || farZ > maxZ) {
                    continue;
                }
                Integer other = ids.get(key(farX, farY, farZ));
                if (other != null && !other.equals(entry.getValue())) {
                    addWall(wallAreas, wallMaterials, entry.getValue(), other, 1.0,
                            cells.material(nx, ny, nz));
                }
            }
        }
        List<Wall> walls = new ArrayList<>();
        for (Map.Entry<String, double[]> entry : wallAreas.entrySet()) {
            String[] parts = entry.getKey().split(":");
            int a = Integer.parseInt(parts[0]);
            int b = Integer.parseInt(parts[1]);
            walls.add(new Wall(a, b, entry.getValue()[0], wallMaterials.get(entry.getKey())));
        }
        return new Graph(List.copyOf(compartments), List.copyOf(walls));
    }

    private static void addWall(Map<String, double[]> areas, Map<String, String> materials,
                                int a, int b, double area, String material) {
        int low = Math.min(a, b);
        int high = Math.max(a, b);
        String key = low + ":" + high;
        areas.computeIfAbsent(key, ignored -> new double[]{0.0})[0] += area;
        materials.putIfAbsent(key, material);
    }

    public static List<Thermo> thermos(Graph graph, List<GasGrid.Node> nodes) {
        Map<Integer, List<GasGrid.Node>> byCompartment = new HashMap<>();
        Map<Long, Integer> ids = new HashMap<>();
        for (Compartment compartment : graph.compartments()) {
            for (long cell : compartment.cells()) {
                ids.put(cell, compartment.id());
            }
        }
        for (GasGrid.Node node : nodes) {
            Integer id = ids.get(key(node.x(), node.y(), node.z()));
            if (id != null) {
                byCompartment.computeIfAbsent(id, ignored -> new ArrayList<>()).add(node);
            }
        }
        List<Thermo> result = new ArrayList<>();
        for (Compartment compartment : graph.compartments()) {
            List<GasGrid.Node> members = byCompartment.getOrDefault(compartment.id(), List.of());
            double amount = 0.0;
            double temperature = 0.0;
            Map<GasSubstance, GasParcel> parts = new LinkedHashMap<>();
            for (GasGrid.Node node : members) {
                amount += node.amount();
                temperature += node.temperature() * node.amount();
                for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                    GasParcel existing = parts.get(entry.getKey());
                    parts.put(entry.getKey(), existing == null ? entry.getValue()
                            : existing.merge(entry.getValue()));
                }
            }
            double average = amount <= 0.0 ? 300.0 : temperature / amount;
            double pressure = amount * average * GasRulesHolder.get().pressureScale()
                    / Math.max(1, compartment.volume());
            Boundary boundary = compartment.touchesBorder() ? Boundary.SEMI : Boundary.SEALED;
            ThermoSystem system = new ThermoSystem(boundary, ThermalBoundary.CONDUCTIVE,
                    average, pressure, compartment.volume());
            for (Map.Entry<GasSubstance, GasParcel> entry : parts.entrySet()) {
                int units = (int) Math.round(entry.getValue().moles());
                if (units > 0) {
                    system.add("gas:" + entry.getKey().formula(), units);
                }
            }
            result.add(new Thermo(compartment.id(), system, amount, Map.copyOf(parts)));
        }
        return List.copyOf(result);
    }

    public static List<Contact> contacts(List<GasGrid.Node> nodes, Cells cells) {
        List<Contact> contacts = new ArrayList<>();
        for (GasGrid.Node node : nodes) {
            double pressure = GasGrid.pressure(node.amount(), node.temperature());
            for (int index = 0; index < DIRECTIONS.length; index++) {
                int[] direction = DIRECTIONS[index];
                int nx = node.x() + direction[0];
                int ny = node.y() + direction[1];
                int nz = node.z() + direction[2];
                double conductance = cells.conductance(node.x(), node.y(), node.z(), nx, ny, nz);
                if (conductance >= 1.0) {
                    continue;
                }
                double area = cells.blocked(nx, ny, nz) ? 1.0 : 1.0 - conductance;
                if (area <= 0.0) {
                    continue;
                }
                contacts.add(new Contact(node.x(), node.y(), node.z(), index, area, pressure,
                        node.temperature(), 0.0, cells.material(nx, ny, nz), node.parts()));
            }
        }
        return List.copyOf(contacts);
    }

    private static long key(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12)
                | ((long) y & 0xFFFL);
    }

    private static int unpackX(long key) {
        return (int) (key >> 38);
    }

    private static int unpackY(long key) {
        return (int) (key & 0xFFFL);
    }

    private static int unpackZ(long key) {
        return (int) ((key >> 12) & 0x3FFFFFFL);
    }
}

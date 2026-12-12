package com.agsl.elesora.materialize.gas;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;

public final class GasGrid {
    private static final double MIN_AMOUNT = 1.0e-6;
    private static final double MIN_TRANSFER = 0.004;
    private static final double EPSILON = 1.0e-5;
    private static final double PRESSURE_FLOW = 0.012;
    private static final double PRESSURE_ACCEL = 0.002;
    private static final double BUOYANCY_ACCEL = 0.25;
    private static final double DENSE_REFERENCE = 0.08;
    private static final double VELOCITY_DRAG = 0.86;
    private static final double MAX_VELOCITY = 0.18;
    private static final double CRITICAL_DISSIPATION = 0.05;
    private static final double PRESSURE_SCALE = 1.0 / 300.0;
    private static final double BODY_THRESHOLD = 1.0e-5;
    private static final double BODY_MERGE_GAP = 2.5;
    private static final double AMBIENT_PRESSURE = 1.0;
    private static final int[][] DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    public record Node(int x, int y, int z, double amount, double temperature, int color,
                       double density, Map<Integer, Double> parts) {
        public Node(int x, int y, int z, double amount, double temperature, int color, double density) {
            this(x, y, z, amount, temperature, color, density, Map.of(color, amount));
        }
    }

    public record Body(List<Node> nodes, double amount, int volume, double centerX, double centerY,
                       double centerZ, double minX, double minY, double minZ, double maxX, double maxY,
                       double maxZ, double temperature, int color, double density) {
    }

    public interface Collider {
        boolean blocked(int x, int y, int z);
    }

    public interface Conductance {
        double between(int fromX, int fromY, int fromZ, int toX, int toY, int toZ);
    }

    private final Map<Long, Node> nodes = new HashMap<>();
    private final Map<Long, double[]> velocities = new HashMap<>();
    private int budget = 512;
    private double decayPerTick = 0.0;
    private double diffusion = 0.05;
    private double turbulence = 0.004;
    private double entrainment = 0.8;
    private double buoyancy = 0.6;
    private double atmosphereDensity = 0.5;
    private double criticalAmount = 0.006;
    private double throttleCooling = 0.0;

    public void setBudget(int budget) {
        this.budget = Math.max(1, budget);
    }

    public void setDecay(double decayPerTick) {
        this.decayPerTick = Math.max(0.0, Math.min(0.5, decayPerTick));
    }

    public void setThrottleCooling(double throttleCooling) {
        this.throttleCooling = Math.max(0.0, Math.min(20.0, throttleCooling));
    }

    public void setDiffusion(double diffusion) {
        this.diffusion = Math.max(0.01, Math.min(0.4, diffusion));
    }

    public void setBuoyancy(double buoyancy) {
        this.buoyancy = Math.max(0.0, Math.min(1.0, buoyancy));
    }

    public void setTurbulence(double turbulence) {
        this.turbulence = Math.max(0.0, Math.min(0.05, turbulence));
    }

    public void setEntrainment(double entrainment) {
        this.entrainment = Math.max(0.0, Math.min(4.0, entrainment));
    }

    public void setCriticalAmount(double criticalAmount) {
        this.criticalAmount = Math.max(1.0e-3, Math.min(0.2, criticalAmount));
    }

    public void setAtmosphereDensity(double atmosphereDensity) {
        this.atmosphereDensity = Math.max(0.0, Math.min(2.0, atmosphereDensity));
    }

    public int budget() {
        return budget;
    }

    public int size() {
        return nodes.size();
    }

    public List<Node> nodes() {
        return List.copyOf(nodes.values());
    }

    public void load(List<Node> loaded) {
        nodes.clear();
        for (Node node : loaded) {
            if (node.amount() > MIN_AMOUNT) {
                nodes.put(key(node.x(), node.y(), node.z()), node);
            }
        }
    }

    public void clear() {
        nodes.clear();
    }

    public void inject(double x, double y, double z, double amount, double temperature) {
        inject(x, y, z, amount, temperature, 0xB8C6D9, 0.5);
    }

    public void inject(double x, double y, double z, double amount, double temperature,
                       int color, double density) {
        int nodeX = floor(x);
        int nodeY = floor(y);
        int nodeZ = floor(z);
        mergeInto(nodes, nodeX, nodeY, nodeZ, amount, temperature,
                new LinkedHashMap<>(Map.of(color, amount)), density, temperature);
        trim();
    }

    public Node nodeAt(int x, int y, int z) {
        return nodes.get(key(x, y, z));
    }

    public void tick(double ambientTemperature, Collider collider) {
        tick(ambientTemperature, collider == null ? null
                : (Conductance) (fromX, fromY, fromZ, toX, toY, toZ) ->
                collider.blocked(toX, toY, toZ) ? 0.0 : 1.0);
    }

    public void tick(double ambientTemperature, double driftX, double driftY, double driftZ) {
        tick(ambientTemperature, (Collider) null);
    }

    public void tick(double ambientTemperature, Conductance conductance) {
        if (nodes.isEmpty()) {
            return;
        }
        Map<Long, Node> next = new HashMap<>(nodes.size() * 2);
        for (Node node : nodes.values()) {
            double amount = node.amount() * (1.0 - decayPerTick);
            if (amount <= MIN_AMOUNT) {
                continue;
            }
            double scale = amount / node.amount();
            Map<Integer, Double> parts = scaleParts(node.parts(), scale);
            double temperature = node.temperature()
                    + (ambientTemperature - node.temperature()) * 0.15;
            mergeInto(next, node.x(), node.y(), node.z(), amount, temperature, parts,
                    node.density(), ambientTemperature);
        }
        for (Node node : nodes.values()) {
            if (node.amount() <= MIN_AMOUNT) {
                continue;
            }
            diffuse(node, next, ambientTemperature, conductance);
        }
        nodes.clear();
        nodes.putAll(next);
        advect(ambientTemperature, conductance);
        entrain(ambientTemperature, conductance);
        trim();
    }

    /**
     * Plume entrainment: a cloud that is moving fast drags surrounding air in sideways, so a
     * rising (or sinking) plume flares out instead of keeping its original footprint. The
     * strength scales with the vertical speed, which is what makes fast plumes spread and
     * stagnant gas only creep.
     */
    private void entrain(double ambient, Conductance conductance) {
        if (entrainment <= 0.0 || nodes.isEmpty()) {
            return;
        }
        Map<Long, Node> next = new HashMap<>(nodes);
        int[][] lateral = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
        for (Node node : nodes.values()) {
            double[] velocity = velocities.get(key(node.x(), node.y(), node.z()));
            if (velocity == null) {
                continue;
            }
            double rise = Math.abs(velocity[1]);
            if (rise < 0.005) {
                continue;
            }
            double share = Math.min(0.25, entrainment * rise);
            double budget = node.amount() * share;
            if (budget <= EPSILON) {
                continue;
            }
            int open = 0;
            for (int[] direction : lateral) {
                int tx = node.x() + direction[0];
                int tz = node.z() + direction[2];
                double conductanceValue = conductance == null ? 1.0
                        : conductance.between(node.x(), node.y(), node.z(), tx, node.y(), tz);
                if (conductanceValue <= 0.0) {
                    continue;
                }
                Node target = nodes.get(key(tx, node.y(), tz));
                if (target != null && target.amount() >= node.amount() * 0.7) {
                    continue;
                }
                open++;
            }
            if (open == 0) {
                continue;
            }
            double perFace = budget / open;
            for (int[] direction : lateral) {
                int tx = node.x() + direction[0];
                int tz = node.z() + direction[2];
                double conductanceValue = conductance == null ? 1.0
                        : conductance.between(node.x(), node.y(), node.z(), tx, node.y(), tz);
                if (conductanceValue <= 0.0) {
                    continue;
                }
                Node target = nodes.get(key(tx, node.y(), tz));
                if (target != null && target.amount() >= node.amount() * 0.7) {
                    continue;
                }
                Node source = next.get(key(node.x(), node.y(), node.z()));
                if (source == null || source.amount() <= EPSILON) {
                    break;
                }
                double moved = Math.min(perFace * conductanceValue, source.amount() - MIN_AMOUNT);
                if (moved <= EPSILON) {
                    continue;
                }
                Map<Integer, Double> parts = scaleParts(source.parts(), moved / source.amount());
                mergeInto(next, tx, node.y(), tz, moved, node.temperature(), parts,
                        node.density(), ambient);
                double left = source.amount() - moved;
                if (left <= MIN_AMOUNT) {
                    next.remove(key(node.x(), node.y(), node.z()));
                    break;
                }
                Map<Integer, Double> leftParts = new LinkedHashMap<>(source.parts());
                for (Map.Entry<Integer, Double> entry : parts.entrySet()) {
                    leftParts.merge(entry.getKey(), -entry.getValue(), Double::sum);
                }
                leftParts.values().removeIf(value -> value <= EPSILON);
                next.put(key(node.x(), node.y(), node.z()),
                        new Node(source.x(), source.y(), source.z(), left,
                                source.temperature(), blendedColor(leftParts), source.density(),
                                Map.copyOf(leftParts)));
            }
        }
        nodes.clear();
        nodes.putAll(next);
    }

    public double[] velocityAt(int x, int y, int z) {
        return velocities.get(key(x, y, z));
    }

    private void advect(double ambient, Conductance conductance) {
        if (nodes.isEmpty()) {
            return;
        }
        Map<Long, Node> next = new HashMap<>(nodes);
        for (Node node : nodes.values()) {
            double pressure = pressure(node.amount(), node.temperature());
            double forceX = 0.0;
            double forceY = (atmosphereDensity - effectiveDensity(node)) * buoyancy * BUOYANCY_ACCEL;
            double forceZ = 0.0;
            for (int[] direction : DIRECTIONS) {
                int tx = node.x() + direction[0];
                int ty = node.y() + direction[1];
                int tz = node.z() + direction[2];
                double conductanceValue = conductance == null ? 1.0
                        : conductance.between(node.x(), node.y(), node.z(), tx, ty, tz);
                if (conductanceValue <= 0.0) {
                    continue;
                }
                Node neighbor = nodes.get(key(tx, ty, tz));
                double neighborPressure = neighbor == null ? 0.0
                        : pressure(neighbor.amount(), neighbor.temperature());
                double gradient = pressure > AMBIENT_PRESSURE
                        ? (pressure - neighborPressure) * conductanceValue * PRESSURE_ACCEL : 0.0;
                forceX += direction[0] * gradient;
                forceY += direction[1] * gradient;
                forceZ += direction[2] * gradient;
            }
            Long key = key(node.x(), node.y(), node.z());
            double[] velocity = velocities.computeIfAbsent(key, ignored -> new double[3]);
            velocity[0] = (velocity[0] + forceX) * VELOCITY_DRAG;
            velocity[1] = (velocity[1] + forceY) * VELOCITY_DRAG;
            velocity[2] = (velocity[2] + forceZ) * VELOCITY_DRAG;
            double speed = Math.sqrt(velocity[0] * velocity[0] + velocity[1] * velocity[1]
                    + velocity[2] * velocity[2]);
            if (speed > MAX_VELOCITY) {
                double scale = MAX_VELOCITY / speed;
                velocity[0] *= scale;
                velocity[1] *= scale;
                velocity[2] *= scale;
                speed = MAX_VELOCITY;
            }
            if (speed <= 0.005) {
                continue;
            }
            // Move mass along every velocity component so plumes travel diagonally and
            // entrain sideways instead of pumping straight up in a column.
            double total = Math.abs(velocity[0]) + Math.abs(velocity[1]) + Math.abs(velocity[2]);
            if (total <= 1.0e-4) {
                continue;
            }
            double budget = Math.min(0.30, speed * 0.6);
            for (int axis = 0; axis < 3; axis++) {
                double component = velocity[axis];
                if (Math.abs(component) < 1.0e-3) {
                    continue;
                }
                int sign = component >= 0.0 ? 1 : -1;
                int tx = node.x() + (axis == 0 ? sign : 0);
                int ty = node.y() + (axis == 1 ? sign : 0);
                int tz = node.z() + (axis == 2 ? sign : 0);
                double conductanceValue = conductance == null ? 1.0
                        : conductance.between(node.x(), node.y(), node.z(), tx, ty, tz);
                if (conductanceValue <= 0.0) {
                    continue;
                }
                double moved = node.amount() * budget * Math.abs(component) / total * conductanceValue;
                if (moved <= EPSILON) {
                    continue;
                }
                Node source = next.get(key);
                if (source == null || source.amount() <= EPSILON) {
                    continue;
                }
                moved = Math.min(moved, source.amount() - MIN_AMOUNT);
                if (moved <= EPSILON) {
                    continue;
                }
                Map<Integer, Double> parts = scaleParts(source.parts(), moved / source.amount());
                mergeInto(next, tx, ty, tz, moved, node.temperature(), parts, node.density(), ambient);
                double left = Math.max(0.0, source.amount() - moved);
                if (left <= MIN_AMOUNT) {
                    next.remove(key);
                    continue;
                }
                Map<Integer, Double> leftParts = new LinkedHashMap<>(source.parts());
                for (Map.Entry<Integer, Double> entry : parts.entrySet()) {
                    leftParts.merge(entry.getKey(), -entry.getValue(), Double::sum);
                }
                leftParts.values().removeIf(value -> value <= EPSILON);
                next.put(key, new Node(source.x(), source.y(), source.z(), left,
                        source.temperature(), blendedColor(leftParts), source.density(),
                        Map.copyOf(leftParts)));
            }
        }
        nodes.clear();
        nodes.putAll(next);
        velocities.keySet().retainAll(nodes.keySet());
    }

    private void diffuse(Node node, Map<Long, Node> next, double ambient, Conductance conductance) {
        for (int[] direction : DIRECTIONS) {
            int tx = node.x() + direction[0];
            int ty = node.y() + direction[1];
            int tz = node.z() + direction[2];
            double conductanceValue = conductance == null ? 1.0
                    : conductance.between(node.x(), node.y(), node.z(), tx, ty, tz);
            if (conductanceValue <= 0.0) {
                continue;
            }
            Node target = nodes.get(key(tx, ty, tz));
            double sourcePressure = pressure(node.amount(), node.temperature());
            double targetPressure = target == null ? 0.0
                    : pressure(target.amount(), target.temperature());
            double pressureFlow = sourcePressure > AMBIENT_PRESSURE
                    && targetPressure < sourcePressure
                    ? (sourcePressure - targetPressure) * PRESSURE_FLOW * 0.5 : 0.0;
            double bulk = Math.max(0.0, pressureFlow) * conductanceValue;
            double thermal = Math.pow(Math.max(0.4, Math.min(2.0, ambient / 300.0)), 1.5);
            double mobility = Math.max(0.35, Math.min(2.2,
                    1.0 / Math.sqrt(Math.max(0.15, node.density()) / 0.5)));

            Map<Integer, Double> moved = new LinkedHashMap<>();
            double movedAmount = 0.0;
            for (Map.Entry<Integer, Double> entry : node.parts().entrySet()) {
                double sourcePart = entry.getValue();
                double targetPart = target == null ? 0.0
                        : target.parts().getOrDefault(entry.getKey(), 0.0);
                // Isotropic gradient diffusion in all six directions: this is what makes a
                // cloud widen sideways instead of stacking into a vertical column.
                double partMove = Math.max(0.0, sourcePart - targetPart) * diffusion * 0.5
                        * conductanceValue * mobility * thermal;
                // Eddy mixing: gas and surrounding air churn even when concentrations match.
                partMove += sourcePart * turbulence * conductanceValue;
                if (partMove > EPSILON) {
                    moved.merge(entry.getKey(), partMove, Double::sum);
                    movedAmount += partMove;
                }
            }
            if (bulk > 0.0 && node.amount() > 0.0) {
                for (Map.Entry<Integer, Double> entry : node.parts().entrySet()) {
                    double share = entry.getValue() / node.amount() * bulk;
                    if (share > EPSILON) {
                        moved.merge(entry.getKey(), share, Double::sum);
                        movedAmount += share;
                    }
                }
            }
            if (movedAmount <= EPSILON || (target == null && movedAmount < MIN_TRANSFER)) {
                continue;
            }
            double limit = node.amount() - MIN_AMOUNT;
            if (movedAmount > limit) {
                double scale = limit / movedAmount;
                Map<Integer, Double> capped = new LinkedHashMap<>();
                double total = 0.0;
                for (Map.Entry<Integer, Double> entry : moved.entrySet()) {
                    double value = entry.getValue() * scale;
                    if (value > EPSILON) {
                        capped.put(entry.getKey(), value);
                        total += value;
                    }
                }
                moved = capped;
                movedAmount = total;
            }
            if (movedAmount <= EPSILON || (target == null && movedAmount < MIN_TRANSFER)) {
                continue;
            }
            double movedTemperature = node.temperature()
                    - throttleCooling * Math.max(0.0, sourcePressure - targetPressure);
            mergeInto(next, tx, ty, tz, movedAmount, movedTemperature, moved, node.density(), ambient);

            Long sourceKey = key(node.x(), node.y(), node.z());
            Node source = next.get(sourceKey);
            if (source != null) {
                Map<Integer, Double> leftParts = new LinkedHashMap<>(source.parts());
                for (Map.Entry<Integer, Double> entry : moved.entrySet()) {
                    leftParts.merge(entry.getKey(), -entry.getValue(), Double::sum);
                }
                leftParts.values().removeIf(value -> value <= EPSILON);
                double left = Math.max(0.0, source.amount() - movedAmount);
                if (left <= MIN_AMOUNT || leftParts.isEmpty()) {
                    next.remove(sourceKey);
                } else {
                    next.put(sourceKey, new Node(source.x(), source.y(), source.z(), left,
                            source.temperature(), blendedColor(leftParts), source.density(),
                            Map.copyOf(leftParts)));
                }
            }
        }
    }

    private static void mergeInto(Map<Long, Node> target, int x, int y, int z, double amount,
                                  double temperature, Map<Integer, Double> parts, double density,
                                  double ambient) {
        if (amount <= EPSILON) {
            return;
        }
        Long key = key(x, y, z);
        Node existing = target.get(key);
        if (existing == null) {
            target.put(key, new Node(x, y, z, amount, temperature,
                    blendedColor(parts), density, Map.copyOf(parts)));
            return;
        }
        double total = existing.amount() + amount;
        double blendedTemperature = (existing.temperature() * existing.amount()
                + temperature * amount) / total;
        double blendedDensity = (existing.density() * existing.amount()
                + density * amount) / total;
        Map<Integer, Double> merged = new LinkedHashMap<>(existing.parts());
        for (Map.Entry<Integer, Double> entry : parts.entrySet()) {
            merged.merge(entry.getKey(), entry.getValue(), Double::sum);
        }
        target.put(key, new Node(x, y, z, total, blendedTemperature, blendedColor(merged),
                blendedDensity, Map.copyOf(merged)));
    }

    public double sampleAmount(double x, double y, double z, double radius) {
        double radiusSq = radius * radius;
        double total = 0.0;
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            total += node.amount();
        }
        return Math.round(total * 100.0) / 100.0;
    }

    public double samplePart(int color, double x, double y, double z, double radius) {
        double radiusSq = radius * radius;
        double total = 0.0;
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            total += node.parts().getOrDefault(color, 0.0);
        }
        return Math.round(total * 100.0) / 100.0;
    }

    public double totalPart(int color) {
        double total = 0.0;
        for (Node node : nodes.values()) {
            total += node.parts().getOrDefault(color, 0.0);
        }
        return total;
    }

    public double sampleTemperature(double x, double y, double z, double radius) {
        double radiusSq = radius * radius;
        double weighted = 0.0;
        double total = 0.0;
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            weighted += node.temperature() * node.amount();
            total += node.amount();
        }
        return total <= 0.0 ? 0.0 : Math.round(weighted / total * 100.0) / 100.0;
    }

    public double pressureAt(double x, double y, double z) {
        Node node = nodes.get(key(floor(x), floor(y), floor(z)));
        return node == null ? 0.0 : pressure(node.amount(), node.temperature());
    }

    public static double pressure(double amount, double temperature) {
        return amount * temperature * PRESSURE_SCALE;
    }

    /**
     * Entrainment dilution: a thin gas cell has mixed with so much air that its density
     * anomaly (and therefore its buoyancy) nearly vanishes. Without this a light cloud keeps
     * accelerating upwards forever and stretches into a tall column.
     */
    public double effectiveDensity(Node node) {
        double concentration = Math.min(1.0, node.amount() / DENSE_REFERENCE);
        return atmosphereDensity + (node.density() - atmosphereDensity) * concentration;
    }

    public List<Body> bodies() {
        List<Body> bodies = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        for (Node node : nodes.values()) {
            if (node.amount() < BODY_THRESHOLD) {
                continue;
            }
            Long start = key(node.x(), node.y(), node.z());
            if (!visited.add(start)) {
                continue;
            }
            List<Node> members = new ArrayList<>();
            Deque<Node> queue = new ArrayDeque<>();
            queue.add(node);
            while (!queue.isEmpty()) {
                Node current = queue.poll();
                members.add(current);
                for (int[] direction : DIRECTIONS) {
                    int x = current.x() + direction[0];
                    int y = current.y() + direction[1];
                    int z = current.z() + direction[2];
                    Node neighbor = nodes.get(key(x, y, z));
                    if (neighbor == null || neighbor.amount() < BODY_THRESHOLD) {
                        continue;
                    }
                    if (visited.add(key(x, y, z))) {
                        queue.add(neighbor);
                    }
                }
            }
            bodies.add(body(members));
        }
        return mergeBodies(bodies);
    }

    private static List<Body> mergeBodies(List<Body> bodies) {
        List<Body> merged = new ArrayList<>(bodies);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < merged.size() && !changed; i++) {
                for (int j = i + 1; j < merged.size(); j++) {
                    if (gap(merged.get(i), merged.get(j)) > BODY_MERGE_GAP) {
                        continue;
                    }
                    List<Node> members = new ArrayList<>(merged.get(i).nodes());
                    members.addAll(merged.get(j).nodes());
                    merged.set(i, body(members));
                    merged.remove(j);
                    changed = true;
                    break;
                }
            }
        }
        return List.copyOf(merged);
    }

    private static double gap(Body first, Body second) {
        double dx = Math.max(0.0, Math.max(first.minX() - second.maxX(),
                second.minX() - first.maxX()));
        double dy = Math.max(0.0, Math.max(first.minY() - second.maxY(),
                second.minY() - first.maxY()));
        double dz = Math.max(0.0, Math.max(first.minZ() - second.maxZ(),
                second.minZ() - first.maxZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Body body(List<Node> members) {
        double amount = 0.0;
        double temperature = 0.0;
        double density = 0.0;
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        double centerX = 0.0;
        double centerY = 0.0;
        double centerZ = 0.0;
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        for (Node node : members) {
            amount += node.amount();
            temperature += node.temperature() * node.amount();
            density += node.density() * node.amount();
            red += ((node.color() >> 16) & 0xFF) * node.amount();
            green += ((node.color() >> 8) & 0xFF) * node.amount();
            blue += (node.color() & 0xFF) * node.amount();
            centerX += (node.x() + 0.5) * node.amount();
            centerY += (node.y() + 0.5) * node.amount();
            centerZ += (node.z() + 0.5) * node.amount();
            minX = Math.min(minX, node.x());
            minY = Math.min(minY, node.y());
            minZ = Math.min(minZ, node.z());
            maxX = Math.max(maxX, node.x() + 1.0);
            maxY = Math.max(maxY, node.y() + 1.0);
            maxZ = Math.max(maxZ, node.z() + 1.0);
        }
        if (amount <= 0.0) {
            return new Body(List.copyOf(members), 0.0, members.size(), 0.0, 0.0, 0.0,
                    0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.5);
        }
        int color = ((int) Math.round(red / amount) << 16)
                | ((int) Math.round(green / amount) << 8)
                | (int) Math.round(blue / amount);
        return new Body(List.copyOf(members), amount, members.size(), centerX / amount,
                centerY / amount, centerZ / amount, minX, minY, minZ, maxX, maxY, maxZ,
                temperature / amount, color, density / amount);
    }

    public void ventBody(Body body, double fraction) {
        if (body == null || fraction <= 0.0) {
            return;
        }
        for (Node node : body.nodes()) {
            Long key = key(node.x(), node.y(), node.z());
            Node current = nodes.get(key);
            if (current == null) {
                continue;
            }
            double amount = current.amount() * (1.0 - Math.min(0.5, fraction));
            if (amount <= MIN_AMOUNT) {
                nodes.remove(key);
            } else {
                Map<Integer, Double> parts = scaleParts(current.parts(), amount / current.amount());
                nodes.put(key, new Node(current.x(), current.y(), current.z(), amount,
                        current.temperature(), blendedColor(parts), current.density(), parts));
            }
        }
    }

    /**
     * Open-system rarefaction. A cloud exposed to open air mixes with the atmosphere: every
     * exposed face leaks a small fraction, and once a cell falls below the critical
     * concentration it dissipates quickly. This is what makes gas "thin out into nothing"
     * instead of freezing into a static block.
     */
    public void ventBoundary(Body body, double rate, Conductance conductance) {
        if (body == null || rate <= 0.0) {
            return;
        }
        for (Node node : body.nodes()) {
            double open = 0.0;
            for (int[] direction : DIRECTIONS) {
                int x = node.x() + direction[0];
                int y = node.y() + direction[1];
                int z = node.z() + direction[2];
                double value = conductance == null ? 1.0
                        : conductance.between(node.x(), node.y(), node.z(), x, y, z);
                if (value <= 0.0) {
                    continue;
                }
                if (!nodes.containsKey(key(x, y, z))) {
                    open += value;
                }
            }
            if (open <= 0.0) {
                continue;
            }
            Long key = key(node.x(), node.y(), node.z());
            Node current = nodes.get(key);
            if (current == null) {
                continue;
            }
            double exposure = Math.min(1.0, open / 6.0);
            double fraction = rate * exposure;
            if (current.amount() < criticalAmount) {
                fraction += (1.0 - current.amount() / criticalAmount) * CRITICAL_DISSIPATION;
            }
            fraction = Math.min(0.8, fraction);
            double amount = current.amount() * (1.0 - fraction);
            if (amount <= MIN_AMOUNT || amount <= criticalAmount * 0.02) {
                nodes.remove(key);
                velocities.remove(key);
            } else {
                Map<Integer, Double> parts = scaleParts(current.parts(), amount / current.amount());
                nodes.put(key, new Node(current.x(), current.y(), current.z(), amount,
                        current.temperature(), blendedColor(parts), current.density(), parts));
            }
        }
    }

    private void trim() {
        if (nodes.size() <= budget) {
            return;
        }
        List<Node> sorted = new ArrayList<>(nodes.values());
        sorted.sort((first, second) -> Double.compare(second.amount(), first.amount()));
        nodes.clear();
        for (int i = 0; i < budget; i++) {
            Node node = sorted.get(i);
            nodes.put(key(node.x(), node.y(), node.z()), node);
        }
    }

    private static Map<Integer, Double> scaleParts(Map<Integer, Double> parts, double scale) {
        Map<Integer, Double> scaled = new LinkedHashMap<>();
        for (Map.Entry<Integer, Double> entry : parts.entrySet()) {
            double value = entry.getValue() * scale;
            if (value > EPSILON) {
                scaled.put(entry.getKey(), value);
            }
        }
        return Map.copyOf(scaled);
    }

    private static int blendedColor(Map<Integer, Double> parts) {
        double total = 0.0;
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        for (Map.Entry<Integer, Double> entry : parts.entrySet()) {
            double amount = entry.getValue();
            int color = entry.getKey();
            total += amount;
            red += ((color >> 16) & 0xFF) * amount;
            green += ((color >> 8) & 0xFF) * amount;
            blue += (color & 0xFF) * amount;
        }
        if (total <= 0.0) {
            return 0xB8C6D9;
        }
        return ((int) Math.round(red / total) << 16)
                | ((int) Math.round(green / total) << 8)
                | (int) Math.round(blue / total);
    }

    private static Long key(int x, int y, int z) {
        return BlockPos.asLong(x, y, z);
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}

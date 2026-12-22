package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.ThermoHolder;
import java.util.function.ToDoubleFunction;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;

import java.util.*;
import java.util.function.BooleanSupplier;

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
    private static final double BODY_THRESHOLD = 1.0e-5;
    private static final double BODY_MERGE_GAP = 2.5;
    private static final int[][] DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };
    private final Map<Long, Node> nodes = new TreeMap<>();
    private final Map<Long, Node> paused = new TreeMap<>();
    private Collider unavailable = (x, y, z) -> false;
    private final Map<Long, double[]> velocities = new HashMap<>();
    private final Map<Long, Double> volumes = new HashMap<>();
    private int budget = 512;
    private boolean committingSource;
    private double tickHeatExchange;
    private double decayPerTick = 0.0;
    private double diffusion = 0.05;
    private double turbulence = 0.004;
    private double entrainment = 0.8;
    private double buoyancy = 0.6;
    private double atmosphereDensity = 0.5;
    private double criticalAmount = 0.006;
    private double ambientPressure = GasRules.DEFAULT.ambientPressure();
    private double minFreeVolume = GasRules.DEFAULT.minFreeVolume();

    private static void subtract(Map<Long, Node> target, Node source,
                                 Map<GasSubstance, GasParcel> moved) {
        Long sourceKey = key(source.x(), source.y(), source.z());
        Map<GasSubstance, GasParcel> left = new LinkedHashMap<>();
        for (Map.Entry<GasSubstance, GasParcel> entry : source.parts().entrySet()) {
            GasParcel parcel = entry.getValue();
            GasParcel taken = moved.get(entry.getKey());
            GasParcel remainder = taken == null ? parcel
                    : new GasParcel(parcel.moles() - taken.moles(), parcel.volume() - taken.volume(),
                    Math.max(0.0, parcel.ionizedMoles() - taken.ionizedMoles()),
                    Math.max(0.0, parcel.ionizationEnergy() - taken.ionizationEnergy()));
            if (remainder.moles() > 0.0) {
                left.put(entry.getKey(), remainder);
            }
        }
        if (left.isEmpty()) {
            target.remove(sourceKey);
            return;
        }
        double amount = 0.0;
        for (GasParcel parcel : left.values()) {
            amount += parcel.moles();
        }
        if (amount <= 0.0) {
            target.remove(sourceKey);
            return;
        }
        target.put(sourceKey, node(source.x(), source.y(), source.z(), amount,
                source.temperature(), normalizeVolume(left, amount)));
    }

    private static void mergeParcel(Map<GasSubstance, GasParcel> parts, GasSubstance substance,
                                    GasParcel parcel) {
        parts.compute(substance, (k, existing) -> existing == null ? parcel : existing.merge(parcel));
    }

    private static void mergeInto(Map<Long, Node> target, int x, int y, int z, double amount,
                                  double temperature, Map<GasSubstance, GasParcel> parts,
                                  double ambient) {
        if (!(amount > 0.0) || !Double.isFinite(amount)) {
            return;
        }
        Long key = key(x, y, z);
        Node existing = target.get(key);
        Map<GasSubstance, GasParcel> merged = new LinkedHashMap<>();
        if (existing != null) {
            merged.putAll(existing.parts());
        }
        for (Map.Entry<GasSubstance, GasParcel> entry : parts.entrySet()) {
            mergeParcel(merged, entry.getKey(), entry.getValue());
        }
        double total = 0.0;
        for (GasParcel parcel : merged.values()) {
            total += parcel.moles();
        }
        if (!(total > 0.0) || !Double.isFinite(total)) {
            return;
        }
        Map<GasSubstance, GasParcel> normalized = normalizeVolume(merged, total);
        double blendedTemperature = temperature;
        if (existing != null) {
            ElementTable table = ElementTableHolder.get();
            double firstCapacity = PlasmaEvolution.capacity(existing, table);
            double secondCapacity = PlasmaEvolution.capacity(parts, table);
            double capacity = firstCapacity + secondCapacity;
            if (Double.isFinite(capacity) && firstCapacity > 0.0 && secondCapacity > 0.0) {
                blendedTemperature = (existing.temperature() * firstCapacity + temperature * secondCapacity) / capacity;
            } else {
                blendedTemperature = (existing.temperature() * existing.amount() + temperature * amount)
                        / (existing.amount() + amount);
            }
        }
        target.put(key, node(x, y, z, total, blendedTemperature, normalized));
    }

    private static Map<GasSubstance, GasParcel> normalizeVolume(
            Map<GasSubstance, GasParcel> parts, double total) {
        Map<GasSubstance, GasParcel> normalized = new LinkedHashMap<>();
        for (Map.Entry<GasSubstance, GasParcel> entry : parts.entrySet()) {
            double moles = entry.getValue().moles();
            if (!(moles > 0.0) || !Double.isFinite(moles)) {
                continue;
            }
            GasParcel parcel = entry.getValue();
            normalized.put(entry.getKey(), new GasParcel(moles, moles / total,
                    parcel.ionizedMoles(), parcel.ionizationEnergy()));
        }
        return normalized;
    }

    private static Node node(int x, int y, int z, double amount, double temperature,
                             Map<GasSubstance, GasParcel> parts) {
        return new Node(x, y, z, amount, temperature, blendedColor(parts), blendedDensity(parts),
                Map.copyOf(parts));
    }

    public static double partMoles(Node node, int color) {
        double total = 0.0;
        for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
            if ((entry.getKey().color() & 0xFFFFFF) == (color & 0xFFFFFF)) {
                total += entry.getValue().moles();
            }
        }
        return total;
    }

    private static double gasConstant() {
        return ThermoHolder.get().gasConstant();
    }

    public static double partialPressure(GasParcel parcel, double temperature, double volume) {
        return idealPressure(parcel.moles(), temperature,
                Math.max(GasRulesHolder.get().minFreeVolume(), volume));
    }

    public static double pressure(double amount, double temperature) {
        return idealPressure(amount, temperature, 1.0);
    }

    private static double idealPressure(double moles, double temperature, double volume) {
        return moles * temperature * gasConstant() / volume;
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

    private static void scaleNode(Map<Long, Node> target, Node node, double scale) {
        Long key = key(node.x(), node.y(), node.z());
        Map<GasSubstance, GasParcel> parts = scaleParts(node.parts(), scale);
        double amount = node.amount() * scale;
        if (amount <= 0.0 || parts.isEmpty()) {
            target.remove(key);
            return;
        }
        target.put(key, node(node.x(), node.y(), node.z(), amount, node.temperature(), parts));
    }

    private static Map<GasSubstance, GasParcel> scaleParts(
            Map<GasSubstance, GasParcel> parts, double scale) {
        Map<GasSubstance, GasParcel> scaled = new LinkedHashMap<>();
        for (Map.Entry<GasSubstance, GasParcel> entry : parts.entrySet()) {
            GasParcel parcel = entry.getValue().scale(scale);
            if (parcel.moles() > 0.0) {
                scaled.put(entry.getKey(), parcel);
            }
        }
        return Map.copyOf(scaled);
    }

    private static int blendedColor(Map<GasSubstance, GasParcel> parts) {
        double total = 0.0;
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        for (Map.Entry<GasSubstance, GasParcel> entry : parts.entrySet()) {
            double moles = entry.getValue().moles();
            int color = entry.getKey().color();
            total += moles;
            red += ((color >> 16) & 0xFF) * moles;
            green += ((color >> 8) & 0xFF) * moles;
            blue += (color & 0xFF) * moles;
        }
        if (total <= 0.0) {
            return 0xB8C6D9;
        }
        return ((int) Math.round(red / total) << 16)
                | ((int) Math.round(green / total) << 8)
                | (int) Math.round(blue / total);
    }

    private static double blendedDensity(Map<GasSubstance, GasParcel> parts) {
        double total = 0.0;
        double density = 0.0;
        for (Map.Entry<GasSubstance, GasParcel> entry : parts.entrySet()) {
            double moles = entry.getValue().moles();
            total += moles;
            density += entry.getKey().density() * moles;
        }
        return total <= 0.0 ? 0.5 : density / total;
    }

    private static Long key(int x, int y, int z) {
        return BlockPos.asLong(x, y, z);
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    public void configure(GasRules rules) {
        setDiffusion(rules.diffusion());
        setTurbulence(rules.turbulence());
        setEntrainment(rules.entrainment());
        setBuoyancy(rules.buoyancy());
        setAtmosphereDensity(rules.atmosphereDensity());
        setCriticalAmount(rules.criticalAmount());
        ambientPressure = Math.max(0.0, rules.ambientPressure());
        minFreeVolume = Math.max(0.002, Math.min(0.5, rules.minFreeVolume()));
    }

    public void setBudget(int budget) {
        this.budget = Math.max(1, budget);
    }

    public void setDecay(double decayPerTick) {
        this.decayPerTick = Math.max(0.0, Math.min(0.5, decayPerTick));
    }

    @Deprecated
    public void setThrottleCooling(double throttleCooling) {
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

    public double advancePlasma(ElementTable table, ToDoubleFunction<Node> sourceTemperature, double sourceRate) {
        if (table == null || sourceTemperature == null || nodes.isEmpty() || committingSource) {
            return 0.0;
        }
        double heat = 0.0;
        for (var entry : nodes.entrySet()) {
            Node old = entry.getValue();
            var result = PlasmaEvolution.advance(old, table, ThermoHolder.get(), GasRulesHolder.get().plasma(),
                    sourceTemperature.applyAsDouble(old), sourceRate);
            entry.setValue(result.node());
            heat += result.externalHeat();
        }
        return heat;
    }

    public static double ionizedFraction(Node node) {
        if (node == null || !(node.amount() > 0.0)) {
            return 0.0;
        }
        double total = 0.0;
        for (GasParcel parcel : node.parts().values()) {
            total += parcel.ionizedMoles();
        }
        return Math.max(0.0, Math.min(1.0, total / node.amount()));
    }

    public double depositHeat(double x, double y, double z, double radius, double energy, ElementTable table) {
        return depositHeat(x, y, z, radius, energy, table, node -> true);
    }

    public double depositHeat(double x, double y, double z, double radius, double energy, ElementTable table,
                              Predicate<Node> accepts) {
        if (table == null || committingSource || !Double.isFinite(energy) || energy <= 0.0
                || !Double.isFinite(radius) || radius <= 0.0 || radius > 32.0 || accepts == null) {
            return 0.0;
        }
        Map<Long, Double> capacities = new TreeMap<>();
        double total = 0.0;
        double radiusSquared = radius * radius;
        try {
            for (var entry : nodes.entrySet()) {
                Node node = entry.getValue();
                double dx = node.x() + 0.5 - x;
                double dy = node.y() + 0.5 - y;
                double dz = node.z() + 0.5 - z;
                if (dx * dx + dy * dy + dz * dz > radiusSquared || !accepts.test(node)) {
                    continue;
                }
                double capacity = PlasmaEvolution.capacity(node, table);
                if (Double.isFinite(capacity) && capacity > 0.0) {
                    capacities.put(entry.getKey(), capacity);
                    total += capacity;
                }
            }
            if (!(total > 0.0) || !Double.isFinite(total)) {
                return 0.0;
            }
            double rise = energy / total;
            if (!(rise > 0.0) || !Double.isFinite(rise)) {
                return 0.0;
            }
            Map<Long, Node> staged = new TreeMap<>();
            double applied = 0.0;
            for (var entry : capacities.entrySet()) {
                Node before = nodes.get(entry.getKey());
                double temperature = before.temperature() + rise;
                if (!Double.isFinite(temperature) || temperature <= before.temperature()) {
                    return 0.0;
                }
                applied += entry.getValue() * (temperature - before.temperature());
                staged.put(entry.getKey(), new Node(before.x(), before.y(), before.z(), before.amount(),
                        temperature, before.color(), before.density(), before.parts()));
            }
            if (!Double.isFinite(applied) || Math.abs(applied - energy) > energy * 1.0e-9) {
                return 0.0;
            }
            nodes.putAll(staged);
            return applied;
        } catch (ArithmeticException | IllegalArgumentException error) {
            return 0.0;
        }
    }

    public int inventorySize() {
        return nodes.size() + paused.size();
    }

    public List<Node> inventory() {
        if (paused.isEmpty()) {
            return nodes();
        }
        Map<Long, Node> all = new TreeMap<>(paused);
        all.putAll(nodes);
        return List.copyOf(all.values());
    }

    public void refreshAvailability(Collider unavailable) {
        this.unavailable = Objects.requireNonNull(unavailable);
        moveAvailability(paused, nodes, false);
        moveAvailability(nodes, paused, true);
    }

    private void moveAvailability(Map<Long, Node> from, Map<Long, Node> to, boolean blocked) {
        var iterator = from.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Node node = entry.getValue();
            if (unavailable.blocked(node.x(), node.y(), node.z()) == blocked) {
                to.put(entry.getKey(), node);
                iterator.remove();
                volumes.remove(entry.getKey());
                velocities.remove(entry.getKey());
            }
        }
    }

    public void load(List<Node> loaded) {
        clear();
        for (Node node : loaded) {
            if (node.amount() > 0.0 && Double.isFinite(node.amount())) {
                var destination = unavailable.blocked(node.x(), node.y(), node.z()) ? paused : nodes;
                destination.put(key(node.x(), node.y(), node.z()), node);
            }
        }
    }

    public void clear() {
        nodes.clear();
        paused.clear();
        velocities.clear();
    }

    public boolean inject(double x, double y, double z, double amount, double temperature) {
        return inject(x, y, z, amount, temperature, 0xB8C6D9, 0.5);
    }

    public boolean inject(double x, double y, double z, double amount, double temperature,
                       int color, double density) {
        return inject(GasSubstance.synthetic(color, density), x, y, z, amount, temperature);
    }

    public boolean inject(ElementTable table, double x, double y, double z, List<ElementCount> counts,
                       double amount, double temperature) {
        return inject(GasSubstance.of(table, counts), x, y, z, amount, temperature);
    }

    public boolean inject(GasSubstance substance, double x, double y, double z, double amount,
                       double temperature) {
        return tryDeposit(floor(x), floor(y), floor(z), Map.of(substance, amount), temperature);
    }

    public boolean tryDeposit(int x, int y, int z, Map<GasSubstance, Double> amounts, double temperature) {
        return tryDeposit(x, y, z, amounts, temperature, () -> true);
    }

    public boolean tryDeposit(int x, int y, int z, Map<GasSubstance, Double> amounts, double temperature,
                              BooleanSupplier consume) {
        Node candidate = preview(x, y, z, amounts, temperature);
        if (candidate == null) {
            return false;
        }
        committingSource = true;
        try {
            if (!consume.getAsBoolean()) {
                return false;
            }
            nodes.put(key(x, y, z), candidate);
            return true;
        } finally {
            committingSource = false;
        }
    }

    public boolean tryDistribute(List<BlockPos> targets, GasSubstance gas, double moles, double temperature) {
        if (targets.isEmpty() || !Double.isFinite(moles) || moles <= 0) {
            return false;
        }
        Map<Long, Node> staged = new TreeMap<>();
        int available = Math.max(0, budget - nodes.size());
        double share = moles / targets.size();
        for (BlockPos pos : targets) {
            long address = key(pos.getX(), pos.getY(), pos.getZ());
            if (staged.containsKey(address) || (!nodes.containsKey(address) && --available < 0)) {
                return false;
            }
            double amount = staged.size() + 1 == targets.size() ? moles - share * staged.size() : share;
            Node candidate = preview(pos.getX(), pos.getY(), pos.getZ(), Map.of(gas, amount), temperature);
            if (candidate == null) {
                return false;
            }
            staged.put(address, candidate);
        }
        nodes.putAll(staged);
        return true;
    }

    private Node preview(int x, int y, int z, Map<GasSubstance, Double> amounts, double temperature) {
        long address = key(x, y, z);
        Node prior = nodes.get(address);
        if (committingSource || paused.containsKey(address) || unavailable.blocked(x, y, z)
                || amounts.isEmpty() || !Double.isFinite(temperature) || temperature <= 0.0
                || (prior == null && nodes.size() >= budget)) {
            return null;
        }
        Map<Long, Node> staged = new LinkedHashMap<>();
        if (prior != null) {
            staged.put(address, prior);
        }
        Map<GasSubstance, GasParcel> parts = new LinkedHashMap<>();
        double total = 0.0;
        for (var entry : amounts.entrySet()) {
            double amount = entry.getValue();
            if (!(amount > 0.0) || !Double.isFinite(amount)) {
                return null;
            }
            total += amount;
            parts.put(entry.getKey(), new GasParcel(amount, 1.0));
        }
        mergeInto(staged, x, y, z, total, temperature, parts, temperature);
        Node candidate = staged.get(address);
        if (candidate == null || !Double.isFinite(candidate.temperature()) || !Double.isFinite(candidate.amount())) {
            return null;
        }
        if (prior != null && !candidate.parts().keySet().containsAll(prior.parts().keySet())) {
            return null;
        }
        for (var entry : amounts.entrySet()) {
            GasParcel old = prior == null ? null : prior.parts().get(entry.getKey());
            GasParcel added = candidate.parts().get(entry.getKey());
            double delta = added == null ? 0.0 : added.moles() - (old == null ? 0.0 : old.moles());
            if (Math.abs(delta - entry.getValue()) > entry.getValue() * 1.0e-9) {
                return null;
            }
        }
        return candidate;
    }

    public Node nodeAt(int x, int y, int z) {
        return nodes.get(key(x, y, z));
    }

    public Node inventoryNodeAt(int x, int y, int z) {
        long address = key(x, y, z);
        Node node = nodes.get(address);
        return node != null ? node : paused.get(address);
    }

    public String dominantFormula(double x, double y, double z, double radius) {
        double radiusSq = radius * radius;
        Map<String, Double> totals = new TreeMap<>();
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                totals.merge(entry.getKey().formula(), entry.getValue().moles(), Double::sum);
            }
        }
        String best = null;
        double moles = 0.0;
        for (Map.Entry<String, Double> entry : totals.entrySet()) {
            if (entry.getValue() > moles) {
                moles = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    public double absorb(double x, double y, double z, double radius, String formula,
                         double amount) {
        return absorb(x, y, z, radius, formula, amount, null);
    }

    public double absorbExact(double x, double y, double z, double radius, String formula, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0 || committingSource) {
            return 0.0;
        }
        Map<Long, Node> before = new TreeMap<>(nodes);
        double absorbed = absorb(x, y, z, radius, formula, amount, null);
        if (Math.abs(absorbed - amount) > amount * 1.0e-9) {
            nodes.clear();
            nodes.putAll(before);
            return 0.0;
        }
        return absorbed;
    }

    public double absorbIdentityExact(double x, double y, double z, double radius,
                                      SpeciesIdentity identity, double amount) {
        if (identity == null || !Double.isFinite(amount) || amount <= 0.0 || committingSource) {
            return 0.0;
        }
        Map<Long, Node> before = new TreeMap<>(nodes);
        double absorbed = absorbIdentity(x, y, z, radius, identity, amount, null);
        if (Math.abs(absorbed - amount) > amount * 1.0e-9) {
            nodes.clear();
            nodes.putAll(before);
            return 0.0;
        }
        return absorbed;
    }

    public double absorb(double x, double y, double z, double radius, String formula,
                         double amount, Map<GasSubstance, Double> collected) {
        return absorbMatching(x, y, z, radius, formula, null, amount, collected);
    }

    public double absorbIdentity(double x, double y, double z, double radius,
                                 SpeciesIdentity identity,
                                 double amount, Map<GasSubstance, Double> collected) {
        return absorbMatching(x, y, z, radius, null, identity, amount, collected);
    }

    private double absorbMatching(double x, double y, double z, double radius, String formula,
                                  SpeciesIdentity identity,
                                  double amount, Map<GasSubstance, Double> collected) {
        if (!Double.isFinite(amount) || amount <= 0.0 || identity == null && (formula == null || formula.isEmpty())) {
            return 0.0;
        }
        double radiusSq = radius * radius;
        List<Node> candidates = new ArrayList<>();
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                candidates.add(node);
            }
        }
        candidates.sort(Comparator
                .comparingDouble((Node node) -> {
                    double dx = x - (node.x() + 0.5);
                    double dy = y - (node.y() + 0.5);
                    double dz = z - (node.z() + 0.5);
                    return dx * dx + dy * dy + dz * dz;
                })
                .thenComparingLong(node -> key(node.x(), node.y(), node.z())));
        double remaining = amount;
        for (Node node : candidates) {
            if (remaining <= 0.0) {
                break;
            }
            Map<GasSubstance, GasParcel> parts = new LinkedHashMap<>();
            double removed = 0.0;
            var ordered = new ArrayList<>(node.parts().entrySet());
            if (ordered.size() > 1) {
                ordered.sort(Comparator.comparing((Map.Entry<GasSubstance, GasParcel> e) -> e.getKey().identity().toString())
                        .thenComparingInt(e -> e.getKey().color()).thenComparingDouble(e -> e.getKey().density()));
            }
            for (Map.Entry<GasSubstance, GasParcel> entry : ordered) {
                GasParcel parcel = entry.getValue();
                if ((identity != null ? entry.getKey().identity().equals(identity) : entry.getKey().formula().equals(formula)) && remaining > 0.0) {
                    double take = Math.min(Math.max(0.0, parcel.moles() - parcel.ionizedMoles()), remaining);
                    if (!(take > 0.0)) {
                        parts.put(entry.getKey(), parcel);
                        continue;
                    }
                    double delta = parcel.moles() - (parcel.moles() - take);
                    if (Math.abs(delta - take) > take * 1.0e-9) {
                        parts.put(entry.getKey(), parcel);
                        continue;
                    }
                    if (collected != null) {
                        collected.merge(entry.getKey(), take, Double::sum);
                    }
                    remaining -= take;
                    removed += take;
                    if (parcel.moles() > take) {
                        parts.put(entry.getKey(), new GasParcel(parcel.moles() - take,
                                parcel.volume(), parcel.ionizedMoles(), parcel.ionizationEnergy()));
                    }
                } else {
                    parts.put(entry.getKey(), parcel);
                }
            }
            if (removed <= 0.0) {
                continue;
            }
            long nodeKey = key(node.x(), node.y(), node.z());
            double total = 0.0;
            for (GasParcel parcel : parts.values()) {
                total += parcel.moles();
            }
            if (total <= 0.0) {
                nodes.remove(nodeKey);
                continue;
            }
            nodes.put(nodeKey, node(node.x(), node.y(), node.z(), total, node.temperature(),
                    normalizeVolume(parts, total)));
        }
        return amount - remaining;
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
        tick(ambientTemperature, conductance, null);
    }

    public void tick(double ambientTemperature, Conductance conductance, Volume volume) {
        tick(ambientTemperature, conductance, volume, node -> ambientTemperature, 0.15);
    }

    public void tick(double ambientTemperature, Conductance conductance, Volume volume,
                     ToDoubleFunction<Node> thermalSource, double relaxation) {
        tick(ambientTemperature, conductance, volume, thermalSource, node -> relaxation);
    }

    public void tick(double ambientTemperature, Conductance conductance, Volume volume,
                     ToDoubleFunction<Node> thermalSource, ToDoubleFunction<Node> relaxation) {
        tickHeatExchange = 0.0;
        if (nodes.isEmpty()) {
            volumes.clear();
            return;
        }
        volumes.clear();
        if (volume != null) {
            for (Node node : nodes.values()) {
                volumes.put(key(node.x(), node.y(), node.z()),
                        Math.max(minFreeVolume, Math.min(1.0,
                                volume.at(node.x(), node.y(), node.z()))));
            }
        }
        Map<Long, Node> next = new HashMap<>(nodes.size() * 2);
        for (Node node : nodes.values()) {
            double scale = 1.0 - decayPerTick;
            if (scale <= 0.0) {
                continue;
            }
            double amount = node.amount() * scale;
            if (amount <= 0.0) {
                continue;
            }
            Map<GasSubstance, GasParcel> parts = scaleParts(node.parts(), scale);
            double localTemperature = thermalSource == null ? ambientTemperature : thermalSource.applyAsDouble(node);
            double requestedRate = relaxation == null ? 0.0 : relaxation.applyAsDouble(node);
            double rate = Double.isFinite(requestedRate) ? Math.clamp(requestedRate, 0.0, 1.0) : 0.0;
            double temperature = Double.isFinite(localTemperature) && localTemperature > 0.0
                    ? node.temperature() + (localTemperature - node.temperature()) * rate
                    : node.temperature();
            ElementTable table = ElementTableHolder.get();
            if (table != null) {
                double before = PlasmaEvolution.internalEnergy(node, table);
                double after = PlasmaEvolution.capacity(parts, table) * temperature;
                for (GasParcel parcel : parts.values()) {
                    after += parcel.ionizationEnergy();
                }
                if (Double.isFinite(before) && Double.isFinite(after)) {
                    tickHeatExchange += after - before;
                }
            }
            mergeInto(next, node.x(), node.y(), node.z(), amount, temperature, parts,
                    ambientTemperature);
        }
        for (Node node : nodes.values()) {
            diffuse(node, next, ambientTemperature, conductance);
        }
        nodes.clear();
        nodes.putAll(next);
        advect(ambientTemperature, conductance);
        entrain(ambientTemperature, conductance);
        if (volume != null) {
            for (Node node : nodes.values()) {
                volumes.computeIfAbsent(key(node.x(), node.y(), node.z()), ignored ->
                        Math.max(minFreeVolume, Math.min(1.0, volume.at(node.x(), node.y(), node.z()))));
            }
        }
    }

    public double tickHeatExchange() {
        return tickHeatExchange;
    }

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
                Map<GasSubstance, GasParcel> parts = scaleParts(source.parts(),
                        moved / source.amount());
                move(next, source, tx, node.y(), tz, parts, ambient);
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
            double pressure = pressureOf(node);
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
                        : pressureOf(neighbor);
                double gradient = pressure > ambientPressure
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
                Map<GasSubstance, GasParcel> parts = scaleParts(source.parts(),
                        moved / source.amount());
                move(next, source, tx, ty, tz, parts, ambient);
            }
        }
        nodes.clear();
        nodes.putAll(next);
        velocities.keySet().retainAll(nodes.keySet());
    }

    private void move(Map<Long, Node> next, Node source, int x, int y, int z,
                      Map<GasSubstance, GasParcel> requested, double ambient) {
        Node target = next.get(key(x, y, z));
        if (unavailable.blocked(x, y, z) || paused.containsKey(key(x, y, z))
                || target == source || (target == null && next.size() >= budget)
                || !Double.isFinite(source.temperature())) {
            return;
        }
        Map<GasSubstance, GasParcel> accepted = new LinkedHashMap<>();
        double amount = 0.0;
        for (var entry : requested.entrySet()) {
            var species = entry.getKey();
            GasParcel available = source.parts().get(species);
            if (available == null) {
                continue;
            }
            double n = Math.min(available.moles(), entry.getValue().moles());
            GasParcel previous = target == null ? null : target.parts().get(species);
            double existing = previous == null ? 0.0 : previous.moles();
            if (!(n > 0.0) || !Double.isFinite(existing + n)
                    || Math.abs(existing + n - existing - n) > n * 1e-9
                    || Math.abs(available.moles() - (available.moles() - n) - n) > n * 1e-9) {
                continue;
            }
            accepted.put(species, available.scale(n / available.moles()));
            amount += n;
        }
        if (!(amount > 0.0) || !Double.isFinite(amount + (target == null ? 0.0 : target.amount()))) {
            return;
        }
        mergeInto(next, x, y, z, amount, source.temperature(), accepted, ambient);
        subtract(next, source, accepted);
    }

    private boolean isolated(Node node) {
        for (int[] direction : DIRECTIONS) {
            if (nodes.containsKey(key(node.x() + direction[0], node.y() + direction[1], node.z() + direction[2]))) {
                return false;
            }
        }
        return true;
    }

    private void diffuse(Node node, Map<Long, Node> next, double ambient, Conductance conductance) {
        if (!(node.temperature() > 0.0) || !Double.isFinite(node.temperature())) {
            return;
        }
        boolean isolatedTrace = node.amount() < MIN_TRANSFER && isolated(node);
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
            double sourcePressure = pressureOf(node);
            double targetPressure = target == null ? 0.0
                    : pressureOf(target);
            double pressureFlow = sourcePressure > ambientPressure
                    && targetPressure < sourcePressure
                    ? (sourcePressure - targetPressure) * PRESSURE_FLOW * 0.5 : 0.0;
            double bulk = Math.max(0.0, pressureFlow) * conductanceValue;
            double thermal = Math.pow(Math.max(0.4, Math.min(2.0, ambient / 300.0)), 1.5);
            double mobility = Math.max(0.35, Math.min(2.2,
                    1.0 / Math.sqrt(Math.max(0.15, node.density()) / 0.5)));
            double sourceVolume = volumeAt(node.x(), node.y(), node.z());
            double targetVolume = volumeAt(tx, ty, tz);

            Map<GasSubstance, GasParcel> moved = new LinkedHashMap<>();
            double movedAmount = 0.0;
            for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                GasSubstance substance = entry.getKey();
                GasParcel parcel = entry.getValue();
                GasParcel targetParcel = target == null ? null : target.parts().get(substance);
                double equivalentMoles = targetParcel == null ? 0.0
                        : targetParcel.moles() * target.temperature() / node.temperature()
                        * sourceVolume / targetVolume;
                double partMove = Math.max(0.0, parcel.moles() - equivalentMoles) * diffusion * 0.5
                        * conductanceValue * mobility * thermal;
                partMove += parcel.moles() * turbulence * conductanceValue;
                if (bulk > 0.0 && node.amount() > 0.0) {
                    partMove += parcel.moles() / node.amount() * bulk;
                }
                if (partMove > 0.0) {
                    GasParcel share = parcel.scale(partMove / parcel.moles());
                    mergeParcel(moved, substance, share);
                    movedAmount += partMove;
                }
            }
            if (!(movedAmount > 0.0) || (target == null && movedAmount < MIN_TRANSFER && !isolatedTrace)) {
                continue;
            }
            double limit = node.amount() - Math.min(MIN_AMOUNT, node.amount() / DIRECTIONS.length);
            if (movedAmount > limit) {
                double scale = limit / movedAmount;
                Map<GasSubstance, GasParcel> capped = new LinkedHashMap<>();
                double total = 0.0;
                for (Map.Entry<GasSubstance, GasParcel> entry : moved.entrySet()) {
                    GasParcel parcel = entry.getValue().scale(scale);
                    if (parcel.moles() > 0.0) {
                        capped.put(entry.getKey(), parcel);
                        total += parcel.moles();
                    }
                }
                moved = capped;
                movedAmount = total;
            }
            if (!(movedAmount > 0.0) || (target == null && movedAmount < MIN_TRANSFER && !isolatedTrace)) {
                continue;
            }
            Node source = next.get(key(node.x(), node.y(), node.z()));
            if (source != null) {
                move(next, source, tx, ty, tz, moved, ambient);
            }
        }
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
        return total;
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
            total += partMoles(node, color);
        }
        return total;
    }

    public double totalPart(int color) {
        double total = 0.0;
        for (Node node : nodes.values()) {
            total += partMoles(node, color);
        }
        return total;
    }

    public double totalMoles() {
        double total = 0.0;
        for (Node node : nodes.values()) {
            total += node.amount();
        }
        return total;
    }

    public double partialPressureAt(int x, int y, int z, GasSubstance substance) {
        Node node = nodes.get(key(x, y, z));
        if (node == null) {
            return 0.0;
        }
        GasParcel parcel = node.parts().get(substance);
        return parcel == null ? 0.0
                : partialPressure(parcel, node.temperature(),
                volumeAt(node.x(), node.y(), node.z()));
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
        return node == null ? 0.0 : pressureOf(node);
    }

    public double pressureOf(Node node) {
        return idealPressure(node.amount(), node.temperature(), volumeAt(node.x(), node.y(), node.z()));
    }

    public Map<String, Double> speciesAt(double x, double y, double z, double radius) {
        double radiusSq = radius * radius;
        Map<String, Double> totals = new TreeMap<>();
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                totals.merge(entry.getKey().formula(), entry.getValue().moles(), Double::sum);
            }
        }
        return totals;
    }

    public Map<GasSubstance, Double> pressuresBySpecies(double x, double y, double z, double radius) {
        return pressuresBySpecies(x, y, z, radius, false);
    }

    public Map<GasSubstance, Double> neutralPressuresBySpecies(double x, double y, double z, double radius) {
        return pressuresBySpecies(x, y, z, radius, true);
    }

    private Map<GasSubstance, Double> pressuresBySpecies(double x, double y, double z, double radius,
                                                         boolean neutralOnly) {
        Map<GasSubstance, Double> result = new LinkedHashMap<>();
        double radiusSq = radius * radius;
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                for (var entry : node.parts().entrySet()) {
                    double moles = entry.getValue().moles()
                            - (neutralOnly ? entry.getValue().ionizedMoles() : 0.0);
                    result.merge(entry.getKey(), idealPressure(Math.max(0.0, moles), node.temperature(),
                            volumeAt(node.x(), node.y(), node.z())), Double::sum);
                }
            }
        }
        return result;
    }

    public double partialPressure(double x, double y, double z, double radius, String formula) {
        return partialPressure(x, y, z, radius, formula, false);
    }

    public double neutralPartialPressure(double x, double y, double z, double radius, String formula) {
        return partialPressure(x, y, z, radius, formula, true);
    }

    private double partialPressure(double x, double y, double z, double radius, String formula,
                                   boolean neutralOnly) {
        double radiusSq = radius * radius;
        double total = 0.0;
        for (Node node : nodes.values()) {
            double dx = x - (node.x() + 0.5);
            double dy = y - (node.y() + 0.5);
            double dz = z - (node.z() + 0.5);
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                if (!entry.getKey().formula().equals(formula)) {
                    continue;
                }
                double moles = entry.getValue().moles()
                        - (neutralOnly ? entry.getValue().ionizedMoles() : 0.0);
                total += idealPressure(Math.max(0.0, moles), node.temperature(),
                        volumeAt(node.x(), node.y(), node.z()));
            }
        }
        return total;
    }

    public double freeVolumeAt(int x, int y, int z) {
        return volumeAt(x, y, z);
    }

    private double volumeAt(int x, int y, int z) {
        return Math.max(minFreeVolume, volumes.getOrDefault(key(x, y, z), 1.0));
    }

    public void relocate(int x, int y, int z, int tx, int ty, int tz) {
        if (unavailable.blocked(tx, ty, tz) || paused.containsKey(key(tx, ty, tz))) {
            return;
        }
        Long sourceKey = key(x, y, z);
        Node node = nodes.remove(sourceKey);
        if (node == null) {
            return;
        }
        velocities.remove(sourceKey);
        mergeInto(nodes, tx, ty, tz, node.amount(), node.temperature(), node.parts(),
                node.temperature());
    }

    public double effectiveDensity(Node node) {
        double concentration = Math.min(1.0, node.amount() / DENSE_REFERENCE);
        return atmosphereDensity + (node.density() - atmosphereDensity) * concentration;
    }

    public List<Body> bodies() {
        return mergeBodies(components(null, BODY_THRESHOLD));
    }

    public List<Body> transportBodies(Conductance conductance) {
        return components(Objects.requireNonNull(conductance), 0.0);
    }

    private List<Body> components(Conductance conductance, double threshold) {
        List<Body> bodies = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        for (Node node : nodes.values()) {
            if (node.amount() < threshold) {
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
                    if (neighbor == null || neighbor.amount() < threshold
                            || conductance != null && !(conductance.between(current.x(), current.y(), current.z(), x, y, z) > 0)) {
                        continue;
                    }
                    if (visited.add(key(x, y, z))) {
                        queue.add(neighbor);
                    }
                }
            }
            bodies.add(body(members));
        }
        return List.copyOf(bodies);
    }

    public double ventBody(Body body, double fraction) {
        if (body == null || fraction <= 0.0) {
            return 0.0;
        }
        double energy = 0.0;
        for (Node node : body.nodes()) {
            Long key = key(node.x(), node.y(), node.z());
            Node current = nodes.get(key);
            if (current == null) {
                continue;
            }
            double scale = 1.0 - Math.min(0.5, fraction);
            double internal = PlasmaEvolution.internalEnergy(current, ElementTableHolder.get());
            if (!Double.isFinite(internal)) {
                continue;
            }
            energy += internal * (1.0 - scale);
            scaleNode(nodes, current, scale);
        }
        return energy;
    }

    public double ventBoundary(Body body, double rate, Conductance conductance) {
        if (body == null || rate <= 0.0) {
            return 0.0;
        }
        double energy = 0.0;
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
            double scale = 1.0 - fraction;
            double internal = PlasmaEvolution.internalEnergy(current, ElementTableHolder.get());
            if (!Double.isFinite(internal)) {
                continue;
            }
            if (current.amount() * scale <= MIN_AMOUNT
                    || current.amount() * scale <= criticalAmount * 0.02) {
                energy += internal;
                nodes.remove(key);
                velocities.remove(key);
            } else {
                energy += internal * (1.0 - scale);
                scaleNode(nodes, current, scale);
            }
        }
        return energy;
    }

    public interface Collider {
        boolean blocked(int x, int y, int z);
    }

    public interface Conductance {
        double between(int fromX, int fromY, int fromZ, int toX, int toY, int toZ);
    }

    public interface Volume {
        double at(int x, int y, int z);
    }

    public record Node(int x, int y, int z, double amount, double temperature, int color,
                       double density, Map<GasSubstance, GasParcel> parts) {
        public Node(int x, int y, int z, double amount, double temperature, int color,
                    double density) {
            this(x, y, z, amount, temperature, color, density,
                    GasSubstance.single(GasSubstance.synthetic(color, density), amount));
        }
    }

    public record Body(List<Node> nodes, double amount, int volume, double centerX, double centerY,
                       double centerZ, double minX, double minY, double minZ, double maxX, double maxY,
                       double maxZ, double temperature, int color, double density) {
    }
}

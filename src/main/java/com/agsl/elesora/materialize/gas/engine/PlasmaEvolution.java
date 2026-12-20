package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementMass;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.thermo.ThermoRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashMap;

public final class PlasmaEvolution {
    private static final int MAX_CACHED_SPECIES = 4096;
    private static final Map<SpeciesIdentity, Double> CAPACITIES = new HashMap<>();
    private static ElementTable cachedTable;
    private static HeatRules cachedRules;
    private static long cachedMassRevision = -1;
    public record Result(GasGrid.Node node, double externalHeat) {
    }

    private record Change(GasSubstance substance, GasParcel parcel, double ionize, double recombine,
                          double released) {
    }

    private PlasmaEvolution() {
    }

    public static double capacity(GasGrid.Node node, ElementTable table) {
        if (node == null || table == null) {
            return 0.0;
        }
        return capacity(node.parts(), table);
    }

    public static double capacity(Map<GasSubstance, GasParcel> parts, ElementTable table) {
        if (parts == null || table == null) {
            return 0.0;
        }
        double capacity = 0.0;
        for (var entry : parts.entrySet()) {
            var substance = entry.getKey();
            double specific = specific(table, substance);
            capacity += entry.getValue().moles() * specific;
        }
        return capacity;
    }

    private static synchronized double specific(ElementTable table, GasSubstance substance) {
        HeatRules rules = HeatRules.Holder.get();
        long revision = ElementMass.revision();
        if (cachedTable != table || cachedRules != rules || cachedMassRevision != revision) {
            CAPACITIES.clear();
            cachedTable = table;
            cachedRules = rules;
            cachedMassRevision = revision;
        }
        if (substance.synthetic()) {
            return substance.density() * rules.phaseSpecific().getOrDefault("gas", 1.0);
        }
        Double cached = CAPACITIES.get(substance.identity());
        if (cached != null) {
            return cached;
        }
        double value;
        try {
            value = HeatCapacity.of(table, substance.counts(), "gas");
        } catch (RuntimeException error) {
            return Double.NaN;
        }
        if (!Double.isFinite(value) || value <= 0.0) {
            return Double.NaN;
        }
        if (CAPACITIES.size() >= MAX_CACHED_SPECIES) {
            CAPACITIES.clear();
        }
        CAPACITIES.put(substance.identity(), value);
        return value;
    }

    public static double internalEnergy(GasGrid.Node node, ElementTable table) {
        return capacity(node, table) * node.temperature() + ionizationEnergy(node);
    }

    public static double ionizationEnergy(GasGrid.Node node) {
        double energy = 0.0;
        for (GasParcel parcel : node.parts().values()) {
            energy += parcel.ionizationEnergy();
        }
        return energy;
    }

    public static Result advance(GasGrid.Node node, ElementTable table, ThermoRules thermo,
                                 GasRules.Plasma rules, double sourceTemperature, double sourceRate) {
        if (node == null || table == null || thermo == null || rules == null
                || !Double.isFinite(node.temperature()) || node.temperature() <= 0.0) {
            return new Result(node, 0.0);
        }
        try {
            double capacity = capacity(node, table);
            if (!(capacity > 0.0) || !Double.isFinite(capacity)) {
                return new Result(node, 0.0);
            }
            double rate = Double.isFinite(sourceRate) ? Math.max(0.0, Math.min(1.0, sourceRate)) : 0.0;
            double heating = Double.isFinite(sourceTemperature)
                    ? Math.max(0.0, sourceTemperature - node.temperature()) * rate : 0.0;
            double temperature = node.temperature() + heating;
            double externalHeat = heating * capacity;
            var ordered = new ArrayList<>(node.parts().entrySet());
            ordered.sort(Comparator.comparing(entry -> entry.getKey().identity().key()));
            var changes = new ArrayList<Change>(ordered.size());
            double requestedEnergy = 0.0;
            double releasedEnergy = 0.0;
            for (var entry : ordered) {
                GasSubstance substance = entry.getKey();
                GasParcel parcel = entry.getValue();
                double target = 0.0;
                if (!substance.synthetic()) {
                    double energy = CompoundMetrics.of(table, substance.counts()).energy();
                    double threshold = thermo.weight("plasma_base") + energy * thermo.weight("plasma_energy");
                    target = Math.max(0.0, Math.min(1.0, (temperature - threshold) / rules.transitionWidth()));
                }
                double desired = parcel.moles() * target - parcel.ionizedMoles();
                double ionize = Math.max(0.0, desired) * rules.ionizationRate();
                double recombine = Math.max(0.0, -desired) * rules.recombinationRate();
                double released = parcel.ionizedMoles() > 0.0
                        ? parcel.ionizationEnergy() * (recombine / parcel.ionizedMoles()) : 0.0;
                requestedEnergy += ionize * rules.energyPerMole();
                releasedEnergy += released;
                changes.add(new Change(substance, parcel, ionize, recombine, released));
            }
            double available = Math.max(0.0, (temperature - HeatRules.Holder.get().min()) * capacity)
                    + releasedEnergy;
            double scale = requestedEnergy > available && requestedEnergy > 0.0 ? available / requestedEnergy : 1.0;
            Map<GasSubstance, GasParcel> parts = new LinkedHashMap<>();
            for (Change change : changes) {
                GasParcel parcel = change.parcel();
                double added = change.ionize() * scale;
                parts.put(change.substance(), new GasParcel(parcel.moles(), parcel.volume(),
                        Math.max(0.0, Math.min(parcel.moles(), parcel.ionizedMoles() + added - change.recombine())),
                        Math.max(0.0, parcel.ionizationEnergy() + added * rules.energyPerMole() - change.released())));
            }
            double finalTemperature = temperature + (releasedEnergy - requestedEnergy * scale) / capacity;
            if (!Double.isFinite(finalTemperature) || finalTemperature <= 0.0) {
                return new Result(node, 0.0);
            }
            return new Result(new GasGrid.Node(node.x(), node.y(), node.z(), node.amount(), finalTemperature,
                    node.color(), node.density(), Map.copyOf(parts)), externalHeat);
        } catch (ArithmeticException | IllegalArgumentException error) {
            return new Result(node, 0.0);
        }
    }
}

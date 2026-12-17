package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LiquidReaction {
    private LiquidReaction() {
    }

    public static ContentCell react(ServerLevel level, BlockPos pos, ContentCell cell,
                                   ElementTable table) {
        if (table == null || cell.empty()) {
            return cell;
        }
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        if (layers.size() <= 1) {
            return reactPair(level, pos, cell, table, cell.moles().keySet());
        }
        for (int index = 0; index + 1 < layers.size(); index++) {
            List<CompositionData> adjacent = new ArrayList<>();
            adjacent.addAll(layers.get(index).species());
            adjacent.addAll(layers.get(index + 1).species());
            ContentCell reacted = reactPair(level, pos, cell, table, adjacent);
            if (reacted != cell) {
                return reacted;
            }
        }
        return cell;
    }

    public static boolean matches(ElementTable table, ContentCell first, ContentCell second) {
        for (FluidRules.ReactionAnchor anchor : FluidRules.get().reactions()) {
            CompositionData left = speciesOf(anchor.a());
            CompositionData right = speciesOf(anchor.b());
            if (left == null || right == null) {
                continue;
            }
            if ((find(first, left, first.moles().keySet()) != null
                    && find(second, right, second.moles().keySet()) != null)
                    || (find(first, right, first.moles().keySet()) != null
                    && find(second, left, second.moles().keySet()) != null)) {
                return true;
            }
        }
        return false;
    }

    public static ContentCell reactWithReservoir(ServerLevel level, BlockPos pos, ContentCell cell,
                                                 ElementTable table) {
        if (table == null || cell.empty()) {
            return cell;
        }
        for (Direction direction : Direction.values()) {
            ReservoirRules.Entry entry = Reservoir.entryAt(level, pos.relative(direction));
            if (entry == null) {
                continue;
            }
            CompositionData boundary = speciesOf(entry.composition().toString());
            if (boundary == null) {
                continue;
            }
            ContentCell reacted = reactWithBoundary(level, pos, cell, table, boundary);
            if (reacted != cell) {
                return reacted;
            }
        }
        return cell;
    }

    private static ContentCell reactWithBoundary(ServerLevel level, BlockPos pos, ContentCell cell,
                                                 ElementTable table, CompositionData boundary) {
        for (FluidRules.ReactionAnchor anchor : FluidRules.get().reactions()) {
            CompositionData left = speciesOf(anchor.a());
            CompositionData right = speciesOf(anchor.b());
            if (left == null || right == null) {
                continue;
            }
            boolean boundaryIsLeft = same(boundary, left);
            boolean boundaryIsRight = same(boundary, right);
            if (boundaryIsLeft == boundaryIsRight) {
                continue;
            }
            boolean vaporizesCell = boundaryIsLeft
                    ? "b".equalsIgnoreCase(anchor.vapor())
                    : "a".equalsIgnoreCase(anchor.vapor());
            if (!vaporizesCell) {
                continue;
            }
            CompositionData cellSpecies = boundaryIsLeft ? right : left;
            Map.Entry<CompositionData, Double> found =
                    find(cell, cellSpecies, cell.moles().keySet());
            if (found == null) {
                continue;
            }
            double moles = found.getValue() * fraction(anchor, cell.temperature());
            if (moles <= 1.0e-9) {
                continue;
            }
            return vaporize(level, pos, table, cell, found, moles);
        }
        return cell;
    }

    private static ContentCell reactPair(ServerLevel level, BlockPos pos, ContentCell cell,
                                        ElementTable table,
                                        Collection<CompositionData> allowed) {
        for (FluidRules.ReactionAnchor anchor : FluidRules.get().reactions()) {
            CompositionData left = speciesOf(anchor.a());
            CompositionData right = speciesOf(anchor.b());
            if (left == null || right == null) {
                continue;
            }
            Map.Entry<CompositionData, Double> first = find(cell, left, allowed);
            Map.Entry<CompositionData, Double> second = find(cell, right, allowed);
            if (first == null || second == null) {
                continue;
            }
            double fraction = fraction(anchor, cell.temperature());
            if (anchor.retain()) {
                CompositionData product = product(table, left, right);
                double load = cell.moles().getOrDefault(product, 0.0)
                        / Math.max(1.0e-9, first.getValue()
                                + (first.getKey().equals(second.getKey()) ? 0.0 : second.getValue()));
                double equilibrium = ExtractionRules.Holder.get().equilibriumRatio();
                fraction *= equilibrium <= 0.0 ? 1.0 : Math.max(0.0, 1.0 - load / equilibrium);
                Map<CompositionData, Integer> coefficients = new LinkedHashMap<>();
                coefficients.put(first.getKey(), -1);
                coefficients.merge(second.getKey(), -1, Integer::sum);
                coefficients.merge(product, 1, Integer::sum);
                ContentCell reacted = advance(cell, coefficients, fraction);
                if (reacted != cell) {
                    return reacted;
                }
                continue;
            }
            boolean vaporizeFirst = !"b".equalsIgnoreCase(anchor.vapor());
            Map.Entry<CompositionData, Double> vapor = vaporizeFirst ? first : second;
            Map.Entry<CompositionData, Double> contact = vaporizeFirst ? second : first;
            double moles = Math.min(vapor.getValue(), contact.getValue()) * fraction;
            if (moles <= 1.0e-9) {
                continue;
            }
            return vaporize(level, pos, table, cell, vapor, moles);
        }
        return cell;
    }

    public static ContentCell advance(ContentCell cell, Map<CompositionData, Integer> coefficients,
                                      double fraction) {
        Map<CompositionData, Double> moles = cell.moles();
        Map<CompositionData, Double> next = advanceMoles(moles, coefficients, fraction);
        return next == moles ? cell : project(cell, next);
    }

    public static Map<CompositionData, Double> advanceMoles(Map<CompositionData, Double> moles,
                                                            Map<CompositionData, Integer> coefficients,
                                                            double fraction) {
        if (!Double.isFinite(fraction) || fraction <= 0.0) {
            return moles;
        }
        Map<ElementCount, Long> balance = new LinkedHashMap<>();
        double limit = Double.POSITIVE_INFINITY;
        for (var entry : coefficients.entrySet()) {
            CompositionData species = entry.getKey();
            int coefficient = entry.getValue();
            if (species.empty()) {
                return moles;
            }
            if (coefficient < 0) {
                double available = moles.getOrDefault(species, 0.0);
                limit = Math.min(limit, available / -(double) coefficient);
            }
            for (ElementCount atom : species.counts()) {
                ElementCount key = new ElementCount(atom.elementIndex(), atom.variantId(), 1);
                balance.merge(key, (long) atom.count() * coefficient, Math::addExact);
            }
        }
        if (!Double.isFinite(limit) || limit <= 0.0
                || balance.values().stream().anyMatch(amount -> amount != 0L)) {
            return moles;
        }
        double extent = limit * Math.min(1.0, fraction);
        Map<CompositionData, Double> next = new LinkedHashMap<>(moles);
        coefficients.forEach((species, coefficient) -> next.merge(species,
                coefficient * extent, Double::sum));
        return next;
    }

    public static Map<CompositionData, Double> adaptIntegerContents(
            Map<String, Integer> contents, Collection<CompositionData> species) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (CompositionData entry : species) {
            int amount = contents.getOrDefault(entry.formula(), 0);
            if (amount > 0) {
                moles.put(entry, (double) amount);
            }
        }
        return moles;
    }

    public static ContentCell project(ContentCell cell, Map<CompositionData, Double> moles) {
        return new ContentCell(cell.volume(), moles, cell.temperature());
    }

    private static double fraction(FluidRules.ReactionAnchor anchor, double temperature) {
        double rate = FreeEnergy.rate(anchor.activationEnergy(), Math.max(1.0, temperature),
                ThermoHolder.get());
        return Math.clamp(rate * anchor.rateScale(), 0.0, Math.clamp(anchor.maxFraction(), 0.0, 1.0));
    }

    private static boolean same(CompositionData first, CompositionData second) {
        return first != null && second != null && first.counts().equals(second.counts());
    }

    private static CompositionData product(ElementTable table, CompositionData first,
                                           CompositionData second) {
        List<ElementCount> counts = new ArrayList<>(first.counts());
        counts.addAll(second.counts());
        GasSubstance substance = GasSubstance.of(table, counts);
        return new CompositionData(substance.formula(), substance.counts());
    }

    private static ContentCell vaporize(ServerLevel level, BlockPos pos, ElementTable table,
                                        ContentCell cell, Map.Entry<CompositionData, Double> species,
                                        double moles) {
        if (level != null) {
            GasSubstance gas = GasSubstance.of(table, species.getKey().counts());
            FieldManager.state(level).inject(gas, pos.getX() + 0.5, pos.getY() + 1.0,
                    pos.getZ() + 0.5, moles, cell.temperature());
        }
        double volume = cell.volume() * LiquidLayers.volumeShare(table, cell, species.getKey());
        return cell.removeFraction(Map.of(species.getKey(), moles), volume * (moles / species.getValue()));
    }

    private static final Set<String> MISSING_WARNED = new HashSet<>();

    private static CompositionData speciesOf(String item) {
        ResourceLocation id = ResourceLocation.tryParse(item);
        if (id == null) {
            warnMissing(item, item);
            return null;
        }
        List<ElementCount> counts = CompositionStore.get(id);
        if (counts.isEmpty()) {
            warnMissing(id.toString(), item);
            return null;
        }
        return new CompositionData("", counts);
    }

    private static void warnMissing(String key, String item) {
        if (MISSING_WARNED.add(key)) {
            Elesora.LOGGER.warn("liquid reaction anchor has no composition for {}; "
                    + "the anchor will never fire", item);
        }
    }

    static Set<String> missingWarned() {
        return MISSING_WARNED;
    }

    private static Map.Entry<CompositionData, Double> find(ContentCell cell,
                                                           CompositionData species,
                                                           Collection<CompositionData> allowed) {
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!allowed.contains(entry.getKey())) {
                continue;
            }
            if (entry.getKey().counts().equals(species.counts())) {
                return entry;
            }
        }
        return null;
    }
}

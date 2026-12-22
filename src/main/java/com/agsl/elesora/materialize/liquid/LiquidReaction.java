package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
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
        if (FluidRules.get().reactions().isEmpty()) {
            return cell;
        }
        return reactLayers(level, pos, cell, table, LiquidLayers.of(table, cell));
    }

    public static boolean matches(ElementTable table, ContentCell first, ContentCell second) {
        for (FluidRules.ReactionAnchor anchor : FluidRules.get().reactions()) {
            if (anchor.reservoirOnly()) {
                continue;
            }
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
        var layers = LiquidLayers.of(table, cell);
        Map<CompositionData, double[]> boundaries = new LinkedHashMap<>();
        WettedFaces faces = null;
        for (Direction direction : Direction.values()) {
            BlockPos other = pos.relative(direction);
            if (!level.hasChunkAt(other)) {
                continue;
            }
            ReservoirRules.Entry entry = Reservoir.entryAt(level, other);
            if (entry == null) {
                continue;
            }
            ReservoirHeat.State stored = ReservoirHeat.state(level, entry, other);
            if (stored == null || stored.volume() <= 0.0) {
                continue;
            }
            if (faces == null) {
                var state = level.getBlockState(pos);
                faces = new WettedFaces(layers, ContentCapacity.free(state) ? List.of()
                        : state.getShape(level, pos).toAabbs());
            }
            var neighbor = level.getBlockState(other);
            double height = level.getFluidState(other).getAmount() / (double) LiquidVolume.LEVELS;
            ContentCell surface = Reservoir.surface(table, stored, Math.min(height, stored.volume()));
            var otherLayers = LiquidLayers.of(table, surface);
            if (otherLayers.isEmpty()) {
                continue;
            }
            var otherShape = neighbor.getShape(level, other).toAabbs();
            if (direction.getAxis().isHorizontal()) {
                double[][] areas = faces.contactAreas(new WettedFaces(otherLayers, otherShape), direction);
                for (int j = 0; j < otherLayers.size(); j++) {
                    var layer = otherLayers.get(j);
                    var portion = new ContentCell(layer.volume(), layer.amounts(), surface.temperature());
                    for (var part : LiquidLayers.volumeShares(table, portion).entrySet()) {
                        double[] boundary = boundaries.computeIfAbsent(part.getKey(), key -> new double[layers.size()]);
                        for (int i = 0; i < layers.size(); i++) {
                            boundary[i] = Math.min(1.0, boundary[i] + areas[i][j] * part.getValue());
                        }
                    }
                }
            } else {
                if (direction == Direction.DOWN && height < 1.0 - 1.0e-9) {
                    continue;
                }
                int index = direction == Direction.DOWN ? otherLayers.size() - 1 : 0;
                var layer = otherLayers.get(index);
                var portion = new ContentCell(layer.volume(), layer.amounts(), surface.temperature());
                double[] areas = new double[layers.size()];
                faces.add(areas, direction, 1.0, otherShape);
                for (var part : LiquidLayers.volumeShares(table, portion).entrySet()) {
                    double[] boundary = boundaries.computeIfAbsent(part.getKey(), key -> new double[layers.size()]);
                    for (int i = 0; i < layers.size(); i++) {
                        boundary[i] = Math.min(1.0, boundary[i] + areas[i] * part.getValue());
                    }
                }
            }
        }
        return reactLayers(level, pos, cell, table, layers, boundaries);
    }

    private record Portion(int layer, CompositionData species) {
        double available(List<LiquidLayers.Layer> layers) {
            return layers.get(layer).amounts().getOrDefault(species, 0.0);
        }
    }

    private record Contact(Portion a, Portion b, double amount) {
        void reserve(Map<Portion, Double> demand) {
            demand.merge(a, amount, Double::sum);
            demand.merge(b, amount, Double::sum);
        }

        double supported(List<LiquidLayers.Layer> layers, Map<Portion, Double> demand) {
            double share = Math.min(a.available(layers) / demand.get(a), b.available(layers) / demand.get(b));
            return amount * Math.min(1.0, share);
        }
    }

    private static List<Contact> contacts(List<LiquidLayers.Layer> layers, CompositionData a,
                                          CompositionData b, double fraction, boolean retain) {
        List<Contact> pairs = new ArrayList<>();
        Map<Portion, Double> demand = new LinkedHashMap<>();
        for (int i = 0; i < layers.size(); i++) {
            Portion left = new Portion(i, a);
            if (left.available(layers) <= 0.0) {
                continue;
            }
            for (int j = Math.max(0, i - 1); j <= Math.min(i + 1, layers.size() - 1); j++) {
                if (a.equals(b) && i != j) {
                    continue;
                }
                Portion right = new Portion(j, b);
                double limit = Math.min(left.available(layers), right.available(layers));
                if (limit > 0.0) {
                    Contact pair = new Contact(left, right, limit);
                    pairs.add(pair);
                    pair.reserve(demand);
                }
            }
        }
        return pairs.stream().map(pair -> new Contact(pair.a(), pair.b(),
                pair.supported(layers, demand) * fraction * (!retain && a.equals(b) ? 2.0 : 1.0))).toList();
    }

    static ContentCell reactLayers(ServerLevel level, BlockPos pos, ContentCell cell,
                                   ElementTable table, List<LiquidLayers.Layer> layers) {
        return reactLayers(level, pos, cell, table, layers, Map.of());
    }

    static ContentCell reactLayers(ServerLevel level, BlockPos pos, ContentCell cell,
                                   ElementTable table, List<LiquidLayers.Layer> layers,
                                   Map<CompositionData, double[]> boundaries) {
        record LocalReaction(List<Contact> contacts, Map<CompositionData, Integer> coefficients, double limit) {}
        List<LocalReaction> reactions = new ArrayList<>();
        Map<Portion, Double> demand = new LinkedHashMap<>();
        Map<Portion, Double> vaporDemand = new LinkedHashMap<>();
        Collection<CompositionData> allowed = cell.moles().keySet();
        List<FluidRules.ReactionAnchor> anchors = new ArrayList<>(FluidRules.get().reactions());
        anchors.sort(Comparator.comparing(FluidRules.ReactionAnchor::a)
                .thenComparing(FluidRules.ReactionAnchor::b)
                .thenComparing(FluidRules.ReactionAnchor::vapor)
                .thenComparingDouble(FluidRules.ReactionAnchor::activationEnergy)
                .thenComparingDouble(FluidRules.ReactionAnchor::rateScale)
                .thenComparingDouble(FluidRules.ReactionAnchor::maxFraction));
        for (FluidRules.ReactionAnchor anchor : anchors) {
            CompositionData left = speciesOf(anchor.a());
            CompositionData right = speciesOf(anchor.b());
            if (left == null || right == null) {
                continue;
            }
            double fraction = fraction(anchor, cell.temperature());
            if (!Double.isFinite(fraction) || fraction <= 0.0) {
                continue;
            }
            boolean vaporB = "b".equalsIgnoreCase(anchor.vapor());
            if (!anchor.retain()) {
                Map<Portion, Double> requested = new LinkedHashMap<>();
                if (!anchor.reservoirOnly()) {
                    for (Contact pair : contacts(layers, left, right, fraction, false)) {
                        requested.merge(vaporB ? pair.b() : pair.a(), pair.amount(), Double::sum);
                    }
                }
                double[] area = boundaries.get(vaporB ? left : right);
                if (area != null && !left.equals(right)) {
                    for (int i = 0; i < layers.size(); i++) {
                        Portion portion = new Portion(i, vaporB ? right : left);
                        double amount = portion.available(layers) * fraction * area[i];
                        if (amount > 0.0) {
                            requested.merge(portion, amount, Math::max);
                        }
                    }
                }
                requested.forEach((source, amount) -> {
                    vaporDemand.merge(source, amount, Double::sum);
                    demand.merge(source, amount, Double::sum);
                });
                continue;
            }
            if (anchor.reservoirOnly()) {
                continue;
            }
            Map.Entry<CompositionData, Double> first = find(cell, left, allowed);
            Map.Entry<CompositionData, Double> second = find(cell, right, allowed);
            if (first == null || second == null) {
                continue;
            }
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
            if (fraction > 0.0 && Double.isFinite(fraction)) {
                List<Contact> pairs = contacts(layers, left, right, fraction, true);
                pairs.forEach(pair -> pair.reserve(demand));
                double limit = left.equals(right) ? first.getValue() / 2.0
                        : Math.min(first.getValue(), second.getValue());
                reactions.add(new LocalReaction(pairs, coefficients, limit));
            }
        }
        List<Channel> retained = new ArrayList<>();
        for (LocalReaction reaction : reactions) {
            double extent = reaction.contacts().stream().mapToDouble(pair -> pair.supported(layers, demand)).sum();
            if (extent > 0.0) {
                retained.add(new Channel(reaction.coefficients(), extent / reaction.limit()));
            }
        }
        Map<CompositionData, Double> next = advanceBatch(cell.moles(), retained, Map.of());
        ContentCell result = next == cell.moles() ? cell : project(cell, next);
        if (vaporDemand.isEmpty()) {
            return result;
        }
        Map<CompositionData, Double> outgoing = new LinkedHashMap<>();
        vaporDemand.forEach((source, amount) -> {
            double scale = Math.min(1.0, source.available(layers) / demand.get(source));
            outgoing.merge(source.species(), amount * scale, Double::sum);
        });
        return release(level, pos, table, cell, result, outgoing);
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
        return advanceBatch(moles, List.of(new Channel(coefficients, fraction)), Map.of());
    }

    public record Channel(Map<CompositionData, Integer> coefficients, double fraction) {
        public Channel {
            coefficients = Map.copyOf(coefficients);
        }

        private String orderKey() {
            return coefficients.entrySet().stream()
                    .map(entry -> entry.getKey().canonicalKey() + "=" + entry.getValue() + ";")
                    .sorted().reduce("", String::concat);
        }
    }

    private record Request(Channel channel, double extent) {
    }

    private static double requestedExtent(Map<CompositionData, Double> moles, Channel channel,
                                          Map<CompositionData, Double> freeProductMoles) {
        if (!Double.isFinite(channel.fraction()) || channel.fraction() <= 0.0) {
            return 0.0;
        }
        Map<ElementVariantKey, Long> balance = new LinkedHashMap<>();
        double limit = Double.POSITIVE_INFINITY;
        double capacity = Double.POSITIVE_INFINITY;
        for (var entry : channel.coefficients().entrySet()) {
            CompositionData species = entry.getKey();
            int coefficient = entry.getValue();
            if (species.empty()) {
                return 0.0;
            }
            if (coefficient < 0) {
                limit = Math.min(limit, moles.getOrDefault(species, 0.0) / -(double) coefficient);
            } else if (coefficient > 0 && freeProductMoles.containsKey(species)) {
                capacity = Math.min(capacity, freeProductMoles.get(species) / coefficient);
            }
            for (ElementCount atom : species.counts()) {
                balance.merge(ElementVariantKey.of(atom), (long) atom.count() * coefficient, Math::addExact);
            }
        }
        if (!Double.isFinite(limit) || limit <= 0.0 || balance.values().stream().anyMatch(n -> n != 0L)) {
            return 0.0;
        }
        return Math.min(capacity, limit * Math.min(1.0, channel.fraction()));
    }

    public static Map<CompositionData, Double> advanceBatch(Map<CompositionData, Double> moles,
                                                            Collection<Channel> channels,
                                                            Map<CompositionData, Double> freeProductMoles) {
        if (channels.isEmpty() || moles.values().stream().anyMatch(n -> !Double.isFinite(n) || n < 0.0)
                || freeProductMoles.values().stream().anyMatch(n -> !Double.isFinite(n) || n < 0.0)) {
            return moles;
        }
        List<Channel> ordered = new ArrayList<>(channels);
        ordered.sort(Comparator.comparing(Channel::orderKey).thenComparingDouble(Channel::fraction));
        List<Request> requests = new ArrayList<>();
        Map<CompositionData, Double> demand = new LinkedHashMap<>();
        Map<CompositionData, Double> output = new LinkedHashMap<>();
        for (Channel channel : ordered) {
            double extent;
            try {
                extent = requestedExtent(moles, channel, freeProductMoles);
            } catch (ArithmeticException overflow) {
                return moles;
            }
            if (extent <= 0.0) {
                continue;
            }
            requests.add(new Request(channel, extent));
            for (var entry : channel.coefficients().entrySet()) {
                double amount = entry.getValue() * extent;
                if (!Double.isFinite(amount)) {
                    return moles;
                }
                (amount < 0.0 ? demand : output).merge(entry.getKey(), Math.abs(amount), Double::sum);
            }
        }
        if (requests.isEmpty()) {
            return moles;
        }
        Map<CompositionData, Double> changes = new LinkedHashMap<>();
        for (Request request : requests) {
            double scale = 1.0;
            for (var entry : request.channel().coefficients().entrySet()) {
                CompositionData species = entry.getKey();
                if (entry.getValue() < 0) {
                    scale = Math.min(scale, moles.get(species) / demand.get(species));
                } else if (entry.getValue() > 0 && freeProductMoles.containsKey(species)) {
                    scale = Math.min(scale, freeProductMoles.get(species) / output.get(species));
                }
            }
            if (!Double.isFinite(scale) || scale <= 0.0) {
                return moles;
            }
            double actual = request.extent() * scale;
            request.channel().coefficients().forEach((species, coefficient) ->
                    changes.merge(species, coefficient * actual, Double::sum));
        }
        Map<CompositionData, Double> next = new LinkedHashMap<>(moles);
        for (var entry : changes.entrySet()) {
            double previous = moles.getOrDefault(entry.getKey(), 0.0);
            double amount = previous + entry.getValue();
            if (!Double.isFinite(amount) || amount < -8.0 * Math.ulp(previous)) {
                return moles;
            }
            next.put(entry.getKey(), Math.max(0.0, amount));
        }
        return next;
    }

    public static Map<CompositionData, Double> adaptIntegerContents(
            Map<String, Integer> contents, Collection<CompositionData> species) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        Map<String, CompositionData> unique = new LinkedHashMap<>();
        for (CompositionData entry : species) {
            int amount = contents.getOrDefault(entry.formula(), 0);
            if (amount > 0) {
                CompositionData previous = unique.putIfAbsent(entry.formula(), entry);
                if (previous != null && !previous.equals(entry)) {
                    throw new IllegalArgumentException("Ambiguous species formula " + entry.formula());
                }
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

    private static CompositionData product(ElementTable table, CompositionData first,
                                           CompositionData second) {
        List<ElementCount> counts = new ArrayList<>(first.counts());
        counts.addAll(second.counts());
        GasSubstance substance = GasSubstance.of(table, counts);
        return new CompositionData(substance.formula(), substance.counts());
    }

    private static ContentCell release(ServerLevel level, BlockPos pos, ElementTable table,
                                       ContentCell before, ContentCell result,
                                       Map<CompositionData, Double> requested) {
        Map<CompositionData, Double> shares = LiquidLayers.volumeShares(table, before);
        Map<CompositionData, Double> taken = new LinkedHashMap<>();
        double volume = 0.0;
        for (var entry : requested.entrySet()) {
            CompositionData key = entry.getKey();
            double available = before.moles().getOrDefault(key, 0.0);
            double amount = Math.min(entry.getValue(), Math.min(available, result.moles().getOrDefault(key, 0.0)));
            if (amount > 0.0 && Double.isFinite(amount)) {
                taken.put(key, amount);
                volume += before.volume() * shares.get(key) * (amount / available);
            }
        }
        if (taken.isEmpty()) {
            return result;
        }
        ContentCell remaining = result.removeFraction(taken, volume);
        if (!LiquidPhaseChange.debited(result, remaining, taken)) {
            return result;
        }
        if (level != null && !LiquidPhaseChange.deposit(level, pos, table, taken, before.temperature())) {
            return result;
        }
        return remaining;
    }

    private static final Set<String> MISSING_WARNED = new HashSet<>();

    private static CompositionData speciesOf(String item) {
        ResourceLocation id = ResourceLocation.tryParse(item);
        if (id == null) {
            warnMissing(item, item);
            return null;
        }
        for (ReservoirRules.Entry rule : ReservoirRules.Holder.get().reservoirs()) {
            if (rule.composition().equals(id)) {
                CompositionData contents = ReservoirHeat.compositionOf(rule);
                return contents.empty() ? null : contents;
            }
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
            if (entry.getKey().equals(species)) {
                return entry;
            }
        }
        return null;
    }
}

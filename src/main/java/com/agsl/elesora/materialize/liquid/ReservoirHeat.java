package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ReservoirHeat extends SavedData {
    private static final String NAME = "elesora_reservoir_heat";
    private static final String STATES = "states";

    public enum Selector {
        DOMINANT,
        POLAR,
        NONPOLAR
    }

    public enum PhaseFilter {
        ANY,
        SOLID,
        LIQUID,
        GAS
    }

    public record State(double heat, double volume, double baseVolume,
                        double baseTemperature, double heatCapacity, double recharge,
                        Map<CompositionData, Double> species) {
        public State {
            Map<String, CompositionData> sorted = new TreeMap<>();
            double total = 0.0;
            for (Map.Entry<CompositionData, Double> entry : species.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    sorted.put(entry.getKey().canonicalKey(), entry.getKey());
                    total += entry.getValue();
                }
            }
            Map<CompositionData, Double> ordered = new LinkedHashMap<>();
            for (CompositionData entry : sorted.values()) {
                double fraction = species.get(entry);
                if (total > 0.0) {
                    if (fraction > 0.0) {
                        ordered.put(entry, fraction / total);
                    }
                } else {
                    ordered.put(entry, fraction);
                }
            }
            species = Collections.unmodifiableMap(ordered);
        }

        public static State of(ReservoirRules.Entry entry) {
            return new State(entry.temperature() * entry.heatCapacity(), entry.baseVolume(),
                    entry.baseVolume(), entry.temperature(), entry.heatCapacity(),
                    entry.recharge(),
                    Map.of(compositionOf(entry), 1.0));
        }

        public double effectiveCapacity() {
            if (baseVolume <= 1.0e-9) {
                return 0.0;
            }
            return heatCapacity * volume / baseVolume;
        }

        public double temperature() {
            double capacity = effectiveCapacity();
            return capacity <= 1.0e-9 ? baseTemperature : heat / capacity;
        }

        public CompositionData composition() {
            List<ElementCount> counts = ContentCell.mixture(species);
            if (counts.isEmpty()) {
                return CompositionData.EMPTY;
            }
            String formula = "";
            for (CompositionData data : species.keySet()) {
                if (!data.formula().isEmpty()) {
                    formula = data.formula();
                    break;
                }
            }
            return new CompositionData(formula, counts);
        }

        public State exchangeHeat(double deltaHeat) {
            double capacity = effectiveCapacity();
            if (capacity <= 1.0e-9) {
                return this;
            }
            double next = HeatRules.Holder.get().clamp(temperature() + deltaHeat / capacity);
            return new State(next * capacity, volume, baseVolume, baseTemperature,
                    heatCapacity, recharge, species);
        }

        public CompositionData dominant() {
            CompositionData best = null;
            double bestFraction = -1.0;
            for (Map.Entry<CompositionData, Double> entry : species.entrySet()) {
                double fraction = entry.getValue();
                boolean better = fraction > bestFraction + 1.0e-12
                        || (Math.abs(fraction - bestFraction) <= 1.0e-12 && best != null
                        && entry.getKey().toString().compareTo(best.toString()) < 0);
                if (better) {
                    best = entry.getKey();
                    bestFraction = fraction;
                }
            }
            return best;
        }

        public Extraction extract(double requested) {
            return extract(requested, Selector.DOMINANT);
        }
        public Extraction extract(double requested, Selector selector) {
            return extract(requested, selector, PhaseFilter.ANY);
        }

        public Extraction extract(double requested, Selector selector, PhaseFilter phaseFilter) {
            return extract(requested, selector, phaseFilter,
                    com.agsl.elesora.thermo.ThermoHolder.get().standardPressure());
        }

        public Extraction extract(double requested, Selector selector, PhaseFilter phaseFilter,
                                  double pressure) {
            if (requested <= 0.0 || volume <= 1.0e-9 || species.isEmpty()) {
                return new Extraction(this, 0.0, 0.0, CompositionData.EMPTY);
            }
            CompositionData target = select(selector, phaseFilter, pressure);
            double targetFraction = target == null ? 0.0
                    : species.getOrDefault(target, 0.0);
            double targetVolume = targetFraction * volume;
            double taken = Math.min(requested, targetVolume);
            if (target == null || taken <= 1.0e-9) {
                return new Extraction(this, 0.0, 0.0, CompositionData.EMPTY);
            }
            double newVolume = volume - taken;
            double removedHeat = heat * (taken / volume);
            Map<CompositionData, Double> remaining = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : species.entrySet()) {
                double amount = entry.getValue() * volume
                        - (entry.getKey().equals(target) ? taken : 0.0);
                if (amount > 0.0 && newVolume > 0.0) {
                    remaining.put(entry.getKey(), amount / newVolume);
                }
            }
            return new Extraction(new State(Math.max(0.0, heat - removedHeat), newVolume,
                    baseVolume, baseTemperature, heatCapacity, recharge, remaining),
                    taken, removedHeat, target);
        }

        public State inject(CompositionData speciesData, double addedVolume,
                            double temperature) {
            if (speciesData == null || speciesData.empty() || addedVolume <= 0.0) {
                return this;
            }
            double totalVolume = Math.max(1.0e-9, volume + addedVolume);
            Map<CompositionData, Double> merged = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : species.entrySet()) {
                double amount = entry.getValue() * volume;
                if (amount > 0.0) {
                    merged.merge(entry.getKey(), amount, Double::sum);
                }
            }
            merged.merge(speciesData, addedVolume, Double::sum);
            Map<CompositionData, Double> next = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : merged.entrySet()) {
                next.put(entry.getKey(), entry.getValue() / totalVolume);
            }
            double incomingHeat = temperature * heatCapacity / baseVolume * addedVolume;
            return new State(heat + incomingHeat, totalVolume, baseVolume, baseTemperature,
                    heatCapacity, recharge, next);
        }

        public State recharged() {
            return recharged(dominant());
        }

        State recharged(CompositionData medium) {
            double rate = Math.clamp(recharge, 0.0, 1.0);
            if (rate == 0.0 || baseVolume <= 0.0) {
                return this;
            }
            double available = species.getOrDefault(medium, 0.0) * volume;
            double delta = medium == null ? 0.0 : Math.max(-available, (baseVolume - volume) * rate);
            double nextVolume = volume + delta;
            double capacity = heatCapacity * nextVolume / baseVolume;
            double transported = delta * heatCapacity / baseVolume
                    * (delta >= 0.0 ? baseTemperature : temperature());
            double mixed = heat + transported;
            double nextHeat = mixed + (baseTemperature * capacity - mixed) * rate;
            if (delta == 0.0) {
                return new State(nextHeat, volume, baseVolume, baseTemperature, heatCapacity,
                        recharge, species);
            }
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            species.forEach((key, share) -> amounts.put(key, share * volume));
            amounts.put(medium, available + delta);
            return new State(nextHeat, nextVolume, baseVolume, baseTemperature, heatCapacity,
                    recharge, amounts);
        }

        private CompositionData select(Selector selector, PhaseFilter phaseFilter,
                                       double pressure) {
            ElementTable table = ElementTableHolder.get();
            ReservoirRules.Solubility rules = ReservoirRules.Holder.get().solubility();
            CompositionData solvent = species.size() > 1 ? dominant() : null;
            double target = selector == Selector.POLAR ? rules.polarMedium()
                    : rules.nonpolarMedium();
            double medium = Solubility.mediumPolarity(table, species, target);
            CompositionData best = null;
            double bestScore = -Double.MAX_VALUE;
            for (Map.Entry<CompositionData, Double> entry : species.entrySet()) {
                if (phaseFilter != PhaseFilter.ANY
                        && !phaseFilter.name().equals(phaseOf(table, entry.getKey(),
                        temperature(), pressure))) {
                    continue;
                }
                if (selector != Selector.DOMINANT && entry.getKey().equals(solvent)) {
                    continue;
                }
                double score = entry.getValue();
                if (table != null && selector != Selector.DOMINANT) {
                    score = Solubility.score(table, species, entry.getKey(), temperature(),
                            medium);
                }
                if (score > bestScore || (score == bestScore && best != null
                        && entry.getKey().toString().compareTo(best.toString()) < 0)) {
                    best = entry.getKey();
                    bestScore = score;
                }
            }
            return best;
        }

        private String phaseOf(ElementTable table, CompositionData data, double temperature,
                               double pressure) {
            return ReservoirHeat.phaseOf(table, data, temperature, pressure);
        }
    }

    public record Extraction(State state, double volume, double heat,
                             CompositionData composition) {
    }

    public static String phaseOf(ElementTable table, CompositionData data, double temperature,
                                 double pressure) {
        if (table == null || data == null || data.empty()) {
            return "";
        }
        com.agsl.elesora.substance.compound.Compound compound =
                com.agsl.elesora.substance.compound.CompoundGenerator
                        .create(table, data.counts());
        if (compound == null) {
            return "";
        }
        com.agsl.elesora.thermo.ThermoRules rules =
                com.agsl.elesora.thermo.ThermoHolder.get();
        return com.agsl.elesora.thermo.PhaseResolver.resolve(compound,
                temperature, pressure, rules).name();
    }

    private final Map<String, State> states = new LinkedHashMap<>();
    private final Map<String, Long> representatives = new LinkedHashMap<>();

    public static ReservoirHeat get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ReservoirHeat::new, ReservoirHeat::load), NAME);
    }

    public static State state(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        if (level == null || entry == null || pos == null) {
            return null;
        }
        ReservoirHeat data = get(level);
        String key = ReservoirBody.key(level, pos, entry);
        data.representatives.put(key, pos.asLong());
        return data.states.computeIfAbsent(key, ignored -> State.of(entry));
    }

    public static State state(ServerLevel level, BlockPos pos) {
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        return entry == null ? null : state(level, entry, pos);
    }

    public static void set(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos,
                           State state) {
        if (level == null || entry == null || pos == null || state == null) {
            return;
        }
        ReservoirHeat data = get(level);
        String key = ReservoirBody.key(level, pos, entry);
        data.states.put(key, state);
        data.representatives.put(key, pos.asLong());
        data.setDirty();
    }

    public static void clear(ServerLevel level) {
        if (level == null) {
            return;
        }
        ReservoirHeat data = get(level);
        data.states.clear();
        data.representatives.clear();
        data.setDirty();
    }

    public static Map<String, State> snapshot(ServerLevel level) {
        return level == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(get(level).states));
    }

    public static int prune(ServerLevel level) {
        return level == null ? 0 : get(level).pruneOn(level);
    }

    int pruneOn(ServerLevel level) {
        List<String> vanished = new ArrayList<>();
        double removedHeat = 0.0;
        for (Map.Entry<String, State> entry : states.entrySet()) {
            Long raw = representatives.get(entry.getKey());
            if (raw == null) {
                continue;
            }
            BlockPos pos = BlockPos.of(raw);
            LevelChunk chunk = level.getChunkSource()
                    .getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            String key = entry.getKey();
            int split = key.indexOf('|');
            String fluid = split < 0 ? key : key.substring(0, split);
            if (chunk == null || fluid.isEmpty()
                    || Reservoir.matches(level.getFluidState(pos), fluid)) {
                continue;
            }
            if (key.startsWith(fluid + "|body:")) {
                BlockPos found = findInSection(level, pos, fluid);
                if (found != null) {
                    representatives.put(key, found.asLong());
                    setDirty();
                    continue;
                }
            }
            vanished.add(key);
            removedHeat += entry.getValue().heat();
        }
        if (vanished.isEmpty()) {
            return 0;
        }
        for (String key : vanished) {
            states.remove(key);
            representatives.remove(key);
        }
        setDirty();
        HeatLedger.addEnvironment(level, removedHeat);
        return vanished.size();
    }

    private static BlockPos findInSection(ServerLevel level, BlockPos base, String fluid) {
        int baseX = base.getX() & ~15;
        int baseY = base.getY() & ~15;
        int baseZ = base.getZ() & ~15;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    BlockPos pos = new BlockPos(baseX + x, baseY + y, baseZ + z);
                    if (Reservoir.matches(level.getFluidState(pos), fluid)) {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    public int stateCount() {
        return states.size();
    }

    public int representativeCount() {
        return representatives.size();
    }

    public static void tick(ServerLevel level) {
        if (level == null) {
            return;
        }
        prune(level);
        ReservoirHeat data = get(level);
        boolean changed = false;
        double exchanged = 0.0;
        for (Map.Entry<String, State> entry : data.states.entrySet()) {
            State previous = entry.getValue();
            CompositionData medium = null;
            if (previous.volume() != previous.baseVolume()) {
                for (var rule : ReservoirRules.Holder.get().reservoirs()) {
                    if (entry.getKey().startsWith(rule.fluid() + "|")) {
                        CompositionData bound = compositionOf(rule);
                        if (!bound.empty()) {
                            medium = bound;
                        }
                        break;
                    }
                }
            }
            State next = previous.recharged(medium);
            if (Math.abs(next.heat() - previous.heat()) > 1.0e-9
                    || Math.abs(next.volume() - previous.volume()) > 1.0e-9) {
                exchanged += next.heat() - previous.heat();
                entry.setValue(next);
                changed = true;
            }
        }
        if (changed) {
            data.setDirty();
            HeatLedger.addEnvironment(level, -exchanged);
        }
    }

    public static CompositionData compositionOf(ReservoirRules.Entry entry) {
        List<ElementCount> counts = CompositionStore.get(entry.composition());
        if (counts.isEmpty()) {
            return CompositionData.EMPTY;
        }
        ElementTable table = ElementTableHolder.get();
        String formula = table == null ? "" : GasSubstance.of(table, counts).formula();
        return new CompositionData(formula, counts);
    }

    private static CompoundTag writeComposition(CompositionData data) {
        CompoundTag tag = new CompoundTag();
        if (data == null) {
            return tag;
        }
        tag.putString("formula", data.formula());
        ListTag list = new ListTag();
        for (ElementCount count : data.counts()) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("element", count.elementIndex());
            entry.putInt("variant", count.variantId());
            entry.putInt("count", count.count());
            list.add(entry);
        }
        tag.put("counts", list);
        return tag;
    }

    private static CompositionData readComposition(CompoundTag tag) {
        List<ElementCount> counts = new ArrayList<>();
        ListTag list = tag.getList("counts", Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            counts.add(new ElementCount(entry.getInt("element"), entry.getInt("variant"),
                    entry.getInt("count")));
        }
        return counts.isEmpty() ? CompositionData.EMPTY
                : new CompositionData(tag.getString("formula"), List.copyOf(counts));
    }

    public static ReservoirHeat load(CompoundTag tag, HolderLookup.Provider registries) {
        ReservoirHeat data = new ReservoirHeat();
        ListTag list = tag.getList(STATES, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            String key = entry.getString("fluid");
            if (key.isEmpty()) {
                continue;
            }
            Map<CompositionData, Double> species = new LinkedHashMap<>();
            ListTag speciesList = entry.getList("species", Tag.TAG_COMPOUND);
            for (int s = 0; s < speciesList.size(); s++) {
                CompoundTag part = speciesList.getCompound(s);
                species.put(readComposition(part.getCompound("composition")),
                        part.getDouble("fraction"));
            }
            data.states.put(key, new State(entry.getDouble("heat"),
                    entry.getDouble("volume"), entry.getDouble("base_volume"),
                    entry.getDouble("base_temperature"),
                    entry.getDouble("heat_capacity"), entry.getDouble("recharge"),
                    species));
            if (entry.contains("representative")) {
                data.representatives.put(key, entry.getLong("representative"));
            } else {
                Long backfilled = backfill(key);
                if (backfilled != null) {
                    data.representatives.put(key, backfilled);
                }
            }
        }
        return data;
    }

    static Long backfill(String key) {
        if (key == null) {
            return null;
        }
        int split = key.indexOf('|');
        if (split < 0 || split + 1 >= key.length()) {
            return null;
        }
        String tail = key.substring(split + 1);
        if (tail.startsWith("body:")) {
            String[] parts = tail.substring(5).split(",");
            if (parts.length != 3) {
                return null;
            }
            try {
                int sectionX = Integer.parseInt(parts[0]);
                int sectionY = Integer.parseInt(parts[1]);
                int sectionZ = Integer.parseInt(parts[2]);
                return new BlockPos(sectionX << 4, sectionY << 4, sectionZ << 4).asLong();
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        try {
            return Long.parseLong(tail);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    Long representativeFor(String key) {
        return representatives.get(key);
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<String, State> entry : states.entrySet()) {
            CompoundTag value = new CompoundTag();
            value.putString("fluid", entry.getKey());
            State state = entry.getValue();
            value.putDouble("heat", state.heat());
            value.putDouble("volume", state.volume());
            value.putDouble("base_volume", state.baseVolume());
            value.putDouble("base_temperature", state.baseTemperature());
            value.putDouble("heat_capacity", state.heatCapacity());
            value.putDouble("recharge", state.recharge());
            ListTag species = new ListTag();
            for (Map.Entry<CompositionData, Double> part : state.species().entrySet()) {
                CompoundTag speciesTag = new CompoundTag();
                speciesTag.put("composition", writeComposition(part.getKey()));
                speciesTag.putDouble("fraction", part.getValue());
                species.add(speciesTag);
            }
            value.put("species", species);
            Long representative = representatives.get(entry.getKey());
            if (representative != null) {
                value.putLong("representative", representative);
            }
            list.add(value);
        }
        tag.put(STATES, list);
        return tag;
    }
}

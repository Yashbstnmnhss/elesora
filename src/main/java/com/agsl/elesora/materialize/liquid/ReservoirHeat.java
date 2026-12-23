package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.materialize.LegacyLiquidStorage;
import com.agsl.elesora.materialize.FluidPart;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

public final class ReservoirHeat extends FluidPart {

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
                    sorted.put(entry.getKey().displayOrderKey(), entry.getKey());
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
            if (species.size() == 1) {
                return species.keySet().iterator().next();
            }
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
                    ThermoHolder.get().standardPressure());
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
            double capacity = effectiveCapacity();
            double nextHeat = heat + (baseTemperature * capacity - heat) * rate;
            return new State(nextHeat, volume, baseVolume, baseTemperature, heatCapacity,
                    recharge, species);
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
        Compound compound =
                CompoundGenerator
                        .create(table, data.counts());
        if (compound == null) {
            return "";
        }
        ThermoRules rules =
                ThermoHolder.get();
        return PhaseResolver.resolve(compound,
                temperature, pressure, rules).name();
    }

    private final Map<String, State> states = new LinkedHashMap<>();
    private final Map<String, Long> representatives = new LinkedHashMap<>();
    private final Map<String, CompoundTag> migrationBaselines = new LinkedHashMap<>();
    private final Set<String> stored = new HashSet<>();

    public static ReservoirHeat get(ServerLevel level) {
        return LegacyLiquidStorage.get(level).reservoirs();
    }

    public static State state(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        if (level == null || entry == null || pos == null) {
            return null;
        }
        ReservoirHeat data = get(level);
        String key = data.keyFor(level, entry, pos);
        if (key == null) {
            return null;
        }
        State existing = data.states.get(key);
        if (existing != null) {
            return existing;
        }
        if (data.stored.contains(key)) {
            return null;
        }
        State created = State.of(entry);
        data.states.put(key, created);
        data.representatives.putIfAbsent(key, pos.asLong());
        data.stored.add(key);
        data.setDirty();
        return created;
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
        String key = data.keyFor(level, entry, pos);
        if (key == null) {
            return;
        }
        data.rememberBaseline(key);
        data.states.put(key, state);
        data.representatives.putIfAbsent(key, pos.asLong());
        data.stored.add(key);
        data.setDirty();
    }

    public static void clear(ServerLevel level) {
        if (level == null) {
            return;
        }
        ReservoirHeat data = get(level);
        data.states.clear();
        data.representatives.clear();
        data.migrationBaselines.clear();
        data.stored.clear();
        data.setDirty();
    }

    public static Map<String, State> snapshot(ServerLevel level) {
        return level == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(get(level).states));
    }

    static boolean hasStoredFor(ServerLevel level, ReservoirRules.Entry entry) {
        return get(level).hasStoredFor(entry);
    }

    enum Ownership {
        OWNED,
        UNOWNED,
        UNKNOWN
    }

    static Ownership ownership(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        ReservoirHeat data = get(level);
        if (!data.hasStoredFor(entry)) {
            return Ownership.UNOWNED;
        }
        String key = data.resolveKey(level, entry, pos);
        if (key != null && data.stored.contains(key)) {
            return Ownership.OWNED;
        }
        ReservoirBody.Body body = ReservoirBody.body(level, pos, entry);
        Set<Long> members = new HashSet<>();
        body.members().forEach(member -> members.add(member.asLong()));
        if (!closedLoadedBody(level, entry, body, members)) {
            return Ownership.UNKNOWN;
        }
        String prefix = entry.fluid() + "|";
        for (String candidate : data.stored) {
            if (!candidate.startsWith(prefix)) {
                continue;
            }
            Long representative = data.representatives.get(candidate);
            if (representative == null || candidate.equals(body.key()) || members.contains(representative)) {
                return Ownership.UNKNOWN;
            }
        }
        return Ownership.UNOWNED;
    }

    private boolean hasStoredFor(ReservoirRules.Entry entry) {
        String prefix = entry.fluid() + "|";
        for (String key : stored) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    static boolean hasStoredAt(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        ReservoirHeat data = get(level);
        if (!data.hasStoredFor(entry)) {
            return false;
        }
        String key = data.resolveKey(level, entry, pos);
        return key != null && data.stored.contains(key);
    }

    static String storedKey(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        ReservoirHeat data = get(level);
        String key = data.resolveKey(level, entry, pos);
        return key != null && data.stored.contains(key) ? key : null;
    }

    static boolean hasStoredKey(ServerLevel level, String key) {
        return key != null && !key.isEmpty() && get(level).stored.contains(key);
    }

    static boolean detachable(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        ReservoirHeat data = get(level);
        String key = data.resolveKey(level, entry, pos);
        if (key == null || !data.stored.contains(key)) {
            return false;
        }
        ReservoirBody.Body body = ReservoirBody.body(level, pos, entry);
        Set<Long> members = new HashSet<>();
        body.members().forEach(member -> members.add(member.asLong()));
        if (!members.contains(pos.asLong()) || !closedLoadedBody(level, entry, body, members)) {
            return false;
        }
        members.remove(pos.asLong());
        if (members.isEmpty()) {
            return true;
        }
        long first = members.iterator().next();
        members.remove(first);
        var queue = new ArrayDeque<Long>();
        queue.add(first);
        while (!queue.isEmpty()) {
            BlockPos current = BlockPos.of(queue.removeFirst());
            for (Direction direction : Direction.values()) {
                long neighbor = current.relative(direction).asLong();
                if (members.remove(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }
        return members.isEmpty();
    }

    static void moveRepresentative(ServerLevel level, ReservoirRules.Entry entry, BlockPos departing) {
        ReservoirHeat data = get(level);
        String key = data.resolveKey(level, entry, departing);
        if (key == null || !data.stored.contains(key)
                || !Long.valueOf(departing.asLong()).equals(data.representatives.get(key))) {
            return;
        }
        for (BlockPos candidate : ReservoirBody.body(level, departing, entry).members()) {
            if (!candidate.equals(departing) && level.hasChunkAt(candidate)
                    && ContentField.get(level).cell(candidate).empty()
                    && !ContentField.get(level).nativeOwned(candidate)
                    && Reservoir.matches(level.getFluidState(candidate), entry.fluid())) {
                data.rememberBaseline(key);
                data.representatives.put(key, candidate.asLong());
                data.setDirty();
                return;
            }
        }
    }

    private String resolveKey(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        ReservoirBody.Body body = ReservoirBody.body(level, pos, entry);
        String current = body.key();
        if (stored.isEmpty()) {
            return current;
        }
        String prefix = entry.fluid() + "|";
        if (body.large() && stored.stream().filter(key -> key.startsWith(prefix)).limit(2).count() > 1) {
            return null;
        }
        String match = null;
        boolean existing = false;
        Set<Long> members = new HashSet<>();
        for (BlockPos member : body.members()) {
            members.add(member.asLong());
        }
        Boolean closed = null;
        for (String key : stored) {
            if (!key.startsWith(prefix)) {
                continue;
            }
            existing = true;
            Long representative = representatives.get(key);
            if (representative == null) {
                return null;
            }
            if (!level.hasChunkAt(BlockPos.of(representative))) {
                if (closed == null) {
                    closed = closedLoadedBody(level, entry, body, members);
                }
                if (key.equals(current) || !closed) {
                    return null;
                }
                continue;
            }
            if (!key.equals(current) && !members.contains(representative)) {
                continue;
            }
            if (match != null && !match.equals(key)) {
                return null;
            }
            match = key;
        }
        return match != null ? match : existing ? null : current;
    }

    private static boolean closedLoadedBody(ServerLevel level, ReservoirRules.Entry entry,
                                            ReservoirBody.Body body, Set<Long> members) {
        if (body.large() || members.isEmpty()) {
            return false;
        }
        for (BlockPos member : body.members()) {
            if (!level.hasChunkAt(member)
                    || !Reservoir.matches(level.getFluidState(member), entry.fluid())) {
                return false;
            }
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = member.relative(direction);
                if (level.isOutsideBuildHeight(neighbor)) {
                    continue;
                }
                if (!level.hasChunkAt(neighbor)
                        || Reservoir.matches(level.getFluidState(neighbor), entry.fluid())
                        && !members.contains(neighbor.asLong())) {
                    return false;
                }
            }
        }
        return true;
    }

    static void discardUnwritten(ServerLevel level, ReservoirRules.Entry entry) {
        ReservoirHeat data = get(level);
        String prefix = entry.fluid() + "|";
        data.states.keySet().removeIf(key -> {
            if (!key.startsWith(prefix) || data.stored.contains(key)) {
                return false;
            }
            data.representatives.remove(key);
            return true;
        });
    }

    public static int prune(ServerLevel level) {
        return level == null ? 0 : get(level).pruneOn(level);
    }

    int pruneOn(ServerLevel level) {
        List<String> vanished = new ArrayList<>();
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
        }
        if (vanished.isEmpty()) {
            return 0;
        }
        double removedHeat = 0.0;
        for (String key : vanished) {
            State state = states.remove(key);
            if (state != null) {
                removedHeat += state.heat();
            }
            representatives.remove(key);
            stored.remove(key);
        }
        if (Math.abs(removedHeat) > 1.0e-9) {
            HeatLedger.addEnvironment(level, removedHeat);
        }
        setDirty();
        return vanished.size();
    }

    private String keyFor(ServerLevel level, ReservoirRules.Entry entry, BlockPos pos) {
        String key = resolveKey(level, entry, pos);
        if (key != null) {
            return key;
        }
        ReservoirBody.Body body = ReservoirBody.body(level, pos, entry);
        String prefix = entry.fluid() + "|";
        for (String existing : stored) {
            if (!existing.startsWith(prefix)) {
                continue;
            }
            Long representative = representatives.get(existing);
            if (representative != null
                    && body.members().contains(BlockPos.of(representative))) {
                return null;
            }
        }
        return body.key();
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
            State next = previous.recharged();
            if (Math.abs(next.heat() - previous.heat()) > 1.0e-9
                    || Math.abs(next.volume() - previous.volume()) > 1.0e-9) {
                exchanged += next.heat() - previous.heat();
                entry.setValue(next);
                data.stored.add(entry.getKey());
                changed = true;
            }
        }
        if (changed) {
            data.setDirty();
            HeatLedger.addEnvironment(level, -exchanged);
        }
    }

    public static CompositionData compositionOf(ReservoirRules.Entry entry) {
        return compositionOf(entry.composition());
    }

    public static CompositionData compositionOf(ResourceLocation item) {
        List<ElementCount> counts = CompositionStore.get(item);
        if (counts.isEmpty()) {
            return CompositionData.EMPTY;
        }
        ContainerView.Content container = ContainerView.of(item);
        if (container.present() && container.shellId() != null) {
            List<ElementCount> shell = CompositionStore.get(container.shellId());
            if (shell.isEmpty()) {
                return CompositionData.EMPTY;
            }
            Map<ElementVariantKey, Integer> remaining = new TreeMap<>();
            for (ElementCount part : counts) {
                remaining.merge(ElementVariantKey.of(part), part.count(), Math::addExact);
            }
            for (ElementCount part : shell) {
                remaining.merge(ElementVariantKey.of(part), -part.count(), Math::addExact);
            }
            if (remaining.values().stream().anyMatch(amount -> amount < 0)) {
                return CompositionData.EMPTY;
            }
            counts = remaining.entrySet().stream().filter(part -> part.getValue() > 0)
                    .map(part -> part.getKey().withCount(part.getValue())).toList();
            if (counts.isEmpty()) {
                return CompositionData.EMPTY;
            }
        }
        ElementTable table = ElementTableHolder.get();
        String formula = table == null ? "" : GasSubstance.of(table, counts).formula();
        return new CompositionData(formula, counts);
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
                species.merge(LiquidSpeciesTag.read(part.getCompound("composition")),
                        part.getDouble("fraction"), Double::sum);
            }
            data.states.put(key, new State(entry.getDouble("heat"),
                    entry.getDouble("volume"), entry.getDouble("base_volume"),
                    entry.getDouble("base_temperature"),
                    entry.getDouble("heat_capacity"), entry.getDouble("recharge"),
                    species));
            data.stored.add(key);
            if (entry.contains("migration_baseline", Tag.TAG_COMPOUND)) {
                data.migrationBaselines.put(key, entry.getCompound("migration_baseline").copy());
            }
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

    private void rememberBaseline(String key) {
        State state = states.get(key);
        if (state != null && !migrationBaselines.containsKey(key)) {
            CompoundTag baseline = stateTag(key, state, representatives.get(key));
            baseline.putInt("version", 1);
            migrationBaselines.put(key, baseline);
        }
    }

    private static CompoundTag stateTag(String key, State state, Long representative) {
        CompoundTag value = new CompoundTag();
        value.putString("fluid", key);
        value.putDouble("heat", state.heat());
        value.putDouble("volume", state.volume());
        value.putDouble("base_volume", state.baseVolume());
        value.putDouble("base_temperature", state.baseTemperature());
        value.putDouble("heat_capacity", state.heatCapacity());
        value.putDouble("recharge", state.recharge());
        ListTag species = new ListTag();
        for (Map.Entry<CompositionData, Double> part : state.species().entrySet()) {
            CompoundTag speciesTag = new CompoundTag();
            speciesTag.put("composition", LiquidSpeciesTag.write(part.getKey()));
            speciesTag.putDouble("fraction", part.getValue());
            species.add(speciesTag);
        }
        value.put("species", species);
        if (representative != null) {
            value.putLong("representative", representative);
        }
        return value;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<String, State> entry : states.entrySet()) {
            if (!stored.contains(entry.getKey())) {
                continue;
            }
            CompoundTag value = stateTag(entry.getKey(), entry.getValue(), representatives.get(entry.getKey()));
            CompoundTag baseline = migrationBaselines.get(entry.getKey());
            if (baseline != null) {
                value.put("migration_baseline", baseline.copy());
            }
            list.add(value);
        }
        tag.put(STATES, list);
        return tag;
    }
}

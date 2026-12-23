package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.content.ModBlockEntities;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class SubstanceLiquidBlockEntity extends BlockEntity {
    private static final String COMPOSITION_KEY = "composition";
    private static final String PROPERTIES_KEY = "properties";
    private static final String PENDING_KEY = "pending_vapour";
    private static final String CELL_KEY = "liquid_cell";
    private final Map<String, Double> pendingVapour = new LinkedHashMap<>();
    private CompositionData composition = CompositionData.EMPTY;
    private LiquidProperties properties = LiquidProperties.DEFAULT;
    private ContentCell cell = ContentCell.EMPTY;

    public SubstanceLiquidBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUBSTANCE.get(), pos, state);
    }

    public CompositionData composition() {
        return composition;
    }

    public ContentCell cell() {
        return cell;
    }

    public LiquidProperties properties() {
        return properties;
    }

    public void setCell(ContentCell value) {
        cell = value == null ? ContentCell.EMPTY : value;
        if (level instanceof ServerLevel server) {
            LiquidCellIndex.add(server, worldPosition);
            if (!cell.empty()) {
                LiquidCellIndex.fallSoon(server, worldPosition);
            }
        }
        refresh();
        sync();
        syncLevel();
    }

    void stageTransport(ServerLevel server, ContentCell value) {
        markTransport(server);
        cell = value;
    }

    void publishTransport(ServerLevel server, ContentCell value) {
        if (cell != value || server.getBlockEntity(worldPosition) != this) {
            return;
        }
        refresh();
        setChanged();
        if (cell.empty()) {
            server.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
            return;
        }
        LiquidCellIndex.add(server, worldPosition);
        LiquidCellIndex.fallSoon(server, worldPosition);
        syncLevel();
        notifyClients();
        var fluid = server.getFluidState(worldPosition).getType();
        server.scheduleTick(worldPosition, fluid, Math.max(1, fluid.getTickDelay(server)));
    }

    void receiveCell(ContentCell value) {
        cell = value == null ? ContentCell.EMPTY : value;
        if (level instanceof ServerLevel server) {
            LiquidCellIndex.add(server, worldPosition);
            react(server);
            if (!cell.empty()) {
                LiquidCellIndex.fallSoon(server, worldPosition);
            }
        }
        refresh();
        sync();
        syncLevel();
    }

    record Split(ContentCell portion, ContentCell remaining) {
    }

    static Split split(ContentCell source, double volume) {
        double taken = PortionMath.portion(source.volume(), Math.max(0.0, volume), LiquidVolume.FULL);
        if (taken <= 0.0 || source.empty()) {
            return new Split(ContentCell.EMPTY, source);
        }
        if (taken == source.volume()) {
            return new Split(source, ContentCell.EMPTY);
        }
        double keep = PortionMath.ratio(taken, source.volume());
        Map<CompositionData, Double> portion = PortionMath.portionMoles(source.moles(), keep);
        Map<CompositionData, Double> remaining = PortionMath.residualMoles(source.moles(), portion);
        return new Split(new ContentCell(taken, portion, source.temperature()),
                new ContentCell(source.volume() - taken, remaining, source.temperature()));
    }

    private long generation = -1;
    private long revision;
    private boolean restoring;
    private boolean recovering;
    private boolean pickingUp;

    boolean pickingUp() {
        return pickingUp;
    }

    boolean removeForPickup() {
        if (level == null || pickingUp || recovering || cell.empty() || cell.volume() != LiquidVolume.FULL
                || level.getBlockEntity(worldPosition) != this) {
            return false;
        }
        pickingUp = true;
        try {
            return level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 11);
        } finally {
            pickingUp = false;
        }
    }
    private long settledAt = Long.MIN_VALUE;

    void markTransport(ServerLevel server) {
        settledAt = server.getGameTime();
    }

    boolean settled(long tick) {
        return settledAt == tick;
    }

    public boolean recovering() {
        return recovering;
    }

    LiquidJournal.State recoveryState() {
        return new LiquidJournal.State(generation, revision, cell);
    }

    void journalRevision(long generation, long revision) {
        this.generation = generation;
        this.revision = revision;
    }

    void stageRecovery(LiquidJournal.State state) {
        journalRevision(state.generation(), state.revision());
        cell = state.cell();
        recovering = false;
    }

    void publishRecovery(LiquidJournal.State before) {
        if (revision != before.revision() || !cell.equals(before.cell())) {
            refresh();
            setChanged();
            syncLevel();
            notifyClients();
        }
    }

    boolean levelNetwork(ServerLevel server) {
        return levelNetwork(server, null);
    }

    boolean levelNetwork(ServerLevel server, SubstanceFlowing flow) {
        long tick = server.getGameTime();
        ContentField field = ContentField.get(server);
        if (recovering || cell.empty() || settled(tick) || field.gravityQueued(worldPosition)) {
            return false;
        }
        if (flow == null && LiquidGravity.queueSource(server, worldPosition, this)) {
            return false;
        }
        var nodes = new TreeMap<BlockPos, SubstanceLiquidBlockEntity>();
        var queue = new ArrayDeque<SubstanceLiquidBlockEntity>();
        var requests = new ArrayList<LiquidBatch.Request>();
        nodes.put(worldPosition, this);
        queue.add(this);
        while (!queue.isEmpty()) {
            var here = queue.removeFirst();
            WettedFaces faces = null;
            for (Direction face : Direction.Plane.HORIZONTAL) {
                var next = here.worldPosition.relative(face);
                if (!server.hasChunkAt(next)
                        || !(server.getBlockEntity(next) instanceof SubstanceLiquidBlockEntity other)
                        || other.recovering || other.settled(tick) || field.gravityQueued(next)) {
                    continue;
                }
                double diff = here.cell.volume() - other.cell.volume();
                if (Math.abs(diff) <= 1.0e-9 || other.cell.empty()) {
                    continue;
                }
                if (!nodes.containsKey(next)) {
                    if (nodes.size() >= LiquidJournal.MAX_MEMBERS || LiquidGravity.queueSource(server, next, other)) {
                        continue;
                    }
                    nodes.put(next, other);
                    queue.add(other);
                }
                if (diff > 0) {
                    if (faces == null) {
                        faces = new WettedFaces(LiquidLayers.of(ElementTableHolder.get(), here.cell), List.of());
                    }
                    LiquidFieldTicker.requestHorizontal(here.worldPosition, next, faces, face,
                            other.cell, List.of(), LiquidVolume.FULL, requests);
                }
            }
        }
        boolean crossChunk = nodes.keySet().stream().anyMatch(pos -> (pos.getX() >> 4) != (worldPosition.getX() >> 4)
                || (pos.getZ() >> 4) != (worldPosition.getZ() >> 4));
        if (flow != null && !crossChunk) {
            return flow.spreadHorizontally(server, nodes, requests);
        }
        if (requests.isEmpty()) {
            return false;
        }
        var initial = new TreeMap<BlockPos, ContentCell>();
        nodes.forEach((pos, holder) -> initial.put(pos, holder.cell));
        var updates = LiquidBatch.spread(ElementTableHolder.get(), initial, requests);
        if (updates.isEmpty() || updates.values().stream().anyMatch(ContentCell::empty)) {
            return false;
        }
        nodes.keySet().retainAll(updates.keySet());
        for (var entry : nodes.entrySet()) {
            var pos = entry.getKey();
            var holder = entry.getValue();
            if (!server.hasChunkAt(pos) || server.getBlockEntity(pos) != holder
                    || holder.cell != initial.get(pos) || holder.settled(tick)) {
                return false;
            }
        }
        if (crossChunk) {
            var journal = LiquidJournal.get(server);
            var before = new TreeMap<BlockPos, LiquidJournal.State>();
            nodes.forEach((pos, holder) -> {
                if (holder.generation < 0) {
                    holder.generation = journal.nextGeneration();
                }
                before.put(pos, new LiquidJournal.State(holder.generation, holder.revision, holder.cell));
            });
            long id = journal.commit(before, updates);
            if (id == 0) {
                for (var pos : nodes.keySet()) {
                    var fluid = server.getFluidState(pos).getType();
                    server.scheduleTick(pos, fluid, fluid.getTickDelay(server));
                }
                return true;
            }
            nodes.values().forEach(holder -> holder.revision = id);
        }
        nodes.forEach((pos, holder) -> {
            holder.cell = updates.get(pos);
            holder.settledAt = tick;
        });
        nodes.values().forEach(SubstanceLiquidBlockEntity::refresh);
        nodes.values().forEach(SubstanceLiquidBlockEntity::setChanged);
        for (var holder : nodes.values()) {
            var pos = holder.worldPosition;
            if (server.hasChunkAt(pos) && server.getBlockEntity(pos) == holder) {
                holder.syncLevel();
                holder.notifyClients();
                var fluid = server.getFluidState(pos).getType();
                server.scheduleTick(pos, fluid, fluid.getTickDelay(server));
            }
        }
        return true;
    }

    boolean transferTo(SubstanceLiquidBlockEntity target, double requested) {
        if (recovering || target.recovering || target == this || target.level != level) {
            return false;
        }
        LiquidTransfer plan;
        if (target.worldPosition.equals(worldPosition.below())) {
            var downward = LiquidTransfer.planDownward(ElementTableHolder.get(), cell,
                    Math.min(requested, LiquidVolume.FULL - target.cell.volume()));
            ContentCell credited = downward == null ? null
                    : LiquidTransfer.credit(ElementTableHolder.get(), target.cell, downward.target());
            plan = credited == null ? null : new LiquidTransfer(downward.source(), credited);
        } else if (target.worldPosition.getY() == worldPosition.getY()
                && worldPosition.distManhattan(target.worldPosition) == 1) {
            var layers = LiquidLayers.of(ElementTableHolder.get(), cell);
            Direction face = Direction.fromDelta(target.worldPosition.getX() - worldPosition.getX(), 0,
                    target.worldPosition.getZ() - worldPosition.getZ());
            var areas = new double[layers.size()];
            new WettedFaces(layers, List.of()).add(areas, face, 1.0, List.of());
            var contact = new ArrayList<Double>(areas.length);
            for (double area : areas) {
                contact.add(area);
            }
            var horizontal = LiquidTransfer.planContact(ElementTableHolder.get(), cell,
                    Math.min(requested, LiquidVolume.FULL - target.cell.volume()), contact);
            ContentCell credited = horizontal == null ? null
                    : LiquidTransfer.credit(ElementTableHolder.get(), target.cell, horizontal.target());
            plan = credited == null ? null : new LiquidTransfer(horizontal.source(), credited);
        } else {
            plan = LiquidTransfer.plan(ElementTableHolder.get(), cell, target.cell, requested, LiquidVolume.FULL);
        }
        if (plan == null) {
            return false;
        }
        if (level instanceof ServerLevel server && !cell.empty() && !target.cell.empty()
                && !plan.source().empty() && !plan.target().empty()
                && ((worldPosition.getX() >> 4) != (target.worldPosition.getX() >> 4)
                || (worldPosition.getZ() >> 4) != (target.worldPosition.getZ() >> 4))) {
            var journal = LiquidJournal.get(server);
            if (generation < 0) {
                generation = journal.nextGeneration();
            }
            if (target.generation < 0) {
                target.generation = journal.nextGeneration();
            }
            var before = new TreeMap<BlockPos, LiquidJournal.State>();
            before.put(worldPosition, new LiquidJournal.State(generation, revision, cell));
            before.put(target.worldPosition, new LiquidJournal.State(target.generation, target.revision, target.cell));
            long id = journal.commit(before, Map.of(worldPosition, plan.source(), target.worldPosition, plan.target()));
            if (id == 0) {
                return false;
            }
            revision = id;
            target.revision = id;
        }
        if (level instanceof ServerLevel server) {
            markTransport(server);
            target.markTransport(server);
        }
        cell = plan.source();
        target.setCell(plan.target());
        refresh();
        if (cell.empty() && level instanceof ServerLevel server) {
            server.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
        } else {
            sync();
            syncLevel();
        }
        return true;
    }

    public ContentCell drain(double volume) {
        if (recovering) {
            return ContentCell.EMPTY;
        }
        Split parts = split(cell, volume);
        if (parts.portion().empty()) {
            return ContentCell.EMPTY;
        }
        cell = parts.remaining();
        refresh();
        if (cell.empty() && level instanceof ServerLevel server) {
            server.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
            return parts.portion();
        }
        sync();
        syncLevel();
        return parts.portion();
    }

    void syncLevel() {
        if (!(level instanceof ServerLevel) || cell.empty()) {
            return;
        }
        BlockState state = level.getBlockState(worldPosition);
        if (!(state.getBlock() instanceof SubstanceLiquidBlock)) {
            return;
        }
        int wanted = LiquidVolume.toLevel(cell.volume());
        if (state.getValue(LiquidBlock.LEVEL) == wanted) {
            return;
        }
        level.setBlock(worldPosition, state.setValue(LiquidBlock.LEVEL, wanted), 2);
    }

    public void setContent(CompositionData value, LiquidProperties material) {
        if (recovering) {
            return;
        }
        composition = value == null ? CompositionData.EMPTY : value;
        properties = material == null ? LiquidProperties.DEFAULT : material;
        if (level instanceof ServerLevel server) {
            LiquidCellIndex.add(server, worldPosition);
        }
        if (value != null && !value.empty() && level instanceof ServerLevel server) {
            double temperature = material == null
                    ? FieldManager.temperatureAt(server, worldPosition)
                    : Math.max(material.temperature(),
                    FieldManager.temperatureAt(server, worldPosition));
            properties = LiquidProperties.of(ElementTableHolder.get(), value.counts(),
                    temperature);
        }
        cell = ContentCell.fromVolume(ElementTableHolder.get(), composition,
                fluidAmount() / (double) LiquidVolume.LEVELS, properties.temperature());
        setChanged();
        sync();
    }

    public double addSpecies(CompositionData species, double moles, double volume) {
        return addSpecies(species, moles, volume, cell.temperature());
    }

    public double addSpecies(CompositionData species, double moles, double volume,
                             double temperature) {
        if (recovering) {
            return volume;
        }
        ContentCell.Transfer transfer = cell.addAtTemperature(ElementTableHolder.get(), species,
                moles, volume, LiquidVolume.FULL, temperature);
        if (transfer.cell() == cell) {
            return transfer.rejectedVolume();
        }
        cell = transfer.cell();
        refresh();
        if (level instanceof ServerLevel server) {
            react(server);
        }
        sync();
        syncLevel();
        return transfer.rejectedVolume();
    }

    public void diffuse(ServerLevel level) {
        if (recovering || cell.empty()) {
            return;
        }
        ContentCell relaxed = cell.relaxTo(
                FieldManager.temperatureAt(level, worldPosition),
                HeatRules.Holder.get().ambientRelax());
        if (Math.abs(relaxed.temperature() - cell.temperature()) > 1.0e-9) {
            ElementTable table = ElementTableHolder.get();
            if (table != null) {
                double delta = HeatCapacity.of(table, relaxed) * relaxed.temperature()
                        - HeatCapacity.of(table, cell) * cell.temperature();
                HeatLedger.addEnvironment(level, -delta);
            }
            cell = relaxed;
            refresh();
            sync();
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (cell.empty()) {
                return;
            }
            BlockPos other = worldPosition.relative(direction);
            if (!level.hasChunkAt(other) || !(level.getBlockEntity(other) instanceof SubstanceLiquidBlockEntity neighbour)
                    || neighbour.recovering || neighbour.cell.empty()) {
                continue;
            }
            equalize(level, neighbour);
        }
    }

    private void equalize(ServerLevel level, SubstanceLiquidBlockEntity other) {
        ElementTable table = ElementTableHolder.get();
        ContentCell first = cell;
        ContentCell second = other.cell;
        Direction direction = Direction.fromDelta(other.worldPosition.getX() - worldPosition.getX(), 0,
                other.worldPosition.getZ() - worldPosition.getZ());
        var plan = LiquidDiffusion.plan(table, first, List.of(), second, List.of(), direction);
        if (plan == null) {
            return;
        }
        ContentCell nextFirst = plan.first();
        ContentCell nextSecond = plan.second();
        if ((worldPosition.getX() >> 4) != (other.worldPosition.getX() >> 4)
                || (worldPosition.getZ() >> 4) != (other.worldPosition.getZ() >> 4)) {
            var journal = LiquidJournal.get(level);
            if (generation < 0) {
                generation = journal.nextGeneration();
            }
            if (other.generation < 0) {
                other.generation = journal.nextGeneration();
            }
            var before = new TreeMap<BlockPos, LiquidJournal.State>();
            before.put(worldPosition, new LiquidJournal.State(generation, revision, first));
            before.put(other.worldPosition, new LiquidJournal.State(other.generation, other.revision, second));
            long id = journal.commit(before, Map.of(worldPosition, nextFirst, other.worldPosition, nextSecond));
            if (id == 0) {
                return;
            }
            revision = id;
            other.revision = id;
        }
        cell = nextFirst;
        other.cell = nextSecond;
        refresh();
        other.refresh();
        react(level);
        other.react(level);
        sync();
        other.sync();
        syncLevel();
        other.syncLevel();
    }

    private void react(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (recovering || table == null || cell.empty()) {
            return;
        }
        ContentCell reacted = LiquidReaction.react(level, worldPosition, cell, table);
        if (reacted != cell) {
            cell = reacted;
            refresh();
        }
    }

    public boolean canEvaporate(ServerLevel level, ElementTable table) {
        return !recovering && cell.moles().keySet().stream()
                .anyMatch(species -> evaporationRate(level, table, species) > 0.0);
    }

    public boolean evolve(ServerLevel level, ElementTable table) {
        if (recovering || table == null || cell.empty()) {
            return false;
        }
        var split = LiquidPhaseChange.split(table, cell, species ->
                FluidRules.get().evaporation().fraction() * evaporationRate(level, table, species));
        return evaporate(level, table, split);
    }

    private boolean evaporate(ServerLevel level, ElementTable table, LiquidPhaseChange.Transfer split) {
        if (split.vapor().isEmpty()) {
            return false;
        }
        if (!LiquidPhaseChange.vaporize(level, worldPosition, table, split, remaining -> {
                    if (cell != split.source() || isRemoved() || level.getBlockEntity(worldPosition) != this) {
                        return false;
                    }
                    cell = remaining;
                    return true;
                })) {
            return false;
        }
        refresh();
        if (cell.empty()) {
            level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
        } else {
            sync();
            syncLevel();
        }
        HeatLedger.addLatent(level, LiquidPhaseChange.latentEnergy(split));
        return true;
    }

    public boolean condense(ServerLevel level, ElementTable table) {
        if (recovering || level == null || table == null || cell.empty() || cell.volume() >= LiquidVolume.FULL) {
            return false;
        }
        FluidRules.Condensation rule = FluidRules.get().condensation();
        var grid = FieldManager.state(level).gasGrid();
        double x = worldPosition.getX() + 0.5;
        double y = worldPosition.getY() + 0.5;
        double z = worldPosition.getZ() + 0.5;
        double temperature = FieldManager.temperatureAt(level, worldPosition);
        GasSubstance chosen = null;
        double moles = 0.0;
        var pressures = grid.neutralPressuresBySpecies(x, y, z, rule.radius());
        var ordered = new ArrayList<>(pressures.keySet());
        ordered.sort(Comparator.comparing(value -> value.identity().key()));
        for (var candidate : ordered) {
            if (candidate.counts().isEmpty()) {
                continue;
            }
            var compound = CompoundGenerator.create(table, candidate.counts());
            if (compound == null) {
                continue;
            }
            double saturation = LiquidVapour.saturationPressure(compound, temperature);
            double available = LiquidVapour.condensationMoles(pressures.get(candidate), saturation, rule.moles());
            if (available > moles) {
                chosen = candidate;
                moles = available;
            }
        }
        if (chosen == null) {
            return false;
        }
        double concentration = ContentCell.molesPerVolume(table,
                new CompositionData(chosen.formula(), chosen.identity()));
        double requested = Math.min(moles, (LiquidVolume.FULL - cell.volume()) * concentration);
        if (requested <= 0.0) {
            return false;
        }
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        HeatLedger.Report ledgerBefore = HeatLedger.report(level);
        grid.absorbIdentity(x, y, z, rule.radius(), chosen.identity(), requested, collected);
        if (collected.isEmpty()) {
            return false;
        }
        double atomMoles = 0.0;
        double volume = cell.volume();
        var next = new LinkedHashMap<>(cell.moles());
        for (var entry : collected.entrySet()) {
            var counts = entry.getKey().counts();
            var key = new CompositionData(entry.getKey().formula(), entry.getKey().identity());
            next.merge(key, entry.getValue(), Double::sum);
            volume += entry.getValue() / concentration;
            atomMoles += LiquidPhaseChange.atoms(counts) * entry.getValue();
        }
        var merged = new ContentCell(volume, next, cell.temperature());
        setCell(merged.withTemperature(cell.temperature() + LiquidPhaseChange.latentDelta(table, merged, atomMoles)));
        HeatLedger.balanceSensible(level, ledgerBefore);
        return true;
    }

    boolean evaporateUnchecked(ElementTable table) {
        return !recovering && level instanceof ServerLevel server && table != null && !cell.empty()
                && evaporate(server, table, LiquidPhaseChange.split(table, cell,
                species -> FluidRules.get().evaporation().fraction()));
    }

    private PhaseProbe probe(ServerLevel level, ElementTable table, CompositionData species) {
        if (level == null || table == null || composition.empty()) {
            return null;
        }
        Compound compound = CompoundGenerator.create(table, species.counts());
        if (compound == null) {
            return null;
        }
        double temperature = Math.max(cell.temperature(),
                FieldManager.temperatureAt(level, worldPosition));
        double pressure = FieldManager.state(level).gasPressureAt(worldPosition.getX() + 0.5,
                worldPosition.getY() + 1.5, worldPosition.getZ() + 0.5);
        List<ReactionChannel> channels = ReactionEngine.evaluate(
                new ReactionContext(table, compound, null,
                        ReactionEnvironment.fixed(temperature, pressure)));
        Phase phase = PhaseResolver.resolve(compound, temperature, pressure, ThermoHolder.get());
        for (ReactionChannel channel : channels) {
            if ("phase".equals(channel.kind())) {
                return new PhaseProbe(channel, phase);
            }
        }
        return new PhaseProbe(null, phase);
    }

    private double evaporationRate(ServerLevel level, ElementTable table, CompositionData species) {
        PhaseProbe probe = probe(level, table, species);
        if (probe == null || (probe.phase() != Phase.GAS && probe.phase() != Phase.PLASMA)) {
            return 0.0;
        }
        if (probe.channel() == null) {
            return 1.0;
        }
        return Math.max(0.05, Math.min(1.0, probe.channel().rate()));
    }

    private void refresh() {
        if (cell.empty()) {
            composition = CompositionData.EMPTY;
            return;
        }
        List<ElementCount> mixture = cell.moles().size() == 1
                ? cell.moles().keySet().iterator().next().counts() : cell.mixture();
        ElementTable table = ElementTableHolder.get();
        String formula = table == null ? composition.formula()
                : GasSubstance.of(table, mixture).formula();
        composition = cell.moles().size() == 1
                ? new CompositionData(formula, cell.moles().keySet().iterator().next().identity())
                : new CompositionData(formula, mixture);
        if (table != null) {
            properties = LiquidProperties.of(table, mixture, cell.temperature());
        }
    }

    private void sync() {
        setChanged();
        notifyClients();
    }

    private void notifyClients() {
        if (level instanceof ServerLevel server) {
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            var update = ClientboundBlockEntityDataPacket.create(this);
            for (var player : server.getServer().getPlayerList().getPlayers()) {
                if (player.level() == server
                        && player.blockPosition().distSqr(worldPosition) < 128.0 * 128.0) {
                    player.connection.send(update);
                }
            }
        }
    }

    private int fluidAmount() {
        return Math.max(1, getBlockState().getFluidState().getAmount());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            var journal = LiquidJournal.get(server);
            if (generation < 0) {
                generation = journal.nextGeneration();
            }
            if (restoring) {
                restoring = false;
                recovering = true;
            }
            LiquidCellIndex.loaded(server, worldPosition);
            reconcileArchive(server);
        }
    }

    void resumeInventory(ServerLevel server) {
        if (level != server || cell.empty()) {
            return;
        }
        refresh();
        reconcileArchive(server);
        syncLevel();
    }

    private void reconcileArchive(ServerLevel server) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double expected = HeatCapacity.of(table, cell) * cell.temperature();
        double recorded = LiquidCellArchive.heatAt(server, worldPosition);
        if (!Double.isFinite(recorded) || Math.abs(recorded - expected) > 1.0e-6) {
            LiquidCellArchive.update(server, worldPosition, expected);
        }
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel server) {
            ElementTable table = ElementTableHolder.get();
            double heat = table == null ? 0.0
                    : HeatCapacity.of(table, cell) * cell.temperature();
            LiquidCellArchive.update(server, worldPosition, heat);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) {
            LiquidCellIndex.remove(server, worldPosition);
            ContentField field = ContentField.active(server);
            if (field != null) {
                field.cancelGravity(worldPosition);
            }
        }
        super.setRemoved();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (generation < 0 && level instanceof ServerLevel server) {
            generation = LiquidJournal.get(server).nextGeneration();
        }
        tag.putLong("liquid_generation", generation);
        tag.putLong("liquid_revision", revision);
        if (!composition.empty()) {
            CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, composition)
                    .result()
                    .ifPresent(value -> tag.put(COMPOSITION_KEY, value));
        }
        LiquidProperties.CODEC.encodeStart(NbtOps.INSTANCE, properties)
                .result()
                .ifPresent(value -> tag.put(PROPERTIES_KEY, value));
        if (!pendingVapour.isEmpty()) {
            CompoundTag pending = new CompoundTag();
            for (Map.Entry<String, Double> entry : pendingVapour.entrySet()) {
                if (entry.getValue() > 1.0e-9) {
                    pending.putDouble(entry.getKey(), entry.getValue());
                }
            }
            tag.put(PENDING_KEY, pending);
        }
        if (!cell.empty()) {
            tag.put(CELL_KEY, ContentField.writeCell(cell));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        generation = tag.getLong("liquid_generation");
        revision = tag.getLong("liquid_revision");
        restoring = true;
        Tag stored = tag.get(COMPOSITION_KEY);
        composition = stored == null ? CompositionData.EMPTY
                : CompositionData.CODEC.parse(NbtOps.INSTANCE, stored)
                .result()
                .orElse(CompositionData.EMPTY);
        Tag material = tag.get(PROPERTIES_KEY);
        properties = material == null ? LiquidProperties.DEFAULT
                : LiquidProperties.CODEC.parse(NbtOps.INSTANCE, material)
                .result()
                .orElse(LiquidProperties.DEFAULT);
        pendingVapour.clear();
        CompoundTag pending = tag.getCompound(PENDING_KEY);
        for (String key : pending.getAllKeys()) {
            pendingVapour.put(key, pending.getDouble(key));
        }
        cell = tag.contains(CELL_KEY) ? ContentField.readCell(tag.getCompound(CELL_KEY)) : ContentCell.EMPTY;
    }

    private record PhaseProbe(ReactionChannel channel, Phase phase) {
    }
}

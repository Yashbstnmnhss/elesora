package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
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

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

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

    private static int atoms(List<ElementCount> counts) {
        int total = 0;
        for (ElementCount count : counts) {
            total += count.count();
        }
        return total;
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
        }
        refresh();
        sync();
        syncLevel();
    }

    record Split(ContentCell portion, ContentCell remaining) {
    }

    static Split split(ContentCell source, double volume) {
        double taken = Math.min(Math.max(0.0, volume), source.volume());
        if (taken <= 0.0 || source.empty()) {
            return new Split(ContentCell.EMPTY, source);
        }
        double keep = taken / source.volume();
        Map<CompositionData, Double> portion = new LinkedHashMap<>();
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : source.moles().entrySet()) {
            double part = entry.getValue() * keep;
            double rest = entry.getValue() - part;
            if (part > 0.0) {
                portion.put(entry.getKey(), part);
            }
            if (rest > 0.0) {
                remaining.put(entry.getKey(), rest);
            }
        }
        return new Split(new ContentCell(taken, portion, source.temperature()),
                new ContentCell(source.volume() - taken, remaining, source.temperature()));
    }

    public ContentCell drain(double volume) {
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

    private void syncLevel() {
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
        cell = composition.empty() ? ContentCell.EMPTY
                : ContentCell.of(composition, atoms(composition.counts()),
                fluidAmount() / (double) LiquidVolume.LEVELS, properties.temperature());
        setChanged();
        sync();
    }

    public double addSpecies(CompositionData species, double moles, double volume) {
        return addSpecies(species, moles, volume, cell.temperature());
    }

    public double addSpecies(CompositionData species, double moles, double volume,
                             double temperature) {
        ContentCell.Transfer transfer = cell.add(species, moles, volume, LiquidVolume.FULL);
        if (transfer.cell() == cell) {
            return transfer.rejectedVolume();
        }
        ElementTable table = ElementTableHolder.get();
        double mixed = cell.empty() ? temperature
                : HeatCapacity.mix(cell.temperature(), HeatCapacity.of(table, cell),
                temperature, HeatCapacity.of(table, species) * moles);
        cell = transfer.cell().withTemperature(mixed);
        refresh();
        if (level instanceof ServerLevel server) {
            react(server);
        }
        sync();
        return transfer.rejectedVolume();
    }

    public void diffuse(ServerLevel level) {
        if (cell.empty()) {
            return;
        }
        ContentCell relaxed = cell.relaxTo(
                com.agsl.elesora.container.FieldManager.temperatureAt(level, worldPosition),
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
            if (!(level.getBlockEntity(other) instanceof SubstanceLiquidBlockEntity neighbour)
                    || neighbour.cell.empty()) {
                continue;
            }
            equalize(level, neighbour);
        }
    }

    private void equalize(ServerLevel level, SubstanceLiquidBlockEntity other) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || immiscible(table, cell, other.cell)) {
            return;
        }
        Set<CompositionData> species = new LinkedHashSet<>(cell.moles().keySet());
        species.addAll(other.cell.moles().keySet());
        for (CompositionData entry : species) {
            double mine = fraction(entry);
            double theirs = other.fraction(entry);
            double difference = mine - theirs;
            if (Math.abs(difference) < 0.01) {
                continue;
            }
            SubstanceLiquidBlockEntity from = difference > 0 ? this : other;
            SubstanceLiquidBlockEntity to = difference > 0 ? other : this;
            double volume = Math.min(from.cell.volume(), to.cell.volume()) * 0.4
                    * Math.abs(difference);
            double moles = from.cell.moles().getOrDefault(entry, 0.0)
                    * (volume / Math.max(1.0e-9, from.cell.volume()));
            double rejected = to.addSpecies(entry, moles, volume, from.cell.temperature());
            double accepted = volume - rejected;
            if (accepted <= 0.0) {
                continue;
            }
            from.cell = from.cell.remove(accepted);
            from.refresh();
            from.react(level);
            from.sync();
        }
    }

    private static boolean immiscible(ElementTable table, ContentCell first, ContentCell second) {
        if (first.moles().isEmpty() || second.moles().isEmpty()) {
            return true;
        }
        if (LiquidReaction.matches(table, first, second)) {
            return false;
        }
        return !Miscibility.miscible(table, first, second);
    }

    private double fraction(CompositionData species) {
        double total = cell.totalMoles();
        return total <= 0.0 ? 0.0 : cell.moles().getOrDefault(species, 0.0) / total;
    }

    private void react(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || cell.empty()) {
            return;
        }
        ContentCell reacted = LiquidReaction.react(level, worldPosition, cell, table);
        if (reacted != cell) {
            cell = reacted;
            refresh();
        }
    }

    public boolean canEvaporate(ServerLevel level, ElementTable table) {
        PhaseProbe probe = probe(level, table);
        return probe != null && (probe.phase() == Phase.GAS || probe.phase() == Phase.PLASMA);
    }

    public boolean canCondense(ServerLevel level, ElementTable table) {
        PhaseProbe probe = probe(level, table);
        return probe != null && (probe.phase() == Phase.LIQUID || probe.phase() == Phase.SOLID);
    }

    public boolean evolve(ServerLevel level, ElementTable table) {
        if (table == null || composition.empty() || !canEvaporate(level, table)) {
            return false;
        }
        double fraction = FluidRules.get().evaporation().fraction() * evaporationRate(level, table);
        if (fraction <= 0.0) {
            return false;
        }
        HeatLedger.Report ledgerBefore = HeatLedger.report(level);
        LiquidPhaseChange.Result result = LiquidPhaseChange.evaporate(table, composition.counts(),
                fraction);
        if (result.evaporated() <= 0) {
            return false;
        }
        List<ElementCount> vapor = LiquidPhaseChange.difference(composition.counts(),
                result.counts());
        double heatDrop = LatentHeat.drop(table, result.counts(), result.evaporated());
        double nextTemperature = HeatRules.Holder.get().clamp(
                cell.temperature() - heatDrop);
        LiquidProperties next = LiquidProperties.of(table, result.counts(), nextTemperature);
        String formula = GasSubstance.of(table, result.counts()).formula();
        setContent(new CompositionData(formula, result.counts()), next);
        if (!vapor.isEmpty()) {
            String vaporFormula = GasSubstance.of(table, vapor).formula();
            FieldManager.injectGas(level, worldPosition.getX() + 0.5,
                    worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, vaporFormula,
                    result.evaporated() / Math.max(1, LiquidPhaseChange.atoms(vapor)),
                    nextTemperature);
        }
        HeatLedger.balanceSensible(level, ledgerBefore);
        return true;
    }

    public boolean condense(ServerLevel level, ElementTable table) {
        if (level == null || table == null || composition.empty()) {
            return false;
        }
        HeatLedger.Report ledgerBefore = HeatLedger.report(level);
        FluidRules.Condensation rule = FluidRules.get().condensation();
        Map<String, Double> species = FieldManager.gasSpeciesAt(level, worldPosition,
                rule.radius());
        String formula = null;
        double best = -1.0;
        for (String candidate : new TreeSet<>(species.keySet())) {
            double partial = FieldManager.gasPartialPressure(level, worldPosition, rule.radius(),
                    candidate);
            if (partial > best) {
                formula = candidate;
                best = partial;
            }
        }
        if (formula == null) {
            return false;
        }
        double partial = FieldManager.gasPartialPressure(level, worldPosition, rule.radius(),
                formula);
        double temperature = FieldManager.temperatureAt(level, worldPosition);
        double saturation = LiquidVapour.saturationPressure(table, formula, temperature);
        double moles = LiquidVapour.condensationMoles(partial, saturation, rule.moles());
        if (moles <= 0.0) {
            return false;
        }
        double absorbed = FieldManager.absorbGas(level, worldPosition, rule.radius(), formula,
                moles);
        if (absorbed <= 0.0) {
            return false;
        }
        List<ElementCount> vapor;
        try {
            vapor = GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return false;
        }
        CompositionData speciesData = new CompositionData(formula, vapor);
        List<ElementCount> merged = materialize(composition.counts(), vapor, speciesData, absorbed);
        if (merged.equals(composition.counts())) {
            return false;
        }
        int condensedAtoms = Math.max(1,
                (int) Math.round(LiquidPhaseChange.atoms(vapor) * absorbed));
        double nextTemperature = HeatRules.Holder.get().clamp(cell.temperature()
                + LatentHeat.rise(table, merged, condensedAtoms));
        LiquidProperties next = LiquidProperties.of(table, merged, nextTemperature);
        setContent(new CompositionData(GasSubstance.of(table, merged).formula(), merged), next);
        HeatLedger.balanceSensible(level, ledgerBefore);
        return true;
    }

    public double pendingMoles(String formula) {
        return pendingVapour.getOrDefault(formula, 0.0);
    }

    boolean evaporateUnchecked(ElementTable table) {
        if (table == null || composition.empty()) {
            return false;
        }
        HeatLedger.Report ledgerBefore = level instanceof ServerLevel server
                ? HeatLedger.report(server) : null;
        LiquidPhaseChange.Result result = LiquidPhaseChange.evaporate(table, composition.counts(),
                FluidRules.get().evaporation().fraction());
        if (result.evaporated() <= 0) {
            return false;
        }
        List<ElementCount> vapor = LiquidPhaseChange.difference(composition.counts(),
                result.counts());
        double heatDrop = LatentHeat.drop(table, result.counts(), result.evaporated());
        double nextTemperature = HeatRules.Holder.get().clamp(
                cell.temperature() - heatDrop);
        LiquidProperties next = LiquidProperties.of(table, result.counts(), nextTemperature);
        String formula = GasSubstance.of(table, result.counts()).formula();
        setContent(new CompositionData(formula, result.counts()), next);
        if (level instanceof ServerLevel server && !vapor.isEmpty()) {
            String vaporFormula = GasSubstance.of(table, vapor).formula();
            FieldManager.injectGas(server, worldPosition.getX() + 0.5,
                    worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, vaporFormula,
                    result.evaporated() / Math.max(1, LiquidPhaseChange.atoms(vapor)),
                    nextTemperature);
        }
        if (level instanceof ServerLevel server && ledgerBefore != null) {
            HeatLedger.balanceSensible(server, ledgerBefore);
        }
        return true;
    }

    private List<ElementCount> materialize(List<ElementCount> liquid, List<ElementCount> vapor,
                                           CompositionData species, double absorbed) {
        LiquidPhaseChange.Materialized result = LiquidPhaseChange.absorb(liquid, vapor,
                pendingVapour.getOrDefault(species.formula(), 0.0), absorbed);
        pendingVapour.put(species.formula(), result.pending());
        return result.units() <= 0 ? liquid : result.counts();
    }

    private PhaseProbe probe(ServerLevel level, ElementTable table) {
        if (level == null || table == null || composition.empty()) {
            return null;
        }
        Compound compound = CompoundGenerator.create(table, composition.counts());
        if (compound == null) {
            return null;
        }
        double temperature = cell.empty() ? FieldManager.temperatureAt(level, worldPosition)
                : Math.max(cell.temperature(),
                FieldManager.temperatureAt(level, worldPosition));
        double pressure = FieldManager.state(level).gasPressureAt(worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5);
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

    private double evaporationRate(ServerLevel level, ElementTable table) {
        PhaseProbe probe = probe(level, table);
        if (probe == null) {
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
        List<ElementCount> mixture = cell.mixture();
        ElementTable table = ElementTableHolder.get();
        String formula = table == null ? composition.formula()
                : GasSubstance.of(table, mixture).formula();
        composition = new CompositionData(formula, mixture);
        if (table != null) {
            properties = LiquidProperties.of(table, mixture, cell.temperature());
        }
    }

    private void sync() {
        setChanged();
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
            LiquidCellIndex.add(server, worldPosition);
            reconcileArchive(server);
        }
    }

    private void reconcileArchive(ServerLevel server) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double expected = HeatCapacity.of(table, cell) * cell.temperature();
        if (Math.abs(LiquidCellArchive.heatAt(server, worldPosition) - expected) > 1.0e-6) {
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
        if (tag.contains(CELL_KEY)) {
            cell = ContentField.readCell(tag.getCompound(CELL_KEY));
        }
    }

    private record PhaseProbe(ReactionChannel channel, Phase phase) {
    }
}

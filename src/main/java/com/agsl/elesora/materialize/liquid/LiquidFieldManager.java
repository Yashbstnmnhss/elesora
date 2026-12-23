package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

public final class LiquidFieldManager {
    static final List<Direction> SPILL_ORDER = List.of(Direction.DOWN, Direction.NORTH,
            Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP);
    private static final int SPILL_BUDGET = 8;
    private static final double VOLUME_EPSILON = 1.0e-9;
    private static final AtomicInteger PENDING_DROPPED = new AtomicInteger();
    private static volatile long LAST_DROP_LOG = Long.MIN_VALUE;
    private static final Map<ServerLevel, Set<ServerPlayer>> PENDING_SYNC = new WeakHashMap<>();
    private static final Map<ServerLevel, BlockPos> DISPLACED_CURSOR = new WeakHashMap<>();
    private static final int DISPLACED_BUDGET = 32;

    private LiquidFieldManager() {
    }

    public static boolean dissolve(ServerLevel level, BlockPos pos, CompositionData species,
                                   double moles, double temperature) {
        ElementTable table = ElementTableHolder.get();
        double concentration = ContentCell.molesPerVolume(table, species);
        if (concentration <= 0.0 || moles <= 0.0) {
            return false;
        }
        double volume = moles / concentration;
        SubstanceLiquidBlockEntity holder = level.getBlockEntity(pos)
                instanceof SubstanceLiquidBlockEntity liquid ? liquid : null;
        if (holder != null && holder.recovering()) {
            return false;
        }
        ContentField field = ContentField.get(level);
        ContentCell current = holder == null ? field.cell(pos) : holder.cell();
        if (current.empty()) {
            return Reservoir.dissolve(level, pos, species, volume, temperature);
        }
        double capacity = holder == null ? capacity(level, pos) : LiquidVolume.FULL;
        ContentCell.Transfer transfer = current.addAtTemperature(table, species, moles, volume,
                capacity, temperature);
        if (transfer.rejectedVolume() > 0.0 || transfer.cell() == current) {
            return false;
        }
        ContentCell mixed = transfer.cell();
        for (var phase : PhaseDistribution.of(table, mixed).phases()) {
            if (phase.amounts().containsKey(species)
                    && !Solubility.accepts(table, phase.amounts(), species, mixed.temperature())) {
                return false;
            }
        }
        if (holder != null) {
            holder.setCell(mixed);
        } else {
            field.put(pos, mixed);
            sync(level, pos);
        }
        return true;
    }

    public static ContentCell cell(ServerLevel level, BlockPos pos) {
        return ContentField.get(level).cell(pos);
    }

    public static boolean canHold(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            return !holder.recovering() && holder.cell().volume() < LiquidVolume.FULL;
        }
        return capacity(level, pos) > 0.0;
    }

    public static List<BlockPos> reachable(ServerLevel level, BlockPos start, int radius) {
        List<BlockPos> visited = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        ContentField field = ContentField.get(level);
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            visited.add(current);
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (seen.contains(next)) {
                    continue;
                }
                if (Math.abs(next.getX() - start.getX()) > radius
                        || Math.abs(next.getY() - start.getY()) > radius
                        || Math.abs(next.getZ() - start.getZ()) > radius) {
                    continue;
                }
                boolean passable = passable(level, next);
                if (!passable && field.cell(next).empty()) {
                    continue;
                }
                seen.add(next);
                if (passable) {
                    queue.add(next);
                } else {
                    visited.add(next);
                }
            }
        }
        return visited;
    }

    public static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SubstanceLiquidBlock) {
            return true;
        }
        if (ContentCapacity.free(level, pos)) {
            return true;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return true;
        }
        return AbsorbentSpec.Holder.match(state.getBlock()) != null;
    }

    public static double capacity(ServerLevel level, BlockPos pos) {
        return ContentCapacity.of(level, pos);
    }

    public static double ambient(ServerLevel level, BlockPos pos) {
        double temperature = FieldManager.temperatureAt(level, pos);
        return temperature > 0.0 ? temperature : FluidRules.get().temperature();
    }

    public static double add(ServerLevel level, BlockPos pos, CompositionData species,
                             double moles, double volume) {
        return add(level, pos, species, moles, volume, ambient(level, pos));
    }

    public static double add(ServerLevel level, BlockPos pos, CompositionData species,
                             double moles, double volume, double temperature) {
        double rejected = addBatch(level, pos, species, moles, volume, temperature);
        sync(level, pos);
        return rejected;
    }

    public static ContentCell insert(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (cell == null || cell.empty()) {
            return ContentCell.EMPTY;
        }
        ElementTable table = ElementTableHolder.get();
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            if (holder.recovering()) {
                return cell;
            }
            var plan = LiquidTransfer.plan(table, cell, holder.cell(), cell.volume(), LiquidVolume.FULL);
            if (plan == null) {
                return cell;
            }
            holder.receiveCell(plan.target());
            return plan.source();
        }
        double rejectedVolume = 0.0;
        Map<CompositionData, Double> rejected = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry
                : LiquidLayers.volumeShares(table, cell).entrySet()) {
            double moles = cell.moles().getOrDefault(entry.getKey(), 0.0);
            double volume = cell.volume() * entry.getValue();
            double left = add(level, pos, entry.getKey(), moles, volume,
                    cell.temperature(), SPILL_BUDGET);
            if (left > 1.0e-9) {
                rejectedVolume += left;
                rejected.merge(entry.getKey(),
                        moles * (left / Math.max(1.0e-9, volume)), Double::sum);
            }
        }
        sync(level, pos);
        return rejectedVolume > 0.0
                ? new ContentCell(rejectedVolume, rejected, cell.temperature())
                : ContentCell.EMPTY;
    }

    public static boolean insertExact(ServerLevel level, BlockPos pos, ContentCell cell,
                                      BooleanSupplier consume) {
        if (level == null || pos == null || cell == null || cell.empty() || consume == null
                || !level.hasChunkAt(pos)) {
            return false;
        }
        ContentField field = ContentField.get(level);
        ContentCell before = field.cell(pos);
        if (Reservoir.entryAt(level, pos) != null
                && (before.empty() || !waterlogged(level.getBlockState(pos)))) {
            return false;
        }
        if (before.empty() && waterlogged(level.getBlockState(pos))) {
            return false;
        }
        double capacity = capacity(level, pos);
        if (cell.volume() > capacity - before.volume()) {
            return false;
        }
        ContentCell after = LiquidTransfer.credit(ElementTableHolder.get(), before, cell);
        if (after == null || !consume.getAsBoolean()) {
            return false;
        }
        field.put(pos, after);
        clearWaterlogged(level, pos);
        sync(level, pos);
        return true;
    }

    static double addBatch(ServerLevel level, BlockPos pos, CompositionData species,
                           double moles, double volume, double temperature) {
        double rejected = add(level, pos, species, moles, volume, temperature, SPILL_BUDGET);
        if (rejected > 0.0) {
            double rejectedMoles = moles * Math.min(1.0, rejected / Math.max(1.0e-9, volume));
            ContentLedger.addEnvironment(level, rejectedMoles, rejected);
        }
        return rejected;
    }

    private static double add(ServerLevel level, BlockPos pos, CompositionData species,
                              double moles, double volume, double temperature, int budget) {
        if (species == null || species.empty() || moles <= 0.0 || !level.hasChunkAt(pos)
                || level.isOutsideBuildHeight(pos)) {
            return volume;
        }
        ElementTable table = ElementTableHolder.get();
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            if (holder.recovering()) {
                return volume;
            }
            ContentCell incoming = ContentCell.of(species, moles, volume, temperature);
            var plan = LiquidTransfer.plan(table, incoming, holder.cell(), volume, LiquidVolume.FULL);
            if (plan == null) {
                return volume;
            }
            holder.receiveCell(plan.target());
            return plan.source().volume();
        }
        ContentField field = ContentField.get(level);
        ContentCell current = field.cell(pos);
        if (Reservoir.entryAt(level, pos) != null
                && (current.empty() || !waterlogged(level.getBlockState(pos)))) {
            return volume;
        }
        if (current.empty() && waterlogged(level.getBlockState(pos))) {
            return volume;
        }
        ContentCell.Transfer transfer = current.addAtTemperature(table, species, moles, volume,
                capacity(level, pos), temperature);
        field.put(pos, transfer.cell());
        boolean waterloggable = level.getBlockState(pos).hasProperty(
                BlockStateProperties.WATERLOGGED);
        if (transfer.cell() != current) {
            clearWaterlogged(level, pos);
        }
        if (transfer.rejectedVolume() <= 0.0 || budget <= 0) {
            return transfer.rejectedVolume();
        }
        if (waterloggable) {
            return transfer.rejectedVolume();
        }
        double remaining = transfer.rejectedVolume();
        double rejectedMoles = transfer.rejectedMoles().getOrDefault(species, 0.0);
        for (Direction direction : SPILL_ORDER) {
            BlockPos next = pos.relative(direction);
            if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next) || !canHold(level, next)) {
                continue;
            }
            double ratio = remaining / transfer.rejectedVolume();
            remaining = add(level, next, species, rejectedMoles * ratio, remaining,
                    temperature, budget - 1);
            if (remaining <= 0.0) {
                return 0.0;
            }
        }
        return remaining;
    }

    static void displaceDetached(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (cell.empty()) {
            return;
        }
        ContentField field = ContentField.get(level);
        ContentCell current = field.cell(pos);
        ContentCell remaining = cell;
        var table = ElementTableHolder.get();
        if (table != null && (!current.empty() || !waterlogged(level.getBlockState(pos))
                && Reservoir.entryAt(level, pos) == null)) {
            var plan = LiquidTransfer.plan(table, cell, current, cell.volume(), capacity(level, pos));
            if (plan != null) {
                field.put(pos, plan.target());
                remaining = plan.source();
                clearWaterlogged(level, pos);
            }
        }
        if (!remaining.empty() && table != null) {
            remaining = distributeDisplaced(level, pos, remaining);
        }
        if (!remaining.empty()) {
            field.holdDisplaced(pos, remaining);
        }
        sync(level, pos);
    }

    public static void spill(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (cell.empty()) {
            return;
        }
        ContentField field = ContentField.get(level);
        field.put(pos, ContentCell.EMPTY);
        clearWaterlogged(level, pos);
        ContentCell remaining = distributeDisplaced(level, pos, cell);
        if (!remaining.empty()) {
            field.holdDisplaced(pos, remaining);
        }
        sync(level, pos);
    }

    private static ContentCell distributeDisplaced(ServerLevel level, BlockPos pos, ContentCell cell) {
        ContentCell remaining = cell;
        for (Direction direction : SPILL_ORDER) {
            if (remaining.empty()) {
                break;
            }
            BlockPos next = pos.relative(direction);
            if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next) || !canHold(level, next)) {
                continue;
            }
            remaining = insert(level, next, remaining);
        }
        return remaining;
    }

    private static double pendingCapacity(ServerLevel level, ContentField field, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) {
            return 0.0;
        }
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof SubstanceLiquidBlock
                || !state.getFluidState().isEmpty() && !field.nativeOwned(pos)
                || field.cell(pos).empty() && Reservoir.entryAt(level, pos) != null) {
            return 0.0;
        }
        return ContentCapacity.of(state, level, pos);
    }

    static void retryDisplaced(ServerLevel level) {
        ContentField field = ContentField.get(level);
        BlockPos first = field.nextDisplaced(DISPLACED_CURSOR.get(level));
        if (first == null) {
            DISPLACED_CURSOR.remove(level);
            return;
        }
        var table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        var updates = new TreeMap<BlockPos, ContentCell>();
        var overflow = new TreeMap<BlockPos, List<ContentCell>>();
        var pending = new TreeMap<BlockPos, List<ContentCell>>();
        var selected = new ArrayList<BlockPos>();
        var graph = new LiquidDisplacement();
        BlockPos pos = first;
        for (int i = 0; i < DISPLACED_BUDGET; i++) {
            DISPLACED_CURSOR.put(level, pos);
            if (level.hasChunkAt(pos)) {
                selected.add(pos);
                ContentCell part = field.displacedHead(pos);
                double capacity = pendingCapacity(level, field, pos);
                ContentCell current = field.cell(pos);
                if (capacity > current.volume()) {
                    var plan = LiquidTransfer.plan(table, part, current, part.volume(), capacity);
                    if (plan != null) {
                        updates.put(pos, plan.target());
                        part = plan.source();
                    }
                }
                if (!part.empty()) {
                    overflow.put(pos, List.of(part));
                    graph.supply(pos, part.volume());
                }
            }
            pos = field.nextDisplaced(pos);
            if (first.equals(pos)) {
                break;
            }
        }
        for (BlockPos source : overflow.keySet()) {
            for (Direction direction : SPILL_ORDER) {
                BlockPos target = source.relative(direction);
                if (!overflow.containsKey(target)) {
                    double capacity = pendingCapacity(level, field, target);
                    graph.outlet(source, target, capacity - updates.getOrDefault(target, field.cell(target)).volume());
                }
            }
        }
        graph.transfer(level, field, overflow, updates, pending, true);
        field.putAll(updates);
        for (BlockPos source : selected) {
            var rest = pending.get(source);
            field.settleDisplaced(source, rest == null ? ContentCell.EMPTY : rest.getFirst());
        }
        if (!updates.isEmpty()) {
            for (BlockPos target : updates.keySet()) {
                field.markTransport(level, target);
                clearWaterlogged(level, target);
            }
            sync(level, updates.keySet());
        }
    }

    public record LayerAccess(int index, double volume, Map<CompositionData, Double> amounts) {
        public LayerAccess {
            amounts = Collections.unmodifiableMap(new LinkedHashMap<>(amounts));
        }
    }

    public static List<LayerAccess> planLayerAccess(List<PhaseDistribution.Phase> phases,
                                                    double localY, double volume,
                                                    boolean allowNextLayer) {
        if (phases == null || phases.isEmpty() || volume <= 0.0) {
            return List.of();
        }
        int surface = -1;
        for (int index = 0; index < phases.size(); index++) {
            if (phases.get(index).volume() > VOLUME_EPSILON) {
                surface = index;
            }
        }
        if (surface < 0) {
            return List.of();
        }
        int target = layerAt(phases, localY);
        if (target < 0 || target > surface) {
            target = surface;
        }
        int deepest = allowNextLayer ? target : surface;
        double remaining = volume;
        List<LayerAccess> accesses = new ArrayList<>();
        for (int index = surface; index >= deepest; index--) {
            PhaseDistribution.Phase phase = phases.get(index);
            double available = phase.volume();
            if (available <= VOLUME_EPSILON) {
                continue;
            }
            double taken = Math.min(remaining, available);
            if (taken <= VOLUME_EPSILON) {
                break;
            }
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            double ratio = taken / available;
            for (Map.Entry<CompositionData, Double> entry : phase.amounts().entrySet()) {
                amounts.put(entry.getKey(), entry.getValue() * ratio);
            }
            accesses.add(new LayerAccess(index, taken, amounts));
            remaining -= taken;
            if (remaining <= VOLUME_EPSILON) {
                break;
            }
        }
        return List.copyOf(accesses);
    }

    public static ContentCell takeLayer(ServerLevel level, BlockPos pos, double localY,
                                       double volume) {
        return takeLayer(level, pos, localY, volume, false);
    }

    public static ContentCell takeLayer(ServerLevel level, BlockPos pos, double localY,
                                       double volume, boolean allowNextLayer) {
        ContentField field = ContentField.get(level);
        SubstanceLiquidBlockEntity holder = level.getBlockEntity(pos)
                instanceof SubstanceLiquidBlockEntity liquid ? liquid : null;
        if (holder != null && holder.recovering()) {
            return ContentCell.EMPTY;
        }
        ContentCell cell = holder == null ? field.cell(pos) : holder.cell();
        if (cell.empty() || volume <= 0.0) {
            return ContentCell.EMPTY;
        }
        if (allowNextLayer && volume >= cell.volume() && cell.volume() <= LiquidVolume.FULL) {
            if (holder != null) {
                return holder.drain(cell.volume());
            }
            field.put(pos, ContentCell.EMPTY);
            clearWaterlogged(level, pos);
            sync(level, pos);
            return cell;
        }
        List<PhaseDistribution.Phase> phases = PhaseDistribution.of(ElementTableHolder.get(), cell).phases();
        if (phases.size() <= 1) {
            return holder == null ? remove(level, pos, volume) : holder.drain(volume);
        }
        List<LayerAccess> plan = planLayerAccess(phases, localY, volume, allowNextLayer);
        if (plan.isEmpty()) {
            return ContentCell.EMPTY;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        double takenVolume = 0.0;
        for (LayerAccess access : plan) {
            takenVolume += access.volume();
            access.amounts().forEach((species, amount) -> amounts.merge(species, amount, Double::sum));
        }
        ContentCell remaining = cell.removeFraction(amounts, takenVolume);
        if (holder == null) {
            field.put(pos, remaining);
            clearWaterlogged(level, pos);
            sync(level, pos);
        } else {
            holder.setCell(remaining);
            if (remaining.empty()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        return new ContentCell(takenVolume, amounts, cell.temperature());
    }

    private static int layerAt(List<PhaseDistribution.Phase> phases, double localY) {
        double bottom = 0.0;
        for (int index = 0; index < phases.size(); index++) {
            bottom += phases.get(index).volume();
            if (localY <= bottom) {
                return index;
            }
        }
        return phases.size() - 1;
    }

    public static ContentCell remove(ServerLevel level, BlockPos pos, double volume) {
        ContentField field = ContentField.get(level);
        ContentCell current = field.cell(pos);
        if (current.empty() || volume <= 0.0) {
            return ContentCell.EMPTY;
        }
        double taken = Math.min(volume, current.volume());
        ContentCell remaining = current.remove(taken);
        ContentCell removed = new ContentCell(taken, scaled(current, taken / current.volume()),
                current.temperature());
        field.put(pos, remaining);
        clearWaterlogged(level, pos);
        sync(level, pos);
        return removed;
    }

    public static ContentCell takeSpecies(ServerLevel level, BlockPos pos,
                                          CompositionData species, double volume) {
        ContentField field = ContentField.get(level);
        ContentCell current = field.cell(pos);
        Double owned = current.moles().get(species);
        if (current.empty() || species == null || owned == null || owned <= 0.0
                || volume <= 0.0) {
            return ContentCell.EMPTY;
        }
        ElementTable table = ElementTableHolder.get();
        double available = current.volume()
                * LiquidLayers.volumeShare(table, current, species);
        double taken = Math.min(volume, available);
        if (taken <= 1.0e-9) {
            return ContentCell.EMPTY;
        }
        double moles = owned * (taken / available);
        ContentCell remaining = current.removeFraction(Map.of(species, moles), taken);
        field.put(pos, remaining);
        clearWaterlogged(level, pos);
        sync(level, pos);
        return ContentCell.of(species, moles, taken, current.temperature());
    }

    public static void restore(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (cell == null || cell.empty()) {
            return;
        }
        ContentField field = ContentField.get(level);
        ContentCell current = field.cell(pos);
        ElementTable table = ElementTableHolder.get();
        LiquidTransfer plan = table == null ? null
                : LiquidTransfer.plan(table, cell, current, cell.volume(), capacity(level, pos));
        ContentCell remaining = cell;
        if (plan != null) {
            field.put(pos, plan.target());
            clearWaterlogged(level, pos);
            remaining = plan.source();
        }
        if (!remaining.empty()) {
            ContentLedger.addEnvironment(level, remaining.totalMoles(), remaining.volume());
        }
        sync(level, pos);
    }

    static void clearWaterlogged(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED, false), 2);
        }
    }

    public static boolean waterlogged(BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED);
    }

    private static Map<CompositionData, Double> scaled(ContentCell cell, double ratio) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            double amount = entry.getValue() * ratio;
            if (amount > 0.0) {
                moles.put(entry.getKey(), amount);
            }
        }
        return moles;
    }

    public record Budgeted(List<LiquidLayers.Layer> kept, int dropped, double droppedVolume,
                           double droppedMoles) {
    }

    public static Budgeted budgetLayers(List<LiquidLayers.Layer> layers, int budget) {
        int limit = Math.max(1, budget);
        if (layers.size() <= limit) {
            return new Budgeted(List.copyOf(layers), 0, 0.0, 0.0);
        }
        List<Integer> order = new ArrayList<>(layers.size());
        for (int index = 0; index < layers.size(); index++) {
            order.add(index);
        }
        order.sort((first, second) -> {
            int byMoles = Double.compare(layers.get(second).moles(), layers.get(first).moles());
            return byMoles != 0 ? byMoles : Integer.compare(first, second);
        });
        Set<Integer> keep = new HashSet<>();
        for (int index = 0; index < limit; index++) {
            keep.add(order.get(index));
        }
        double droppedVolume = 0.0;
        double droppedMoles = 0.0;
        double keptMass = 0.0;
        for (int index = 0; index < layers.size(); index++) {
            LiquidLayers.Layer layer = layers.get(index);
            if (keep.contains(index)) {
                keptMass += layer.moles() * Math.max(1.0e-9, layer.density());
            } else {
                droppedVolume += layer.volume();
                droppedMoles += layer.moles();
            }
        }
        List<LiquidLayers.Layer> kept = new ArrayList<>(limit);
        for (int index = 0; index < layers.size(); index++) {
            if (!keep.contains(index)) {
                continue;
            }
            LiquidLayers.Layer layer = layers.get(index);
            double mass = layer.moles() * Math.max(1.0e-9, layer.density());
            double extra = keptMass > 1.0e-12
                    ? droppedVolume * mass / keptMass
                    : droppedVolume / limit;
            kept.add(new LiquidLayers.Layer(layer.species(), layer.amounts(), layer.moles(),
                    layer.volume() + extra, layer.density()));
        }
        return new Budgeted(List.copyOf(kept), layers.size() - limit, droppedVolume,
                droppedMoles);
    }

    private static void noteDropped(ServerLevel level, int dropped, int budget,
                                    double droppedVolume, double droppedMoles) {
        long now = level.getGameTime();
        PENDING_DROPPED.addAndGet(dropped);
        if (now - LAST_DROP_LOG < 200) {
            return;
        }
        LAST_DROP_LOG = now;
        Elesora.LOGGER.info("liquid sync: merged {} dropped layers into kept layers by mass "
                        + "share over budget {} (volume {}, moles {}, dimension {})",
                PENDING_DROPPED.getAndSet(0), budget, droppedVolume, droppedMoles,
                level.dimension().location());
    }

    public static void sync(ServerLevel level, BlockPos center) {
        sync(level, List.of(center));
    }

    static void sync(ServerLevel level, Collection<BlockPos> centers) {
        if (centers == null || centers.isEmpty()) {
            return;
        }
        for (BlockPos center : centers) {
            NativeLiquidBridge.refreshNativeProjection(level, center);
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level) {
                continue;
            }
            BlockPos playerPos = player.blockPosition();
            if (centers.stream().anyMatch(center -> center.distSqr(playerPos) <= 64.0 * 64.0)) {
                requestPlayerSync(player);
            }
        }
    }

    public static void requestPlayerSync(ServerPlayer player) {
        if (player.level() instanceof ServerLevel level) {
            PENDING_SYNC.computeIfAbsent(level, ignored -> new HashSet<>()).add(player);
        }
    }

    static void flushSync(ServerLevel level) {
        Set<ServerPlayer> players = PENDING_SYNC.remove(level);
        if (players == null || players.isEmpty()) {
            return;
        }
        Map<BlockPos, ContentCell> snapshot = ContentField.get(level).snapshot();
        for (ServerPlayer player : players) {
            if (player.level() == level && player.connection != null) {
                sendPlayerSnapshot(level, player, snapshot);
            }
        }
    }

    private static void sendPlayerSnapshot(ServerLevel level, ServerPlayer player,
                                           Map<BlockPos, ContentCell> snapshot) {
        ElementTable table = ElementTableHolder.get();
        List<LiquidFieldPayload.Cell> cells = new ArrayList<>();
        for (BlockPos pos : syncPositions(snapshot, List.of(player.blockPosition()))) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            ContentCell cell = snapshot.get(pos);
            int tint = table == null ? 0xB8C6D9
                    : LiquidProperties.of(table, cell.mixture(), cell.temperature()).tint();
            List<LiquidFieldPayload.Layer> layers = new ArrayList<>();
            int dropped = 0;
            double droppedVolume = 0.0;
            double droppedMoles = 0.0;
            if (table != null) {
                List<LiquidLayers.Layer> derived = LiquidLayers.of(table, cell);
                Budgeted budgeted = budgetLayers(derived, Config.LIQUID_LAYER_BUDGET.get());
                dropped = budgeted.dropped();
                droppedVolume = budgeted.droppedVolume();
                droppedMoles = budgeted.droppedMoles();
                for (LiquidLayers.Layer layer : budgeted.kept()) {
                    int layerTint = LiquidProperties.of(table,
                            new ContentCell(layer.volume(), layer.amounts(),
                                    cell.temperature()).mixture()).tint();
                    layers.add(new LiquidFieldPayload.Layer((float) layer.volume(), layerTint));
                }
            }
            if (layers.isEmpty()) {
                layers.add(new LiquidFieldPayload.Layer((float) cell.volume(), tint));
            }
            if (dropped > 0) {
                noteDropped(level, dropped, Config.LIQUID_LAYER_BUDGET.get(), droppedVolume,
                        droppedMoles);
            }
            cells.add(new LiquidFieldPayload.Cell(pos.getX(), pos.getY(), pos.getZ(),
                    (float) cell.volume(), tint, List.copyOf(layers),
                    LiquidEntitySupport.anchoredWater(level, cell)));
        }
        LiquidFieldPayload payload = new LiquidFieldPayload(List.copyOf(cells));
        PacketDistributor.sendToPlayer(player, payload);
    }

    static List<BlockPos> syncPositions(Map<BlockPos, ContentCell> snapshot,
                                        Collection<BlockPos> centers) {
        Set<BlockPos> ordered = new TreeSet<>(centers);
        Map<BlockPos, List<BlockPos>> buckets = new HashMap<>();
        for (BlockPos center : ordered) {
            BlockPos bucket = new BlockPos(Math.floorDiv(center.getX(), 64),
                    Math.floorDiv(center.getY(), 64), Math.floorDiv(center.getZ(), 64));
            buckets.computeIfAbsent(bucket, ignored -> new ArrayList<>()).add(center);
        }
        List<BlockPos> selected = new ArrayList<>();
        for (Map.Entry<BlockPos, ContentCell> entry : snapshot.entrySet()) {
            if (entry.getValue().moles().isEmpty()) {
                continue;
            }
            if (nearAny(entry.getKey(), buckets)) {
                selected.add(entry.getKey());
            }
        }
        return List.copyOf(selected);
    }

    private static boolean nearAny(BlockPos pos, Map<BlockPos, List<BlockPos>> buckets) {
        int x = Math.floorDiv(pos.getX(), 64);
        int y = Math.floorDiv(pos.getY(), 64);
        int z = Math.floorDiv(pos.getZ(), 64);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    List<BlockPos> centers = buckets.get(new BlockPos(x + dx, y + dy, z + dz));
                    if (centers == null) {
                        continue;
                    }
                    for (BlockPos center : centers) {
                        if (pos.distSqr(center) <= 64.0 * 64.0) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public static boolean mix(ServerLevel level, BlockPos from, BlockPos to, double fraction) {
        if (!level.hasChunkAt(from) || !level.hasChunkAt(to) || from.equals(to) || !Double.isFinite(fraction) || fraction <= 0.0) {
            return false;
        }
        ContentField field = ContentField.get(level);
        ContentCell source = field.cell(from);
        ContentCell target = field.cell(to);
        var plan = LiquidTransfer.plan(ElementTableHolder.get(), source, target,
                source.volume() * fraction, capacity(level, to));
        if (plan == null) {
            return false;
        }
        field.put(from, plan.source());
        field.put(to, plan.target());
        if (plan.source().empty()) {
            clearWaterlogged(level, from);
        }
        clearWaterlogged(level, to);
        sync(level, List.of(from, to));
        return true;
    }

}

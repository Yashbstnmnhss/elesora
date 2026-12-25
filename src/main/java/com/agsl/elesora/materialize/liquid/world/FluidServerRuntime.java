package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.compat.ConcreteCompat;
import com.agsl.elesora.materialize.liquid.compat.FireCompat;
import com.agsl.elesora.materialize.liquid.compat.LavaCompat;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewPayload;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.WeakHashMap;

public final class FluidServerRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger("elesora-fluid-v1");
    private static final int WORLDGEN_BLOCK_BUDGET = 1024;
    private static final Direction[] SPILL_ORDER = {
            Direction.DOWN, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST, Direction.UP
    };
    private static final Map<ServerLevel, State> ACTIVE = new WeakHashMap<>();
    private static final Map<MinecraftServer, ServerMode> MODES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_SYNC_CHUNK = new WeakHashMap<>();

    private FluidServerRuntime() {
    }

    public enum ServerMode {
        FINITE_NEW,
        FINITE_EXISTING,
        LEGACY
    }

    public record Status(boolean active, int cells, long transactionId, int managedCells,
                         long ruleHash) {
    }

    private static final class State {
        private final FluidWorldSavedData data;
        private final Set<BlockPos> managed = new TreeSet<>();
        private final CompositionData primaryWater;
        private final Set<CompositionData> waterLikeSpecies;
        private boolean projectAll = true;
        private boolean viewDirty = true;
        private long ticks;

        private State(FluidWorldSavedData data, CompositionData primaryWater,
                      Set<CompositionData> waterLikeSpecies) {
            this.data = data;
            this.primaryWater = primaryWater;
            this.waterLikeSpecies = waterLikeSpecies == null ? Set.of() : Set.copyOf(waterLikeSpecies);
        }

        private Status status() {
            return new Status(true, data.world().size(), data.world().lastAppliedTransaction(),
                    managed.size(), data.metadata().ruleHash());
        }
    }

    public static ServerMode mode(ServerLevel level) {
        return level == null ? ServerMode.LEGACY : mode(level.getServer());
    }

    public static ServerMode mode(MinecraftServer server) {
        if (server == null) {
            return ServerMode.LEGACY;
        }
        synchronized (MODES) {
            ServerMode existing = MODES.get(server);
            if (existing != null) {
                return existing;
            }
            ServerMode computed = modeForRoot(server.getWorldPath(LevelResource.ROOT));
            MODES.put(server, computed);
            return computed;
        }
    }

    public static ServerMode modeForRoot(Path root) {
        if (root == null) {
            return ServerMode.LEGACY;
        }
        LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(root);
        if (inspection.requiresRejection()) {
            return ServerMode.LEGACY;
        }
        if (Files.isRegularFile(root.resolve("data")
                .resolve(FluidWorldSavedData.NAME + ".dat"))) {
            return ServerMode.FINITE_EXISTING;
        }
        return ServerMode.FINITE_NEW;
    }

    public static boolean deferOldChain(ServerLevel level) {
        return level != null && (ACTIVE.containsKey(level)
                || mode(level) != ServerMode.LEGACY);
    }

    public static void onChunkLoaded(ServerLevel level, ChunkPos pos) {
        WorldgenWaterInitializer.onChunkLoaded(level, pos);
    }

    public static void onChunkUnloaded(ServerLevel level, ChunkPos pos) {
        WorldgenWaterInitializer.onChunkUnloaded(level, pos);
    }

    public static void onServerStarted(MinecraftServer server) {
        if (server == null) {
            return;
        }
        ServerMode serverMode = mode(server);
        if (serverMode == ServerMode.LEGACY) {
            LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(
                    server.getWorldPath(LevelResource.ROOT));
            for (ServerLevel level : server.getAllLevels()) {
                LOGGER.warn("fluid v1 inactive for legacy world {}: {}",
                        level.dimension().location(), inspection.warning());
            }
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            LOGGER.error("fluid v1 cannot resolve water species from rules anchor");
            return;
        }
        Set<CompositionData> waterLike = Set.of(water);
        for (ServerLevel level : server.getAllLevels()) {
            try {
                Status status = enable(level, water, waterLike);
                LOGGER.info("fluid v1 default finite: mode={} dimension={} cells={} transaction={}",
                        serverMode, level.dimension().location(), status.cells(),
                        status.transactionId());
            } catch (RuntimeException error) {
                LOGGER.error("fluid v1 refused world {}", level.dimension().location(), error);
            }
        }
    }

    public static void onServerStopped(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            ACTIVE.remove(level);
            WorldgenWaterInitializer.clear(level);
        }
        synchronized (MODES) {
            MODES.remove(server);
        }
        LAST_SYNC_CHUNK.clear();
    }

    public static boolean hasSavedData(ServerLevel level) {
        Path folder = DimensionType.getStorageFolder(level.dimension(),
                level.getServer().getWorldPath(LevelResource.ROOT));
        return Files.isRegularFile(folder.resolve("data").resolve(FluidWorldSavedData.NAME + ".dat"));
    }

    public static Status enable(ServerLevel level) {
        return enable(level, null, Set.of());
    }

    public static Status enable(ServerLevel level, CompositionData primaryWater,
                                Set<CompositionData> waterLikeSpecies) {
        if (level == null) {
            throw new IllegalArgumentException("Fluid runtime requires a server level");
        }
        State existing = ACTIVE.get(level);
        if (existing != null) {
            return existing.status();
        }
        Path root = level.getServer().getWorldPath(LevelResource.ROOT);
        LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(root);
        if (inspection.requiresRejection()) {
            throw new IllegalStateException(inspection.warning());
        }
        FluidWorldSavedData data = FluidWorldSavedData.get(level);
        return activate(level, data, primaryWater, waterLikeSpecies);
    }

    public static Status activate(ServerLevel level, FluidWorldSavedData data,
                                  CompositionData primaryWater,
                                  Set<CompositionData> waterLikeSpecies) {
        if (level == null || data == null) {
            throw new IllegalArgumentException("Fluid runtime requires a server level and data");
        }
        State existing = ACTIVE.get(level);
        if (existing != null) {
            return existing.status();
        }
        if (!data.metadata().current()) {
            throw new IllegalStateException("Unsupported fluid v1 metadata in "
                    + level.dimension().location());
        }
        CompositionData resolvedWater = primaryWater;
        Set<CompositionData> resolvedWaterLike = waterLikeSpecies == null
                ? Set.of() : Set.copyOf(waterLikeSpecies);
        if (resolvedWater == null || resolvedWater.empty()) {
            CompositionData rulesWater = WaterSpecies.fromRules();
            if (!rulesWater.empty()) {
                resolvedWater = rulesWater;
                if (resolvedWaterLike.isEmpty()) {
                    resolvedWaterLike = Set.of(rulesWater);
                }
            }
        }
        State state = new State(data, resolvedWater, resolvedWaterLike);
        ACTIVE.put(level, state);
        LOGGER.info("fluid v1 enabled: dimension={} cells={} transaction={} ruleHash={}",
                level.dimension().location(), data.world().size(),
                data.world().lastAppliedTransaction(), data.metadata().ruleHash());
        return state.status();
    }

    public static void disable(ServerLevel level) {
        if (level != null) {
            ACTIVE.remove(level);
        }
    }

    public static boolean active(ServerLevel level) {
        return level != null && ACTIVE.containsKey(level);
    }

    public static boolean manages(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        State state = ACTIVE.get(level);
        return state != null && state.managed.contains(pos);
    }

    public static CompositionData primaryWater(ServerLevel level) {
        State state = level == null ? null : ACTIVE.get(level);
        return state == null || state.primaryWater == null ? CompositionData.EMPTY : state.primaryWater;
    }

    public static Set<CompositionData> waterLikeSpecies(ServerLevel level) {
        State state = level == null ? null : ACTIVE.get(level);
        return state == null ? Set.of() : state.waterLikeSpecies;
    }

    public static FluidContent cell(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return FluidContent.EMPTY;
        }
        State state = ACTIVE.get(level);
        return state == null ? FluidContent.EMPTY : state.data.world().cell(pos);
    }

    public static Map<BlockPos, FluidContent> snapshot(ServerLevel level) {
        State state = level == null ? null : ACTIVE.get(level);
        return state == null ? Map.of() : state.data.world().snapshot();
    }

    public static void reproject(ServerLevel level, BlockPos pos) {
        State state = level == null ? null : ACTIVE.get(level);
        if (state == null || pos == null || state.data.world().cell(pos).empty()) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                Set.of(pos), state.primaryWater, state.waterLikeSpecies);
        state.viewDirty = true;
    }

    private static void extinguishFireAt(ServerLevel level, BlockPos pos, State state) {
        if (!(level.getBlockState(pos).getBlock() instanceof BaseFireBlock)) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next)) {
                continue;
            }
            FluidContent content = state.data.world().cell(next);
            if (content.empty()) {
                continue;
            }
            AqueousView view = AqueousView.of(table, content, state.waterLikeSpecies,
                    state.primaryWater, FluidRules.get().v1().aqueous());
            if (view.extinguishesFire() && FireCompat.extinguish(level, pos)) {
                return;
            }
        }
    }

    public static void onBlockChanged(ServerLevel level, BlockPos pos) {
        State state = level == null ? null : ACTIVE.get(level);
        if (state == null || pos == null || !level.hasChunkAt(pos)
                || level.isOutsideBuildHeight(pos)) {
            return;
        }
        BlockPos at = pos.immutable();
        FluidContent content = state.data.world().cell(at);
        if (content.empty()) {
            extinguishFireAt(level, at, state);
            if (state.managed.remove(at)) {
                state.viewDirty = true;
            }
            return;
        }
        BlockState current = level.getBlockState(at);
        double capacity = LiquidGeometry.capacity(current, level, at);
        if (capacity <= 0.0) {
            state.data.commit(Map.of(at, FluidContent.EMPTY));
            state.managed.remove(at);
            state.viewDirty = true;
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                Set.of(at), state.primaryWater, state.waterLikeSpecies);
        state.viewDirty = true;
    }

    public static boolean tick(ServerLevel level) {
        State state = ACTIVE.get(level);
        if (state == null) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return true;
        }
        LiquidWorld world = state.data.world();
        if (state.primaryWater != null && !state.primaryWater.empty()) {
            Map<BlockPos, FluidContent> generated = WorldgenWaterInitializer.nextBatch(
                    level, table, state.primaryWater, world, WORLDGEN_BLOCK_BUDGET);
            if (!generated.isEmpty()) {
                state.data.commit(generated);
                state.projectAll = false;
                state.viewDirty = true;
                LiquidLevelProjection.project(level, table, world, state.managed,
                        generated.keySet(), state.primaryWater, state.waterLikeSpecies);
            }
        }
        if (state.projectAll) {
            state.projectAll = false;
            if (!world.snapshot().isEmpty()) {
                LiquidLevelProjection.project(level, table, world, state.managed,
                        world.snapshot().keySet(), state.primaryWater, state.waterLikeSpecies);
            }
        }
        if (world.size() > 0) {
            LiquidFlowSystem.Geometry geometry = new LiquidFlowSystem.Geometry() {
                @Override
                public double capacity(BlockPos pos) {
                    if (pos == null || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                        return 0.0;
                    }
                    BlockState blockState = level.getBlockState(pos);
                    if ((WorldgenWaterInitializer.isMainFluid(blockState.getFluidState())
                            || blockState.getBlock() instanceof LiquidBlock
                            && !(blockState.getBlock() instanceof SubstanceLiquidBlock))
                            && world.cell(pos).empty()) {
                        return 0.0;
                    }
                    return LiquidGeometry.capacity(blockState, level, pos);
                }

                @Override
                public double capacityFor(BlockPos pos, FluidContent content, ElementTable contentTable) {
                    if (pos == null || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                        return 0.0;
                    }
                    BlockState blockState = level.getBlockState(pos);
                    if ((WorldgenWaterInitializer.isMainFluid(blockState.getFluidState())
                            || blockState.getBlock() instanceof LiquidBlock
                            && !(blockState.getBlock() instanceof SubstanceLiquidBlock))
                            && world.cell(pos).empty()) {
                        return 0.0;
                    }
                    return LiquidGeometry.capacityFor(contentTable, content, blockState, level, pos);
                }

                @Override
                public double surfaceElevation(BlockPos pos, double volume, double capacity,
                                               FluidContent content, ElementTable contentTable) {
                    if (pos == null || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                        return pos == null ? 0.0 : pos.getY();
                    }
                    BlockState blockState = level.getBlockState(pos);
                    return pos.getY() + LiquidGeometry.surfaceElevation(blockState, level, pos,
                            volume, capacity, 1.0);
                }

                @Override
                public double flowScale(BlockPos pos, FluidContent content, ElementTable contentTable) {
                    if (contentTable == null || content == null || content.empty()) {
                        return 1.0;
                    }
                    FluidProperties properties = FluidProperties.of(contentTable, content);
                    if (!properties.hot()) {
                        return 1.0;
                    }
                    double viscosity = Math.max(1.0, properties.viscosity());
                    if (viscosity <= 1500.0) {
                        return 1.0;
                    }
                    return Math.max(0.05, Math.min(1.0, 1000.0 / viscosity));
                }

                @Override
                public boolean contained(BlockPos pos) {
                    if (pos == null || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                        return false;
                    }
                    double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
                    return capacity > 0.0 && capacity < LiquidGeometry.fullVolume() - 1.0e-9;
                }

                @Override
                public boolean sealed(BlockPos pos) {
                    if (pos == null || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                        return false;
                    }
                    return LiquidGeometry.sealed(level.getBlockState(pos));
                }

                @Override
                public double openFraction(BlockPos from, BlockPos to) {
                    if (from == null || to == null) {
                        return 1.0;
                    }
                    int dx = Integer.signum(to.getX() - from.getX());
                    int dy = Integer.signum(to.getY() - from.getY());
                    int dz = Integer.signum(to.getZ() - from.getZ());
                    if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) {
                        return 1.0;
                    }
                    net.minecraft.core.Direction direction = net.minecraft.core.Direction.fromDelta(dx, dy, dz);
                    if (direction == null) {
                        return 1.0;
                    }
                    double fromOpen = LiquidGeometry.openFraction(level.getBlockState(from), level,
                            from, direction);
                    if (fromOpen <= 0.0) {
                        return 0.0;
                    }
                    double toOpen = LiquidGeometry.openFraction(level.getBlockState(to), level,
                            to, direction.getOpposite());
                    return Math.min(fromOpen, toOpen);
                }
            };
            LiquidWorldTicker.Step step = state.data.tick(table, geometry);
            if (step.changed()) {
                state.viewDirty = true;
                LiquidLevelProjection.project(level, table, world, state.managed,
                        step.changedPositions(), state.primaryWater, state.waterLikeSpecies);
                for (BlockPos changed : step.changedPositions()) {
                    if (!world.cell(changed).empty()) {
                        ConcreteCompat.hardenAround(level, changed);
                    }
                }
                if (LavaCompat.tick(level, table, step.changedPositions()) > 0) {
                    state.viewDirty = true;
                }
            }
            if (PressureCompat.tick(level, table, state.data) > 0) {
                state.viewDirty = true;
            }
            Set<BlockPos> evaporated = LiquidEvaporation.tick(level, table, state.data);
            if (!evaporated.isEmpty()) {
                state.viewDirty = true;
                LiquidLevelProjection.project(level, table, world, state.managed,
                        evaporated, state.primaryWater, state.waterLikeSpecies);
            }
            if (++state.ticks % 40L == 0L) {
                Set<BlockPos> condensed = LiquidCondensation.tick(level, table, state.data);
                if (!condensed.isEmpty()) {
                    state.viewDirty = true;
                    LiquidLevelProjection.project(level, table, world, state.managed,
                            condensed, state.primaryWater, state.waterLikeSpecies);
                }
            }
            Set<BlockPos> reacted = LiquidAnchorReaction.tick(level, table, state.data);
            if (!reacted.isEmpty()) {
                state.viewDirty = true;
                LiquidLevelProjection.project(level, table, world, state.managed,
                        reacted, state.primaryWater, state.waterLikeSpecies);
            }
        }
        if (state.viewDirty) {
            syncAll(level, state);
        }
        for (ServerPlayer player : level.players()) {
            long chunk = new ChunkPos(player.blockPosition()).toLong();
            Long previous = LAST_SYNC_CHUNK.put(player, chunk);
            if (previous == null || previous != chunk) {
                syncViews(level, player);
            }
        }
        return true;
    }

    public static void commit(ServerLevel level, Map<BlockPos, FluidContent> next) {
        State state = requireActive(level);
        state.data.commit(next);
        state.viewDirty = true;
        ElementTable table = ElementTableHolder.get();
        if (table != null && next != null && !next.isEmpty()) {
            state.projectAll = false;
            LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                    next.keySet(), state.primaryWater, state.waterLikeSpecies);
            for (BlockPos pos : next.keySet()) {
                if (!state.data.world().cell(pos).empty()) {
                    ConcreteCompat.hardenAround(level, pos);
                }
            }
            if (LavaCompat.tick(level, table, next.keySet()) > 0) {
                state.viewDirty = true;
            }
        }
        if (state.viewDirty) {
            syncAll(level, state);
        }
    }

    public static boolean clearCell(ServerLevel level, BlockPos pos) {
        State state = level == null ? null : ACTIVE.get(level);
        if (state == null || pos == null || state.data.world().cell(pos).empty()) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        state.data.commit(Map.of(pos.immutable(), FluidContent.EMPTY));
        state.viewDirty = true;
        if (table != null) {
            LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                    Set.of(pos.immutable()), state.primaryWater, state.waterLikeSpecies);
            syncAll(level, state);
        }
        return true;
    }

    public static FluidContent place(ServerLevel level, BlockPos pos, FluidContent content) {
        State state = level == null ? null : ACTIVE.get(level);
        ElementTable table = ElementTableHolder.get();
        if (state == null || pos == null || table == null || content == null || content.empty()) {
            return content == null ? FluidContent.EMPTY : content;
        }
        FluidContent remaining = content;
        Map<BlockPos, FluidContent> changes = new TreeMap<>();
        java.util.List<BlockPos> candidates = new java.util.ArrayList<>();
        candidates.add(pos.immutable());
        BlockState targetState = level.getBlockState(pos);
        double targetCapacity = LiquidGeometry.capacityFor(table, content, targetState, level, pos);
        double targetVolume = VolumeModel.volume(table, state.data.world().cell(pos));
        boolean spill = !LiquidGeometry.sealed(targetState) && targetCapacity > 1.0e-9
                && (targetCapacity >= LiquidGeometry.fullVolume() - 1.0e-9
                || targetCapacity - targetVolume <= 1.0e-9);
        if (spill) {
            for (Direction direction : SPILL_ORDER) {
                candidates.add(pos.relative(direction).immutable());
            }
        }
        for (BlockPos candidate : candidates) {
            if (remaining.empty()) {
                break;
            }
            if (!level.hasChunkAt(candidate) || level.isOutsideBuildHeight(candidate)) {
                continue;
            }
            BlockState stateAt = level.getBlockState(candidate);
            if (!candidate.equals(pos) && LiquidGeometry.sealed(stateAt)) {
                continue;
            }
            double capacity = LiquidGeometry.capacityFor(table, content, stateAt, level, candidate);
            if (!(capacity > 0.0)) {
                continue;
            }
            FluidContent current = changes.getOrDefault(candidate,
                    state.data.world().cell(candidate));
            if (stateAt.getBlock() instanceof LiquidBlock
                    && !(stateAt.getBlock() instanceof SubstanceLiquidBlock)
                    && current.empty()) {
                continue;
            }
            double free = capacity - VolumeModel.volume(table, current);
            if (!(free > 1.0e-9)) {
                continue;
            }
            double movable = Math.min(VolumeModel.volume(table, remaining), free);
            if (!(movable > 1.0e-12)) {
                continue;
            }
            LiquidTransfer.Split split = LiquidTransfer.split(table, remaining, movable);
            if (split.portion().empty()) {
                continue;
            }
            FluidContent next = LiquidTransfer.credit(table, current, split.portion(), capacity);
            if (next == null) {
                continue;
            }
            changes.put(candidate, next);
            remaining = split.remaining();
        }
        if (!changes.isEmpty()) {
            state.data.commit(changes);
            state.viewDirty = true;
            LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                    changes.keySet(), state.primaryWater, state.waterLikeSpecies);
            for (BlockPos changed : changes.keySet()) {
                if (!state.data.world().cell(changed).empty()) {
                    ConcreteCompat.hardenAround(level, changed);
                }
            }
            if (LavaCompat.tick(level, table, changes.keySet()) > 0) {
                state.viewDirty = true;
            }
            if (state.viewDirty) {
                syncAll(level, state);
            }
        }
        return remaining;
    }

    public static boolean spill(ServerLevel level, BlockPos pos, FluidContent content) {
        State state = ACTIVE.get(level);
        ElementTable table = ElementTableHolder.get();
        if (state == null || pos == null || table == null || content == null || content.empty()) {
            return false;
        }
        Map<BlockPos, FluidContent> changes = new TreeMap<>();
        changes.put(pos.immutable(), FluidContent.EMPTY);
        FluidContent remaining = content;
        for (Direction direction : SPILL_ORDER) {
            if (remaining.empty()) {
                break;
            }
            BlockPos next = pos.relative(direction);
            if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next)) {
                continue;
            }
            double capacity = LiquidGeometry.capacity(level.getBlockState(next), level, next);
            if (!(capacity > 0.0)) {
                continue;
            }
            FluidContent current = state.data.world().cell(next);
            double free = capacity - VolumeModel.volume(table, current);
            if (!(free > 1.0e-12)) {
                continue;
            }
            double movable = Math.min(VolumeModel.volume(table, remaining), free);
            LiquidTransfer.Split split = LiquidTransfer.split(table, remaining, movable);
            if (split.portion().empty()) {
                continue;
            }
            FluidContent nextContent = LiquidTransfer.credit(table, current, split.portion(), capacity);
            if (nextContent == null) {
                continue;
            }
            changes.put(next.immutable(), nextContent);
            remaining = split.remaining();
        }
        if (!remaining.empty()) {
            for (Map.Entry<CompositionData, Double> entry : remaining.amounts().entrySet()) {
                if (entry.getValue() > 0.0) {
                    double speciesVolume = VolumeModel.volume(table,
                            Map.of(entry.getKey(), entry.getValue()));
                    ContentLedger.addEnvironment(level, entry.getKey(), entry.getValue(),
                            speciesVolume);
                }
            }
        }
        state.data.commit(changes);
        state.viewDirty = true;
        LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                changes.keySet(), state.primaryWater, state.waterLikeSpecies);
        return true;
    }

    public static void clear(ServerLevel level) {
        State state = ACTIVE.get(level);
        if (state == null) {
            return;
        }
        LiquidLevelProjection.clearManaged(level, state.managed);
        state.data.clear();
        WorldgenWaterInitializer.clear(level);
        state.projectAll = true;
        state.viewDirty = true;
    }

    public static void syncViews(ServerLevel level, ServerPlayer player) {
        State state = ACTIVE.get(level);
        if (state == null || player == null || player.connection == null) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos center = player.blockPosition();
        int viewDistance = Math.max(4, level.getServer().getPlayerList().getViewDistance());
        int radius = Math.max(64, Math.min(256, viewDistance * 16));
        int vertical = Math.max(32, Math.min(128, radius / 2));
        Map<BlockPos, FluidContent> near = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : state.data.world().snapshot().entrySet()) {
            BlockPos pos = entry.getKey();
            if (Math.abs(pos.getX() - center.getX()) <= radius
                    && Math.abs(pos.getZ() - center.getZ()) <= radius
                    && Math.abs(pos.getY() - center.getY()) <= vertical) {
                near.put(pos, entry.getValue());
            }
        }
        LiquidView view = LiquidViewBuilder.build(table, near, state.waterLikeSpecies,
                state.primaryWater, LiquidGeometry.forLevel(level));
        PacketDistributor.sendToPlayer(player, new LiquidViewPayload(view));
    }

    private static void syncAll(ServerLevel level, State state) {
        var players = level.players();
        if (players.isEmpty()) {
            return;
        }
        for (ServerPlayer player : players) {
            syncViews(level, player);
        }
        state.viewDirty = false;
    }

    public static Status status(ServerLevel level) {
        State state = ACTIVE.get(level);
        if (state == null) {
            return new Status(false, 0, 0, 0, 0);
        }
        return state.status();
    }

    private static State requireActive(ServerLevel level) {
        State state = ACTIVE.get(level);
        if (state == null) {
            throw new IllegalStateException("Fluid v1 runtime is not active in "
                    + (level == null ? "null" : level.dimension().location()));
        }
        return state;
    }
}

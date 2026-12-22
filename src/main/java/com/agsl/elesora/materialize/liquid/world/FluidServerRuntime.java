package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

public final class FluidServerRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger("elesora-fluid-v1");
    private static final Map<ServerLevel, State> ACTIVE = new WeakHashMap<>();

    private FluidServerRuntime() {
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

    public static void onServerStarted(MinecraftServer server) {
        if (server == null) {
            return;
        }
        LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(
                server.getWorldPath(LevelResource.ROOT));
        for (ServerLevel level : server.getAllLevels()) {
            if (hasSavedData(level)) {
                try {
                    enable(level);
                } catch (RuntimeException error) {
                    LOGGER.error("fluid v1 refused world {}", level.dimension().location(), error);
                }
            } else if (inspection.requiresRejection()) {
                LOGGER.warn("fluid v1 inactive for legacy world {}: {}",
                        level.dimension().location(), inspection.warning());
            }
        }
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
        State state = new State(data, primaryWater, waterLikeSpecies);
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

    public static FluidContent cell(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return FluidContent.EMPTY;
        }
        State state = ACTIVE.get(level);
        return state == null ? FluidContent.EMPTY : state.data.world().cell(pos);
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
        if (state.projectAll) {
            state.projectAll = false;
            if (!world.snapshot().isEmpty()) {
                LiquidLevelProjection.project(level, table, world, state.managed,
                        world.snapshot().keySet(), state.primaryWater, state.waterLikeSpecies);
            }
        }
        if (world.size() == 0) {
            return true;
        }
        LiquidWorldTicker.Step step = state.data.tick(table, LiquidGeometry.forLevel(level));
        if (step.changed()) {
            LiquidLevelProjection.project(level, table, world, state.managed,
                    step.changedPositions(), state.primaryWater, state.waterLikeSpecies);
        }
        return true;
    }

    public static void commit(ServerLevel level, Map<BlockPos, FluidContent> next) {
        State state = requireActive(level);
        state.data.commit(next);
        ElementTable table = ElementTableHolder.get();
        if (table != null && next != null && !next.isEmpty()) {
            state.projectAll = false;
            LiquidLevelProjection.project(level, table, state.data.world(), state.managed,
                    next.keySet(), state.primaryWater, state.waterLikeSpecies);
        }
    }

    public static void clear(ServerLevel level) {
        State state = ACTIVE.get(level);
        if (state == null) {
            return;
        }
        LiquidLevelProjection.clearManaged(level, state.managed);
        state.data.clear();
        state.projectAll = true;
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

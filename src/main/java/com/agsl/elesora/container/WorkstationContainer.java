package com.agsl.elesora.container;

import com.agsl.elesora.materialize.liquid.ContentCell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Optional;

public final class WorkstationContainer {
    private WorkstationContainer() {
    }

    public static boolean supports(ServerLevel level, BlockPos pos) {
        return ContainerSpace.isContainer(level, pos);
    }

    public static Optional<ContainerKind> kind(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return Optional.empty();
        }
        return ContainerResolver.resolve(level.getBlockState(pos));
    }

    public static String spaceId(BlockPos pos) {
        return ContainerSpace.of(pos);
    }

    public static ContentCell get(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return ContentCell.EMPTY;
        }
        return ContainerStateSavedData.get(level).state(ContainerSpace.of(pos));
    }

    public static boolean set(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (level == null || pos == null || cell == null || cell.empty()) {
            return false;
        }
        String id = ContainerSpace.of(pos);
        ContainerSpace.Scan scan = ContainerSpace.scan(level, pos, id);
        if (scan == ContainerSpace.Scan.FAILED) {
            ContainerSpace.warn("container state discarded after failed re-scan: " + id);
            return false;
        }
        ContainerStateSavedData.get(level).put(id, cell);
        return true;
    }

    public static boolean clear(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        ContainerStateSavedData.get(level).remove(ContainerSpace.of(pos));
        return true;
    }

    public static ThermoSystem system(ServerLevel level, BlockPos pos, Ambient ambient) {
        return system(level, pos, ambient, get(level, pos));
    }

    public static ThermoSystem system(ServerLevel level, BlockPos pos, Ambient ambient,
                                      ContentCell cell) {
        ContainerKind kind = kind(level, pos).orElse(ContainerKind.BARREL);
        ThermoSystem system = ContainerResolver.systemFor(kind, ambient);
        if (cell != null && !cell.empty()) {
            system.setTemperature(cell.temperature());
        }
        return system;
    }
}

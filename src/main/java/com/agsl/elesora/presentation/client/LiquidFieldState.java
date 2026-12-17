package com.agsl.elesora.presentation.client;

import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import net.minecraft.core.BlockPos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class LiquidFieldState {
    private static volatile List<LiquidFieldPayload.Cell> cells = List.of();
    private static volatile Set<Long> positions = Set.of();

    private LiquidFieldState() {
    }

    public static void accept(LiquidFieldPayload payload) {
        cells = payload.cells();
        Set<Long> next = new HashSet<>(cells.size());
        for (LiquidFieldPayload.Cell cell : cells) {
            next.add(new BlockPos(cell.x(), cell.y(), cell.z()).asLong());
        }
        positions = Set.copyOf(next);
    }

    public static void clear() {
        cells = List.of();
        positions = Set.of();
    }

    public static List<LiquidFieldPayload.Cell> cells() {
        return cells;
    }

    public static boolean skipVanillaWater(boolean ledgerCell, boolean naturalContained,
                                           boolean ownLiquidBlock) {
        return (ledgerCell || naturalContained) && !ownLiquidBlock;
    }

    public static LiquidFieldPayload.Cell cellAt(BlockPos pos) {
        long key = pos.asLong();
        if (!positions.contains(key)) {
            return null;
        }
        for (LiquidFieldPayload.Cell cell : cells) {
            if (cell.x() == pos.getX() && cell.y() == pos.getY() && cell.z() == pos.getZ()) {
                return cell;
            }
        }
        return null;
    }

    public static boolean has(BlockPos pos) {
        return positions.contains(pos.asLong());
    }
}

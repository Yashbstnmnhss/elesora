package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LiquidFieldManager {
    private static final List<Direction> SPILL_ORDER = List.of(Direction.DOWN, Direction.NORTH,
            Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP);
    private static final int SPILL_BUDGET = 8;

    private LiquidFieldManager() {
    }

    public static LiquidCell cell(ServerLevel level, BlockPos pos) {
        return LiquidField.get(level).cell(pos);
    }

    public static boolean canHold(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced()) {
            return true;
        }
        return state.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    public static double add(ServerLevel level, BlockPos pos, CompositionData species,
                             double moles, double volume) {
        double rejected = add(level, pos, species, moles, volume, SPILL_BUDGET);
        ElementTable table = ElementTableHolder.get();
        if (table != null) {
            LiquidField field = LiquidField.get(level);
            LiquidCell before = field.cell(pos);
            LiquidCell after = LiquidReaction.react(level, pos, before, table);
            if (after != before) {
                field.put(pos, after);
            }
        }
        sync(level, pos);
        return rejected;
    }

    private static double add(ServerLevel level, BlockPos pos, CompositionData species,
                              double moles, double volume, int budget) {
        LiquidField field = LiquidField.get(level);
        LiquidCell current = field.cell(pos);
        LiquidCell.Transfer transfer = current.add(species, moles, volume, LiquidVolume.FULL);
        field.put(pos, transfer.cell());
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !state.getValue(BlockStateProperties.WATERLOGGED)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED, true), 3);
        }
        if (transfer.rejectedVolume() <= 0.0 || budget <= 0) {
            return transfer.rejectedVolume();
        }
        double remaining = transfer.rejectedVolume();
        double rejectedMoles = transfer.rejectedMoles().getOrDefault(species, 0.0);
        for (Direction direction : SPILL_ORDER) {
            BlockPos next = pos.relative(direction);
            if (!canHold(level, next)) {
                continue;
            }
            double ratio = remaining / transfer.rejectedVolume();
            remaining = add(level, next, species, rejectedMoles * ratio, remaining, budget - 1);
            if (remaining <= 0.0) {
                return 0.0;
            }
        }
        if (level.getBlockState(pos.above()).isAir()) {
            return 0.0;
        }
        return remaining;
    }

    public static LiquidCell remove(ServerLevel level, BlockPos pos, double volume) {
        LiquidField field = LiquidField.get(level);
        LiquidCell current = field.cell(pos);
        if (current.empty() || volume <= 0.0) {
            return LiquidCell.EMPTY;
        }
        double taken = Math.min(volume, current.volume());
        LiquidCell remaining = current.remove(taken);
        LiquidCell removed = new LiquidCell(taken, scaled(current, taken / current.volume()));
        field.put(pos, remaining);
        sync(level, pos);
        return removed;
    }

    private static Map<CompositionData, Double> scaled(LiquidCell cell, double ratio) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            double amount = entry.getValue() * ratio;
            if (amount > 1.0e-9) {
                moles.put(entry.getKey(), amount);
            }
        }
        return moles;
    }

    public static void sync(ServerLevel level, BlockPos center) {
        ElementTable table = ElementTableHolder.get();
        List<LiquidFieldPayload.Cell> cells = new ArrayList<>();
        for (Map.Entry<BlockPos, LiquidCell> entry : LiquidField.get(level).snapshot().entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.distSqr(center) > 64.0 * 64.0) {
                continue;
            }
            int tint = table == null ? 0xB8C6D9
                    : LiquidProperties.of(table, dominant(entry.getValue())).tint();
            cells.add(new LiquidFieldPayload.Cell(pos.getX(), pos.getY(), pos.getZ(),
                    (float) entry.getValue().volume(), tint));
        }
        LiquidFieldPayload payload = new LiquidFieldPayload(List.copyOf(cells));
        for (var player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() == level) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    private static List<com.agsl.elesora.substance.compound.ElementCount> dominant(
            LiquidCell cell) {
        CompositionData best = null;
        double moles = -1.0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (entry.getValue() > moles) {
                moles = entry.getValue();
                best = entry.getKey();
            }
        }
        return best == null ? List.of() : best.counts();
    }

    public static void mix(ServerLevel level, BlockPos from, BlockPos to, double fraction) {
        LiquidField field = LiquidField.get(level);
        LiquidCell source = field.cell(from);
        if (source.empty() || fraction <= 0.0) {
            return;
        }
        double movedVolume = source.volume() * Math.min(1.0, fraction);
        double totalMoles = Math.max(1.0e-9, source.totalMoles());
        LiquidCell reduced = source.remove(movedVolume);
        field.put(from, reduced);
        for (Map.Entry<CompositionData, Double> entry : source.moles().entrySet()) {
            double share = entry.getValue() / totalMoles;
            add(level, to, entry.getKey(), entry.getValue() * (movedVolume / source.volume()),
                    movedVolume * share);
        }
        sync(level, to);
    }

}

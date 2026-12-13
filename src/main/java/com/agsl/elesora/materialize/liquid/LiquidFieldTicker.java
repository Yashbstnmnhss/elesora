package com.agsl.elesora.materialize.liquid;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import com.agsl.elesora.binding.CompositionData;

public final class LiquidFieldTicker {
    private static final double SHARE = 0.25;

    private LiquidFieldTicker() {
    }

    public static void tick(ServerLevel level) {
        LiquidField field = LiquidField.get(level);
        for (Map.Entry<BlockPos, LiquidCell> entry : field.snapshot().entrySet()) {
            spread(level, field, entry.getKey(), entry.getValue());
        }
    }

    private static void spread(ServerLevel level, LiquidField field, BlockPos pos,
                               LiquidCell cell) {
        if (cell.volume() <= 0.125) {
            return;
        }
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!LiquidFieldManager.canHold(level, next)) {
                continue;
            }
            LiquidCell target = field.cell(next);
            double free = LiquidVolume.FULL - target.volume();
            if (free <= 0.0) {
                continue;
            }
            double moved = Math.min(free, cell.volume() * SHARE);
            if (moved <= 1.0e-6) {
                continue;
            }
            if (level.getBlockState(next).isAir()) {
                CompositionData species = cell.moles().keySet().iterator().next();
                int atoms = 0;
                for (var count : species.counts()) {
                    atoms += count.count();
                }
                LiquidCell removed = LiquidFieldManager.remove(level, pos, moved);
                if (removed.empty()) {
                    continue;
                }
                BlockState fluid = com.agsl.elesora.registration.ModFluids.SUBSTANCE.get()
                        .defaultFluidState().createLegacyBlock()
                        .setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,
                                com.agsl.elesora.materialize.liquid.LiquidVolume.toLevel(moved));
                level.setBlock(next, fluid, 11);
                CompositionData placed = new CompositionData(species.formula(),
                        species.counts());
                LiquidProperties properties = LiquidProperties.of(
                        com.agsl.elesora.substance.element.ElementTableHolder.get(),
                        species.counts());
                level.getServer().tell(new net.minecraft.server.TickTask(
                        level.getServer().getTickCount() + 1, () -> {
                            if (level.getBlockEntity(next)
                                    instanceof SubstanceLiquidBlockEntity holder) {
                                holder.setContent(placed, properties);
                            }
                        }));
                cell = field.cell(pos);
                if (cell.empty()) {
                    return;
                }
                continue;
            }
            for (Map.Entry<CompositionData, Double> species : cell.moles().entrySet()) {
                double moles = species.getValue() * (moved / cell.volume());
                double rejected = LiquidFieldManager.add(level, next, species.getKey(), moles,
                        moved / Math.max(1, cell.moles().size()));
                moved -= rejected;
            }
            if (moved <= 1.0e-6) {
                continue;
            }
            LiquidFieldManager.remove(level, pos, moved);
            cell = field.cell(pos);
            if (cell.empty()) {
                return;
            }
        }
    }
}

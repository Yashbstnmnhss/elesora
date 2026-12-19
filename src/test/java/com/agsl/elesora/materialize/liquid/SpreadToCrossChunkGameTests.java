package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class SpreadToCrossChunkGameTests {
    private static final BlockPos SOURCE = new BlockPos(15, 3, 0);
    private static final BlockPos TARGET = new BlockPos(16, 3, 0);
    private static final double EPSILON = 1.0e-9;

    private SpreadToCrossChunkGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_spread_to_cross_chunk")
    public static void spreadToCreatesTargetBeforeCrossChunkTransfer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ChunkPos sourceChunk = new ChunkPos(SOURCE);
        ChunkPos targetChunk = new ChunkPos(TARGET);
        for (int x : new int[]{SOURCE.getX(), TARGET.getX()}) {
            for (int z = -1; z <= 1; z++) {
                level.getChunkAt(new BlockPos(x, SOURCE.getY(), z));
            }
        }
        if (!check(helper, (SOURCE.getX() & 15) == 15 && (TARGET.getX() & 15) == 0
                        && sourceChunk.x + 1 == targetChunk.x,
                "fixture is not on a chunk boundary")) {
            return;
        }
        if (!check(helper, level.getChunkSource().getChunkNow(sourceChunk.x, sourceChunk.z) != null
                        && level.getChunkSource().getChunkNow(targetChunk.x, targetChunk.z) != null,
                "fixture chunks are not loaded")) {
            return;
        }
        int element = lowestViscosity(table);
        int viscosity = LiquidProperties.of(table, List.of(new ElementCount(element, 2))).viscosity();
        CompositionData species = new CompositionData(
                table.at(element).symbol() + "2", List.of(new ElementCount(element, 2)));
        ContentCell initial = new ContentCell(1.0, Map.of(species, 2.0), 300.0);
        try {
            level.setBlock(SOURCE.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(TARGET.below(), Blocks.STONE.defaultBlockState(), 3);
            for (Direction direction : List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST)) {
                level.setBlock(SOURCE.relative(direction), Blocks.STONE.defaultBlockState(), 3);
            }
            BlockState sourceState = ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                    .setValue(LiquidBlock.LEVEL, 1);
            level.setBlock(SOURCE, sourceState, 3);
            if (!check(helper, level.getBlockEntity(SOURCE) instanceof SubstanceLiquidBlockEntity,
                    "missing source block entity")) {
                return;
            }
            SubstanceLiquidBlockEntity source = (SubstanceLiquidBlockEntity) level.getBlockEntity(SOURCE);
            source.setCell(initial);
            level.setBlock(TARGET, Blocks.AIR.defaultBlockState(), 3);

            FluidState fluidState = level.getFluidState(SOURCE);
            if (!check(helper, fluidState.getType() instanceof SubstanceFlowing,
                    "source is not a SubstanceFlowing fluid")) {
                return;
            }
            ((SubstanceFlowing) fluidState.getType()).tick(level, SOURCE, fluidState);

            BlockState targetState = level.getBlockState(TARGET);
            ContentCell targetCell = level.getBlockEntity(TARGET) instanceof SubstanceLiquidBlockEntity entity
                    ? entity.cell() : ContentCell.EMPTY;
            ContentCell sourceCell = source.cell();
            if (!check(helper, targetState.getBlock() instanceof SubstanceLiquidBlock,
                    "vanilla spread did not create the target block: " + targetState
                            + " viscosity=" + viscosity + " source=" + sourceCell)) {
                return;
            }
            if (targetCell.empty()) {
                if (!check(helper, sourceCell.equals(initial),
                        "target left empty but source changed: " + sourceCell)) {
                    return;
                }
                Elesora.LOGGER.info("SPREAD_TO_CROSS_CHUNK target={} source={} viscosity={} "
                                + "result=DEFECT targetCreatedButTransferRejected",
                        targetCell, sourceCell, viscosity);
            } else {
                double before = initial.totalMoles();
                double after = sourceCell.totalMoles() + targetCell.totalMoles();
                if (!check(helper, Math.abs(before - after) <= EPSILON * Math.max(1.0, before),
                        "transferred moles are not conserved: " + before + " -> " + after)) {
                    return;
                }
                double volumeBefore = initial.volume();
                double volumeAfter = sourceCell.volume() + targetCell.volume();
                if (!check(helper, Math.abs(volumeBefore - volumeAfter) <= EPSILON,
                        "transferred volume is not conserved: " + volumeBefore + " -> " + volumeAfter)) {
                    return;
                }
                Elesora.LOGGER.info("SPREAD_TO_CROSS_CHUNK target={} source={} viscosity={} "
                                + "result=TRANSFERRED molesBefore={} molesAfter={}",
                        targetCell, sourceCell, viscosity, before, after);
            }
            helper.succeed();
        } finally {
            for (BlockPos pos : List.of(SOURCE, TARGET, SOURCE.below(), TARGET.below(),
                    SOURCE.north(), SOURCE.south(), SOURCE.west())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                ContentField.get(level).put(pos, ContentCell.EMPTY);
            }
        }
    }

    private static int lowestViscosity(ElementTable table) {
        int chosen = 0;
        int best = Integer.MAX_VALUE;
        for (int index = 0; index < table.elements().size(); index++) {
            int viscosity = LiquidProperties.of(table, List.of(new ElementCount(index, 2))).viscosity();
            if (viscosity < best) {
                best = viscosity;
                chosen = index;
            }
        }
        return chosen;
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }
}

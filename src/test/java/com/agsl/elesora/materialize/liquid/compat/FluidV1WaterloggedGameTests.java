package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1WaterloggedGameTests {
    private FluidV1WaterloggedGameTests() {
    }

    private static boolean activate(GameTestHelper helper, ServerLevel level, long seed) {
        CompositionData water = WaterSpecies.fromRules();
        ElementTable table = ElementTableHolder.get();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return false;
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(seed), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        FluidServerRuntime.clear(level);
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Waterlogged")
    public static void solidPlacementClearsGhostCell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockState original = level.getBlockState(pos);
        if (!activate(helper, level, 98L)) {
            return;
        }
        try {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            double full = LiquidGeometry.fullVolume();
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, full);
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
            FluidServerRuntime.onBlockChanged(level, pos);
            if (!FluidServerRuntime.cell(level, pos).empty()) {
                helper.fail("ghost cell survived solid placement: "
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level, pos)));
                return;
            }
            level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            if (!level.getBlockState(pos).getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("v1 failed to waterlog placed stairs: " + level.getBlockState(pos));
                return;
            }
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
            FluidServerRuntime.onBlockChanged(level, pos);
            if (!FluidServerRuntime.cell(level, pos).empty()) {
                helper.fail("ghost cell survived replacing waterlogged stairs with stone");
                return;
            }
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            AbsorbentSpec spec = AbsorbentSpec.Holder.match(Blocks.SPONGE);
            BlockPos side = pos.east();
            level.setBlock(side, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(side, Blocks.SPONGE.defaultBlockState(), 2);
            if (spec == null) {
                helper.fail("sponge absorbent spec missing");
                return;
            }
            boolean absorbed = SpongeCompat.absorb(level, side, spec);
            if (absorbed || !FluidServerRuntime.cell(level, side).empty()
                    || !level.getBlockState(side).is(Blocks.SPONGE)) {
                helper.fail("sponge absorbed ghost cell from non-void block: absorbed="
                        + absorbed + " state=" + level.getBlockState(side));
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(pos, original, 2);
            level.setBlock(pos.east(), Blocks.AIR.defaultBlockState(), 2);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Waterlogged")
    public static void allWaterloggableShapesStoreAndProjectByVoid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockState original = level.getBlockState(pos);
        if (!activate(helper, level, 99L)) {
            return;
        }
        List<BlockState> shapes = List.of(
                Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false),
                Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false)
                        .setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.OUTER_LEFT)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST),
                Blocks.OAK_SLAB.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false)
                        .setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP),
                Blocks.OAK_FENCE.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false),
                Blocks.IRON_BARS.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false),
                Blocks.CHEST.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false),
                Blocks.OAK_TRAPDOOR.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false)
                        .setValue(BlockStateProperties.HALF, Half.TOP),
                Blocks.COBBLESTONE_WALL.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false));
        try {
            for (BlockState shape : shapes) {
                level.setBlock(pos, shape, 2);
                double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
                if (!(capacity > 0.0) || capacity >= LiquidGeometry.fullVolume() - 1.0e-9) {
                    helper.fail("bad void capacity " + capacity + " for " + shape);
                    return;
                }
                FluidContent cell = LiquidTransferHelper.fill(table, water, capacity);
                FluidServerRuntime.commit(level, Map.of(pos, cell));
                BlockState projected = level.getBlockState(pos);
                if (!projected.hasProperty(BlockStateProperties.WATERLOGGED)
                        || !projected.getValue(BlockStateProperties.WATERLOGGED)) {
                    helper.fail("shape not waterlogged after commit: " + projected);
                    return;
                }
                double stored = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
                if (Math.abs(stored - capacity) > 1.0e-9) {
                    helper.fail("shape volume changed " + stored + " vs " + capacity
                            + " for " + shape);
                    return;
                }
                FluidServerRuntime.commit(level, Map.of(pos, FluidContent.EMPTY));
                BlockState cleared = level.getBlockState(pos);
                if (!cleared.hasProperty(BlockStateProperties.WATERLOGGED)
                        || cleared.getValue(BlockStateProperties.WATERLOGGED)) {
                    helper.fail("shape stayed waterlogged after drain: " + cleared);
                    return;
                }
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(pos, original, 2);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Waterlogged")
    public static void openWaterloggedStairsFlowsOutAllOpenSides(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> sides = List.of(pos.north(), pos.south(), pos.east(), pos.west());
        List<BlockPos> touched = new ArrayList<>(sides);
        touched.add(pos);
        touched.add(pos.below());
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos at : touched) {
            originals.add(level.getBlockState(at));
        }
        if (!activate(helper, level, 102L)) {
            return;
        }
        try {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            for (BlockPos side : sides) {
                level.setBlock(side, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(side.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity);
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            for (int tick = 0; tick < 30; tick++) {
                FluidServerRuntime.tick(level);
            }
            double stairVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
            double total = 0.0;
            for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                total += VolumeModel.volume(table, content);
            }
            double spread = 0.0;
            for (BlockPos side : sides) {
                spread += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
            }
            BlockState stairsState = Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            double closedFraction = LiquidGeometry.openFraction(stairsState, level, pos,
                    Direction.NORTH);
            if (closedFraction > 1.0e-6) {
                helper.fail("solid north stair face is not closed: " + closedFraction);
                return;
            }
            if (!(spread > 1.0e-6) || Math.abs(total - capacity) > 1.0e-6
                    || stairVolume >= capacity - 1.0e-6) {
                helper.fail("open waterlogged stairs did not flow out on all sides: stair="
                        + stairVolume + " spread=" + spread + " total=" + total
                        + " capacity=" + capacity);
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Waterlogged")
    public static void adjacentWaterloggedCellsHoldSeparateCellsWithoutLeak(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos left = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos right = left.east();
        List<BlockPos> walls = List.of(left.north(), left.south(), left.below(), left.above(),
                left.west(), right.north(), right.south(), right.below(), right.above(),
                right.east());
        List<BlockPos> touched = new ArrayList<>(walls);
        touched.add(left);
        touched.add(right);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        if (!activate(helper, level, 100L)) {
            return;
        }
        try {
            for (BlockPos pos : walls) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            }
            level.setBlock(left, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            level.setBlock(right, Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false)
                    .setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM), 2);
            double leftCapacity = LiquidGeometry.capacity(level.getBlockState(left), level, left);
            double rightCapacity = LiquidGeometry.capacity(level.getBlockState(right), level, right);
            FluidContent leftCell = LiquidTransferHelper.fill(table, water, leftCapacity);
            FluidContent rightCell = LiquidTransferHelper.fill(table, water, rightCapacity);
            FluidServerRuntime.commit(level, Map.of(left, leftCell, right, rightCell));
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            double leftVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, left));
            double rightVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, right));
            if (!level.getBlockState(left).getValue(BlockStateProperties.WATERLOGGED)
                    || !level.getBlockState(right).getValue(BlockStateProperties.WATERLOGGED)
                    || Math.abs(leftVolume - leftCapacity) > 1.0e-9
                    || Math.abs(rightVolume - rightCapacity) > 1.0e-9) {
                helper.fail("adjacent waterlogged cells leaked or lost projection left="
                        + leftVolume + "/" + leftCapacity + " right=" + rightVolume
                        + "/" + rightCapacity + " states=" + level.getBlockState(left)
                        + " | " + level.getBlockState(right));
                return;
            }
            for (BlockPos side : walls) {
                if (!FluidServerRuntime.cell(level, side).empty()) {
                    helper.fail("contained pair leaked into " + side);
                    return;
                }
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    private static final class LiquidTransferHelper {
        private LiquidTransferHelper() {
        }

        static FluidContent fill(ElementTable table, CompositionData water, double volume) {
            return WorldgenWaterBaseline.sourceCell(table, water, 300.0, volume);
        }
    }
}

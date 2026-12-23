package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1BoundaryReactionGameTests {
    private FluidV1BoundaryReactionGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1BoundaryReaction")
    public static void naturalLavaBoundaryVaporizesWaterCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos lavaPos = pos.east();
        BlockPos gasPos = pos.above();
        List<BlockPos> touched = box(pos, 1, 1, 1);
        touched.addAll(box(lavaPos, 0, 1, 0));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(115L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(lavaPos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            level.setBlock(gasPos, Blocks.AIR.defaultBlockState(), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    capacity * 0.5);
            double before = cell.amounts().get(water);
            data.commit(Map.of(pos, cell));
            level.setBlock(lavaPos, Blocks.LAVA.defaultBlockState(), 2);
            for (int tick = 0; tick < 10; tick++) {
                FluidServerRuntime.tick(level);
            }
            double after = 0.0;
            for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                after += content.amounts().getOrDefault(water, 0.0);
            }
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gas = node == null ? 0.0
                    : node.parts().values().stream().mapToDouble(GasParcel::moles).sum();
            boolean lavaView = level.getBlockState(lavaPos).getFluidState().is(FluidTags.LAVA);
            if (!(after < before) || !(gas > 0.0)
                    || Math.abs((before - after) - gas) > 1.0e-9 || !lavaView) {
                helper.fail("natural lava boundary reaction mismatch before=" + before
                        + " after=" + after + " gas=" + gas + " lavaView=" + lavaView
                        + " lavaState=" + level.getBlockState(lavaPos));
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < unique.size(); index++) {
                level.setBlock(unique.get(index), originals.get(index), 2);
            }
        }
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1BoundaryReaction")
    public static void naturalWaterBoundaryVaporizesLavaCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("fluid species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos waterPos = pos.east();
        BlockPos gasPos = pos.above();
        List<BlockPos> unique = box(pos, 1, 1, 1);
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(116L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            level.setBlock(gasPos, Blocks.AIR.defaultBlockState(), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, lava, 300.0,
                    capacity * 0.5);
            double before = cell.amounts().get(lava);
            data.commit(Map.of(pos, cell));
            level.setBlock(waterPos, Blocks.WATER.defaultBlockState(), 2);
            for (int tick = 0; tick < 10; tick++) {
                FluidServerRuntime.tick(level);
            }
            double after = 0.0;
            for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                after += content.amounts().getOrDefault(lava, 0.0);
            }
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gas = node == null ? 0.0
                    : node.parts().values().stream().mapToDouble(GasParcel::moles).sum();
            boolean waterView = level.getBlockState(waterPos).getFluidState().is(FluidTags.WATER);
            if (!(after < before) || !(gas > 0.0)
                    || Math.abs((before - after) - gas) > 1.0e-9 || !waterView) {
                helper.fail("natural water boundary reaction mismatch before=" + before
                        + " after=" + after + " gas=" + gas + " waterView=" + waterView
                        + " waterState=" + level.getBlockState(waterPos));
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < unique.size(); index++) {
                level.setBlock(unique.get(index), originals.get(index), 2);
            }
        }
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1BoundaryReaction")
    public static void waterloggedVoidReactionVentsThroughOpenShape(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("fluid species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos gasPos = pos.above();
        List<BlockPos> touched = box(pos, 1, 1, 1);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(117L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            level.setBlock(gasPos, Blocks.AIR.defaultBlockState(), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
            FluidContent waterPart = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    capacity * 0.5);
            FluidContent lavaPart = WorldgenWaterBaseline.sourceCell(table, lava, 300.0,
                    capacity * 0.5);
            double waterBefore = waterPart.amounts().get(water);
            double lavaBefore = lavaPart.amounts().get(lava);
            FluidContent mixed = new FluidContent(Map.of(
                    water, waterBefore, lava, lavaBefore), 300.0);
            data.commit(Map.of(pos, mixed));
            for (int tick = 0; tick < 10; tick++) {
                FluidServerRuntime.tick(level);
            }
            FluidContent after = FluidServerRuntime.cell(level, pos);
            double waterRemaining = after.amounts().getOrDefault(water, 0.0);
            double lavaRemaining = after.amounts().getOrDefault(lava, 0.0);
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gas = node == null ? 0.0
                    : node.parts().values().stream().mapToDouble(GasParcel::moles).sum();
            boolean leaked = !FluidServerRuntime.cell(level, pos.east()).empty();
            double vaporized = waterBefore - waterRemaining;
            if (!(vaporized > 0.0) || Math.abs(gas - vaporized) > 1.0e-9
                    || Math.abs(lavaRemaining - lavaBefore) > 1.0e-9 || leaked) {
                helper.fail("waterlogged reaction mismatch waterBefore=" + waterBefore
                        + " waterRemaining=" + waterRemaining + " lavaBefore=" + lavaBefore
                        + " lavaRemaining=" + lavaRemaining + " gas=" + gas + " leaked=" + leaked);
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

    @GameTest(template = "empty", timeoutTicks = 140, batch = "serial_fluidV1BoundaryReaction")
    public static void waterloggedShapesReactAcrossNaturalLavaBoundary(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        List<BlockState> holders = new ArrayList<>();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            holders.add(Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
                    .setValue(BlockStateProperties.WATERLOGGED, false));
        }
        holders.add(Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM)
                .setValue(BlockStateProperties.WATERLOGGED, false));
        holders.add(Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP)
                .setValue(BlockStateProperties.WATERLOGGED, false));
        holders.add(Blocks.OAK_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false));
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos lavaPos = pos.east();
        List<BlockPos> touched = box(pos, 1, 1, 1);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(123L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            for (BlockState holder : holders) {
                FluidServerRuntime.clear(level);
                GasGrid grid = FieldManager.state(level).gasGrid();
                grid.clear();
                for (BlockPos blockPos : touched) {
                    level.setBlock(blockPos, Blocks.TRIPWIRE.defaultBlockState(), 2);
                }
                level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(pos, holder, 2);
                double capacity = LiquidGeometry.capacity(holder, level, pos);
                if (!(capacity > 0.0)) {
                    helper.fail("holder has no capacity " + holder);
                    return;
                }
                FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                        capacity * 0.5);
                double before = cell.amounts().get(water);
                FluidServerRuntime.commit(level, Map.of(pos, cell));
                level.setBlock(lavaPos, Blocks.LAVA.defaultBlockState(), 2);
                for (int tick = 0; tick < 10; tick++) {
                    FluidServerRuntime.tick(level);
                }
                double after = 0.0;
                for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                    after += content.amounts().getOrDefault(water, 0.0);
                }
                double gas = FieldManager.gasSpeciesAt(level, pos, 2.5).values().stream()
                        .mapToDouble(Double::doubleValue).sum();
                boolean lavaView = level.getBlockState(lavaPos).getFluidState().is(FluidTags.LAVA);
                if (!(after < before) || !(gas > 0.0)
                        || Math.abs((before - after) - gas) > 1.0e-9 || !lavaView) {
                    helper.fail("shape boundary reaction mismatch holder=" + holder
                            + " before=" + before + " after=" + after + " gas=" + gas
                            + " lavaView=" + lavaView + " lavaState="
                            + level.getBlockState(lavaPos));
                    return;
                }
                FluidServerRuntime.clear(level);
                grid.clear();
                for (int index = 0; index < touched.size(); index++) {
                    level.setBlock(touched.get(index), originals.get(index), 2);
                }
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            FieldManager.state(level).gasGrid().clear();
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    private static List<BlockPos> box(BlockPos center, int west, int east, int horizontal) {
        List<BlockPos> positions = new ArrayList<>();
        for (int dx = -west; dx <= east; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -horizontal; dz <= horizontal; dz++) {
                    positions.add(center.offset(dx, dy, dz));
                }
            }
        }
        return positions;
    }
}

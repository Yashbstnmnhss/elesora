package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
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
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1CompatFeaturesGameTests {
    private FluidV1CompatFeaturesGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void aqueousCellExtinguishesFire(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(125L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pos.east(), Blocks.FIRE.defaultBlockState(), 2);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            if (!level.getBlockState(pos.east()).isAir()) {
                helper.fail("water projection did not extinguish adjacent fire: "
                        + level.getBlockState(pos.east()));
                return;
            }
            level.setBlock(pos.west(), Blocks.FIRE.defaultBlockState(), 2);
            FluidServerRuntime.onBlockChanged(level, pos.west());
            if (!level.getBlockState(pos.west()).isAir()) {
                helper.fail("fire placed next to v1 water was not extinguished: "
                        + level.getBlockState(pos.west()));
                return;
            }
            level.setBlock(pos.above(), Blocks.FIRE.defaultBlockState(), 2);
            FluidServerRuntime.commit(level, Map.of(pos.above(),
                    WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                            LiquidGeometry.fullVolume())));
            if (level.getBlockState(pos.above()).is(Blocks.FIRE)) {
                helper.fail("v1 water did not replace fire block");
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void pointedDripstoneDripsV1SourceIntoCauldron(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos cauldronPos = helper.absolutePos(new BlockPos(2, 1, 2));
        List<BlockPos> touched = box(cauldronPos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(126L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(cauldronPos, Blocks.CAULDRON.defaultBlockState(), 2);
            BlockPos tipPos = cauldronPos.above(2);
            BlockState pointed = Blocks.POINTED_DRIPSTONE.defaultBlockState()
                    .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                    .setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP)
                    .setValue(PointedDripstoneBlock.WATERLOGGED, false);
            level.setBlock(tipPos, pointed, 2);
            BlockPos sourcePos = tipPos.above();
            FluidContent source = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            double beforeVolume = VolumeModel.volume(table, source);
            FluidServerRuntime.commit(level, Map.of(sourcePos, source));
            PointedDripstoneBlock.maybeTransferFluid(pointed, level, tipPos, 0.0F);
            FluidContent cauldron = FluidServerRuntime.cell(level, cauldronPos);
            double stored = VolumeModel.volume(table, cauldron);
            double remaining = VolumeModel.volume(table, FluidServerRuntime.cell(level, sourcePos));
            double unit = CauldronWater.unit();
            if (Math.abs(stored - unit) > 1.0e-9
                    || Math.abs((beforeVolume - remaining) - unit) > 1.0e-9
                    || !CauldronWater.isWaterCauldron(level.getBlockState(cauldronPos))) {
                helper.fail("dripstone transfer mismatch stored=" + stored + " unit=" + unit
                        + " sourceRemaining=" + remaining + " state="
                        + level.getBlockState(cauldronPos));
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void bucketPickupAndPlaceKeepV1ContentConserved(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos target = source.east();
        BlockPos half = source.west();
        List<BlockPos> touched = box(source);
        touched.addAll(box(target));
        touched.addAll(box(half));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(127L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(source, target, half)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(source, full));
            ItemStack bucket = ((BucketPickup) Blocks.WATER).pickupBlock(null, level, source,
                    level.getBlockState(source));
            if (bucket.isEmpty() || bucket.getItem() != Items.WATER_BUCKET
                    || !FluidServerRuntime.cell(level, source).empty()) {
                helper.fail("v1 water pickup did not fill a bucket or did not clear cell: "
                        + bucket + " cell=" + FluidServerRuntime.cell(level, source));
                return;
            }
            if (!((BucketItem) Items.WATER_BUCKET).emptyContents(null, level, target, null, bucket)) {
                helper.fail("v1 bucket emptyContents rejected valid placement");
                return;
            }
            FluidContent placed = FluidServerRuntime.cell(level, target);
            if (Math.abs(VolumeModel.volume(table, placed) - LiquidGeometry.fullVolume()) > 1.0e-9
                    || placed.temperature() != full.temperature()
                    || Math.abs(placed.totalMoles() - full.totalMoles()) > 1.0e-9
                    || level.getBlockState(target).isAir()) {
                helper.fail("bucket placement did not restore v1 content: " + placed
                        + " block=" + level.getBlockState(target));
                return;
            }
            FluidContent partial = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume() * 0.5);
            FluidServerRuntime.commit(level, Map.of(half, partial));
            ItemStack partialPickup = ((BucketPickup) Blocks.WATER).pickupBlock(null, level, half,
                    level.getBlockState(half));
            if (!partialPickup.isEmpty()
                    || !FluidServerRuntime.cell(level, half).equals(partial)) {
                helper.fail("partial cell was picked up by bucket: " + partialPickup);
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

    private static List<BlockPos> box(BlockPos center) {
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 4; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        return touched;
    }
}

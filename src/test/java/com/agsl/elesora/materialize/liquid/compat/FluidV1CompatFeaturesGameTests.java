package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.CarrierExchange;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.LiquidProbe;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidDemoScene;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidProjection;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewPayload;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void sealedCauldronOverpressureReleasesContent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos hotPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos coldPos = hotPos.east(3);
        List<BlockPos> touched = box(hotPos);
        touched.addAll(box(coldPos));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(128L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos cauldron : List.of(hotPos, coldPos)) {
                level.setBlock(cauldron, Blocks.CAULDRON.defaultBlockState(), 2);
            }
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, water, 1400.0,
                    CauldronWater.unit());
            FluidContent cold = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    CauldronWater.unit());
            FluidServerRuntime.commit(level, Map.of(hotPos, hot, coldPos, cold));
            double beforeMoles = ContentLedger.environmentMoles(level);
            double beforeVolume = ContentLedger.environmentVolume(level);
            FluidServerRuntime.tick(level);
            FluidContent hotAfter = FluidServerRuntime.cell(level, hotPos);
            FluidContent coldAfter = FluidServerRuntime.cell(level, coldPos);
            double lostMoles = ContentLedger.environmentMoles(level) - beforeMoles;
            double lostVolume = ContentLedger.environmentVolume(level) - beforeVolume;
            if (!hotAfter.empty()
                    || Math.abs(lostMoles - hot.totalMoles()) > 1.0e-9
                    || Math.abs(lostVolume - CauldronWater.unit()) > 1.0e-9
                    || coldAfter.empty()
                    || !coldAfter.equals(cold)
                    || !CauldronWater.isWaterCauldron(level.getBlockState(hotPos))) {
                helper.fail("sealed overpressure mismatch hotAfter=" + hotAfter
                        + " coldAfter=" + coldAfter + " lostMoles=" + lostMoles
                        + " expectedMoles=" + hot.totalMoles()
                        + " lostVolume=" + lostVolume
                        + " hotState=" + level.getBlockState(hotPos));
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void v1WaterOverSoulSandAndMagmaProjectsBubbleColumns(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos soulPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos magmaPos = soulPos.east(3);
        List<BlockPos> touched = box(soulPos);
        touched.addAll(box(magmaPos));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(129L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos base : List.of(soulPos, magmaPos)) {
                level.setBlock(base, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(base.above(2), Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(soulPos, Blocks.SOUL_SAND.defaultBlockState(), 2);
            level.setBlock(magmaPos, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(
                    soulPos.above(), full,
                    soulPos.above(2), full,
                    magmaPos.above(), full));
            BlockState soulColumn = level.getBlockState(soulPos.above());
            BlockState soulTop = level.getBlockState(soulPos.above(2));
            BlockState magmaColumn = level.getBlockState(magmaPos.above());
            if (!soulColumn.is(Blocks.BUBBLE_COLUMN)
                    || soulColumn.getValue(BubbleColumnBlock.DRAG_DOWN)
                    || !soulTop.is(Blocks.BUBBLE_COLUMN)
                    || soulTop.getValue(BubbleColumnBlock.DRAG_DOWN)
                    || !magmaColumn.is(Blocks.BUBBLE_COLUMN)
                    || !magmaColumn.getValue(BubbleColumnBlock.DRAG_DOWN)) {
                helper.fail("bubble column projection mismatch soul=" + soulColumn
                        + " soulTop=" + soulTop + " magma=" + magmaColumn);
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void rainFillsV1CauldronWithBalancedEnvironmentLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(130L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos, Blocks.WATER_CAULDRON.defaultBlockState()
                    .setValue(LayeredCauldronBlock.LEVEL, 1), 2);
            FluidContent initial = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    CauldronWater.unit());
            FluidServerRuntime.commit(level, Map.of(pos, initial));
            double beforeMoles = ContentLedger.environmentMoles(level);
            for (int attempt = 0; attempt < 200; attempt++) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof LayeredCauldronBlock) {
                    state.getBlock().handlePrecipitation(state, level, pos, Biome.Precipitation.RAIN);
                }
            }
            FluidContent after = FluidServerRuntime.cell(level, pos);
            double expected = Math.min(LiquidGeometry.fullVolume(),
                    VolumeModel.volume(table, initial) + 2.0 * CauldronWater.unit());
            double stored = VolumeModel.volume(table, after);
            double contributed = ContentLedger.environmentMoles(level) - beforeMoles;
            if (Math.abs(stored - expected) > 1.0e-9
                    || Math.abs(contributed + after.totalMoles() - initial.totalMoles()) > 1.0e-9
                    || !CauldronWater.isWaterCauldron(level.getBlockState(pos))) {
                helper.fail("rain cauldron mismatch stored=" + stored + " expected=" + expected
                        + " contributed=" + contributed
                        + " state=" + level.getBlockState(pos));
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
    public static void v1WaterProjectsSourceFluidStateForFishing(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(131L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(pos, full));
            var fluid = level.getFluidState(pos);
            if (!fluid.is(FluidTags.WATER) || !fluid.isSource()
                    || fluid.getHeight(level, pos) <= 0.0F) {
                helper.fail("v1 water projection is not a fishable vanilla source: " + fluid
                        + " block=" + level.getBlockState(pos));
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
    public static void liquidAccessRoutesToV1Runtime(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(132L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            FluidContent half = WorldgenWaterBaseline.sourceCell(table, water, 300.0, 0.5);
            FluidServerRuntime.commit(level, Map.of(pos, half));
            ContentCell read = LiquidAccess.cell(level, pos);
            if (read.empty() || Math.abs(read.volume() - 0.5) > 1.0e-9
                    || !LiquidAccess.snapshot(level).containsKey(pos)
                    || LiquidAccess.capacity(level, pos) <= 0.0
                    || !LiquidAccess.canHold(level, pos)) {
                helper.fail("v1 liquid access read mismatch: " + read);
                return;
            }
            double moles = half.amounts().get(water);
            double rejected = LiquidAccess.add(level, pos, water, moles * 0.5, 0.25, 300.0);
            double afterAdd = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
            if (rejected > 1.0e-9 || Math.abs(afterAdd - 0.75) > 1.0e-9) {
                helper.fail("v1 liquid access add mismatch: rejected=" + rejected
                        + " volume=" + afterAdd);
                return;
            }
            ContentCell extra = new ContentCell(0.25, Map.of(water, moles * 0.5), 300.0);
            if (!LiquidAccess.insertExact(level, pos, extra, () -> true)
                    || Math.abs(VolumeModel.volume(table, FluidServerRuntime.cell(level, pos)) - 1.0) > 1.0e-9
                    || !ContentField.get(level).cell(pos).empty()) {
                helper.fail("v1 liquid access insertExact mismatch: "
                        + FluidServerRuntime.cell(level, pos));
                return;
            }
            LiquidAccess.put(level, pos, ContentCell.EMPTY);
            if (!FluidServerRuntime.cell(level, pos).empty()
                    || !LiquidAccess.cell(level, pos).empty()) {
                helper.fail("v1 liquid access put empty did not clear runtime cell");
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < uniqueSize(originals); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    private static int uniqueSize(List<BlockState> values) {
        return values.size();
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void liquidCarrierFillsAndPoursOnV1Ledger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos target = source.east(2);
        List<BlockPos> touched = box(source);
        touched.addAll(box(target));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(133L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(source, target)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(source, full));
            ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
            if (!LiquidCarrier.fill(level, source, stack).consumesAction()
                    || !FluidServerRuntime.cell(level, source).empty()) {
                helper.fail("v1 carrier did not take layer: " + stack);
                return;
            }
            ContentCell carried = stack.get(ElesoraComponents.CONTENT_CELL.get());
            if (carried == null || carried.empty()
                    || carried.moles().size() != full.amounts().size()) {
                helper.fail("v1 carrier sample missing: " + carried);
                return;
            }
            if (!LiquidCarrier.pour(level, target, stack).consumesAction()
                    || stack.has(ElesoraComponents.CONTENT_CELL.get())
                    || stack.has(ElesoraComponents.COMPOSITION.get())) {
                helper.fail("v1 carrier pour did not clear stack: " + stack);
                return;
            }
            FluidContent poured = FluidServerRuntime.cell(level, target);
            if (Math.abs(VolumeModel.volume(table, poured) - LiquidGeometry.fullVolume()) > 1.0e-9
                    || Math.abs(poured.totalMoles() - full.totalMoles()) > 1.0e-9
                    || !ContentField.get(level).cell(target).empty()) {
                helper.fail("v1 carrier pour mismatch: " + poured);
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void spongeSqueezeReleasesV1ContentToCarrier(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        AbsorbentSpec spec = AbsorbentSpec.Holder.match(Blocks.WET_SPONGE);
        if (table == null || water.empty() || spec == null) {
            helper.fail("water species, element table or sponge spec missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(134L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos, Blocks.WET_SPONGE.defaultBlockState(), 2);
            FluidContent stored = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    CauldronWater.unit());
            FluidServerRuntime.commit(level, Map.of(pos, stored));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.COMPOUND_SAMPLE.get()));
            if (!SpongeCompat.squeeze(level, pos, player, InteractionHand.MAIN_HAND, spec)
                    .consumesAction()) {
                helper.fail("v1 sponge squeeze did not consume");
                return;
            }
            ContentCell carried = player.getMainHandItem().get(ElesoraComponents.CONTENT_CELL.get());
            if (!FluidServerRuntime.cell(level, pos).empty()
                    || carried == null || carried.empty()
                    || Math.abs(VolumeModel.volume(table, new FluidContent(carried.moles(),
                    carried.temperature())) - CauldronWater.unit()) > 1.0e-9
                    || !level.getBlockState(pos).is(Blocks.SPONGE)) {
                helper.fail("v1 sponge squeeze mismatch carried=" + carried
                        + " cell=" + FluidServerRuntime.cell(level, pos)
                        + " state=" + level.getBlockState(pos));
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
    public static void liquidProbeAndCarrierExchangeUseV1Ledger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos target = pos.east();
        List<BlockPos> touched = box(pos);
        touched.addAll(box(target));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(135L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(pos, target)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(pos, full));
            LiquidProperties expected = LiquidProperties.of(table, water.counts(), 300.0);
            LiquidProperties probed = LiquidProbe.properties(level, pos);
            if (probed.temperature() != expected.temperature()
                    || probed.tint() != expected.tint()) {
                helper.fail("v1 liquid probe mismatch expected=" + expected + " got=" + probed);
                return;
            }
            ContentCell cell = LiquidAccess.cell(level, pos);
            CarrierExchange.put(level, target, cell);
            if (Math.abs(VolumeModel.volume(table, FluidServerRuntime.cell(level, target)) - 1.0) > 1.0e-9) {
                helper.fail("carrier exchange did not write v1 cell: "
                        + FluidServerRuntime.cell(level, target));
                return;
            }
            CarrierExchange.clear(level, target);
            if (!FluidServerRuntime.cell(level, target).empty()) {
                helper.fail("carrier exchange clear did not empty v1 cell");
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void bucketPourOnFullSurfaceSpillsWithoutLoss(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(136L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(pos, pos.north(), pos.east(), pos.above(), pos.above(2))) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(pos, full));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            var result = FluidBucketCompat.use(level, pos, player, InteractionHand.MAIN_HAND,
                    Direction.UP);
            FluidContent targetAfter = FluidServerRuntime.cell(level, pos);
            double spilled = 0.0;
            for (Direction direction : Direction.values()) {
                spilled += VolumeModel.volume(table,
                        FluidServerRuntime.cell(level, pos.relative(direction)));
            }
            double total = VolumeModel.volume(table, targetAfter) + spilled;
            if (result != InteractionResult.CONSUME
                    || player.getMainHandItem().getItem() != Items.BUCKET
                    || Math.abs(total - 2.0) > 1.0e-6) {
                helper.fail("pour on full surface did not spill conservatively result=" + result
                        + " hand=" + player.getMainHandItem() + " total=" + total
                        + " spilled=" + spilled);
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
    public static void lavaWaterContactUsesCoolingConversionData(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("water or lava species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos waterPos = pos.east();
        List<BlockPos> touched = box(pos);
        touched.addAll(box(waterPos));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(137L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(pos, waterPos)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                    LiquidGeometry.fullVolume());
            FluidContent cool = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(pos, hot, waterPos, cool));
            BlockState cooled = level.getBlockState(pos);
            if (FluidServerRuntime.cell(level, pos).empty() == false
                    || cooled.isAir() || cooled.getBlock() instanceof LiquidBlock
                    || FluidServerRuntime.cell(level, waterPos).empty()) {
                helper.fail("lava/water cooling mismatch state=" + cooled
                        + " hotCell=" + FluidServerRuntime.cell(level, pos)
                        + " waterCell=" + FluidServerRuntime.cell(level, waterPos));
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void hotCellPayloadCarriesHotFlagForRenderer(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("water or lava species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        FluidContent hot = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                LiquidGeometry.fullVolume());
        LiquidView view = LiquidViewBuilder.build(table, Map.of(pos, hot), Set.of(water),
                water, LiquidGeometry.forLevel(level));
        List<LiquidFieldPayload.Cell> cells = new LiquidViewPayload(view).fieldPayload().cells();
        if (cells.size() != 1 || !cells.getFirst().hot()) {
            helper.fail("hot liquid payload missing hot flag: " + cells);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void waterloggedStairsDrainsToAirNeighboursConservatively(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(138L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            level.setBlock(center, stairs, 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(center), level, center);
            FluidContent initial = WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity);
            FluidServerRuntime.commit(level, Map.of(center, initial));
            for (int tick = 0; tick < 30; tick++) {
                FluidServerRuntime.tick(level);
            }
            double centerAfter = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            double total = snapshotVolume(table, level);
            if (!(centerAfter < capacity - 1.0e-3) || total < capacity - 1.0e-5) {
                helper.fail("stairs did not drain: capacity=" + capacity
                        + " centerAfter=" + centerAfter + " total=" + total
                        + " state=" + level.getBlockState(center));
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void basinDrainsSidewaysIntoLateralHole(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 1, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(139L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos floor = center.offset(dx, -1, dz);
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
                }
            }
            FluidContent initial = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            BlockPos source = center.east(2);
            FluidServerRuntime.commit(level, Map.of(source, initial));
            for (int tick = 0; tick < 40; tick++) {
                FluidServerRuntime.tick(level);
            }
            double below = VolumeModel.volume(table, FluidServerRuntime.cell(level, center.below()));
            double sourceAfter = VolumeModel.volume(table, FluidServerRuntime.cell(level, source));
            if (!(below > 1.0e-3) || !(sourceAfter < VolumeModel.volume(table, initial) - 1.0e-3)) {
                StringBuilder cells = new StringBuilder();
                for (var entry : FluidServerRuntime.snapshot(level).entrySet()) {
                    if (Math.abs(entry.getKey().getX() - center.getX()) <= 3
                            && Math.abs(entry.getKey().getZ() - center.getZ()) <= 3
                            && Math.abs(entry.getKey().getY() - center.getY()) <= 2) {
                        cells.append(entry.getKey().subtract(center)).append("=")
                                .append(VolumeModel.volume(table, entry.getValue())).append(" ");
                    }
                }
                helper.fail("water did not drain sideways into hole: below=" + below
                        + " sourceAfter=" + sourceAfter
                        + " stateBelow=" + level.getBlockState(center.below())
                        + " stateSource=" + level.getBlockState(source)
                        + " cells=" + cells);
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void bottomSlabPourAndPickupConservesWaterAndBucket(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(140L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            BlockState slab = Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
            level.setBlock(center, slab, 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            var pour = FluidBucketCompat.use(level, center, player, InteractionHand.MAIN_HAND,
                    Direction.UP);
            double capacity = LiquidGeometry.capacity(level.getBlockState(center), level, center);
            double afterPour = VolumeModel.volume(table, FluidServerRuntime.cell(level, center))
                    + bucketVolume(table, player.getMainHandItem());
            if (pour != InteractionResult.CONSUME
                    || Math.abs(afterPour - LiquidGeometry.fullVolume()) > 1.0e-6) {
                helper.fail("slab pour did not conserve: result=" + pour + " total=" + afterPour
                        + " capacity=" + capacity + " hand=" + player.getMainHandItem());
                return;
            }
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            ItemStack carriedBefore = player.getMainHandItem().copy();
            double carriedVolume = bucketVolume(table, carriedBefore);
            double beforePickup = snapshotVolume(table, level) + carriedVolume;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            var pickup = FluidBucketCompat.use(level, center, player, InteractionHand.MAIN_HAND,
                    Direction.UP);
            double afterPickup = snapshotVolume(table, level)
                    + carriedVolume + bucketVolume(table, player.getMainHandItem());
            boolean slabEmpty = FluidServerRuntime.cell(level, center).empty();
            if (pickup != InteractionResult.CONSUME
                    || !slabEmpty || Math.abs(beforePickup - afterPickup) > 1.0e-5) {
                helper.fail("slab pickup did not conserve: pickup=" + pickup + " slabEmpty=" + slabEmpty
                        + " before=" + beforePickup + " after=" + afterPickup
                        + " hand=" + player.getMainHandItem()
                        + " state=" + level.getBlockState(center));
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

    private static double bucketVolume(ElementTable table, ItemStack stack) {
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (cell == null || cell.empty()) {
            return 0.0;
        }
        return VolumeModel.volume(table, new FluidContent(cell.moles(), cell.temperature()));
    }

    @GameTest(template = "empty", timeoutTicks = 140, batch = "serial_fluidV1Compat")
    public static void oakStairTroughDrainsOnlyThroughFrontGap(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    touched.add(origin.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(152L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            for (int dy = 0; dy <= 1; dy++) {
                for (int dx = -3; dx <= 3; dx++) {
                    level.setBlock(origin.offset(dx, dy, -3), Blocks.BARRIER.defaultBlockState(), 2);
                    level.setBlock(origin.offset(dx, dy, 3), Blocks.BARRIER.defaultBlockState(), 2);
                }
                for (int dz = -3; dz <= 3; dz++) {
                    level.setBlock(origin.offset(-3, dy, dz), Blocks.BARRIER.defaultBlockState(), 2);
                    level.setBlock(origin.offset(3, dy, dz), Blocks.BARRIER.defaultBlockState(), 2);
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                level.setBlock(origin.offset(dx, 0, -1), Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.SOUTH), 2);
            }
            for (int dz = 0; dz <= 1; dz++) {
                level.setBlock(origin.offset(-1, 0, dz), Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.EAST), 2);
                level.setBlock(origin.offset(1, 0, dz), Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.WEST), 2);
            }
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            var result = FluidBucketCompat.use(level, origin, player, InteractionHand.MAIN_HAND,
                    Direction.UP);
            for (int tick = 0; tick < 60; tick++) {
                FluidServerRuntime.tick(level);
            }
            List<BlockPos> walls = List.of(
                    origin.offset(-1, 0, -1), origin.offset(0, 0, -1),
                    origin.offset(1, 0, -1), origin.offset(-1, 0, 0),
                    origin.offset(1, 0, 0), origin.offset(-1, 0, 1),
                    origin.offset(1, 0, 1));
            for (BlockPos wall : walls) {
                BlockState state = level.getBlockState(wall);
                double volume = VolumeModel.volume(table, FluidServerRuntime.cell(level, wall));
                if (!(state.getBlock() instanceof StairBlock)
                        || state.getValue(BlockStateProperties.WATERLOGGED)
                        || volume > 1.0e-6) {
                    helper.fail("trough wall leaked or waterlogged at " + wall + " state=" + state
                            + " volume=" + volume);
                    return;
                }
            }
            List<BlockPos> dryOuter = List.of(
                    origin.offset(-2, 0, -2), origin.offset(0, 0, -2),
                    origin.offset(2, 0, -2), origin.offset(-2, 0, 0),
                    origin.offset(2, 0, 0), origin.offset(-2, 0, 1),
                    origin.offset(2, 0, 1));
            for (BlockPos pos : dryOuter) {
                double volume = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
                if (volume > 1.0e-6) {
                    helper.fail("water leaked outside stair wall at " + pos + " volume=" + volume);
                    return;
                }
            }
            double center = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin));
            double gap = VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, origin.south()));
            double front = VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, origin.south(2)));
            double total = snapshotVolume(table, level);
            if (result != InteractionResult.CONSUME || center < 0.05 || gap < 0.05
                    || front < 0.05 || Math.abs(total - 1.0) > 0.02) {
                helper.fail("trough front overflow mismatch result=" + result
                        + " center=" + center + " gap=" + gap + " front=" + front
                        + " total=" + total);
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

    private static double snapshotVolume(ElementTable table, ServerLevel level) {
        double total = 0.0;
        for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
            total += VolumeModel.volume(table, content);
        }
        return total;
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void milkBucketPoursAndRefillsV1Ledger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData milk = WaterSpecies.fromItem(
                ResourceLocation.parse("elesora:milk_bucket"), table);
        if (table == null || water.empty() || milk.empty()) {
            helper.fail("milk or water species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(141L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MILK_BUCKET.get()));
            var pour = FluidBucketCompat.use(level, pos, player, InteractionHand.MAIN_HAND,
                    Direction.UP);
            FluidContent placed = FluidServerRuntime.cell(level, pos);
            if (pour != InteractionResult.CONSUME
                    || player.getMainHandItem().getItem() != Items.BUCKET
                    || placed.empty()
                    || !placed.amounts().containsKey(milk)
                    || !"milk".equals(LiquidProjection.of(table, placed,
                    LiquidGeometry.fullVolume()).anchorRole())) {
                helper.fail("milk pour mismatch result=" + pour + " hand="
                        + player.getMainHandItem() + " cell=" + placed);
                return;
            }
            var view = LiquidViewBuilder.build(table, Map.of(pos, placed), Set.of(water),
                    water, LiquidGeometry.forLevel(level));
            if (view.cells().size() != 1
                    || view.cells().getFirst().layers().isEmpty()
                    || view.cells().getFirst().layers().getFirst().tint() != 0xFFFFFF
                    || view.cells().getFirst().tint() != 0xFFFFFF
                    || FluidRules.get().anchor("milk").tint()
                    != 0xFFFFFF) {
                helper.fail("milk view tint mismatch: " + view.cells());
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            var fill = FluidBucketCompat.use(level, pos, player, InteractionHand.MAIN_HAND,
                    Direction.UP);
            ContentCell carried = player.getMainHandItem()
                    .get(com.agsl.elesora.content.ElesoraComponents.CONTENT_CELL.get());
            if (fill != InteractionResult.CONSUME
                    || player.getMainHandItem().getItem() != ModItems.MILK_BUCKET.get()
                    || carried == null || carried.empty()
                    || !carried.moles().containsKey(milk)
                    || !FluidServerRuntime.cell(level, pos).empty()
                    || Math.abs(carried.volume() - LiquidGeometry.fullVolume()) > 1.0e-6) {
                helper.fail("milk fill mismatch result=" + fill + " hand="
                        + player.getMainHandItem() + " cell=" + carried
                        + " remaining=" + FluidServerRuntime.cell(level, pos));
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void waterloggedFenceDrainsSidewaysToAirAndConserves(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(143L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            BlockState fence = Blocks.OAK_FENCE.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            level.setBlock(center, fence, 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(center), level, center);
            FluidContent initial = WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity);
            FluidServerRuntime.commit(level, Map.of(center, initial));
            FluidServerRuntime.place(level, center.above(), initial);
            for (int tick = 0; tick < 40; tick++) {
                FluidServerRuntime.tick(level);
            }
            double centerAfter = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            double neighbors = 0.0;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                neighbors += VolumeModel.volume(table,
                        FluidServerRuntime.cell(level, center.relative(direction)));
            }
            double total = snapshotVolume(table, level);
            if (!(centerAfter < capacity * 0.75) || !(neighbors > 0.05)
                    || Math.abs(total - capacity * 2.0) > 1.0e-4) {
                helper.fail("waterlogged fence did not drain sideways: capacity=" + capacity
                        + " centerAfter=" + centerAfter + " neighbors=" + neighbors
                        + " total=" + total + " state=" + level.getBlockState(center));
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

    @GameTest(template = "empty", timeoutTicks = 40, batch = "serial_fluidV1Compat")
    public static void vanillaFenceGateIsNotWaterloggableInLedger(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(pos, Blocks.OAK_FENCE_GATE.defaultBlockState(), 2);
        BlockState state = level.getBlockState(pos);
        double capacity = LiquidGeometry.capacity(state, level, pos);
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) || capacity > 1.0e-9) {
            helper.fail("vanilla fence gate must stay dry: state=" + state + " capacity=" + capacity);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void holeBucketPourRemainsSingleCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(center);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(144L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.STONE.defaultBlockState(), 2);
            }
            level.setBlock(center, Blocks.AIR.defaultBlockState(), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            var result = FluidBucketCompat.use(level, center.below(), player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            double total = snapshotVolume(table, level);
            double centerVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            double aboveVolume = VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, center.above()));
            if (result != InteractionResult.CONSUME
                    || Math.abs(total - 1.0) > 1.0e-5
                    || Math.abs(centerVolume - 1.0) > 1.0e-5
                    || aboveVolume > 1.0e-9) {
                helper.fail("hole bucket pour mismatch result=" + result + " total=" + total
                        + " center=" + centerVolume + " above=" + aboveVolume
                        + " state=" + level.getBlockState(center));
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void buttonPourFallsToGroundAroundButton(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(center.above());
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(145L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            level.setBlock(center, Blocks.STONE_BUTTON.defaultBlockState(), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            var result = FluidBucketCompat.use(level, center, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            for (int tick = 0; tick < 60; tick++) {
                FluidServerRuntime.tick(level);
            }
            double total = snapshotVolume(table, level);
            double highVolume = 0.0;
            double groundVolume = 0.0;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    highVolume += VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, center.offset(dx, 1, dz)));
                    groundVolume += VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, center.offset(dx, 0, dz)));
                }
            }
            if (result != InteractionResult.CONSUME
                    || Math.abs(total - 1.0) > 1.0e-5
                    || level.getBlockState(center).is(Blocks.STONE_BUTTON)
                    || highVolume > 1.0e-4
                    || groundVolume < 0.99) {
                helper.fail("button pour mismatch result=" + result + " total=" + total
                        + " high=" + highVolume + " ground=" + groundVolume
                        + " state=" + level.getBlockState(center));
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void fullWaterloggedStairsOverflowsToAirNeighbour(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(146L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            level.setBlock(center, stairs, 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(center), level, center);
            FluidServerRuntime.commit(level, Map.of(center,
                    WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity)));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            var result = FluidBucketCompat.use(level, center, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            double placedTotal = snapshotVolume(table, level);
            if (result != InteractionResult.CONSUME
                    || Math.abs(placedTotal - capacity - 1.0) > 1.0e-5
                    || !player.getMainHandItem().is(Items.BUCKET)) {
                helper.fail("full stairs overflow mismatch result=" + result + " total=" + placedTotal
                        + " expected=" + (capacity + 1.0) + " hand=" + player.getMainHandItem());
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void lavaStaysOutOfQuartzStairsAndKeepsVolume(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("water or lava species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(147L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            List<BlockPos> ring = new ArrayList<>();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos side = center.relative(direction);
                ring.add(side);
                level.setBlock(side, Blocks.QUARTZ_STAIRS.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            }
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(center, hot));
            for (int tick = 0; tick < 40; tick++) {
                FluidServerRuntime.tick(level);
            }
            double total = snapshotVolume(table, level);
            double centerVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            double leaked = 0.0;
            boolean waterlogged = false;
            for (BlockPos side : ring) {
                leaked += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
                BlockState state = level.getBlockState(side);
                waterlogged |= state.hasProperty(BlockStateProperties.WATERLOGGED)
                        && state.getValue(BlockStateProperties.WATERLOGGED);
            }
            if (Math.abs(total - 1.0) > 1.0e-4 || leaked > 1.0e-9 || waterlogged
                    || Math.abs(centerVolume - 1.0) > 1.0e-4) {
                helper.fail("lava leaked into quartz stairs total=" + total + " leaked=" + leaked
                        + " waterlogged=" + waterlogged + " center=" + centerVolume);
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

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_fluidV1Compat")
    public static void lavaBucketOnQuartzStairTopPlacesAboveNotInside(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("water or lava species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(148L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            level.setBlock(center, Blocks.QUARTZ_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
            var result = FluidBucketCompat.use(level, center, player, InteractionHand.MAIN_HAND,
                    Direction.UP, center.getY() + 1.0);
            double aboveBefore = VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, center.above()));
            double insideBefore = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            for (int tick = 0; tick < 30; tick++) {
                FluidServerRuntime.tick(level);
            }
            BlockState stairState = level.getBlockState(center);
            double insideAfter = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            double total = snapshotVolume(table, level);
            if (result != InteractionResult.CONSUME || aboveBefore < 0.99 || insideBefore > 1.0e-9
                    || insideAfter > 1.0e-9
                    || stairState.getValue(BlockStateProperties.WATERLOGGED)
                    || total > 1.0 + 1.0e-4 || total < 0.9
                    || !player.getMainHandItem().is(Items.BUCKET)) {
                helper.fail("lava stair-top pour mismatch result=" + result
                        + " aboveBefore=" + aboveBefore + " insideBefore=" + insideBefore
                        + " insideAfter=" + insideAfter + " total=" + total
                        + " state=" + stairState + " hand=" + player.getMainHandItem());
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
    public static void tinyLavaFilmDoesNotForgeSolidBlocks(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("water or lava species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos hotPos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos waterPos = hotPos.east();
        List<BlockPos> touched = box(hotPos);
        touched.addAll(box(waterPos));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(149L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(hotPos, waterPos)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, 0.1);
            FluidContent cool = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(hotPos, hot, waterPos, cool));
            for (int tick = 0; tick < 10; tick++) {
                FluidServerRuntime.tick(level);
            }
            BlockState cooled = level.getBlockState(hotPos);
            FluidContent hotAfter = FluidServerRuntime.cell(level, hotPos);
            if (hotAfter.empty() || !(cooled.getBlock() instanceof LiquidBlock
                    || cooled.isAir()) || cooled.getBlock() == Blocks.STONE
                    || cooled.getBlock() == Blocks.OBSIDIAN
                    || cooled.getBlock() == Blocks.COBBLESTONE) {
                helper.fail("tiny lava film was forged into solid: state=" + cooled
                        + " hotAfter=" + hotAfter);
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void coolingConversionRecordsConsumedSpeciesInLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("water or lava species missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos hotPos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos waterPos = hotPos.east();
        List<BlockPos> touched = box(hotPos);
        touched.addAll(box(waterPos));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(150L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(hotPos, waterPos)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                    LiquidGeometry.fullVolume());
            FluidContent cool = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            double before = ContentLedger.environmentMoles(level);
            FluidServerRuntime.commit(level, Map.of(hotPos, hot, waterPos, cool));
            for (int tick = 0; tick < 3; tick++) {
                FluidServerRuntime.tick(level);
            }
            double after = ContentLedger.environmentMoles(level);
            double expected = hot.amounts().values().stream().mapToDouble(Double::doubleValue).sum();
            if (!(Math.abs(after - before - expected) < 1.0e-5)
                    || ContentLedger.environmentSpecies(level).keySet().stream()
                    .noneMatch(species -> species.equals(lava))
                    || !FluidServerRuntime.cell(level, hotPos).empty()
                    || level.getBlockState(hotPos).getBlock() instanceof LiquidBlock) {
                helper.fail("cooling ledger mismatch delta=" + (after - before)
                        + " expected=" + expected + " state=" + level.getBlockState(hotPos)
                        + " hotCell=" + FluidServerRuntime.cell(level, hotPos));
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

    @GameTest(template = "empty", timeoutTicks = 160, batch = "serial_fluidV1Compat")
    public static void bottomSlabWaterDrainsIntoLowerFreeCellByElevation(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos slabPos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos freePos = slabPos.east();
        List<BlockPos> touched = box(slabPos);
        touched.addAll(box(freePos));
        List<BlockPos> unique = touched.stream().distinct().toList();
        List<BlockState> originals = new ArrayList<>(unique.size());
        for (BlockPos blockPos : unique) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(151L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : unique) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (BlockPos open : List.of(slabPos, freePos)) {
                level.setBlock(open, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(open.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            level.setBlock(slabPos, Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true), 2);
            double cap = LiquidGeometry.capacity(level.getBlockState(slabPos), level, slabPos);
            FluidServerRuntime.commit(level, Map.of(
                    slabPos, WorldgenWaterBaseline.sourceCell(table, water, 300.0, cap * 0.5),
                    freePos, WorldgenWaterBaseline.sourceCell(table, water, 300.0, 0.2)));
            for (int tick = 0; tick < 120; tick++) {
                FluidServerRuntime.tick(level);
            }
            double slabAfter = VolumeModel.volume(table, FluidServerRuntime.cell(level, slabPos));
            double freeAfter = VolumeModel.volume(table, FluidServerRuntime.cell(level, freePos));
            if (!(slabAfter < 0.05) || !(freeAfter > 0.40)
                    || Math.abs(slabAfter + freeAfter - 0.45) > 1.0e-4) {
                helper.fail("slab elevation balance mismatch slab=" + slabAfter
                        + " free=" + freeAfter + " total=" + (slabAfter + freeAfter));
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Compat")
    public static void fluidDemoSceneShowsThreeFluidsLayersAndLavaWaterCooling(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(5, 1, 5));
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(142L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            FluidDemoScene.Scene scene = FluidDemoScene.build(level, center, table, water);
            FluidContent layers = FluidServerRuntime.cell(level, scene.layersPos());
            FluidContent milk = FluidServerRuntime.cell(level, scene.milkPos());
            FluidContent lava = FluidServerRuntime.cell(level, scene.lavaPos());
            LiquidView view = LiquidViewBuilder.build(table, Map.of(scene.layersPos(), layers),
                    Set.of(water), water, LiquidGeometry.forLevel(level));
            int layerCount = view.cells().isEmpty() ? 0 : view.cells().getFirst().layers().size();
            BlockState cooled = level.getBlockState(scene.contactHot());
            if (layers.amounts().size() < 2 || layerCount < 2
                    || milk.empty() || lava.empty()
                    || !FluidServerRuntime.cell(level, scene.contactHot()).empty()
                    || cooled.isAir() || cooled.getBlock() instanceof LiquidBlock
                    || scene.notes().isEmpty()) {
                helper.fail("fluid demo scene mismatch layers=" + layers + " layerCount=" + layerCount
                        + " milk=" + milk + " lava=" + lava + " cooled=" + cooled
                        + " notes=" + scene.notes());
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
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

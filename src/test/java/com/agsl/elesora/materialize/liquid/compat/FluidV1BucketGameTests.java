package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1BucketGameTests {
    private FluidV1BucketGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void bucketPourAndPickupConserveExactWaterContent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos below = target.below();
        List<BlockPos> touched = List.of(target, below);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(88L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(below, Blocks.STONE.defaultBlockState(), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            InteractionResult pour = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (pour != InteractionResult.CONSUME) {
                helper.fail("water bucket pour did not consume: " + pour);
                return;
            }
            if (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.BUCKET) {
                helper.fail("pour did not return empty bucket");
                return;
            }
            FluidContent placed = FluidServerRuntime.cell(level, target);
            double full = LiquidGeometry.fullVolume();
            if (Math.abs(VolumeModel.volume(table, placed) - full) > 1.0e-9) {
                helper.fail("placed cell volume mismatch: " + VolumeModel.volume(table, placed));
                return;
            }
            BlockState state = level.getBlockState(target);
            if (!(state.getBlock() instanceof LiquidBlock)
                    || state.getValue(LiquidBlock.LEVEL) != 0) {
                helper.fail("pour did not project source water: " + state);
                return;
            }
            double beforeMoles = placed.totalMoles();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult fill = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (fill != InteractionResult.CONSUME) {
                helper.fail("empty bucket pickup did not consume: " + fill);
                return;
            }
            ItemStack filled = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (filled.getItem() != Items.WATER_BUCKET) {
                helper.fail("pickup did not return water bucket: " + filled);
                return;
            }
            ContentCell stored = filled.get(ElesoraComponents.CONTENT_CELL.get());
            if (stored == null || stored.empty()) {
                helper.fail("pickup did not store content component");
                return;
            }
            FluidContent carried = new FluidContent(stored.moles(), stored.temperature());
            if (Math.abs(VolumeModel.volume(table, carried) - full) > 1.0e-9
                    || Math.abs(carried.totalMoles() - beforeMoles) > 1.0e-9) {
                helper.fail("bucket roundtrip changed water content");
                return;
            }
            if (!FluidServerRuntime.cell(level, target).empty()
                    || level.getBlockState(target).getBlock() instanceof LiquidBlock) {
                helper.fail("pickup left world cell or projected water behind");
                return;
            }
            Item waterBucket = Items.WATER_BUCKET;
            if (filled.getItem() != waterBucket) {
                helper.fail("unexpected bucket item " + filled.getItem());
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void partialHotCellFillsAndPoursLavaBucketConservatively(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos destination = helper.absolutePos(new BlockPos(4, 2, 1));
        List<BlockPos> touched = new ArrayList<>();
        for (BlockPos center : List.of(source, destination)) {
            touched.add(center);
            touched.add(center.below());
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                touched.add(center.relative(direction));
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(109L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos center : List.of(source, destination)) {
                level.setBlock(center.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(center, Blocks.AIR.defaultBlockState(), 2);
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    level.setBlock(center.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
                }
            }
            double half = LiquidGeometry.fullVolume() * 0.5;
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, water, 1300.0, half);
            FluidServerRuntime.commit(level, Map.of(source, hot));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult fill = FluidBucketCompat.use(level, source, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            ItemStack filled = player.getItemInHand(InteractionHand.MAIN_HAND);
            ContentCell stored = filled.get(ElesoraComponents.CONTENT_CELL.get());
            double storedVolume = stored == null ? -1.0 : VolumeModel.volume(table,
                    new FluidContent(stored.moles(), stored.temperature()));
            if (fill != InteractionResult.CONSUME || filled.getItem() != Items.LAVA_BUCKET
                    || Math.abs(storedVolume - half) > 1.0e-9
                    || !FluidServerRuntime.cell(level, source).empty()) {
                helper.fail("partial hot fill mismatch result=" + fill + " hand=" + filled
                        + " stored=" + storedVolume + " remaining="
                        + FluidServerRuntime.cell(level, source));
                return;
            }
            InteractionResult pour = FluidBucketCompat.use(level, destination, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            FluidContent placed = FluidServerRuntime.cell(level, destination);
            if (pour != InteractionResult.CONSUME
                    || player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.BUCKET
                    || Math.abs(VolumeModel.volume(table, placed) - half) > 1.0e-9
                    || Math.abs(placed.temperature() - 1300.0) > 1.0e-6
                    || !level.getBlockState(destination).is(Blocks.LAVA)) {
                helper.fail("partial hot pour mismatch result=" + pour + " placed=" + placed
                        + " state=" + level.getBlockState(destination));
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void lavaBucketPartialPourOntoStairsAndRefillConservesContent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos stairs = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos solid = helper.absolutePos(new BlockPos(4, 2, 1));
        BlockPos target = solid.above();
        List<BlockPos> touched = List.of(stairs, solid, target);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(110L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            level.setBlock(solid, Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(stairs), level, stairs);
            double full = LiquidGeometry.fullVolume();
            if (!(capacity > 0.0 && capacity < full)) {
                helper.fail("unexpected stairs capacity " + capacity);
                return;
            }
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
            InteractionResult pour = FluidBucketCompat.use(level, stairs, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            FluidContent stairsCell = FluidServerRuntime.cell(level, stairs);
            ItemStack partial = player.getItemInHand(InteractionHand.MAIN_HAND);
            ContentCell left = partial.get(ElesoraComponents.CONTENT_CELL.get());
            double leftVolume = left == null ? -1.0 : VolumeModel.volume(table,
                    new FluidContent(left.moles(), left.temperature()));
            if (pour != InteractionResult.CONSUME || partial.getItem() != Items.LAVA_BUCKET
                    || left == null || left.empty()
                    || Math.abs(VolumeModel.volume(table, stairsCell) - capacity) > 1.0e-9
                    || Math.abs(leftVolume + capacity - full) > 1.0e-9) {
                helper.fail("partial lava pour onto stairs mismatch result=" + pour
                        + " hand=" + partial + " cell=" + stairsCell
                        + " cellVolume=" + VolumeModel.volume(table, stairsCell)
                        + " left=" + leftVolume + " capacity=" + capacity
                        + " state=" + level.getBlockState(stairs));
                return;
            }
            InteractionResult rest = FluidBucketCompat.use(level, solid, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            FluidContent placed = FluidServerRuntime.cell(level, target);
            if (rest != InteractionResult.CONSUME
                    || player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.BUCKET
                    || Math.abs(VolumeModel.volume(table, placed) - leftVolume) > 1.0e-9
                    || !level.getBlockState(target).is(Blocks.LAVA)
                    || Math.abs(placed.temperature() - 1300.0) > 1.0e-6) {
                helper.fail("partial lava remainder pour mismatch result=" + rest
                        + " hand=" + player.getItemInHand(InteractionHand.MAIN_HAND)
                        + " placed=" + placed + " state=" + level.getBlockState(target));
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult refill = FluidBucketCompat.use(level, stairs, player,
                    InteractionHand.MAIN_HAND, null);
            ItemStack filled = player.getItemInHand(InteractionHand.MAIN_HAND);
            ContentCell stored = filled.get(ElesoraComponents.CONTENT_CELL.get());
            double storedVolume = stored == null ? -1.0 : VolumeModel.volume(table,
                    new FluidContent(stored.moles(), stored.temperature()));
            if (refill != InteractionResult.CONSUME || filled.getItem() != Items.LAVA_BUCKET
                    || Math.abs(storedVolume - capacity) > 1.0e-9
                    || !FluidServerRuntime.cell(level, stairs).empty()) {
                helper.fail("stairs lava refill mismatch result=" + refill + " hand=" + filled
                        + " stored=" + storedVolume + " cell="
                        + FluidServerRuntime.cell(level, stairs)
                        + " state=" + level.getBlockState(stairs));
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void lavaBucketPourAndPickupConservesHotContent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        touched.add(target);
        touched.add(target.below());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            touched.add(target.relative(direction));
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(108L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                level.setBlock(target.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
            }
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
            InteractionResult pour = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (pour != InteractionResult.CONSUME
                    || player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.BUCKET) {
                helper.fail("lava pour failed: result=" + pour + " hand="
                        + player.getItemInHand(InteractionHand.MAIN_HAND) + " state="
                        + level.getBlockState(target) + " cell="
                        + FluidServerRuntime.cell(level, target));
                return;
            }
            FluidContent placed = FluidServerRuntime.cell(level, target);
            if (placed.empty() || !level.getBlockState(target).is(Blocks.LAVA)) {
                helper.fail("lava cell not projected as lava: state=" + level.getBlockState(target)
                        + " content=" + placed);
                return;
            }
            List<ElementCount> lavaContent = ContainerContentSpec.composition(table, "lava")
                    .orElse(List.of());
            boolean lavaSpecies = !lavaContent.isEmpty()
                    && placed.amounts().keySet().stream()
                    .anyMatch(species -> species.counts().equals(lavaContent));
            boolean waterSpecies = placed.amounts().keySet().stream()
                    .anyMatch(species -> species.counts().equals(water.counts()));
            if (!lavaSpecies || waterSpecies) {
                helper.fail("lava bucket content was not the hot anchor content species: "
                        + placed.amounts().keySet() + " content/lava=" + lavaContent);
                return;
            }
            double volume = VolumeModel.volume(table, placed);
            double temperature = placed.temperature();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult fill = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (fill != InteractionResult.CONSUME || held.getItem() != Items.LAVA_BUCKET) {
                helper.fail("lava pickup failed: result=" + fill + " hand=" + held
                        + " cellEmpty=" + FluidServerRuntime.cell(level, target).empty());
                return;
            }
            ContentCell stored = held.get(ElesoraComponents.CONTENT_CELL.get());
            double carried = stored == null ? -1.0 : VolumeModel.volume(table,
                    new FluidContent(stored.moles(), stored.temperature()));
            if (Math.abs(carried - volume) > 1.0e-9
                    || !FluidServerRuntime.cell(level, target).empty()) {
                helper.fail("lava bucket roundtrip mismatch carried=" + carried
                        + " placed=" + volume + " temperature=" + temperature);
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void bucketPickupFromPartialCellStoresPartialContent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        touched.add(target);
        touched.add(target.below());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            touched.add(target.relative(direction));
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(105L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                level.setBlock(target.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
            }
            double full = LiquidGeometry.fullVolume();
            FluidContent source = WorldgenWaterBaseline.sourceCell(table, water, 300.0, full);
            double half = full * 0.5;
            FluidContent partial = LiquidTransfer.split(table, source, half).portion();
            FluidServerRuntime.commit(level, Map.of(target, partial));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult result = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (result != InteractionResult.CONSUME) {
                helper.fail("partial bucket fill did not consume: " + result);
                return;
            }
            ItemStack filled = player.getItemInHand(InteractionHand.MAIN_HAND);
            ContentCell stored = filled.get(ElesoraComponents.CONTENT_CELL.get());
            if (filled.getItem() != Items.WATER_BUCKET || stored == null) {
                helper.fail("partial fill did not create water bucket content: " + filled);
                return;
            }
            FluidContent carried = new FluidContent(stored.moles(), stored.temperature());
            double carriedVolume = VolumeModel.volume(table, carried);
            if (Math.abs(carriedVolume - half) > 1.0e-6
                    || !FluidServerRuntime.cell(level, target).empty()
                    || level.getBlockState(target).getBlock() instanceof LiquidBlock) {
                helper.fail("partial bucket pickup mismatch stored=" + carriedVolume
                        + " expected=" + half + " remaining="
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level, target)));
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void creativeBucketPourKeepsBucketAndPlacedWater(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = new ArrayList<>();
        touched.add(target);
        touched.add(target.below());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            touched.add(target.relative(direction));
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(103L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                level.setBlock(target.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
            }
            Player player = helper.makeMockPlayer(GameType.CREATIVE);
            player.getAbilities().instabuild = true;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            InteractionResult result = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (result != InteractionResult.CONSUME) {
                helper.fail("creative pour did not consume interaction: " + result);
                return;
            }
            if (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.WATER_BUCKET) {
                helper.fail("creative pour consumed water bucket: "
                        + player.getItemInHand(InteractionHand.MAIN_HAND));
                return;
            }
            for (int tick = 0; tick < 10; tick++) {
                FluidServerRuntime.tick(level);
            }
            double volume = VolumeModel.volume(table, FluidServerRuntime.cell(level, target));
            if (Math.abs(volume - LiquidGeometry.fullVolume()) > 1.0e-6) {
                helper.fail("creative poured water vanished: volume=" + volume
                        + " state=" + level.getBlockState(target));
                return;
            }
            if (!(level.getBlockState(target).getBlock() instanceof LiquidBlock)) {
                helper.fail("creative poured water not projected: " + level.getBlockState(target));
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void creativeBucketOnOpenFloorSpreadsAndConservesVolume(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(3, 2, 3));
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                touched.add(target.offset(dx, 0, dz));
                touched.add(target.offset(dx, -1, dz));
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    touched.add(target.offset(dx, 1, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(104L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(target.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(target.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 2);
                    if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                        level.setBlock(target.offset(dx, 1, dz), Blocks.BARRIER.defaultBlockState(), 2);
                    }
                }
            }
            Player player = helper.makeMockPlayer(GameType.CREATIVE);
            player.getAbilities().instabuild = true;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            InteractionResult result = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (result != InteractionResult.CONSUME) {
                helper.fail("creative floor pour did not consume interaction: " + result);
                return;
            }
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            double total = 0.0;
            int cells = 0;
            for (var entry : FluidServerRuntime.snapshot(level).entrySet()) {
                double volume = VolumeModel.volume(table, entry.getValue());
                if (volume > 0.0) {
                    total += volume;
                    if (level.getBlockState(entry.getKey()).getBlock() instanceof LiquidBlock) {
                        cells++;
                    }
                }
            }
            if (Math.abs(total - LiquidGeometry.fullVolume()) > 1.0e-6
                    || cells < 2 || VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, target)) <= 0.0) {
                helper.fail("creative floor water vanished or unprojected: total=" + total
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void bucketPourFlowsOffPillarAndConservesVolume(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos pour = base.above(2);
        List<BlockPos> touched = List.of(base.below(), base, base.above(), pour);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(90L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(base, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(base.above(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pour, Blocks.AIR.defaultBlockState(), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            InteractionResult result = FluidBucketCompat.use(level, pour, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (result != InteractionResult.CONSUME) {
                helper.fail("bucket pour on pillar did not consume: " + result);
                return;
            }
            if (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.BUCKET) {
                helper.fail("bucket pour on pillar did not leave empty bucket");
                return;
            }
            for (int tick = 0; tick < 4; tick++) {
                FluidServerRuntime.tick(level);
            }
            double total = 0.0;
            boolean fell = false;
            for (var entry : FluidServerRuntime.snapshot(level).entrySet()) {
                double volume = VolumeModel.volume(table, entry.getValue());
                total += volume;
                if (volume > 0.0 && entry.getKey().getY() < pour.getY()) {
                    fell = true;
                }
            }
            if (Math.abs(total - LiquidGeometry.fullVolume()) > 1.0e-9) {
                helper.fail("bucket waterfall changed total volume: " + total);
                return;
            }
            if (!fell) {
                helper.fail("bucket water stayed at pour height without falling");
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Bucket")
    public static void bucketFillsAndDrainsWaterloggedVoidWithoutOverflow(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockState> originals = new ArrayList<>();
        originals.add(level.getBlockState(target));
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(89L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(target, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            InteractionResult pour = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, null);
            if (pour != InteractionResult.CONSUME) {
                helper.fail("waterlogged pour did not consume: " + pour);
                return;
            }
            BlockState wet = level.getBlockState(target);
            if (!wet.getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("waterlogged block was not marked wet");
                return;
            }
            double capacity = LiquidGeometry.capacity(wet, level, target);
            FluidContent placed = FluidServerRuntime.cell(level, target);
            if (Math.abs(VolumeModel.volume(table, placed) - capacity) > 1.0e-9) {
                helper.fail("waterlogged cell did not fill void capacity: "
                        + VolumeModel.volume(table, placed) + " vs " + capacity);
                return;
            }
            ItemStack remaining = player.getItemInHand(InteractionHand.MAIN_HAND);
            ContentCell left = remaining.get(ElesoraComponents.CONTENT_CELL.get());
            if (remaining.getItem() != Items.WATER_BUCKET || left == null || left.empty()) {
                helper.fail("partial pour did not leave exact remainder in bucket");
                return;
            }
            double leftVolume = VolumeModel.volume(table,
                    new FluidContent(left.moles(), left.temperature()));
            double expectedLeft = LiquidGeometry.fullVolume() - capacity;
            if (Math.abs(leftVolume - expectedLeft) > 1.0e-9) {
                helper.fail("bucket remainder mismatch: " + leftVolume + " vs " + expectedLeft);
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult fill = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, null);
            if (fill != InteractionResult.CONSUME) {
                helper.fail("waterlogged pickup did not consume: " + fill);
                return;
            }
            BlockState dry = level.getBlockState(target);
            if (dry.getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("pickup did not clear waterlogged flag");
                return;
            }
            if (!FluidServerRuntime.cell(level, target).empty()) {
                helper.fail("pickup left waterlogged cell behind");
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(target, originals.getFirst(), 2);
        }
    }
}

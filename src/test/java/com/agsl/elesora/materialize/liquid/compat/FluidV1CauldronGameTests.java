package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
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
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1CauldronGameTests {
    private FluidV1CauldronGameTests() {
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Cauldron")
    public static void bucketFillsCauldronAndPickupEmptiesConservatively(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        BlockPos target = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockState> originals = new ArrayList<>();
        originals.add(level.getBlockState(target));
        if (!activate(helper, level, 91L)) {
            return;
        }
        try {
            level.setBlock(target, Blocks.CAULDRON.defaultBlockState(), 2);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            InteractionResult pour = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (pour != InteractionResult.CONSUME) {
                helper.fail("water bucket on cauldron did not consume: " + pour);
                return;
            }
            if (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.BUCKET) {
                helper.fail("water bucket on cauldron did not leave empty bucket");
                return;
            }
            double full = LiquidGeometry.fullVolume();
            double volume = VolumeModel.volume(table, FluidServerRuntime.cell(level, target));
            if (Math.abs(volume - full) > 1.0e-9) {
                helper.fail("cauldron cell not filled: " + volume);
                return;
            }
            BlockState filled = level.getBlockState(target);
            if (!filled.is(Blocks.WATER_CAULDRON)
                    || filled.getValue(LayeredCauldronBlock.LEVEL) != 3) {
                helper.fail("cauldron projection not full water cauldron: " + filled);
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult fill = FluidBucketCompat.use(level, target, player,
                    InteractionHand.MAIN_HAND, Direction.UP);
            if (fill != InteractionResult.CONSUME) {
                helper.fail("empty bucket on cauldron did not consume: " + fill);
                return;
            }
            ItemStack hand = player.getItemInHand(InteractionHand.MAIN_HAND);
            ContentCell stored = hand.get(ElesoraComponents.CONTENT_CELL.get());
            if (hand.getItem() != Items.WATER_BUCKET || stored == null || stored.empty()) {
                helper.fail("bucket pickup from cauldron missing content");
                return;
            }
            double carried = VolumeModel.volume(table,
                    new FluidContent(stored.moles(), stored.temperature()));
            if (Math.abs(carried - full) > 1.0e-9) {
                helper.fail("bucket pickup changed cauldron water volume: " + carried);
                return;
            }
            if (!FluidServerRuntime.cell(level, target).empty()
                    || !level.getBlockState(target).is(Blocks.CAULDRON)) {
                helper.fail("emptied cauldron kept cell or state: "
                        + level.getBlockState(target));
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(target, originals.getFirst(), 2);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Cauldron")
    public static void bottleFillAndPourConserveCauldronUnits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos target = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockState> originals = new ArrayList<>();
        originals.add(level.getBlockState(target));
        if (!activate(helper, level, 92L)) {
            return;
        }
        try {
            level.setBlock(target, Blocks.CAULDRON.defaultBlockState(), 2);
            double full = LiquidGeometry.fullVolume();
            double unit = CauldronWater.unit();
            double temperature = 300.0;
            FluidContent fullCell = WorldgenWaterBaseline.sourceCell(table, water, temperature, full);
            FluidServerRuntime.commit(level, Map.of(target, fullCell));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            for (int taken = 1; taken <= 3; taken++) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
                InteractionResult result = CauldronCompat.use(level, target, player,
                        InteractionHand.MAIN_HAND);
                if (result != InteractionResult.CONSUME
                        || player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.POTION) {
                    helper.fail("glass bottle fill failed at unit " + taken + ": " + result);
                    return;
                }
                double expect = full - unit * taken;
                double actual = VolumeModel.volume(table, FluidServerRuntime.cell(level, target));
                if (Math.abs(actual - expect) > 1.0e-9) {
                    helper.fail("bottle fill volume mismatch: " + actual + " vs " + expect);
                    return;
                }
            }
            if (!level.getBlockState(target).is(Blocks.CAULDRON)) {
                helper.fail("emptied cauldron state after bottles: " + level.getBlockState(target));
                return;
            }
            for (int added = 1; added <= 3; added++) {
                player.setItemInHand(InteractionHand.MAIN_HAND,
                        PotionContents.createItemStack(Items.POTION, Potions.WATER));
                InteractionResult result = CauldronCompat.use(level, target, player,
                        InteractionHand.MAIN_HAND);
                if (result != InteractionResult.CONSUME
                        || player.getItemInHand(InteractionHand.MAIN_HAND).getItem() != Items.GLASS_BOTTLE) {
                    helper.fail("water bottle pour failed at unit " + added + ": " + result);
                    return;
                }
                double expect = unit * added;
                double actual = VolumeModel.volume(table, FluidServerRuntime.cell(level, target));
                if (Math.abs(actual - expect) > 1.0e-9) {
                    helper.fail("bottle pour volume mismatch: " + actual + " vs " + expect);
                    return;
                }
                BlockState state = level.getBlockState(target);
                if (!state.is(Blocks.WATER_CAULDRON)
                        || state.getValue(LayeredCauldronBlock.LEVEL) != added) {
                    helper.fail("bottle pour projection mismatch: " + state);
                    return;
                }
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(target, originals.getFirst(), 2);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Cauldron")
    public static void lowerFillLevelConsumesLedgerAndProjectsLevels(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        BlockPos target = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BlockState> originals = new ArrayList<>();
        originals.add(level.getBlockState(target));
        if (!activate(helper, level, 93L)) {
            return;
        }
        try {
            level.setBlock(target, Blocks.CAULDRON.defaultBlockState(), 2);
            CompositionData water = WaterSpecies.fromRules();
            double full = LiquidGeometry.fullVolume();
            double unit = CauldronWater.unit();
            FluidContent fullCell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, full);
            FluidServerRuntime.commit(level, Map.of(target, fullCell));
            for (int step = 1; step <= 3; step++) {
                BlockState state = level.getBlockState(target);
                LayeredCauldronBlock.lowerFillLevel(state, level, target);
                double actual = VolumeModel.volume(table, FluidServerRuntime.cell(level, target));
                double expect = Math.max(0.0, full - unit * step);
                if (Math.abs(actual - expect) > 1.0e-9) {
                    helper.fail("lowerFillLevel volume mismatch step=" + step
                            + " actual=" + actual + " expect=" + expect);
                    return;
                }
                BlockState projected = level.getBlockState(target);
                if (step == 3) {
                    if (!projected.is(Blocks.CAULDRON)) {
                        helper.fail("lowerFillLevel did not empty cauldron: " + projected);
                        return;
                    }
                } else if (!projected.is(Blocks.WATER_CAULDRON)
                        || projected.getValue(LayeredCauldronBlock.LEVEL) != 3 - step) {
                    helper.fail("lowerFillLevel projection mismatch step=" + step
                            + ": " + projected);
                    return;
                }
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(target, originals.getFirst(), 2);
        }
    }
}

package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class VanillaInteropGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    private VanillaInteropGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void waterloggedViewNeverQuenchesNeighbouringLava(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData water = species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (water == null) {
            helper.fail("water anchor composition missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos lava = pos.east();
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        LiquidFieldManager.add(level, pos, water, 4.0, ContentCapacity.of(level, pos) * 0.5);
        if (level.getBlockState(pos).getValue(BlockStateProperties.WATERLOGGED)) {
            helper.fail("our liquid injected the vanilla water view");
            return;
        }
        level.updateNeighborsAt(pos, Blocks.OAK_STAIRS);
        helper.runAfterDelay(3, () -> {
            BlockState state = level.getBlockState(lava);
            if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.COBBLESTONE)
                    || !state.getFluidState().is(FluidTags.LAVA)) {
                helper.fail("the WATERLOGGED view quenched natural lava: " + state);
                return;
            }
            Elesora.LOGGER.info("vanilla interop: waterlogged view stayed false, lava {}", state);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void naturalLavaReactsThroughTheDataDrivenAnchor(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData water = species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (water == null) {
            helper.fail("water anchor composition missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos lava = pos.east();
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        if (Reservoir.entryAt(level, lava) == null) {
            helper.fail("natural lava is not a reservoir boundary");
            return;
        }
        LiquidFieldManager.add(level, pos, water, 4.0, ContentCapacity.of(level, pos) * 0.5);
        double before = LiquidFieldManager.cell(level, pos).totalMoles();
        double gasBefore = gasMoles(level, pos);
        LiquidFieldTicker.tick(level);
        ContentCell after = LiquidFieldManager.cell(level, pos);
        double gasAfter = gasMoles(level, pos);
        if (before - after.totalMoles() <= 1.0e-6) {
            helper.fail("the finite side was not consumed: " + before + " -> "
                    + after.totalMoles());
            return;
        }
        if (gasAfter - gasBefore <= 1.0e-6) {
            helper.fail("the vapour was not injected: " + gasBefore + " -> " + gasAfter);
            return;
        }
        if (Math.abs((before - after.totalMoles()) - (gasAfter - gasBefore)) > 0.05) {
            helper.fail("the anchor reaction broke conservation: liquid "
                    + (before - after.totalMoles()) + " gas " + (gasAfter - gasBefore));
            return;
        }
        if (!level.getBlockState(lava).getFluidState().is(FluidTags.LAVA)) {
            helper.fail("the vanilla view owned the reaction");
            return;
        }
        Elesora.LOGGER.info("vanilla interop: lava boundary consumed {} moles, injected {} gas",
                before - after.totalMoles(), gasAfter - gasBefore);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void naturalWaterReactsThroughTheHotAnchor(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData lava = species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (lava == null) {
            helper.fail("lava anchor composition missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos water = pos.east();
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        if (Reservoir.entryAt(level, water) == null) {
            helper.fail("natural water is not a reservoir boundary");
            return;
        }
        LiquidFieldManager.add(level, pos, lava, 4.0, ContentCapacity.of(level, pos) * 0.5);
        double before = LiquidFieldManager.cell(level, pos).totalMoles();
        double gasBefore = gasMoles(level, pos);
        LiquidFieldTicker.tick(level);
        ContentCell after = LiquidFieldManager.cell(level, pos);
        double gasAfter = gasMoles(level, pos);
        if (before - after.totalMoles() <= 1.0e-6 || gasAfter - gasBefore <= 1.0e-6) {
            helper.fail("hot anchor did not react: liquid " + before + " -> "
                    + after.totalMoles() + " gas " + gasBefore + " -> " + gasAfter);
            return;
        }
        Elesora.LOGGER.info("vanilla interop: water boundary consumed {} moles, injected {} gas",
                before - after.totalMoles(), gasAfter - gasBefore);
        helper.succeed();
    }

    private static CompositionData species(ResourceLocation id, ElementTable table) {
        List<ElementCount> counts = CompositionStore.get(id);
        if (counts.isEmpty()) {
            return null;
        }
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        double total = 0.0;
        for (double amount : FieldManager.gasSpeciesAt(level, pos, 4.0).values()) {
            total += amount;
        }
        return total;
    }
}

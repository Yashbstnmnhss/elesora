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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidReactionProgressGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final int RADIUS = 4;
    private static final double EPSILON = 1.0e-9;

    private LiquidReactionProgressGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 160, batch = "liquid_behavior_reaction")
    public static void reactionConsumesReactantProducesGasAndResumesAfterProductRemoval(
            GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> water = CompositionStore.get(
                ResourceLocation.parse("minecraft:water_bucket"));
        List<ElementCount> lava = CompositionStore.get(
                ResourceLocation.parse("minecraft:lava_bucket"));
        if (water.isEmpty() || lava.isEmpty()) {
            helper.fail("water/lava anchor compositions missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER).offset(0, 200, 0);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double capacity = ContentCapacity.of(level, pos);
        CompositionData waterData = new CompositionData(
                GasSubstance.of(table, water).formula(), water);
        CompositionData lavaData = new CompositionData(
                GasSubstance.of(table, lava).formula(), lava);
        ContentCell cell = new ContentCell(Math.max(1.0e-3, capacity),
                Map.of(waterData, 8.0, lavaData, 8.0), 300.0);
        ContentField.get(level).put(pos, cell);
        String product = GasSubstance.of(table, water).formula();
        FluidRules original = FluidRules.get();
        FluidRules noEvaporation = new FluidRules(original.axes(), original.flow(),
                original.motion(), original.buoyancy(), original.fall(), original.canSwim(),
                original.canDrown(), original.anchors(), original.sounds(), original.effects(),
                new FluidRules.Evaporation(0.0), original.condensation(), original.phase(),
                original.reactions(), original.mixing(), original.immersion());
        List<Double> reactant = new ArrayList<>();
        List<Double> productGas = new ArrayList<>();
        try {
            FluidRules.set(noEvaporation);
            reactant.add(waterMoles(level, pos, waterData));
            productGas.add(gasMoles(level, pos));
            for (int step = 0; step < 10; step++) {
                LiquidFieldTicker.tick(level);
                reactant.add(waterMoles(level, pos, waterData));
                productGas.add(gasMoles(level, pos));
            }
            assertStrictlyDecreasing(helper, reactant, "reactant");
            assertStrictlyIncreasing(helper, productGas, "product gas");
            assertNoStallThenJump(helper, reactant, "reactant");
            assertNoStallThenJump(helper, productGas, "product gas");
            double lastGas = productGas.get(productGas.size() - 1);
            double absorbed = FieldManager.absorbGas(level, pos, RADIUS, product, lastGas);
            double gasAfterAbsorb = gasMoles(level, pos);
            double reactantBeforeResume = waterMoles(level, pos, waterData);
            for (int step = 0; step < 5; step++) {
                LiquidFieldTicker.tick(level);
            }
            double reactantAfterResume = waterMoles(level, pos, waterData);
            double gasAfterResume = gasMoles(level, pos);
            if (reactantAfterResume >= reactantBeforeResume - EPSILON) {
                helper.fail("reaction did not resume after the product was removed: reactant "
                        + reactantBeforeResume + " -> " + reactantAfterResume);
                return;
            }
            if (gasAfterResume <= gasAfterAbsorb + EPSILON) {
                helper.fail("no new product gas after the product was removed: absorbed="
                        + absorbed + " gas=" + gasAfterAbsorb + " -> " + gasAfterResume);
                return;
            }
        } finally {
            FluidRules.set(original);
        }
        helper.succeed();
    }

    private static double waterMoles(ServerLevel level, BlockPos pos,
                                     CompositionData water) {
        return ContentField.get(level).cell(pos).moles().getOrDefault(water, 0.0);
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        double total = 0.0;
        for (double amount : FieldManager.gasSpeciesAt(level, pos, RADIUS).values()) {
            total += amount;
        }
        return total;
    }

    private static void assertStrictlyDecreasing(GameTestHelper helper, List<Double> series,
                                                 String label) {
        for (int index = 1; index < series.size(); index++) {
            if (!(series.get(index) < series.get(index - 1) - EPSILON)) {
                helper.fail(label + " did not decrease at step " + index + ": " + series);
                return;
            }
        }
    }

    private static void assertStrictlyIncreasing(GameTestHelper helper, List<Double> series,
                                                 String label) {
        for (int index = 1; index < series.size(); index++) {
            if (!(series.get(index) > series.get(index - 1) + EPSILON)) {
                helper.fail(label + " did not increase at step " + index + ": " + series);
                return;
            }
        }
    }

    private static void assertNoStallThenJump(GameTestHelper helper, List<Double> series,
                                              String label) {
        for (int index = 0; index + 3 < series.size(); index++) {
            double first = series.get(index);
            double second = series.get(index + 1);
            double third = series.get(index + 2);
            double fourth = series.get(index + 3);
            boolean stalled = Math.abs(second - first) <= EPSILON
                    && Math.abs(third - second) <= EPSILON;
            boolean jumped = Math.abs(fourth - third) > EPSILON;
            if (stalled && jumped) {
                helper.fail(label + " stalled for two ticks then jumped: " + series);
                return;
            }
        }
    }
}

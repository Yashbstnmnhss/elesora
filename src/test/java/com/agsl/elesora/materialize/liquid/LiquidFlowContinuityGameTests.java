package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidFlowContinuityGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final double EPSILON = 1.0e-9;

    private LiquidFlowContinuityGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "liquid_behavior_flow_continuity")
    public static void spreadProgressesEveryTickWhileCapacityRemains(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER).offset(0, 240, 0);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        List<BlockPos> neighbours = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            level.setBlockAndUpdate(next, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true));
            neighbours.add(next);
        }
        CompositionData species = new CompositionData("probe",
                List.of(new ElementCount(0, 2)));
        FluidRules original = FluidRules.get();
        FluidRules noEvaporation = new FluidRules(original.axes(), original.flow(),
                original.motion(), original.buoyancy(), original.fall(), original.canSwim(),
                original.canDrown(), original.anchors(), original.sounds(), original.effects(),
                new FluidRules.Evaporation(0.0), original.condensation(), original.phase(),
                original.reactions(), original.mixing(), original.immersion());
        List<Double> stored = new ArrayList<>();
        try {
            FluidRules.set(noEvaporation);
            for (int step = 0; step < 4; step++) {
                LiquidFieldManager.add(level, pos, species, 2.0, 0.3);
                LiquidFieldTicker.tick(level);
                stored.add(neighbourMoles(level, neighbours));
            }
            assertStrictlyIncreasing(helper, stored, "stored in neighbours");
            assertNoStallThenJump(helper, stored, "stored in neighbours");
        } finally {
            FluidRules.set(original);
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            for (BlockPos next : neighbours) {
                ContentField.get(level).put(next, ContentCell.EMPTY);
                level.setBlockAndUpdate(next, Blocks.AIR.defaultBlockState());
            }
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    private static double neighbourMoles(ServerLevel level, List<BlockPos> neighbours) {
        double total = 0.0;
        for (BlockPos pos : neighbours) {
            total += ContentField.get(level).cell(pos).totalMoles();
        }
        return total;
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

package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidSpillGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    private LiquidSpillGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void nonPlayerPlacementSpillsInsteadOfLeavingAGhostCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos drain = pos.below();
        level.setBlockAndUpdate(drain, ModBlocks.CONTENT_DISPLAY.get().defaultBlockState());
        CompositionData species = new CompositionData("probe",
                List.of(new ElementCount(0, 2)));
        ContentCell cell = new ContentCell(1.0, Map.of(species, 4.0), 300.0);
        ContentField.get(level).put(pos, cell);
        level.setBlockAndUpdate(pos, Blocks.BARRIER.defaultBlockState());
        if (LiquidFieldManager.canHold(level, pos)) {
            helper.fail("barrier must not hold liquid (capacity model changed?)");
            return;
        }
        if (!ContentField.get(level).cell(pos).empty()) {
            helper.fail("ghost cell left at the replaced block");
            return;
        }
        if (ContentField.get(level).cell(drain).totalMoles() <= 0.0) {
            helper.fail("displaced liquid did not spill to the neighbour below");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void unrecoverableLossEntersTheContentLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(pos.relative(direction), Blocks.BARRIER.defaultBlockState());
        }
        CompositionData species = new CompositionData("probe",
                List.of(new ElementCount(0, 2)));
        double beforeVolume = ContentLedger.environmentVolume(level);
        double beforeMoles = ContentLedger.environmentMoles(level);
        ContentCell cell = new ContentCell(0.5, Map.of(species, 2.0), 300.0);
        ContentField.get(level).put(pos, cell);
        LiquidFieldManager.spill(level, pos, cell);
        double lostVolume = ContentLedger.environmentVolume(level) - beforeVolume;
        double lostMoles = ContentLedger.environmentMoles(level) - beforeMoles;
        if (lostVolume <= 0.0 || lostMoles <= 0.0) {
            helper.fail("environment loss was not recorded: volume=" + lostVolume
                    + " moles=" + lostMoles);
            return;
        }
        helper.succeed();
    }
}

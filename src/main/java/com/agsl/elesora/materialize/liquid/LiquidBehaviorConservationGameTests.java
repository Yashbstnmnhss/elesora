package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidBehaviorConservationGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final int RADIUS = 8;
    private static final double TOLERANCE = 1.0e-6;

    private LiquidBehaviorConservationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 160,
            batch = "liquid_behavior_conservation")
    public static void placeThenBreakWaterloggedBlockConservesFieldBlockAndLedger(
            GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER).offset(0, 160, 0);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ContentField.get(level).put(pos, ContentCell.EMPTY);
        CompositionData species = new CompositionData("probe",
                List.of(new ElementCount(0, 2)));
        ContentCell initial = new ContentCell(0.5, Map.of(species, 2.0), 300.0);
        ContentField.get(level).put(pos, initial);
        Amount before = localAmount(level, pos);
        double environmentMoles = ContentLedger.environmentMoles(level);
        double environmentVolume = ContentLedger.environmentVolume(level);
        double gasMoles = ContentLedger.audit(level).gasMoles();
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot,
                Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, true), null));
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        ContentCell placedCell = ContentField.get(level).cell(pos);
        if (!placedCell.moles().equals(initial.moles())) {
            helper.fail("placing a waterloggable block changed the cell: " + placedCell);
            return;
        }
        Amount placed = localAmount(level, pos);
        if (!placed.matches(before, TOLERANCE)) {
            helper.fail("placing a waterloggable block changed field content: before=" + before
                    + " after=" + placed);
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(20, () -> {
            Amount after = localAmount(level, pos);
            double ventedMoles = ContentLedger.environmentMoles(level) - environmentMoles;
            double ventedVolume = ContentLedger.environmentVolume(level) - environmentVolume;
            double gas = ContentLedger.audit(level).gasMoles() - gasMoles;
            double lostMoles = before.moles() - after.moles();
            double lostVolume = before.volume() - after.volume();
            if (lostMoles > ventedMoles + gas + TOLERANCE) {
                helper.fail("moles vanished without a vent entry: before=" + before
                        + " after=" + after + " environment=" + ventedMoles
                        + " gas=" + gas);
                return;
            }
            if (after.moles() > before.moles() + TOLERANCE) {
                helper.fail("moles were created across place/break: before=" + before
                        + " after=" + after);
                return;
            }
            if (lostVolume > ventedVolume + TOLERANCE) {
                helper.fail("volume vanished without a vent entry: before=" + before
                        + " after=" + after + " environment=" + ventedVolume);
                return;
            }
            if (after.volume() > before.volume() + TOLERANCE) {
                helper.fail("volume was created across place/break: before=" + before
                        + " after=" + after);
                return;
            }
            if (ventedMoles <= TOLERANCE && ventedVolume <= TOLERANCE
                    && gas <= TOLERANCE && !after.matches(before, TOLERANCE)) {
                helper.fail("content changed without any vent: before=" + before
                        + " after=" + after);
                return;
            }
            if (after.moles() <= TOLERANCE) {
                helper.fail("the broken waterlogged block left no liquid anywhere: before="
                        + before + " after=" + after);
                return;
            }
            helper.succeed();
        });
    }

    private static Amount localAmount(ServerLevel level, BlockPos center) {
        ContentField field = ContentField.get(level);
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        double volume = 0.0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -RADIUS, -RADIUS),
                center.offset(RADIUS, RADIUS, RADIUS))) {
            ContentCell cell = field.cell(pos);
            if (!cell.empty()) {
                volume += cell.volume();
                for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                    moles.merge(entry.getKey(), entry.getValue(), Double::sum);
                }
            }
            if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                volume += holder.cell().volume();
                for (Map.Entry<CompositionData, Double> entry
                        : holder.cell().moles().entrySet()) {
                    moles.merge(entry.getKey(), entry.getValue(), Double::sum);
                }
            }
        }
        double total = 0.0;
        for (double amount : moles.values()) {
            total += amount;
        }
        return new Amount(total, volume);
    }

    private record Amount(double moles, double volume) {
        boolean matches(Amount other, double tolerance) {
            return Math.abs(moles - other.moles) <= tolerance
                    && Math.abs(volume - other.volume) <= tolerance;
        }
    }
}

package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidCondensation;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1CondensationGameTests {
    private FluidV1CondensationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Condensation")
    public static void condensationAbsorbsGasAndConservesAcrossCalls(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        CompositionData liquid = new CompositionData(
                GasSubstance.of(table, counts).formula(), counts);
        List<ElementCount> vaporCounts = List.of(new ElementCount(0, 2));
        String vapor = GasSubstance.of(table, vaporCounts).formula();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(119L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            prepareBox(level, pos);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, liquid, 300.0, 0.5);
            data.commit(Map.of(pos, cell));
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.5;
            double z = pos.getZ() + 0.5;
            FieldManager.injectGas(level, x, y, z, vapor, 3.0, 300.0);
            double beforeMoles = FluidServerRuntime.cell(level, pos).totalMoles();
            double absorbedTotal = 0.0;
            for (int call = 0; call < 4; call++) {
                double gasBefore = FieldManager.state(level).gasAmountAt(x, y, z, 2.0);
                LiquidCondensation.tick(level, table, data);
                double gasAfter = FieldManager.state(level).gasAmountAt(x, y, z, 2.0);
                absorbedTotal += gasBefore - gasAfter;
            }
            FluidContent after = FluidServerRuntime.cell(level, pos);
            double afterMoles = after.totalMoles();
            double condensed = 0.0;
            for (Map.Entry<CompositionData, Double> entry : after.amounts().entrySet()) {
                if (entry.getKey().formula().equals(vapor)) {
                    condensed += entry.getValue();
                }
            }
            if (!(absorbedTotal > 0.0) || Math.abs(absorbedTotal - condensed) > 1.0e-8
                    || Math.abs(afterMoles - beforeMoles - condensed) > 1.0e-8) {
                helper.fail("condensation mass mismatch absorbed=" + absorbedTotal
                        + " condensed=" + condensed + " moles=" + beforeMoles
                        + "->" + afterMoles);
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Condensation")
    public static void condensationPrefersHigherPartialPressure(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty() || table.elements().size() < 2) {
            helper.fail("element table or water species missing");
            return;
        }
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        CompositionData liquid = new CompositionData(
                GasSubstance.of(table, counts).formula(), counts);
        List<ElementCount> richCounts = List.of(new ElementCount(0, 2));
        List<ElementCount> leanCounts = List.of(new ElementCount(1, 1));
        String rich = GasSubstance.of(table, richCounts).formula();
        String lean = GasSubstance.of(table, leanCounts).formula();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(120L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            prepareBox(level, pos);
            data.commit(Map.of(pos, WorldgenWaterBaseline.sourceCell(table, liquid, 300.0, 0.5)));
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.5;
            double z = pos.getZ() + 0.5;
            FieldManager.injectGas(level, x, y, z, rich, 6.0, 300.0);
            FieldManager.injectGas(level, x, y, z, lean, 1.0, 300.0);
            Map<String, Double> before = FieldManager.gasSpeciesAt(level, pos, 2.0);
            LiquidCondensation.tick(level, table, data);
            Map<String, Double> after = FieldManager.gasSpeciesAt(level, pos, 2.0);
            if (after.getOrDefault(rich, 0.0) >= before.getOrDefault(rich, 0.0)
                    || Math.abs(after.getOrDefault(lean, 0.0)
                    - before.getOrDefault(lean, 0.0)) > 1.0e-6) {
                helper.fail("condensation partial pressure preference failed before=" + before
                        + " after=" + after);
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Condensation")
    public static void condensationConservesEnthalpyLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        CompositionData liquid = new CompositionData(
                GasSubstance.of(table, counts).formula(), counts);
        List<ElementCount> vaporCounts = List.of(new ElementCount(0, 2));
        String vapor = GasSubstance.of(table, vaporCounts).formula();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(121L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            prepareBox(level, pos);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, liquid, 300.0, 0.5);
            data.commit(Map.of(pos, cell));
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.5;
            double z = pos.getZ() + 0.5;
            FieldManager.injectGas(level, x, y, z, vapor, 3.0, 300.0);
            double beforeMoles = FluidServerRuntime.cell(level, pos).totalMoles();
            HeatLedger.Report before = HeatLedger.report(level);
            LiquidCondensation.tick(level, table, data);
            HeatLedger.Report after = HeatLedger.report(level);
            double afterMoles = FluidServerRuntime.cell(level, pos).totalMoles();
            double scale = Math.max(1.0, Math.max(Math.abs(before.total()),
                    Math.abs(after.total())));
            if (!(afterMoles > beforeMoles)
                    || Math.abs(before.total() - after.total()) > scale * 1.0e-9) {
                helper.fail("condensation enthalpy ledger mismatch moles=" + beforeMoles
                        + "->" + afterMoles + " ledger=" + before.total()
                        + "->" + after.total());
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

    private static List<BlockPos> box(BlockPos center) {
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        return touched;
    }

    private static void prepareBox(ServerLevel level, BlockPos pos) {
        for (BlockPos blockPos : box(pos)) {
            level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
        }
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
    }
}

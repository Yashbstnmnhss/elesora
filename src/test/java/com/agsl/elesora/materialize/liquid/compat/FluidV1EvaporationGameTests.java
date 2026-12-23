package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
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
public final class FluidV1EvaporationGameTests {
    private FluidV1EvaporationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Evaporation")
    public static void hotCellEvaporatesIntoGasFieldAndCools(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        Compound compound = CompoundGenerator.create(table, water.counts());
        if (compound == null) {
            helper.fail("cannot resolve water compound");
            return;
        }
        double boiling = PhaseResolver.boilingPoint(compound, ThermoHolder.get());
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos gasPos = pos.above();
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(113L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            prepareBox(level, pos);
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, water, boiling + 2000.0,
                    LiquidGeometry.fullVolume());
            if (hot.empty()) {
                helper.fail("hot cell missing");
                return;
            }
            double initialTemperature = hot.temperature();
            data.commit(Map.of(pos, hot));
            double liquidBefore = hot.totalMoles();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            double liquidAfter = 0.0;
            double temperatureAfter = 0.0;
            for (FluidContent cell : FluidServerRuntime.snapshot(level).values()) {
                liquidAfter += cell.amounts().getOrDefault(water, 0.0);
                temperatureAfter = Math.max(temperatureAfter, cell.temperature());
            }
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gas = node == null ? 0.0
                    : node.parts().values().stream().mapToDouble(GasParcel::moles).sum();
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            double scale = Math.max(1.0, Math.max(Math.abs(ledgerBefore.total()),
                    Math.abs(ledgerAfter.total())));
            if (!(liquidAfter < liquidBefore) || !(gas > 0.0)
                    || Math.abs((liquidBefore - liquidAfter) - gas) > 1.0e-9
                    || !(temperatureAfter < initialTemperature)
                    || !(ledgerAfter.latent() > ledgerBefore.latent())
                    || Math.abs(ledgerBefore.total() - ledgerAfter.total()) > scale * 1.0e-9) {
                helper.fail("hot evaporation mismatch before=" + liquidBefore
                        + " after=" + liquidAfter + " gas=" + gas
                        + " temp=" + initialTemperature + "->" + temperatureAfter
                        + " latent=" + ledgerBefore.latent() + "->" + ledgerAfter.latent()
                        + " ledger=" + ledgerBefore.total() + "->" + ledgerAfter.total());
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Evaporation")
    public static void coldCellDoesNotEvaporate(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos gasPos = pos.above();
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(114L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            prepareBox(level, pos);
            FluidContent cold = WorldgenWaterBaseline.sourceCell(table, water, 250.0,
                    LiquidGeometry.fullVolume());
            data.commit(Map.of(pos, cold));
            double before = cold.totalMoles();
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            double after = FluidServerRuntime.cell(level, pos).amounts().getOrDefault(water, 0.0);
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gas = node == null ? 0.0
                    : node.parts().values().stream().mapToDouble(GasParcel::moles).sum();
            if (Math.abs(after - before) > 1.0e-12 || gas != 0.0) {
                helper.fail("cold cell evaporated: liquid " + before + "->" + after
                        + " gas=" + gas);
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

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Evaporation")
    public static void evaporationRejectsAtFullGasBudgetThenRetriesOnce(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        Compound compound = CompoundGenerator.create(table, water.counts());
        if (compound == null) {
            helper.fail("cannot resolve water compound");
            return;
        }
        double boiling = PhaseResolver.boilingPoint(compound, ThermoHolder.get());
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos carrierPos = pos.east(2);
        BlockPos releasePos = pos.above();
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        BlockState carrierOriginal = level.getBlockState(carrierPos);
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(115L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            FluidServerRuntime.clear(level);
            prepareBox(level, pos);
            level.setBlock(carrierPos, Blocks.AIR.defaultBlockState(), 2);
            FluidContent hot = WorldgenWaterBaseline.sourceCell(table, water, boiling + 2000.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(pos, hot));
            BlockState blockBefore = level.getBlockState(pos);
            double temperatureBefore = hot.temperature();
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x223344, 0.5);
            if (!grid.tryDeposit(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ(),
                    Map.of(carrier, 1.0), 300.0)) {
                helper.fail("carrier node was not created");
                return;
            }
            GasGrid.Node carrierBefore = grid.nodeAt(carrierPos.getX(), carrierPos.getY(),
                    carrierPos.getZ());
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            FluidServerRuntime.tick(level);
            FluidContent rejected = FluidServerRuntime.cell(level, pos);
            GasGrid.Node releaseAfter = grid.nodeAt(releasePos.getX(), releasePos.getY(),
                    releasePos.getZ());
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            double scale = Math.max(1.0, Math.abs(ledgerBefore.total()));
            if (!rejected.equals(hot) || !blockBefore.equals(level.getBlockState(pos))
                    || grid.size() != 1 || releaseAfter != null
                    || carrierBefore == null
                    || !carrierBefore.equals(grid.nodeAt(carrierPos.getX(), carrierPos.getY(),
                    carrierPos.getZ()))
                    || Math.abs(ledgerBefore.total() - ledgerAfter.total()) > scale * 1.0e-9) {
                helper.fail("full gas budget changed v1 cell=" + rejected.equals(hot)
                        + " block=" + blockBefore.equals(level.getBlockState(pos))
                        + " state=" + level.getBlockState(pos)
                        + " grid=" + grid.size() + " release=" + releaseAfter
                        + " carrierSame=" + (carrierBefore != null
                        && carrierBefore.equals(grid.nodeAt(carrierPos.getX(),
                        carrierPos.getY(), carrierPos.getZ())))
                        + " ledger=" + ledgerBefore.total() + "->" + ledgerAfter.total());
                return;
            }
            grid.setBudget(2);
            HeatLedger.Report retryBefore = HeatLedger.report(level);
            FluidServerRuntime.tick(level);
            FluidContent accepted = FluidServerRuntime.cell(level, pos);
            GasGrid.Node releaseNode = grid.nodeAt(releasePos.getX(), releasePos.getY(),
                    releasePos.getZ());
            HeatLedger.Report retryAfter = HeatLedger.report(level);
            double retryScale = Math.max(1.0, Math.abs(retryBefore.total()));
            double loss = hot.amounts().getOrDefault(water, 0.0)
                    - accepted.amounts().getOrDefault(water, 0.0);
            double gas = 0.0;
            if (releaseNode != null) {
                for (GasParcel parcel : releaseNode.parts().values()) {
                    gas += parcel.moles();
                }
            }
            if (!(loss > 0.0) || !(gas > 0.0) || Math.abs(gas - loss) > 1.0e-9
                    || !(accepted.temperature() < temperatureBefore)
                    || grid.size() != 2 || releaseNode == null
                    || Math.abs(retryBefore.total() - retryAfter.total()) > retryScale * 1.0e-9) {
                helper.fail("gas budget retry mismatch loss=" + loss + " gas=" + gas
                        + " temp=" + temperatureBefore + "->" + accepted.temperature()
                        + " grid=" + grid.size()
                        + " ledger=" + retryBefore.total() + "->" + retryAfter.total());
                return;
            }
            helper.succeed();
        } finally {
            grid.setBudget(originalBudget);
            grid.clear();
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
            level.setBlock(carrierPos, carrierOriginal, 2);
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

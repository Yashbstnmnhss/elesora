package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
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
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidEvaporationGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    private LiquidEvaporationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void hotCellEvaporatesIntoTheGasField(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        Compound compound = CompoundGenerator.create(table, counts);
        if (compound == null) {
            helper.fail("cannot build probe compound");
            return;
        }
        double boiling = PhaseResolver.boilingPoint(compound, ThermoHolder.get());
        ContentCell hot = new ContentCell(0.5, Map.of(new CompositionData(formula, counts), 4.0),
                boiling + 2000.0);
        ContentField.get(level).put(pos, hot);
        FieldManager.clearGas(level);
        double liquidBefore = hot.totalMoles();
        double gasBefore = gasMoles(level, pos);
        LiquidFieldTicker.evaporate(level);
        ContentCell after = LiquidFieldManager.cell(level, pos);
        double gasAfter = gasMoles(level, pos);
        if (after.totalMoles() >= liquidBefore) {
            helper.fail("hot liquid did not evaporate: " + liquidBefore + " -> "
                    + after.totalMoles());
            return;
        }
        if (gasAfter <= gasBefore) {
            helper.fail("evaporated moles did not enter the gas field: " + gasBefore
                    + " -> " + gasAfter);
            return;
        }
        if (after.temperature() >= hot.temperature()) {
            helper.fail("evaporation did not consume latent heat: " + hot.temperature()
                    + " -> " + after.temperature());
            return;
        }
        Elesora.LOGGER.info("evaporation: liquid {} -> {} gas {} -> {}",
                liquidBefore, after.totalMoles(), gasBefore, gasAfter);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void coldCellDoesNotEvaporate(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        ContentCell cold = new ContentCell(0.5, Map.of(new CompositionData(formula, counts), 4.0),
                250.0);
        ContentField.get(level).put(pos, cold);
        double gasBefore = gasMoles(level, pos);
        LiquidFieldTicker.evaporate(level);
        if (LiquidFieldManager.cell(level, pos).totalMoles() < cold.totalMoles()) {
            helper.fail("cold liquid evaporated below its boiling point");
            return;
        }
        if (gasMoles(level, pos) != gasBefore) {
            helper.fail("cold liquid injected gas");
            return;
        }
        helper.succeed();
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        double total = 0.0;
        for (double value : FieldManager.gasSpeciesAt(level, pos, 4.0).values()) {
            total += value;
        }
        return total;
    }
}

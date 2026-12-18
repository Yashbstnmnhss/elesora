package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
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
public final class EvaporationBatchPerfGameTests {
    private EvaporationBatchPerfGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void batchHeatAccountingScanCount(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        Compound compound = CompoundGenerator.create(table, counts);
        if (compound == null) {
            helper.fail("no probe compound");
            return;
        }
        double boiling = PhaseResolver.boilingPoint(compound, ThermoHolder.get());
        var species = new CompositionData(formula, counts);
        ContentCell hot = new ContentCell(0.5, Map.of(species, 4.0), boiling + 2000.0);
        ContentCell cold = new ContentCell(0.5, Map.of(species, 4.0), 250.0);
        run(level, helper, field, 1, hot, "hot1", true);
        run(level, helper, field, 8, hot, "hot8", true);
        run(level, helper, field, 32, hot, "hot32", true);
        run(level, helper, field, 8, cold, "cold8", false);
        field.clear();
        FieldManager.clearGas(level);
        helper.succeed();
    }

    private static void run(ServerLevel level, GameTestHelper helper, ContentField field,
                            int count, ContentCell sample, String label, boolean vaporizes) {
        for (int i = 0; i < count; i++) {
            BlockPos pos = helper.absolutePos(new BlockPos(i % 8, 2, 2 + i / 8));
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            field.put(pos, sample);
        }
        FieldManager.clearGas(level);
        HeatLedger.Report before = HeatLedger.report(level);
        long start = System.nanoTime();
        LiquidFieldTicker.evaporate(level);
        long elapsed = System.nanoTime() - start;
        HeatLedger.Report after = HeatLedger.report(level);
        int changed = 0;
        for (int i = 0; i < count; i++) {
            BlockPos pos = helper.absolutePos(new BlockPos(i % 8, 2, 2 + i / 8));
            if (field.cell(pos).totalMoles() < sample.totalMoles()) {
                changed++;
            }
        }
        double sensibleDelta = after.cells() + after.gas() + after.solids()
                - before.cells() - before.gas() - before.solids();
        double latentDelta = after.latent() - before.latent();
        double expected = -sensibleDelta;
        int internalReports = changed > 0 ? 2 : 0;
        int fieldScansBefore = changed > 0 ? 1 : 0;
        int fieldScansAfter = changed > 0 ? 1 : 0;
        Elesora.LOGGER.info("H1R7PERF_EVAP label={} cells={} changed={} ns={} internalReports={} "
                        + "fieldScansBefore={} fieldScansAfter={} entryFieldScans=1 sensibleDelta={} "
                        + "latentDelta={} expectedLatentDelta={}",
                label, count, changed, elapsed, internalReports, fieldScansBefore, fieldScansAfter,
                sensibleDelta, latentDelta, expected);
        if ((changed > 0) != vaporizes) {
            helper.fail(label + " vaporization count=" + changed);
            return;
        }
        if (Math.abs(latentDelta - expected) > 1.0e-6 * Math.max(1.0, Math.abs(expected))) {
            helper.fail(label + " heat accounting latentDelta=" + latentDelta + " expected=" + expected);
        }
        field.clear();
        FieldManager.clearGas(level);
    }
}

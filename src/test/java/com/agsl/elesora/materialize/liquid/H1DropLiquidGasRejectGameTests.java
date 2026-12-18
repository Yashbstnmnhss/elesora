package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropLiquidGasRejectGameTests {
    private static final String BATCH = "serial_h1_drop_liquid_gas_reject";
    private static final double EPS = 1.0e-9;
    private static final List<String> LINES = new ArrayList<>();

    private H1DropLiquidGasRejectGameTests() {
    }

    private record EvapCase(CompositionData material, double temperature, boolean standardGas) {
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        Elesora.LOGGER.info("H1DROP_LIQUID_GAS_REJECT {}", text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-liquid-gas-reject-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
        } catch (IOException error) {
            Elesora.LOGGER.error("H1DROP_LIQUID_GAS_REJECT save failed {}", error.toString());
        }
    }

    private static String compositionText(CompositionData value) {
        if (value == null) {
            return "null";
        }
        return value.formula() + "[counts=" + value.counts()
                + ",key=" + value.canonicalKey() + "]";
    }

    private static String cellText(ContentCell cell) {
        if (cell == null) {
            return "null";
        }
        if (cell.empty()) {
            return "EMPTY[volume=" + cell.volume() + ",temp=" + cell.temperature() + "]";
        }
        StringBuilder moles = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!first) {
                moles.append(",");
            }
            first = false;
            moles.append(compositionText(entry.getKey())).append("=").append(entry.getValue());
        }
        moles.append("}");
        return "cell[volume=" + cell.volume() + ",totalMoles=" + cell.totalMoles()
                + ",temp=" + cell.temperature() + ",moles=" + moles + "]";
    }

    private static String ledgerText(HeatLedger.Report report) {
        return "ledger[total=" + report.total() + ",cells=" + report.cells()
                + ",gas=" + report.gas() + ",reservoirs=" + report.reservoirs()
                + ",solids=" + report.solids() + ",items=" + report.items()
                + ",latent=" + report.latent() + ",environment=" + report.environment() + "]";
    }

    private static String gasNodeText(GasGrid.Node node) {
        if (node == null) {
            return "null";
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
            parts.add(entry.getKey().formula() + "|" + entry.getKey().identity().key()
                    + "=" + entry.getValue().moles());
        }
        parts.sort(String::compareTo);
        return "node[x=" + node.x() + ",y=" + node.y() + ",z=" + node.z()
                + ",amount=" + node.amount() + ",temp=" + node.temperature()
                + ",parts=" + parts + "]";
    }

    private static boolean heatConserved(HeatLedger.Report before, HeatLedger.Report after) {
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        return Math.abs(after.total() - before.total()) <= tolerance;
    }

    private static boolean sameNode(GasGrid.Node first, GasGrid.Node second) {
        return first == null ? second == null : first.equals(second);
    }

    private static void reset(ServerLevel level) {
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        HeatLedger.clear(level);
    }

    private static EvapCase findEvapCase(ElementTable table, double ambient, double pressure) {
        EvapCase fallback = null;
        var thermo = ThermoHolder.get();
        for (Element element : table.elements()) {
            for (int count = 1; count <= 4; count++) {
                List<ElementCount> counts = List.of(new ElementCount(element.index(), count));
                Compound compound = CompoundGenerator.create(table, counts);
                if (compound == null) {
                    continue;
                }
                double boiling = PhaseResolver.boilingPoint(compound, thermo);
                if (!Double.isFinite(boiling)) {
                    continue;
                }
                double hot = Math.floor(Math.min(4990.0,
                        Math.max(boiling + 100.0, ambient + 50.0)) * 10.0) / 10.0;
                if (!(hot > ambient)
                        || compound.phase(hot, pressure, thermo) != Phase.GAS) {
                    continue;
                }
                CompositionData material = new CompositionData(
                        GasSubstance.of(table, counts).formula(), counts);
                boolean standardGas = compound.phase(thermo.standardTemperature(), pressure, thermo)
                        == Phase.GAS;
                EvapCase candidate = new EvapCase(material, hot, standardGas);
                if (standardGas) {
                    return candidate;
                }
                if (fallback == null) {
                    fallback = candidate;
                }
            }
        }
        return fallback;
    }

    private static ContentCell cooledRemaining(ElementTable table, LiquidPhaseChange.Transfer split) {
        ContentCell remaining = split.remaining();
        if (remaining.empty()) {
            return ContentCell.EMPTY;
        }
        double atomMoles = 0.0;
        for (Map.Entry<CompositionData, Double> entry : split.vapor().entrySet()) {
            atomMoles += entry.getValue() * LiquidPhaseChange.atoms(entry.getKey().counts());
        }
        return remaining.withTemperature(remaining.temperature()
                - LiquidPhaseChange.latentDelta(table, remaining, atomMoles));
    }

    private static Map<GasSubstance, Double> gasBatch(ElementTable table,
                                                       Map<CompositionData, Double> vapor) {
        java.util.LinkedHashMap<GasSubstance, Double> batch = new java.util.LinkedHashMap<>();
        vapor.forEach((key, value) -> batch.merge(GasSubstance.of(table, key.identity()), value, Double::sum));
        return batch;
    }

    private static boolean sameCell(ContentCell expected, ContentCell actual) {
        if (expected.empty() || actual.empty()) {
            return expected.empty() == actual.empty()
                    && Math.abs(expected.volume() - actual.volume()) <= 1.0e-9
                    && Math.abs(expected.temperature() - actual.temperature()) <= 1.0e-9;
        }
        if (Math.abs(expected.volume() - actual.volume()) > 1.0e-9
                || Math.abs(expected.temperature() - actual.temperature()) > 1.0e-6) {
            return false;
        }
        double expectedTotal = expected.totalMoles();
        double actualTotal = actual.totalMoles();
        if (Math.abs(expectedTotal - actualTotal) > Math.max(1.0e-9, expectedTotal * 1.0e-9)) {
            return false;
        }
        for (Map.Entry<CompositionData, Double> entry : expected.moles().entrySet()) {
            double other = actual.moles().getOrDefault(entry.getKey(), 0.0);
            if (Math.abs(entry.getValue() - other) > Math.max(1.0e-9, entry.getValue() * 1.0e-9)) {
                return false;
            }
        }
        return actual.moles().size() == expected.moles().size();
    }

    private static double partMoles(GasGrid.Node node, GasSubstance substance) {
        if (node == null) {
            return 0.0;
        }
        GasParcel parcel = node.parts().get(substance);
        return parcel == null ? 0.0 : parcel.moles();
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = BATCH)
    public static void liquidFieldEvaporationRejectsAtFullGasBudgetThenRetriesOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 3, 2));
        BlockPos carrierPos = pos.east(2);
        BlockPos releasePos = pos.above();
        ContentField field = ContentField.get(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(carrierPos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(releasePos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            double pressure = FieldManager.state(level).gasPressureAt(
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            EvapCase evap = findEvapCase(table, ambient, pressure);
            if (evap == null) {
                helper.fail("no evaporating liquid species found");
                return;
            }
            ContentCell cell = ContentCell.of(evap.material(), 1.0, 0.5, evap.temperature());
            double fraction = Math.min(0.25,
                    FluidRules.get().evaporation().fraction() * 0.05);
            LiquidPhaseChange.Transfer split = LiquidPhaseChange.split(table, cell, species -> {
                Compound compound = CompoundGenerator.create(table, species.counts());
                if (compound == null) {
                    return 0.0;
                }
                Phase phase = PhaseResolver.resolve(compound, evap.temperature(), pressure,
                        ThermoHolder.get());
                return phase == Phase.GAS || phase == Phase.PLASMA ? fraction : 0.0;
            });
            if (split.vapor().isEmpty()) {
                helper.fail("evaporation fixture split produced no vapor");
                return;
            }
            ContentCell expectedAfter = cooledRemaining(table, split);
            Map<GasSubstance, Double> expectedGas = gasBatch(table, split.vapor());
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x223344, 0.5);
            if (!grid.tryDeposit(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ(),
                    Map.of(carrier, 1.0), 300.0)) {
                helper.fail("carrier node was not created");
                return;
            }
            GasGrid.Node carrierBefore = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            field.put(pos, cell);
            BlockState blockBefore = level.getBlockState(pos);
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            LiquidFieldTicker.evaporate(level);
            ContentCell rejectedCell = field.cell(pos);
            BlockState blockAfter = level.getBlockState(pos);
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node carrierAfter = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasGrid.Node releaseAfter = grid.nodeAt(releasePos.getX(), releasePos.getY(), releasePos.getZ());
            record("field_evap", "case=FULL_REJECT budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " before=" + cellText(cell) + " after=" + cellText(rejectedCell)
                    + " carrierBefore=" + gasNodeText(carrierBefore)
                    + " carrierAfter=" + gasNodeText(carrierAfter)
                    + " releaseAfter=" + gasNodeText(releaseAfter)
                    + " blockBefore=" + blockBefore + " blockAfter=" + blockAfter
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (!sameCell(cell, rejectedCell) || !blockBefore.equals(blockAfter)
                    || grid.size() != 1 || releaseAfter != null
                    || !sameNode(carrierBefore, carrierAfter)
                    || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("full gas budget changed field liquid, block, gas or heat");
                return;
            }
            grid.setBudget(2);
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            LiquidFieldTicker.evaporate(level);
            ContentCell acceptedCell = field.cell(pos);
            BlockState retryBlockAfter = level.getBlockState(pos);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            GasGrid.Node carrierAfterRetry = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasGrid.Node releaseNode = grid.nodeAt(releasePos.getX(), releasePos.getY(), releasePos.getZ());
            record("field_evap", "case=FULL_RETRY budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " before=" + cellText(cell) + " after=" + cellText(acceptedCell)
                    + " expectedAfter=" + cellText(expectedAfter)
                    + " releaseNode=" + gasNodeText(releaseNode)
                    + " expectedGas=" + expectedGas
                    + " carrierAfter=" + gasNodeText(carrierAfterRetry)
                    + " blockAfter=" + retryBlockAfter
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!sameCell(expectedAfter, acceptedCell)
                    || !retryBlockAfter.equals(blockBefore)
                    || grid.size() != 2 || releaseNode == null
                    || !sameNode(carrierBefore, carrierAfterRetry)
                    || Math.abs(releaseNode.temperature() - evap.temperature()) > 1.0e-9
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("field evaporation retry did not credit exactly once");
                return;
            }
            double expectedTotal = 0.0;
            for (Map.Entry<GasSubstance, Double> entry : expectedGas.entrySet()) {
                double actual = partMoles(releaseNode, entry.getKey());
                if (Math.abs(actual - entry.getValue()) > EPS) {
                    helper.fail("field evaporation gas species mismatch: " + entry.getKey()
                            + " expected=" + entry.getValue() + " actual=" + actual);
                    return;
                }
                expectedTotal += entry.getValue();
            }
            if (Math.abs(releaseNode.amount() - expectedTotal) > EPS) {
                helper.fail("field evaporation gas total mismatch: expected=" + expectedTotal
                        + " actual=" + releaseNode.amount());
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = BATCH)
    public static void blockEntityEvaporationRejectsAtFullGasBudgetThenRetriesOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 3, 4));
        BlockPos carrierPos = pos.east(2);
        BlockPos releasePos = pos.above();
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            level.setBlockAndUpdate(carrierPos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(releasePos, Blocks.AIR.defaultBlockState());
            level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                    .setValue(LiquidBlock.LEVEL, 4), 11);
            if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("missing substance liquid block entity");
                return;
            }
            double ambient = FieldManager.temperatureAt(level, pos);
            double pressure = FieldManager.state(level).gasPressureAt(
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            EvapCase evap = findEvapCase(table, ambient, pressure);
            if (evap == null) {
                helper.fail("no evaporating liquid species found");
                return;
            }
            LiquidProperties properties = LiquidProperties.of(table, evap.material().counts(),
                    evap.temperature());
            holder.setContent(evap.material(), properties);
            ContentCell cell = holder.cell();
            if (cell.empty() || !holder.canEvaporate(level, table)) {
                helper.fail("block entity evaporation fixture cannot evaporate: " + cellText(cell));
                return;
            }
            double beforeFraction = evap.standardGas()
                    ? FluidRules.get().evaporation().fraction()
                    : Math.min(1.0, FluidRules.get().evaporation().fraction());
            LiquidPhaseChange.Transfer split = LiquidPhaseChange.split(table, cell,
                    species -> beforeFraction);
            ContentCell expectedAfter = evap.standardGas() ? cooledRemaining(table, split) : null;
            Map<GasSubstance, Double> expectedGas = gasBatch(table, split.vapor());
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x556677, 0.5);
            if (!grid.tryDeposit(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ(),
                    Map.of(carrier, 1.0), 300.0)) {
                helper.fail("carrier node was not created");
                return;
            }
            GasGrid.Node carrierBefore = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            BlockState blockBefore = level.getBlockState(pos);
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean rejected = holder.evolve(level, table);
            ContentCell rejectedCell = holder.cell();
            BlockState blockAfter = level.getBlockState(pos);
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node carrierAfter = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasGrid.Node releaseAfter = grid.nodeAt(releasePos.getX(), releasePos.getY(), releasePos.getZ());
            record("block_evap", "case=FULL_REJECT budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + rejected
                    + " standardGas=" + evap.standardGas()
                    + " before=" + cellText(cell) + " after=" + cellText(rejectedCell)
                    + " carrierBefore=" + gasNodeText(carrierBefore)
                    + " carrierAfter=" + gasNodeText(carrierAfter)
                    + " releaseAfter=" + gasNodeText(releaseAfter)
                    + " blockBefore=" + blockBefore + " blockAfter=" + blockAfter
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (rejected || !sameCell(cell, rejectedCell) || !blockBefore.equals(blockAfter)
                    || grid.size() != 1 || releaseAfter != null
                    || !sameNode(carrierBefore, carrierAfter)
                    || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("full gas budget changed block entity liquid, block, gas or heat");
                return;
            }
            grid.setBudget(2);
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            boolean accepted = holder.evolve(level, table);
            ContentCell acceptedCell = holder.cell();
            BlockState retryBlockAfter = level.getBlockState(pos);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            GasGrid.Node carrierAfterRetry = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasGrid.Node releaseNode = grid.nodeAt(releasePos.getX(), releasePos.getY(), releasePos.getZ());
            double expectedTotal = 0.0;
            for (double value : expectedGas.values()) {
                expectedTotal += value;
            }
            record("block_evap", "case=FULL_RETRY budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted
                    + " standardGas=" + evap.standardGas()
                    + " before=" + cellText(cell) + " after=" + cellText(acceptedCell)
                    + " expectedAfter=" + cellText(expectedAfter)
                    + " releaseNode=" + gasNodeText(releaseNode)
                    + " expectedGas=" + expectedGas + " expectedTotal=" + expectedTotal
                    + " carrierAfter=" + gasNodeText(carrierAfterRetry)
                    + " blockAfter=" + retryBlockAfter
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!accepted || !(level.getBlockState(pos).getBlock() instanceof SubstanceLiquidBlock)
                    || !(acceptedCell.temperature() < cell.temperature())
                    || !(acceptedCell.volume() < cell.volume())
                    || grid.size() != 2 || releaseNode == null
                    || !sameNode(carrierBefore, carrierAfterRetry)
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("block entity evaporation retry changed block, gas or heat incorrectly");
                return;
            }
            if (expectedAfter != null && !sameCell(expectedAfter, acceptedCell)) {
                helper.fail("block entity evaporation after cell differs from observed ratio: expected="
                        + cellText(expectedAfter) + " actual=" + cellText(acceptedCell));
                return;
            }
            double gasTotal = 0.0;
            for (Map.Entry<GasSubstance, Double> entry : expectedGas.entrySet()) {
                double actual = partMoles(releaseNode, entry.getKey());
                if (evap.standardGas()) {
                    if (Math.abs(actual - entry.getValue()) > EPS) {
                        helper.fail("block evaporation gas species mismatch: " + entry.getKey()
                                + " expected=" + entry.getValue() + " actual=" + actual);
                        return;
                    }
                    gasTotal += actual;
                } else {
                    gasTotal += actual;
                }
            }
            if (evap.standardGas() && Math.abs(gasTotal - expectedTotal) > EPS) {
                helper.fail("block evaporation gas total mismatch: expected=" + expectedTotal
                        + " actual=" + gasTotal);
                return;
            }
            double bubbleTotal = 0.0;
            for (double value : releaseNode.parts().values().stream().map(GasParcel::moles).toList()) {
                bubbleTotal += value;
            }
            double liquidLoss = cell.totalMoles() - acceptedCell.totalMoles();
            if (!(liquidLoss > 0.0) || !(bubbleTotal > 0.0)
                    || Math.abs(bubbleTotal - releaseNode.amount()) > EPS
                    || Math.abs(liquidLoss - bubbleTotal) > Math.max(1.0e-9, liquidLoss * 1.0e-9)
                    || releaseNode.parts().size() != cell.moles().size()
                    || acceptedCell.moles().size() != cell.moles().size()) {
                helper.fail("block evaporation did not match liquid loss with gas credit: liquidLoss="
                        + liquidLoss + " gas=" + bubbleTotal);
                return;
            }
            for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                double loss = entry.getValue()
                        - acceptedCell.moles().getOrDefault(entry.getKey(), 0.0);
                GasSubstance gas = GasSubstance.of(table, entry.getKey().identity());
                double credited = partMoles(releaseNode, gas);
                if (!(loss > 0.0)
                        || Math.abs(loss - credited) > Math.max(1.0e-9, loss * 1.0e-9)) {
                    helper.fail("block evaporation species mismatch: " + compositionText(entry.getKey())
                            + " liquidLoss=" + loss + " gasCredit=" + credited);
                    return;
                }
            }
        } finally {
            grid.setBudget(originalBudget);
            if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                holder.setCell(ContentCell.EMPTY);
            }
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            reset(level);
        }
        helper.succeed();
    }
}

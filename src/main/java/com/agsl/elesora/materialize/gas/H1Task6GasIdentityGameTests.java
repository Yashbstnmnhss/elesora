package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlockEntity;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1Task6GasIdentityGameTests {
    private H1Task6GasIdentityGameTests() {
    }

    private static GasSubstance isomer(ElementTable table, long hash) {
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        GasSubstance base = GasSubstance.of(table, counts);
        return new GasSubstance(new SpeciesIdentity(counts, Optional.of(hash)),
                base.formula(), base.color(), base.density());
    }

    private static void placePartial(ServerLevel level, BlockPos pos, List<ElementCount> counts) {
        ElementTable table = ElementTableHolder.get();
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                .setValue(LiquidBlock.LEVEL, 4), 11);
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            holder.setContent(new CompositionData("test", counts), LiquidProperties.of(table, counts));
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100,
            batch = "serial_h1t6_formulaGroupsSumIsomers")
    public static void formulaGroupsSumIsomersButSpeciesStaySeparate(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        GasGrid grid = new GasGrid();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        grid.inject(left, 0.5, 0.5, 0.5, 2.0, 300.0);
        grid.inject(right, 0.5, 0.5, 0.5, 3.0, 300.0);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        if (node == null || node.parts().size() != 2) {
            helper.fail("same formula isomers did not stay separate");
            return;
        }
        Map<String, Double> species = grid.speciesAt(0.5, 0.5, 0.5, 1.0);
        if (species.size() != 1 || Math.abs(species.get(left.formula()) - 5.0) > 1.0e-6) {
            helper.fail("formula grouping did not sum both isomers: " + species);
            return;
        }
        double pressureLeft = grid.partialPressureAt(0, 0, 0, left);
        double pressureRight = grid.partialPressureAt(0, 0, 0, right);
        double byFormula = grid.partialPressure(0.5, 0.5, 0.5, 1.0, left.formula());
        if (Math.abs(byFormula - (pressureLeft + pressureRight)) > 1.0e-6
                || Math.abs(byFormula - pressureLeft) < 1.0e-6
                || Math.abs(byFormula - pressureRight) < 1.0e-6) {
            helper.fail("partial pressure by formula and by species disagree");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100,
            batch = "serial_h1t6_collectGasKeepsIsomerIdentities")
    public static void collectGasKeepsIsomerIdentities(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        FieldManager.clearGas(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        grid.inject(left, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.5, 300.0);
        grid.inject(right, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5.0, 300.0);
        Map<String, Double> grouped = FieldManager.gasSpeciesAt(level, pos, 2.0);
        if (grouped.size() != 1 || Math.abs(grouped.get(left.formula()) - 5.5) > 1.0e-6) {
            helper.fail("world formula grouping did not sum both isomers: " + grouped);
            return;
        }
        Map<GasSubstance, Double> collected = new LinkedHashMap<>(
                FieldManager.state(level).collectGas(pos, 2.0, left.formula(), 2.0));
        if (collected.size() != 2) {
            helper.fail("collectGas lost one isomer identity: " + collected);
            return;
        }
        boolean first = false;
        boolean second = false;
        double summed = 0.0;
        for (Map.Entry<GasSubstance, Double> entry : collected.entrySet()) {
            summed += entry.getValue();
            Optional<Long> hash = entry.getKey().identity().structureHash();
            if (hash.isPresent() && hash.get() == 11L) {
                first = true;
            }
            if (hash.isPresent() && hash.get() == 22L) {
                second = true;
            }
        }
        if (!first || !second || Math.abs(summed - 2.0) > 1.0e-6) {
            helper.fail("collectGas entries did not keep both structures: " + collected);
            return;
        }
        FieldManager.clearGas(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100,
            batch = "serial_h1t6_condensationKeepsIsomerIdentities")
    public static void condensationSelectionKeepsIsomerIdentities(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        FieldManager.clearGas(level);
        List<ElementCount> vapor = List.of(new ElementCount(0, 2));
        placePartial(level, pos, List.of(new ElementCount(0, 4)));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        GasGrid grid = FieldManager.state(level).gasGrid();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        grid.inject(left, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.5, 300.0);
        grid.inject(right, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5.0, 300.0);
        Map<String, Double> before = FieldManager.gasSpeciesAt(level, pos, 2.0);
        if (before.size() != 1 || !before.containsKey(left.formula())) {
            helper.fail("condensation selection saw unexpected formulas: " + before);
            return;
        }
        if (!holder.condense(level, table)) {
            helper.fail("condensation did not run");
            return;
        }
        Map<String, Double> after = FieldManager.gasSpeciesAt(level, pos, 2.0);
        if (!(after.getOrDefault(left.formula(), 0.0) < before.get(left.formula()))) {
            helper.fail("condensation did not remove the selected formula");
            return;
        }
        ContentCell cell = holder.cell();
        int vaporEntries = 0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!entry.getKey().counts().equals(vapor)) {
                continue;
            }
            vaporEntries++;
            if (entry.getKey().identity().structureHash().isEmpty()) {
                helper.fail("condensation dropped structure identity: " + entry.getKey());
                return;
            }
        }
        if (vaporEntries == 0) {
            helper.fail("condensation added no vapor species");
            return;
        }
        FieldManager.clearGas(level);
        helper.succeed();
    }
}

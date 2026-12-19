package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class ExtractionGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final double EPSILON = 1.0e-9;
    private static final FluidRules ORIGINAL_FLUID = FluidRules.get();
    private static final ExtractionRules ORIGINAL_EXTRACTION = ExtractionRules.Holder.get();

    private ExtractionGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_behavior_extraction")
    public static void retainedProductStallsAndResumesAfterDrain(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> firstCounts = CompositionStore.get(
                ResourceLocation.parse("minecraft:water_bucket"));
        List<ElementCount> secondCounts = CompositionStore.get(
                ResourceLocation.parse("minecraft:lava_bucket"));
        if (firstCounts.isEmpty() || secondCounts.isEmpty()) {
            helper.fail("water/lava anchor compositions missing");
            return;
        }
        CompositionData first = new CompositionData("A", firstCounts);
        CompositionData second = new CompositionData("B", secondCounts);
        List<ElementCount> combined = new ArrayList<>(firstCounts);
        combined.addAll(secondCounts);
        GasSubstance substance = GasSubstance.of(table, combined);
        CompositionData product = new CompositionData(substance.formula(), substance.counts());

        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, 10.0);
        moles.put(second, 10.0);
        ContentCell cell = new ContentCell(1.0, moles, 300.0);
        FluidRules.set(retainAnchor());
        ExtractionRules.Holder.set(new ExtractionRules(0.2, 1.0, 2.0));
        try {
            List<Double> productSeries = new ArrayList<>();
            for (int step = 0; step < 12; step++) {
                cell = LiquidReaction.react(null, helper.absolutePos(CENTER), cell, table);
                productSeries.add(cell.moles().getOrDefault(product, 0.0));
            }
            if (productSeries.get(productSeries.size() - 1)
                    - productSeries.get(productSeries.size() - 4) >= 0.01) {
                helper.fail("reaction did not stall as the product accumulated: " + productSeries);
                return;
            }
            double stalled = cell.moles().getOrDefault(product, 0.0);
            double before = cell.moles().getOrDefault(first, 0.0)
                    + cell.moles().getOrDefault(second, 0.0);
            cell = cell.remove(product, stalled);
            ContentCell resumed = LiquidReaction.react(null, helper.absolutePos(CENTER), cell, table);
            double after = resumed.moles().getOrDefault(first, 0.0)
                    + resumed.moles().getOrDefault(second, 0.0);
            if (!(after < before - EPSILON)) {
                helper.fail("reaction did not resume after the product phase was drained: "
                        + before + " -> " + after);
                return;
            }
        } finally {
            FluidRules.set(ORIGINAL_FLUID);
            ExtractionRules.Holder.set(ORIGINAL_EXTRACTION);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_behavior_extraction")
    public static void takingAPhaseClosesTheLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("no element table");
            return;
        }
        double gapLimit = FluidRules.get().mixing().polarityGap();
        CompositionData first = null;
        CompositionData second = null;
        for (int left = 0; left < table.elements().size() && first == null; left++) {
            for (int right = left + 1; right < table.elements().size(); right++) {
                CompositionData candidate = new CompositionData("P",
                        List.of(new ElementCount(left, 1), new ElementCount(right, 1)));
                if (Solubility.polarityOf(table, candidate) > gapLimit + 0.05) {
                    first = candidate;
                    second = new CompositionData("Q",
                            List.of(new ElementCount(right, 2)));
                    break;
                }
            }
        }
        if (first == null || second == null) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, 2.0);
        moles.put(second, 2.0);
        ContentField.get(level).put(pos, new ContentCell(1.0, moles, 300.0));
        ContentCell original = ContentField.get(level).cell(pos);
        ContentCell taken = LiquidFieldManager.takeLayer(level, pos, 0.1, 0.1);
        ContentCell remaining = ContentField.get(level).cell(pos);
        if (taken.empty()) {
            helper.fail("layer take returned nothing");
            return;
        }
        if (Math.abs(original.volume() - taken.volume() - remaining.volume()) > EPSILON) {
            helper.fail("layer take did not close volume: " + original.volume() + " -> "
                    + taken.volume() + " + " + remaining.volume());
            return;
        }
        for (Map.Entry<CompositionData, Double> entry : original.moles().entrySet()) {
            double sum = taken.moles().getOrDefault(entry.getKey(), 0.0)
                    + remaining.moles().getOrDefault(entry.getKey(), 0.0);
            if (Math.abs(sum - entry.getValue()) > EPSILON) {
                helper.fail("layer take did not close species " + entry.getKey() + ": "
                        + entry.getValue() + " -> " + sum);
                return;
            }
        }
        helper.succeed();
    }

    private static FluidRules retainAnchor() {
        FluidRules original = FluidRules.get();
        return new FluidRules(original.axes(), original.flow(), original.motion(),
                original.buoyancy(), original.fall(), original.canSwim(), original.canDrown(),
                original.anchors(), original.sounds(), original.effects(), original.evaporation(),
                original.condensation(), original.phase(),
                List.of(new FluidRules.ReactionAnchor("minecraft:water_bucket",
                        "minecraft:lava_bucket", "hard", 24.0, 0.5, 0.5, "a", true)),
                original.mixing(), original.immersion());
    }
}

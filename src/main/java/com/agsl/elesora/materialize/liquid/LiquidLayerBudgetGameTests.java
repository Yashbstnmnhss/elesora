package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidLayerBudgetGameTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    private LiquidLayerBudgetGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void syncRespectsTheLayerBudget(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        int budget = Config.LIQUID_LAYER_BUDGET.get();
        if (budget < 1) {
            helper.fail("layer budget must be positive: " + budget);
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        Map<CompositionData, Double> species = new LinkedHashMap<>();
        for (int index = 0; index < 12; index++) {
            CompositionData data = new CompositionData("probe" + index,
                    List.of(new ElementCount(index % table.elements().size(), 1 + index)));
            species.put(data, 1.0 + index);
        }
        ContentCell cell = new ContentCell(12.0, species, 300.0);
        ContentField.get(level).put(pos, cell);
        LiquidFieldManager.sync(level, pos);
        List<LiquidLayers.Layer> derived = LiquidLayers.of(table, cell);
        LiquidFieldManager.Budgeted budgeted = LiquidFieldManager.budgetLayers(derived, budget);
        if (budgeted.kept().size() > budget) {
            helper.fail("layer payload exceeds budget: kept=" + budgeted.kept().size()
                    + " budget=" + budget);
            return;
        }
        helper.succeed();
    }
}

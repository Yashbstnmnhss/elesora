package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidLayersGameTests {
    private LiquidLayersGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void layerVolumesSumToTheCellVolume(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        int elements = table.elements().size();
        for (int index = 0; index < 6; index++) {
            CompositionData species = new CompositionData("probe" + index,
                    List.of(new ElementCount((index * 3) % elements, 1 + index)));
            moles.put(species, 1.0 + index * 0.5);
        }
        ContentCell cell = new ContentCell(9.0, moles, 300.0);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        if (layers.isEmpty()) {
            helper.fail("cell must form at least one layer");
            return;
        }
        double total = 0.0;
        double moleTotal = 0.0;
        for (LiquidLayers.Layer layer : layers) {
            total += layer.volume();
            moleTotal += layer.moles();
        }
        if (Math.abs(total - cell.volume()) > 1.0e-6) {
            helper.fail("layer volumes must fill the cell: " + total + " vs " + cell.volume());
            return;
        }
        if (Math.abs(moleTotal - cell.totalMoles()) > 1.0e-9) {
            helper.fail("layer moles must conserve: " + moleTotal + " vs " + cell.totalMoles());
            return;
        }
        helper.succeed();
    }
}

package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.materialize.liquid.world.AqueousCompatibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AqueousViewTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "W", "w", 1, 9.0, 0.5, 2.0, 1.0, List.of(), false),
                new Element(1, 1, 2, "S", "s", 3, 1.0, 9.0, 8.0, 9.0, List.of(), false)));
    }

    private static CompositionData species(String name, int first, int second) {
        if (second == 0) {
            return new CompositionData(name, List.of(new ElementCount(first, 1)));
        }
        return new CompositionData(name, List.of(new ElementCount(first, 1), new ElementCount(second, 1)));
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void aqueousViewFollowsDerivedWaterLikeFractionAndTemperature() {
        ElementTable table = table();
        CompositionData water = species("W", 0, 0);
        CompositionData salt = species("S", 1, 0);
        FluidRules.Aqueous rules = FluidRules.Aqueous.DEFAULT;
        AqueousView saline = AqueousView.of(table, new FluidContent(Map.of(water, 8.0, salt, 2.0), 300.0),
                Set.of(water), water, rules);
        assertTrue(saline.aqueous());
        assertTrue(saline.canIrrigate());
        assertTrue(saline.canDrown());
        assertTrue(saline.supportsBoating());
        assertTrue(saline.extinguishesFire());
        assertTrue(saline.hardensConcrete());
        assertTrue(saline.spongeAbsorbable());
        assertTrue(AqueousCompatibility.projectedWaterlogged(true, saline));
        assertFalse(AqueousCompatibility.projectedWaterlogged(false, saline));
        AqueousView concentrated = AqueousView.of(table,
                new FluidContent(Map.of(water, 1.0, salt, 9.0), 300.0), Set.of(water), water, rules);
        assertFalse(concentrated.aqueous());
        assertFalse(concentrated.canIrrigate());
        AqueousView hot = AqueousView.of(table, FluidContent.of(water, 1.0, 900.0),
                Set.of(water), water, rules);
        assertFalse(hot.aqueous());
    }

    @Test
    void extraWaterLikeSpeciesCountAsAqueous() {
        ElementTable table = table();
        CompositionData water = species("W", 0, 0);
        CompositionData solvent = species("W2", 0, 1);
        CompositionData oil = species("O", 1, 0);
        AqueousView view = AqueousView.of(table,
                new FluidContent(Map.of(solvent, 7.0, oil, 3.0), 300.0),
                Set.of(water, solvent), water, FluidRules.Aqueous.DEFAULT);
        assertTrue(view.aqueous());
        assertTrue(view.primaryWaterFraction() == 0.0);
        assertTrue(view.waterLikeFraction() >= 0.2);
        AqueousView empty = AqueousView.of(table, FluidContent.EMPTY, Set.of(water), water,
                FluidRules.Aqueous.DEFAULT);
        assertFalse(empty.aqueous());
    }
}

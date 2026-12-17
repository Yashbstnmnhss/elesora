package com.agsl.elesora.refactor;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasRulesHolder;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.ThermoHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class RefactorGasHandoffTest {
    private static final double TEMPERATURE = 300.0;
    private static final double MOLES_A = 2.0;
    private static final double MOLES_B = 1.0;
    private static final double FULL_VOLUME = 1.0;
    private static final double LIQUID_VOLUME = 0.6;
    private static final double LIMITED_VOLUME = FULL_VOLUME - LIQUID_VOLUME;

    private record Handoff(String id, String carrier, double moles, double volume,
                           double temperature, double pressure, double heat,
                           String heatSource, String heatSink) {
        void emit() {
            System.out.println(String.format(Locale.ROOT,
                    "HANDOFF|%s|%s|n=%.3f|V=%.4f|T=%.1f|P=%.6f|Q=%.4f|from=%s|to=%s",
                    id, carrier, moles, volume, temperature, pressure, heat, heatSource, heatSink));
        }
    }

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(0L, List.of(first, second));
    }

    private static GasSubstance substance(ElementTable table, String formula) {
        return GasSubstance.of(table, GasFormula.parse(table, formula));
    }

    private static CompositionData liquidSpecies(ElementTable table) {
        return new CompositionData("X2", GasFormula.parse(table, "X2"));
    }

    private static ContentCell finiteLiquid(ElementTable table) {
        return ContentCell.of(liquidSpecies(table), MOLES_A, LIQUID_VOLUME, TEMPERATURE);
    }

    private static GasGrid sealed(ElementTable table, double freeVolume) {
        GasGrid grid = new GasGrid();
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "X2"), MOLES_A, TEMPERATURE);
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "Y2"), MOLES_B, TEMPERATURE);
        GasGrid.Conductance sealed = (fromX, fromY, fromZ, toX, toY, toZ) -> 0.0;
        grid.tick(TEMPERATURE, sealed, (x, y, z) -> freeVolume);
        return grid;
    }

    private static HeatLedger.Report report(ElementTable table, GasGrid grid, ContentCell liquid) {
        double gas = 0.0;
        for (GasGrid.Node node : grid.nodes()) {
            for (var part : node.parts().entrySet()) {
                gas += part.getValue().moles()
                        * HeatCapacity.of(table, part.getKey().counts(), "gas")
                        * node.temperature();
            }
        }
        double cells = HeatCapacity.of(table, liquid) * liquid.temperature();
        return new HeatLedger.Report(cells, gas, 0.0, 0.0, 0.0, 0.0, 0.0);
    }

    private static ContentLedger.Audit audit(GasGrid grid, ContentCell liquid) {
        return new ContentLedger.Audit(liquid.totalMoles(), 0.0, grid.totalMoles(),
                0.0, 0.0, 1, 0);
    }

    @Test
    void partialPressureDerivedFromFreeVolume() {
        ElementTable table = table();
        GasGrid grid = sealed(table, FULL_VOLUME);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        GasSubstance a = substance(table, "X2");
        GasSubstance b = substance(table, "Y2");
        double r = ThermoHolder.get().gasConstant();
        double volume = grid.freeVolumeAt(0, 0, 0);
        double pA = grid.partialPressureAt(0, 0, 0, a);
        double pB = grid.partialPressureAt(0, 0, 0, b);
        assertEquals(FULL_VOLUME, volume, 1.0e-9);
        assertEquals(MOLES_A * r * TEMPERATURE / volume, pA, 1.0e-9);
        assertEquals(MOLES_B * r * TEMPERATURE / volume, pB, 1.0e-9);
        assertEquals(pA + pB, grid.pressureOf(node), 1.0e-9);
        new Handoff("H1", "gas-A", MOLES_A, volume, TEMPERATURE, pA,
                MOLES_A * HeatCapacity.of(table, a.counts(), "gas") * TEMPERATURE,
                "inject:sensible", "gas-node").emit();
        new Handoff("H2", "gas-B", MOLES_B, volume, TEMPERATURE, pB,
                MOLES_B * HeatCapacity.of(table, b.counts(), "gas") * TEMPERATURE,
                "inject:sensible", "gas-node").emit();
        System.out.println(String.format(Locale.ROOT,
                "DERIVE|R=%.6f|sum_n=%.3f|V=%.4f|sumP=%.6f|pressureOf=%.6f",
                r, MOLES_A + MOLES_B, volume, pA + pB, grid.pressureOf(node)));
    }

    @Test
    void finiteLiquidReducesFreeVolumeAndScalesPressure() {
        ElementTable table = table();
        GasGrid full = sealed(table, FULL_VOLUME);
        GasGrid limited = sealed(table, LIMITED_VOLUME);
        GasGrid clamped = sealed(table, 0.005);
        ContentCell liquid = finiteLiquid(table);
        GasSubstance a = substance(table, "X2");
        GasSubstance b = substance(table, "Y2");
        double r = ThermoHolder.get().gasConstant();
        assertEquals(LIQUID_VOLUME, liquid.volume(), 1.0e-9);
        assertEquals(LIMITED_VOLUME, limited.freeVolumeAt(0, 0, 0), 1.0e-9);
        double pFull = full.partialPressureAt(0, 0, 0, a);
        double pLimited = limited.partialPressureAt(0, 0, 0, a);
        double pLimitedB = limited.partialPressureAt(0, 0, 0, b);
        assertEquals(FULL_VOLUME / LIMITED_VOLUME, pLimited / pFull, 1.0e-9);
        assertEquals(MOLES_A * r * TEMPERATURE / LIMITED_VOLUME, pLimited, 1.0e-9);
        assertEquals(MOLES_B * r * TEMPERATURE / LIMITED_VOLUME, pLimitedB, 1.0e-9);
        assertEquals(pLimited + pLimitedB, limited.pressureAt(0.5, 0.5, 0.5), 1.0e-9);
        double min = GasRulesHolder.get().minFreeVolume();
        assertEquals(min, clamped.freeVolumeAt(0, 0, 0), 1.0e-9);
        assertEquals(MOLES_A * r * TEMPERATURE / min,
                clamped.partialPressureAt(0, 0, 0, a), 1.0e-9);
        double liquidHeat = HeatCapacity.of(table, liquid) * liquid.temperature();
        new Handoff("H3", "gas-A|finite-liquid", MOLES_A, LIMITED_VOLUME, TEMPERATURE,
                pLimited, liquidHeat, "finite-liquid:sensible", "finite-liquid:retained").emit();
        new Handoff("H5", "gas-A|min-clamp", MOLES_A, min, TEMPERATURE,
                clamped.partialPressureAt(0, 0, 0, a), 0.0, "none", "none").emit();
        System.out.println(String.format(Locale.ROOT,
                "DERIVE|V_full=%.4f|P_full=%.6f|V_limited=%.4f|P_limited=%.6f|ratio=%.6f|V_min=%.4f",
                FULL_VOLUME, pFull, LIMITED_VOLUME, pLimited,
                pLimited / pFull, min));
    }

    @Test
    void absorbHandoffMovesGasHeatToConsumerNotEnvironment() {
        ElementTable table = table();
        GasGrid grid = sealed(table, LIMITED_VOLUME);
        ContentCell liquid = finiteLiquid(table);
        GasSubstance a = substance(table, "X2");
        HeatLedger.Report before = report(table, grid, liquid);
        ContentLedger.Audit auditBefore = audit(grid, liquid);
        double absorbed = grid.absorb(0.5, 0.5, 0.5, 1.0, "X2", 0.5);
        assertEquals(0.5, absorbed, 1.0e-9);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        GasParcel parcelA = node.parts().get(a);
        assertEquals(1.5, parcelA.moles(), 1.0e-9);
        assertEquals(0.6, parcelA.volume(), 1.0e-6);
        double r = ThermoHolder.get().gasConstant();
        double pressure = grid.partialPressureAt(0, 0, 0, a);
        assertEquals(1.5 * r * TEMPERATURE / LIMITED_VOLUME, pressure, 1.0e-9);
        double pressureByShare = 1.5 * r * TEMPERATURE / parcelA.volume();
        assertTrue(Math.abs(pressureByShare - pressure) > 1.0e-6);
        double moved = 0.5 * HeatCapacity.of(table, a.counts(), "gas") * TEMPERATURE;
        new Handoff("H4", "gas-A|absorb", 0.5, LIMITED_VOLUME, TEMPERATURE,
                pressure, moved, "gas-node:sensible", "reaction-consumer:absorbed").emit();
        HeatLedger.Report after = report(table, grid, liquid);
        ContentLedger.Audit auditAfter = audit(grid, liquid);
        assertEquals(before.gas() - moved, after.gas(), 1.0e-8);
        assertEquals(before.cells(), after.cells(), 1.0e-9);
        assertEquals(0.0, after.latent(), 1.0e-9);
        assertEquals(0.0, after.environment(), 1.0e-9);
        assertEquals(after.total(), after.cells() + after.gas(), 1.0e-9);
        assertEquals(auditBefore.totalMoles() - 0.5, auditAfter.totalMoles(), 1.0e-9);
        assertTrue(auditAfter.balanced(auditBefore.totalMoles() - 0.5, 1.0e-9));
        System.out.println(String.format(Locale.ROOT,
                "HEAT|before=%.6f|after=%.6f|moved=%.6f|latent=%.6f|environment=%.6f|share_v=%.3f|P_v=%.6f|P_free=%.6f",
                before.total(), after.total(), moved, after.latent(), after.environment(),
                parcelA.volume(), pressureByShare, pressure));
    }

    @Test
    void sealedGasHasNoSaturationConstraint() {
        ElementTable table = table();
        GasGrid grid = sealed(table, GasRulesHolder.get().minFreeVolume());
        ContentCell liquid = finiteLiquid(table);
        HeatLedger.Report report = report(table, grid, liquid);
        double pressure = grid.pressureAt(0.5, 0.5, 0.5);
        assertTrue(pressure > 1.0);
        assertEquals(MOLES_A + MOLES_B, grid.totalMoles(), 1.0e-9);
        assertEquals(2, grid.nodeAt(0, 0, 0).parts().size());
        assertEquals(0.0, report.latent(), 1.0e-9);
        assertEquals(0.0, report.environment(), 1.0e-9);
        System.out.println(String.format(Locale.ROOT,
                "PHASE_CHANGE|enabled=false|saturation_constraint=not_applied|P=%.6f|gas_n=%.3f|latent=%.6f",
                pressure, grid.totalMoles(), report.latent()));
    }
}

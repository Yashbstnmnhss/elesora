package com.agsl.elesora.materialize.gas.engine;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GasDepositTest {
    @Test
    void identityPressureAndWithdrawalStaySeparate() {
        var grid = new GasGrid();
        var left = new GasSubstance(new com.agsl.elesora.substance.compound.SpeciesIdentity(
                List.of(new com.agsl.elesora.substance.compound.ElementCount(0, 1)), java.util.Optional.of(11L)),
                "X", 1, 1);
        var right = new GasSubstance(new com.agsl.elesora.substance.compound.SpeciesIdentity(
                List.of(new com.agsl.elesora.substance.compound.ElementCount(0, 1)), java.util.Optional.of(22L)),
                "X", 1, 1);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(left, 0.5, right, 5.0), 300));
        var pressure = grid.pressuresBySpecies(0.5, 0.5, 0.5, 1);
        assertEquals(10, pressure.get(right) / pressure.get(left), 1e-9);
        var collected = new java.util.LinkedHashMap<GasSubstance, Double>();
        assertEquals(0.5, grid.absorbIdentity(0.5, 0.5, 0.5, 1, right.identity(), 0.5, collected), 1e-9);
        assertEquals(Map.of(right, 0.5), collected);
        assertEquals(0.5, grid.nodeAt(0, 0, 0).parts().get(left).moles(), 1e-9);
    }

    @Test
    void unloadedNodesAreFrozenAndOnlyResumeOnceAfterSave() {
        var grid = new GasGrid();
        var trace = GasSubstance.synthetic(12, 1.2);
        assertTrue(grid.tryDeposit(16, 64, 0, Map.of(trace, 1e-10), 550));
        var original = grid.nodeAt(16, 64, 0);
        grid.refreshAvailability((x, y, z) -> x >= 16);
        assertEquals(0, grid.size());
        assertFalse(grid.tryDeposit(16, 64, 0, Map.of(trace, 1.0), 310));
        assertEquals(0.0, grid.absorb(15.5, 64, 0, 4, trace.formula(), 1));
        grid.setDecay(0.3);
        grid.tick(280, (GasGrid.Conductance) null);
        assertEquals(List.of(original), grid.inventory());
        var archive = new GasSavedData();
        archive.capture(grid);
        var restored = new GasGrid();
        restored.refreshAvailability((x, y, z) -> x >= 16);
        GasSavedData.load(archive.save(new CompoundTag(), null), null).applyTo(restored);
        assertEquals(0, restored.size());
        assertEquals(List.of(original), restored.inventory());
        restored.refreshAvailability((x, y, z) -> false);
        restored.refreshAvailability((x, y, z) -> false);
        assertEquals(List.of(original), restored.nodes());
        assertEquals(restored.nodes(), restored.inventory());
    }

    @Test
    void nearbyCloudsSeparatedByWallRemainSeparateForVenting() {
        var grid = new GasGrid();
        var gas = GasSubstance.synthetic(3, 1.0);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(gas, 1e-10), 300));
        assertTrue(grid.tryDeposit(1, 0, 0, Map.of(gas, 2.0), 300));
        var separated = grid.transportBodies((x, y, z, a, b, c) -> 0);
        assertEquals(2, separated.size());
        assertEquals(1, grid.transportBodies((x, y, z, a, b, c) -> 1).size());
        grid.ventBoundary(separated.getFirst(), 0.25, (x, y, z, a, b, c) -> 0);
        assertEquals(1e-10, grid.nodeAt(0, 0, 0).amount());
    }

    @Test
    void traceTravelsWithCarrierWithoutOverdrawingOrEvicting() {
        var grid = new GasGrid();
        grid.setBudget(5);
        grid.setDiffusion(0.4);
        grid.setDecay(0);
        var carrier = GasSubstance.synthetic(1, 1.0);
        var trace = GasSubstance.synthetic(2, 2.0);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(carrier, 8.0, trace, 0.000012), 300));
        for (int i = 0; i < 25; i++) {
            grid.tick(300, (GasGrid.Conductance) null);
            assertTrue(grid.size() <= 5);
            double bulk = 0;
            double small = 0;
            for (var node : grid.nodes()) {
                assertEquals(node.amount(), node.parts().values().stream().mapToDouble(GasParcel::moles).sum(), 1e-12);
                if (node.parts().containsKey(carrier)) {
                    bulk += node.parts().get(carrier).moles();
                }
                if (node.parts().containsKey(trace)) {
                    small += node.parts().get(trace).moles();
                }
            }
            assertEquals(8.0, bulk, 1e-10);
            assertEquals(0.000012, small, 1e-16);
        }
        assertTrue(grid.nodes().stream().filter(n -> n.parts().containsKey(trace)).count() > 1);
    }

    @Test
    void isolatedTraceCanDiffuseAndReloadWithoutDisappearing() {
        var grid = new GasGrid();
        grid.setBudget(7);
        var gas = GasSubstance.synthetic(7, 1.0);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(gas, 1e-10), 300));
        grid.tick(300, (GasGrid.Conductance) null);
        assertTrue(grid.size() > 1);
        var restored = new GasGrid();
        restored.load(grid.nodes());
        for (int step = 0; step < 8; step++) {
            restored.tick(300, (GasGrid.Conductance) null);
        }
        assertEquals(1e-10, restored.nodes().stream().mapToDouble(GasGrid.Node::amount).sum(), 1e-22);
    }

    @Test
    void nestedSourceCannotOverwriteStagedCredit() {
        var grid = new GasGrid();
        var gas = GasSubstance.synthetic(4, 1.0);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(gas, 1.0), 300, () -> {
            assertFalse(grid.tryDistribute(List.of(BlockPos.ZERO), gas, 2.0, 300));
            return true;
        }));
        assertEquals(1.0, grid.nodeAt(0, 0, 0).amount());
        assertThrows(IllegalStateException.class, () -> grid.tryDeposit(0, 0, 0, Map.of(gas, 2.0), 300,
                () -> { throw new IllegalStateException(); }));
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(gas, 3.0), 300));
        assertEquals(4.0, grid.nodeAt(0, 0, 0).amount());
    }

    @Test
    void fanOutAndSourceRefusalLeaveNoPartialCredit() {
        GasGrid grid = new GasGrid();
        grid.setBudget(1);
        var gas = GasSubstance.synthetic(1, 1.0);
        var targets = List.of(BlockPos.ZERO, BlockPos.ZERO.east());
        assertFalse(grid.tryDistribute(targets, gas, 3, 300));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(gas, 1.0), 300, () -> false));
        assertEquals(0, grid.size());
        grid.setBudget(2);
        assertTrue(grid.tryDistribute(targets, gas, 3, 300));
        assertEquals(1.5, grid.nodeAt(0, 0, 0).amount());
        assertEquals(1.5, grid.nodeAt(1, 0, 0).amount());
        assertFalse(grid.tryDeposit(2, 0, 0, Map.of(gas, 1.0), 300, () -> fail("spent source")));
    }

    @Test
    void batchCannotEvictOrPartiallyDeposit() {
        GasGrid grid = new GasGrid();
        grid.setBudget(1);
        var a = GasSubstance.synthetic(1, 1.0);
        var b = GasSubstance.synthetic(2, 2.0);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(a, 2.0), 300));
        var before = grid.nodeAt(0, 0, 0);
        assertFalse(grid.tryDeposit(1, 0, 0, Map.of(a, 10.0), 300));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(a, 1.0, b, -1e-10), 300));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(b, Double.NaN), 300));
        assertSame(before, grid.nodeAt(0, 0, 0));
        assertNull(grid.nodeAt(1, 0, 0));
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(a, 1.0, b, 4.0), 300));
        assertEquals(7.0, grid.nodeAt(0, 0, 0).amount(), 1e-10);
    }
}

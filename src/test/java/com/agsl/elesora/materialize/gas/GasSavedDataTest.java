package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class GasSavedDataTest {
    @Test
    void saveAndLoadRoundTripKeepsNodesAndParts() {
        GasGrid grid = new GasGrid();
        grid.inject(1.5, 2.5, 3.5, 4.0, 300.0, 0xFF0000, 0.2);
        grid.inject(4.5, 2.5, 3.5, 2.0, 310.0, 0x0000FF, 0.9);

        GasSavedData data = new GasSavedData();
        data.capture(grid);
        CompoundTag tag = data.save(new CompoundTag(), RegistryAccess.EMPTY);

        GasSavedData restored = GasSavedData.load(tag, RegistryAccess.EMPTY);
        GasGrid copy = new GasGrid();
        restored.applyTo(copy);

        assertEquals(2, copy.size());
        assertEquals(4.0, copy.totalPart(0xFF0000), 0.001);
        assertEquals(2.0, copy.totalPart(0x0000FF), 0.001);
        assertTrue(copy.sampleAmount(1.5, 2.5, 3.5, 1.0) > 0.0);
    }
}

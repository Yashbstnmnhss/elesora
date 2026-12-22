package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    private static CompoundTag ionizedTag() {
        GasGrid grid = new GasGrid();
        grid.inject(1.5, 2.5, 3.5, 4.0, 300.0, 0xFF0000, 0.2);
        GasSavedData data = new GasSavedData();
        data.capture(grid);
        CompoundTag tag = data.save(new CompoundTag(), RegistryAccess.EMPTY);
        CompoundTag part = tag.getList("nodes", Tag.TAG_COMPOUND).getCompound(0)
                .getList("parts", Tag.TAG_COMPOUND).getCompound(0);
        part.putDouble("moles", 4.0);
        part.putDouble("ionized", 1.25);
        part.putDouble("ionization_energy", 250.0);
        return tag;
    }

    @Test
    void ionizationFieldsRoundTripAndRejectInvalidStates() {
        GasSavedData restored = GasSavedData.load(ionizedTag(), RegistryAccess.EMPTY);
        GasGrid copy = new GasGrid();
        restored.applyTo(copy);
        var parcel = copy.inventory().get(0).parts().values().iterator().next();
        assertEquals(1.25, parcel.ionizedMoles(), 0.0);
        assertEquals(250.0, parcel.ionizationEnergy(), 0.0);

        List<Consumer<CompoundTag>> invalid = List.of(
                part -> part.remove("ionized"),
                part -> part.remove("ionization_energy"),
                part -> part.putString("ionized", "bad"),
                part -> part.putString("ionization_energy", "bad"),
                part -> part.putDouble("ionized", Double.NaN),
                part -> part.putDouble("ionized", -0.5),
                part -> part.putDouble("ionized", 5.0),
                part -> part.putDouble("ionization_energy", -1.0),
                part -> part.putDouble("ionized", 0.0),
                part -> part.putDouble("ionization_energy", 0.0));
        for (var mutation : invalid) {
            CompoundTag bad = ionizedTag();
            CompoundTag part = bad.getList("nodes", Tag.TAG_COMPOUND).getCompound(0)
                    .getList("parts", Tag.TAG_COMPOUND).getCompound(0);
            mutation.accept(part);
            assertThrows(IllegalArgumentException.class,
                    () -> GasSavedData.load(bad, RegistryAccess.EMPTY));
        }
    }
}

package com.agsl.elesora.container;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class ContainerStateSavedDataTest {
    private static final CompositionData SPECIES =
            new CompositionData("AB", List.of(ElementCount.of(3, 2)));

    @AfterEach
    void reset() {
        ContainerSpace.resetNotice();
        ContainerStateHolder.clear();
    }

    @Test
    void saveAndLoadRoundTripKeepsCellAmountAndTemperature() {
        String id = ContainerSpace.of(new BlockPos(4, 5, 6));
        ContentCell cell = ContentCell.of(SPECIES, 3.5, 2.25, 412.0);
        ContainerStateSavedData data = new ContainerStateSavedData();
        data.put(id, cell);

        CompoundTag tag = data.save(new CompoundTag(), null);
        CompoundTag again = data.save(new CompoundTag(), null);
        assertEquals(tag, again);

        ContainerStateSavedData loaded = ContainerStateSavedData.load(tag, null);
        ContentCell restored = loaded.state(id);
        assertEquals(cell.volume(), restored.volume(), 1.0e-9);
        assertEquals(cell.temperature(), restored.temperature(), 1.0e-9);
        assertEquals(cell.totalMoles(), restored.totalMoles(), 1.0e-9);
        assertEquals(3.5, restored.moles().get(SPECIES), 1.0e-9);
        assertEquals(1, loaded.size());
    }

    @Test
    void holderIsAReadOnlyViewOfStoredSpaces() {
        String id = ContainerSpace.of(new BlockPos(1, 2, 3));
        ContainerStateSavedData data = new ContainerStateSavedData();
        data.put(id, ContentCell.of(SPECIES, 2.0, 1.0, 350.0));

        Map<String, ContainerStateHolder.View> view = ContainerStateHolder.get();
        assertEquals(2.0, view.get(id).amount(SPECIES), 1.0e-9);
        assertEquals(1.0, view.get(id).volume(), 1.0e-9);
        assertEquals(350.0, view.get(id).temperature(), 1.0e-9);
        assertThrows(UnsupportedOperationException.class, () -> view.clear());

        data.remove(id);
        assertFalse(ContainerStateHolder.get().containsKey(id));
        assertEquals(ContentCell.EMPTY, data.state(id));
    }

    @Test
    void failedRescanDiscardsOnlyMissingSpacesAndWarns() {
        ContainerStateSavedData data = new ContainerStateSavedData();
        String kept = ContainerSpace.of(new BlockPos(1, 1, 1));
        String lost = ContainerSpace.of(new BlockPos(9, 9, 9));
        data.put(kept, ContentCell.of(SPECIES, 2.0, 1.0, 300.0));
        data.put(lost, ContentCell.of(SPECIES, 4.0, 2.0, 300.0));

        List<String> warnings = new ArrayList<>();
        ContainerSpace.setNotice(warnings::add);
        int discarded = data.rescan(id -> id.equals(kept));

        assertEquals(1, discarded);
        assertEquals(1, data.size());
        assertEquals(2.0, data.state(kept).totalMoles(), 1.0e-9);
        assertEquals(0.0, data.state(lost).totalMoles(), 1.0e-9);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains(lost));
        assertTrue(warnings.get(0).contains("failed re-scan"));
    }

    @Test
    void spaceIdentityIgnoresBlockInstanceAndRoundTrips() {
        BlockPos pos = new BlockPos(7, 8, 9);
        String first = ContainerSpace.of(pos);
        assertEquals(first, ContainerSpace.of(pos));
        assertEquals(pos, ContainerSpace.posOf(first));
        assertEquals(null, ContainerSpace.posOf("room:1,2,3"));
    }

    @Test
    void emptyCellIsNotStored() {
        ContainerStateSavedData data = new ContainerStateSavedData();
        String id = ContainerSpace.of(new BlockPos(2, 2, 2));
        data.put(id, ContentCell.of(SPECIES, 1.0, 1.0, 300.0));
        assertFalse(data.state(id).empty());
        data.put(id, ContentCell.EMPTY);
        assertEquals(0, data.size());
        Tag saved = data.save(new CompoundTag(), null).get("spaces");
        assertTrue(saved instanceof net.minecraft.nbt.ListTag list && list.isEmpty());
    }
}

package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.ContainerCarrierTransfer;
import com.agsl.elesora.container.ContainerStateBlockEntity;
import com.agsl.elesora.materialize.liquid.ContentCarrier;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorPortionAuditTest {
    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    @Test
    void addMatrixRecordsRequestedAcceptedAndRejected() {
        CompositionData a = species(0, 2);
        CompositionData b = species(1, 1);

        ContentCell.Transfer empty = ContentCell.EMPTY.add(b, 4.0, 0.5, 1.0);
        assertEquals(0.5, empty.cell().volume(), 1.0e-9);
        assertEquals(4.0, empty.cell().moles().get(b), 1.0e-9);
        assertEquals(0.0, empty.rejectedVolume(), 1.0e-9);
        assertTrue(empty.rejectedMoles().isEmpty());

        ContentCell half = ContentCell.of(a, 2.0, 0.5);
        ContentCell.Transfer halfAdd = half.add(b, 2.0, 0.5, 1.0);
        assertEquals(1.0, halfAdd.cell().volume(), 1.0e-9);
        assertEquals(2.0, halfAdd.cell().moles().get(a), 1.0e-9);
        assertEquals(2.0, halfAdd.cell().moles().get(b), 1.0e-9);
        assertEquals(0.0, halfAdd.rejectedVolume(), 1.0e-9);
        assertTrue(halfAdd.rejectedMoles().isEmpty());

        ContentCell.Transfer exact = half.add(b, 2.0, 0.25, 0.5);
        assertSame(half, exact.cell());
        assertEquals(0.25, exact.rejectedVolume(), 1.0e-9);
        assertEquals(2.0, exact.rejectedMoles().get(b), 1.0e-9);

        ContentCell.Transfer over = half.add(b, 4.0, 0.75, 1.0);
        assertEquals(1.0, over.cell().volume(), 1.0e-9);
        assertEquals(8.0 / 3.0, over.cell().moles().get(b), 1.0e-9);
        assertEquals(0.25, over.rejectedVolume(), 1.0e-9);
        assertEquals(4.0 / 3.0, over.rejectedMoles().get(b), 1.0e-9);
    }

    @Test
    void addIllegalInputsEitherIgnoreOrCorruptAndNeverBookNaN() {
        CompositionData a = species(0, 2);
        CompositionData b = species(1, 1);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5);

        ContentCell.Transfer nanAmount = cell.add(b, Double.NaN, 0.5, 1.0);
        assertEquals(1.0, nanAmount.cell().volume(), 1.0e-9);
        assertNull(nanAmount.cell().moles().get(b));
        assertEquals(0.0, nanAmount.rejectedVolume(), 1.0e-9);
        assertTrue(nanAmount.rejectedMoles().isEmpty());

        ContentCell.Transfer nanVolume = cell.add(b, 2.0, Double.NaN, 1.0);
        assertTrue(Double.isNaN(nanVolume.cell().volume()));
        assertTrue(Double.isNaN(nanVolume.rejectedVolume()));
        assertTrue(nanVolume.rejectedMoles().containsKey(b));

        ContentCell.Transfer nanCapacity = cell.add(b, 2.0, 0.5, Double.NaN);
        assertTrue(Double.isNaN(nanCapacity.cell().volume()));

        ContentCell.Transfer nullSpecies = cell.add(null, 1.0, 0.5, 1.0);
        assertSame(cell, nullSpecies.cell());
        assertEquals(0.0, nullSpecies.rejectedVolume(), 1.0e-9);
        assertTrue(nullSpecies.rejectedMoles().isEmpty());

        ContentCell.Transfer emptySpecies = cell.add(CompositionData.EMPTY, 1.0, 0.5, 1.0);
        assertSame(cell, emptySpecies.cell());

        ContentCell.Transfer negativeAmount = cell.add(b, -1.0, 0.5, 1.0);
        assertSame(cell, negativeAmount.cell());
        assertEquals(0.0, negativeAmount.rejectedVolume(), 1.0e-9);
        assertTrue(negativeAmount.rejectedMoles().isEmpty());

        ContentCell.Transfer negativeVolume = cell.add(b, 1.0, -0.5, 1.0);
        assertSame(cell, negativeVolume.cell());
        assertEquals(0.0, negativeVolume.rejectedVolume(), 1.0e-9);
        assertTrue(negativeVolume.rejectedMoles().isEmpty());
    }

    @Test
    void removeVolumeMatrixClampsAndDropsTheRemovedPortion() {
        CompositionData a = species(0, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5);

        assertSame(ContentCell.EMPTY, ContentCell.EMPTY.remove(0.5));

        ContentCell half = cell.remove(0.25);
        assertEquals(0.25, half.volume(), 1.0e-9);
        assertEquals(1.0, half.moles().get(a), 1.0e-9);
        assertEquals(1.0, cell.totalMoles() - half.totalMoles(), 1.0e-9);

        ContentCell exact = cell.remove(0.5);
        assertEquals(0.0, exact.volume(), 1.0e-9);
        assertTrue(exact.moles().isEmpty());

        ContentCell over = cell.remove(1.0);
        assertEquals(exact, over);

        assertSame(cell, cell.remove(-1.0));
        assertSame(cell, cell.remove(0.0));
    }

    @Test
    void removeVolumeIllegalInputCorruptsVolume() {
        CompositionData a = species(0, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5);
        ContentCell result = cell.remove(Double.NaN);
        assertTrue(Double.isNaN(result.volume()));
        assertTrue(result.moles().isEmpty());
    }

    @Test
    void removeMapMatrixClampsPerSpeciesAndScalesVolume() {
        CompositionData a = species(0, 2);
        CompositionData b = species(1, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5)
                .add(b, 2.0, 0.5, 1.0).cell();

        assertSame(ContentCell.EMPTY, ContentCell.EMPTY.remove(Map.of(a, 1.0)));

        ContentCell half = cell.remove(Map.of(a, 1.0));
        assertEquals(0.75, half.volume(), 1.0e-9);
        assertEquals(1.0, half.moles().get(a), 1.0e-9);
        assertEquals(2.0, half.moles().get(b), 1.0e-9);

        ContentCell exact = cell.remove(Map.of(a, 2.0));
        assertEquals(0.5, exact.volume(), 1.0e-9);
        assertFalse(exact.moles().containsKey(a));

        ContentCell over = cell.remove(Map.of(a, 5.0));
        assertEquals(exact, over);

        assertSame(cell, cell.remove(null));
        assertSame(cell, cell.remove(Map.of()));
        assertSame(cell, cell.remove(Map.of(species(2, 1), 1.0)));
    }

    @Test
    void removeMapIllegalInputCorruptsVolumeAndDropsSpecies() {
        CompositionData a = species(0, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5);
        ContentCell result = cell.remove(Map.of(a, Double.NaN));
        assertTrue(Double.isNaN(result.volume()));
        assertTrue(result.moles().isEmpty());
    }

    @Test
    void removeSpeciesMatrixAndIllegal() {
        CompositionData a = species(0, 2);
        CompositionData b = species(1, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5)
                .add(b, 2.0, 0.5, 1.0).cell();

        assertSame(ContentCell.EMPTY, ContentCell.EMPTY.remove(a, 1.0));

        ContentCell half = cell.remove(a, 1.0);
        assertEquals(0.75, half.volume(), 1.0e-9);
        assertEquals(1.0, half.moles().get(a), 1.0e-9);

        ContentCell exact = cell.remove(a, 2.0);
        assertEquals(0.5, exact.volume(), 1.0e-9);
        assertFalse(exact.moles().containsKey(a));

        ContentCell over = cell.remove(a, 5.0);
        assertEquals(exact, over);

        assertSame(cell, cell.remove(a, 0.0));
        assertSame(cell, cell.remove(a, -1.0));
        assertSame(cell, cell.remove(null, 1.0));

        ContentCell nan = cell.remove(a, Double.NaN);
        assertTrue(Double.isNaN(nan.volume()));
        assertFalse(nan.moles().containsKey(a));
        assertEquals(2.0, nan.moles().get(b), 1.0e-9);
    }

    @Test
    void removeFractionMatrixSubtractsMolesAndVolumeIndependently() {
        CompositionData a = species(0, 2);
        CompositionData b = species(1, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5)
                .add(b, 2.0, 0.5, 1.0).cell();

        ContentCell empty = ContentCell.EMPTY.removeFraction(Map.of(a, 1.0), 0.5);
        assertEquals(0.0, empty.volume(), 1.0e-9);
        assertTrue(empty.moles().isEmpty());

        ContentCell half = cell.removeFraction(Map.of(a, 1.0), 0.5);
        assertEquals(0.5, half.volume(), 1.0e-9);
        assertEquals(1.0, half.moles().get(a), 1.0e-9);
        assertEquals(2.0, half.moles().get(b), 1.0e-9);

        ContentCell exact = cell.removeFraction(Map.of(a, 2.0), 1.0);
        assertEquals(0.0, exact.volume(), 1.0e-9);
        assertFalse(exact.moles().containsKey(a));
        assertEquals(2.0, exact.moles().get(b), 1.0e-9);

        ContentCell over = cell.removeFraction(Map.of(a, 5.0), 1.0);
        assertEquals(exact, over);

        assertSame(cell, cell.removeFraction(null, 0.5));
        assertSame(cell, cell.removeFraction(Map.of(), 0.5));
        assertSame(cell, cell.removeFraction(Map.of(a, 1.0), 0.0));
    }

    @Test
    void removeFractionIllegalInputCorruptsVolumeOrDropsSpecies() {
        CompositionData a = species(0, 2);
        ContentCell cell = ContentCell.of(a, 2.0, 0.5);

        ContentCell nanVolume = cell.removeFraction(Map.of(a, 1.0), Double.NaN);
        assertTrue(Double.isNaN(nanVolume.volume()));
        assertEquals(1.0, nanVolume.moles().get(a), 1.0e-9);

        ContentCell nanMoles = cell.removeFraction(Map.of(a, Double.NaN), 0.25);
        assertEquals(0.25, nanMoles.volume(), 1.0e-9);
        assertTrue(nanMoles.moles().isEmpty());
    }

    @Test
    void contentCarrierIsAMarkerWithoutUnitsOrLedger() {
        assertTrue(ContentCarrier.class.isInterface());
        assertEquals(0, ContentCarrier.class.getDeclaredMethods().length);
        assertEquals(0, ContentCarrier.class.getDeclaredFields().length);
    }

    @Test
    void applyRequiresServerSideObjectsAndHasNoPureOverload() {
        Method apply = null;
        for (Method method : ContainerCarrierTransfer.class.getDeclaredMethods()) {
            if (method.getName().equals("apply")) {
                apply = method;
                break;
            }
        }
        assertNotNull(apply);
        assertTrue(Modifier.isStatic(apply.getModifiers()));
        assertEquals(3, apply.getParameterCount());
        assertEquals(ContainerStateBlockEntity.class, apply.getParameterTypes()[0]);
        assertEquals(ItemStack.class, apply.getParameterTypes()[1]);
        assertEquals(Player.class, apply.getParameterTypes()[2]);
        assertEquals(ItemInteractionResult.class, apply.getReturnType());
    }
}

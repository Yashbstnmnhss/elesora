package com.agsl.elesora.binding.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.substance.compound.ElementCount;

class BindingSavedDataTest {
    @AfterEach
    void reset() {
        CompositionStore.clear();
        PartLedger.clear();
        CompositionSolver.clear();
        RootHolder.clear();
    }

    @Test
    void roundTripsCompositionsAndParts() {
        ResourceLocation sword = ResourceLocation.parse("minecraft:iron_sword");
        ResourceLocation ingot = ResourceLocation.parse("minecraft:iron_ingot");
        ResourceLocation stick = ResourceLocation.parse("minecraft:stick");
        CompositionStore.put(sword, List.of(new ElementCount(3, 2), new ElementCount(7, 1)));
        PartLedger.put(sword, List.of(ingot, ingot, ingot, stick));
        RootHolder.set(Map.of(sword, ingot));

        BindingSavedData data = new BindingSavedData();
        data.capture(42L, 123L);
        CompoundTag tag = data.save(new CompoundTag(), null);
        BindingSavedData loaded = BindingSavedData.load(tag, null);

        assertTrue(loaded.matches(42L, 123L));
        assertFalse(loaded.matches(43L, 123L));
        assertFalse(loaded.matches(42L, 124L));
        assertFalse(loaded.stale(42L, 123L));
        assertTrue(loaded.stale(42L, 124L));
        assertEquals(1, loaded.compositions());
        assertEquals(1, loaded.parts());

        loaded.apply();
        assertEquals(2, CompositionStore.get(sword).size());
        assertEquals(List.of(ingot, ingot, ingot, stick), PartLedger.slotsOf(sword));
        assertEquals(2, PartLedger.partsOf(sword).size());
        assertEquals(ingot, RootHolder.rootOf(sword));
    }
}

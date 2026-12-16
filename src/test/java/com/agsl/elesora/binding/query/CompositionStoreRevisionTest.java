package com.agsl.elesora.binding.query;

import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompositionStoreRevisionTest {
    private static final ResourceLocation TARGET = ResourceLocation.parse("elesora:revision_probe");

    @Test
    void compositionChangesAdvanceTheRevision() {
        CompositionStore.clear();
        long start = CompositionStore.revision();
        CompositionStore.put(TARGET, List.of(new ElementCount(0, 1)));
        assertTrue(CompositionStore.revision() > start);
        long afterPut = CompositionStore.revision();
        CompositionStore.clear();
        assertTrue(CompositionStore.revision() > afterPut);
        assertEquals(List.of(), CompositionStore.get(TARGET));
    }
}

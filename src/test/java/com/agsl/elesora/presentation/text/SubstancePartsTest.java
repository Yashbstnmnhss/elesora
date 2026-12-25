package com.agsl.elesora.presentation.text;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SubstancePartsTest {
    @Test
    void actualFinishComponentsTakePrecedenceOverBindingFallback() {
        var base = new CompositionData("Ab2", List.of(new ElementCount(0, 2)));
        var finish = new CompositionData("Cd", List.of(new ElementCount(1, 1)));
        var assembly = new FinishAssembly(base, finish, List.of());
        assertEquals(List.of("base Ab2", "finish Cd"), SubstanceParts.of(assembly, List.of("head old")));
    }

    @Test
    void fallbackIsCopiedAndMissingDataIsEmpty() {
        var fallback = new ArrayList<>(List.of("head Ab2"));
        var result = SubstanceParts.of(null, fallback);
        fallback.clear();
        assertEquals(List.of("head Ab2"), result);
        assertThrows(UnsupportedOperationException.class, result::clear);
        assertEquals(List.of(), SubstanceParts.of(null, null));
    }
}

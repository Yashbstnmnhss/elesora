package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CompositeSourceTest {
    @Test
    void retainedAssemblyNeverInventsAnExtraElementOrVariant() {
        var host = List.of(new ElementCount(1, 2, 2));
        var own = List.of(new ElementCount(1, 2, 3), new ElementCount(2, 0, 1));
        assertEquals(own, Composites.retainedAssembly(own, host));
        assertTrue(Composites.retainedAssembly(own, List.of(new ElementCount(1, 1, 1))).isEmpty());
        assertTrue(Composites.retainedAssembly(host, host).isEmpty());
    }
}

package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.view.DefectView;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class DefectViewTest {
    @Test
    void opaqueBindingHasNoLatticeOrder() {
        Binding opaque = Binding.opaque(ResourceLocation.parse("minecraft:iron_sword"), List.of());
        DefectView.Spectrum spectrum = DefectView.spectrum(null, opaque);
        assertEquals(0.0, spectrum.latticeOrder(), 0.0001);
        assertEquals(0.0, spectrum.defectCapacity(), 0.0001);
    }
}

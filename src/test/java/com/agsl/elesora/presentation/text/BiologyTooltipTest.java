package com.agsl.elesora.presentation.text;

import com.agsl.elesora.binding.biology.BiologyFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class BiologyTooltipTest {
    @BeforeEach
    void setUp() throws Exception {
        BiologyFixtures.loadHolders();
    }

    @Test
    void shiftShowsOnlyOrganAndEnvironment() {
        String line = BiologyTooltip.shiftLine(BiologyFixtures.id("elesora:fibrous"),
                BiologyFixtures.id("elesora:aquatic"));
        assertEquals("fibrous · aquatic", line);
        assertFalse(line.contains("insulating"));
        assertFalse(line.contains("solvent"));
        assertFalse(line.contains("membrane"));
    }

    @Test
    void missingOrganOrEnvironmentNeverExposesInternalTags() {
        assertEquals("", BiologyTooltip.shiftLine(null, BiologyFixtures.id("elesora:aquatic")));
        assertEquals("", BiologyTooltip.shiftLine(BiologyFixtures.id("elesora:unknown"), null));
        assertEquals("hide", BiologyTooltip.shiftLine(BiologyFixtures.id("elesora:hide"), null));
    }
}

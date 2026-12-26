package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.Bundle;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class OreFrozenGradeTest {
    @Test
    void publishedGradeReadsFrozenBundleInsteadOfRecomputingFromMassOrSimilarity() {
        var bundle=Bundle.normalize(Map.of("test:gangue",7.0,"test:raw",3.0));
        assertEquals(0.3,OreView.frozenGrade(bundle,"test:raw").orElseThrow(),1e-12);
        assertTrue(OreView.frozenGrade(bundle,"test:refined").isEmpty());
    }
    @Test
    void missingOrInvalidDepositNeverReceivesAnArtificialGrade() {
        assertTrue(OreView.frozenGrade(Bundle.EMPTY,"test:raw").isEmpty());
        assertTrue(OreView.frozenGrade(Bundle.of("test:raw",1),"test:raw").isEmpty());
        assertTrue(OreView.frozenGrade(new Bundle(Map.of("test:raw",0.2,"test:gangue",0.5)),"test:raw").isEmpty());
        assertTrue(OreView.frozenGrade(new Bundle(Map.of("test:raw",0.2,"test:gangue",Double.NaN)),"test:raw").isEmpty());
    }
}

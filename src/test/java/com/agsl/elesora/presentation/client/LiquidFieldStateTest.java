package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFieldStateTest {
    @Test
    void ledgerCellsSuppressVanillaWaterOnlyForForeignBlocks() {
        assertTrue(LiquidFieldState.skipVanillaWater(true, false, false),
                "ledger cell on a foreign block draws its own void water");
        assertFalse(LiquidFieldState.skipVanillaWater(true, false, true),
                "the mod's own liquid block keeps its own renderer");
        assertFalse(LiquidFieldState.skipVanillaWater(false, false, false),
                "non-ledger cells are untouched");
        assertFalse(LiquidFieldState.skipVanillaWater(false, false, true),
                "non-ledger cells are untouched");
    }

    @Test
    void naturalWaterloggedBlocksUseTheSameVoidRenderer() {
        assertTrue(LiquidFieldState.skipVanillaWater(false, true, false),
                "natural waterlogged voids must not fall back to a full vanilla water cube");
        assertFalse(LiquidFieldState.skipVanillaWater(false, true, true),
                "the mod's own liquid block keeps its own renderer");
    }
}

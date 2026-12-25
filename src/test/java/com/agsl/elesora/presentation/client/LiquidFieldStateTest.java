package com.agsl.elesora.presentation.client;

import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void thinHorizontalSpreadStartsFromZeroWhileSourcesAppearImmediately() {
        LiquidFieldState.clear();
        BlockPos thin = new BlockPos(10, 64, 10);
        BlockPos source = new BlockPos(20, 64, 20);
        assertEquals(0.0, LiquidFieldState.displayVolume(thin, 0.1), 1.0e-9);
        assertEquals(0.8, LiquidFieldState.displayVolume(source, 0.8), 1.0e-9);
    }

    @Test
    void brieflyMissingCellKeepsSmoothingEntryForReappearance() throws Exception {
        LiquidFieldState.clear();
        BlockPos pos = new BlockPos(30, 64, 30);
        LiquidFieldState.accept(new LiquidFieldPayload(List.of(
                new LiquidFieldPayload.Cell(pos.getX(), pos.getY(), pos.getZ(), 0.5f, 0x336699,
                        List.of(new LiquidFieldPayload.Layer(0.5f, 0x336699)), false, false))));
        assertEquals(0.5, LiquidFieldState.displayVolume(pos, 0.5), 1.0e-9);
        LiquidFieldState.accept(new LiquidFieldPayload(List.of()));
        Thread.sleep(30L);
        double smoothed = LiquidFieldState.displayVolume(pos, 0.9);
        assertTrue(smoothed < 0.9 && smoothed > 0.5);
    }
}

package com.agsl.elesora.materialize.liquid.presentation;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidViewPayloadTest {
    private static LiquidView.Cell cell(int x, int y, int z, double volume, double fraction,
                                        boolean aqueous, int tint) {
        return new LiquidView.Cell(new BlockPos(x, y, z).asLong(), volume, fraction, 4,
                false, aqueous, false, 0.8, 301.0, 1, tint);
    }

    @Test
    void streamCodecRoundTripsViewCellsDeterministically() {
        LiquidView view = new LiquidView(List.of(
                cell(1, 64, 2, 0.5, 0.5, true, 0x336699),
                cell(-3, 70, 4, 1.0, 1.0, false, 0x112233)));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        LiquidViewPayload.write(buffer, view);
        LiquidView decoded = LiquidViewPayload.read(buffer);
        assertEquals(view, decoded);
        assertEquals(2, decoded.cells().size());
        assertEquals(4, decoded.cells().getFirst().vanillaLevel());
        assertTrue(decoded.cells().getFirst().aqueous());
    }

    @Test
    void fieldPayloadConversionFeedsExistingReadOnlyRendererShape() {
        LiquidView view = new LiquidView(List.of(
                cell(1, 64, 2, 0.5, 0.5, true, 0x336699),
                cell(2, 64, 2, 2.0, 1.0, false, 0x112233)));
        LiquidFieldPayload payload = new LiquidViewPayload(view).fieldPayload();
        assertEquals(2, payload.cells().size());
        LiquidFieldPayload.Cell first = payload.cells().getFirst();
        assertEquals(1, first.x());
        assertEquals(64, first.y());
        assertEquals(2, first.z());
        assertEquals(0.5F, first.volume(), 1.0e-6F);
        assertEquals(0x336699, first.tint());
        assertEquals(1, first.layers().size());
        assertEquals(0.5F, first.layers().getFirst().height(), 1.0e-6F);
        assertTrue(first.water());
        LiquidFieldPayload.Cell clamped = payload.cells().get(1);
        assertEquals(1.0F, clamped.volume(), 1.0e-6F);
    }
}

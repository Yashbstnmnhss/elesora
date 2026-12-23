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
        LiquidView.Cell layered = new LiquidView.Cell(new BlockPos(4, 64, 5).asLong(), 0.75,
                0.75, 2, false, false, false, 0.0, 300.0, 2, 0x224466,
                List.of(new LiquidView.Layer(0.5, 0x224466),
                        new LiquidView.Layer(0.25, 0xAA8844)));
        LiquidView view = new LiquidView(List.of(
                cell(1, 64, 2, 0.5, 0.5, true, 0x336699),
                cell(-3, 70, 4, 1.0, 1.0, false, 0x112233),
                layered));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        LiquidViewPayload.write(buffer, view);
        LiquidView decoded = LiquidViewPayload.read(buffer);
        assertEquals(view, decoded);
        assertEquals(3, decoded.cells().size());
        assertEquals(4, decoded.cells().getFirst().vanillaLevel());
        assertTrue(decoded.cells().getFirst().aqueous());
        assertEquals(2, decoded.cells().get(2).layers().size());
        assertEquals(0.25, decoded.cells().get(2).layers().get(1).volume(), 1.0e-9);
        assertEquals(0xAA8844, decoded.cells().get(2).layers().get(1).tint());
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

    @Test
    void fieldPayloadKeepsPhaseLayersAndScalesThemToClampedVolume() {
        LiquidView.Cell layered = new LiquidView.Cell(new BlockPos(4, 64, 5).asLong(), 2.0,
                1.0, 0, false, false, false, 0.0, 300.0, 2, 0x224466,
                List.of(new LiquidView.Layer(1.2, 0x224466),
                        new LiquidView.Layer(0.8, 0xAA8844)));
        LiquidFieldPayload payload = new LiquidViewPayload(new LiquidView(List.of(layered)))
                .fieldPayload();
        LiquidFieldPayload.Cell mapped = payload.cells().getFirst();
        assertEquals(1.0F, mapped.volume(), 1.0e-6F);
        assertEquals(2, mapped.layers().size());
        assertEquals(0.6F, mapped.layers().get(0).height(), 1.0e-6F);
        assertEquals(0.4F, mapped.layers().get(1).height(), 1.0e-6F);
        assertEquals(0x224466, mapped.layers().get(0).tint());
        assertEquals(0xAA8844, mapped.layers().get(1).tint());
    }
}

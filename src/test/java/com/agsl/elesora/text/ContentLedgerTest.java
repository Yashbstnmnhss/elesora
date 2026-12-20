package com.agsl.elesora.text;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.presentation.text.ContentLedger;
import com.agsl.elesora.substance.compound.ElementCount;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ContentLedgerTest {
    @Test
    void sameFormulaDoesNotMergeDifferentIdentities() {
        CompositionData first = new CompositionData("X", List.of(new ElementCount(0, 0, 2)));
        CompositionData second = new CompositionData("X", List.of(new ElementCount(0, 1, 2)));
        ContentCell cell = new ContentCell(0.5, Map.of(first, 1.0, second, 0.0000001));
        var entries = ContentLedger.entries(cell, 3);
        assertEquals(2, entries.size());
        assertEquals("X", entries.get(0).formula());
        assertEquals("X", entries.get(1).formula());
        assertNotEquals(entries.get(0).amount(), entries.get(1).amount());
        assertEquals(1, ContentLedger.entries(cell, 1).size());
    }

    @Test
    void tinyAndInvalidAmountsAreNotShownAsZero() {
        assertNotEquals("0.00", ContentLedger.amount(1e-12));
        assertEquals("?", ContentLedger.amount(Double.POSITIVE_INFINITY));
        assertEquals("?", ContentLedger.amount(0));
        assertEquals(List.of(), ContentLedger.entries(ContentCell.EMPTY, 3));
    }

    @Test
    void streamedCellPreservesTheDisplayedInstanceAmounts() {
        CompositionData first = new CompositionData("X", List.of(new ElementCount(0, 0, 2)));
        CompositionData second = new CompositionData("X", List.of(new ElementCount(0, 1, 2)));
        ContentCell original = new ContentCell(0.5, Map.of(first, 1.0, second, 0.0000001), 450.0);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        ContentCell.STREAM_CODEC.encode(buffer, original);
        ContentCell decoded = ContentCell.STREAM_CODEC.decode(buffer);
        assertEquals(original, decoded);
        assertEquals(ContentLedger.entries(original, 3), ContentLedger.entries(decoded, 3));
    }
}

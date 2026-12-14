package com.agsl.elesora.platform.network;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementTablePayloadTest {
    @Test
    void tableRoundTripsWithEveryPrimitive() {
        ElementTable table = ElementTableGenerator.generate(11L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        ElementTablePayload payload = new ElementTablePayload(table);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        ElementTablePayload.CODEC.encode(buffer, payload);
        ElementTable decoded = ElementTablePayload.CODEC.decode(buffer).table();

        assertEquals(table.seed(), decoded.seed());
        assertEquals(table.elements().size(), decoded.elements().size());
        for (int index = 0; index < table.elements().size(); index++) {
            Element expected = table.at(index);
            Element actual = decoded.at(index);
            assertEquals(expected, actual);
        }
    }

    @Test
    void rowIndexMatchesTableSlot() {
        ElementTable table = ElementTableGenerator.generate(-3L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        ElementTablePayload payload = new ElementTablePayload(table);
        for (int index = 0; index < payload.table().elements().size(); index++) {
            assertEquals(index, payload.table().at(index).index());
        }
        assertTrue(payload.table().elements().size() >= 32);
    }
}

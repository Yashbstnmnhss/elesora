package com.agsl.elesora.platform.network;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record ElementTablePayload(ElementTable table) implements CustomPacketPayload {
    public static final Type<ElementTablePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "element_table"));
    public static final StreamCodec<FriendlyByteBuf, ElementTablePayload> CODEC = StreamCodec.of(
            ElementTablePayload::encode,
            ElementTablePayload::decode);

    private static void encode(FriendlyByteBuf buf, ElementTablePayload payload) {
        ElementTable table = payload.table();
        buf.writeLong(table.seed());
        buf.writeVarInt(table.elements().size());
        for (Element element : table.elements()) {
            buf.writeVarInt(element.index());
            buf.writeVarInt(element.period());
            buf.writeVarInt(element.group());
            buf.writeUtf(element.symbol(), 4);
            buf.writeUtf(element.key(), 64);
            buf.writeVarInt(element.valence());
            buf.writeDouble(element.affinity());
            buf.writeDouble(element.cohesion());
            buf.writeDouble(element.reactivity());
            buf.writeDouble(element.energy());
            buf.writeVarInt(element.tags().size());
            for (String tag : element.tags()) {
                buf.writeUtf(tag, 32);
            }
            buf.writeBoolean(element.anomalous());
            buf.writeVarInt(element.coreCount());
            buf.writeDouble(element.abundance());
            buf.writeBoolean(element.stable());
        }
    }

    private static ElementTablePayload decode(FriendlyByteBuf buf) {
        long seed = buf.readLong();
        int size = buf.readVarInt();
        List<Element> elements = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            int index = buf.readVarInt();
            int period = buf.readVarInt();
            int group = buf.readVarInt();
            String symbol = buf.readUtf(4);
            String key = buf.readUtf(64);
            int valence = buf.readVarInt();
            double affinity = buf.readDouble();
            double cohesion = buf.readDouble();
            double reactivity = buf.readDouble();
            double energy = buf.readDouble();
            int tagCount = buf.readVarInt();
            List<String> tags = new ArrayList<>(tagCount);
            for (int tag = 0; tag < tagCount; tag++) {
                tags.add(buf.readUtf(32));
            }
            boolean anomalous = buf.readBoolean();
            int core = buf.readVarInt();
            double abundance = buf.readDouble();
            boolean stable = buf.readBoolean();
            elements.add(new Element(index, period, group, symbol, key, valence, affinity, cohesion,
                    reactivity, energy, List.copyOf(tags), anomalous, core, abundance, stable));
        }
        return new ElementTablePayload(new ElementTable(seed, List.copyOf(elements)));
    }

    @Override
    public @NotNull Type<ElementTablePayload> type() {
        return TYPE;
    }
}

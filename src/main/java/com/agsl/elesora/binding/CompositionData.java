package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

public record CompositionData(String formula, List<ElementCount> counts) {
    public static final CompositionData EMPTY = new CompositionData("", List.of());

    public static final Codec<CompositionData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("formula", "").forGetter(CompositionData::formula),
            ElementCount.CODEC.listOf().optionalFieldOf("counts", List.of()).forGetter(CompositionData::counts)
    ).apply(instance, CompositionData::new));

    public static final StreamCodec<FriendlyByteBuf, CompositionData> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.formula(), 64);
                buf.writeVarInt(value.counts().size());
                for (ElementCount count : value.counts()) {
                    ElementCount.STREAM_CODEC.encode(buf, count);
                }
            },
            buf -> {
                String formula = buf.readUtf(64);
                int size = buf.readVarInt();
                List<ElementCount> counts = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    counts.add(ElementCount.STREAM_CODEC.decode(buf));
                }
                return new CompositionData(formula, List.copyOf(counts));
            });

    public boolean empty() {
        return formula.isEmpty() || counts.isEmpty();
    }

    public String canonicalKey() {
        StringBuilder key = new StringBuilder(formula);
        key.append('|');
        for (ElementCount count : counts) {
            key.append(count.elementIndex()).append(':')
                    .append(count.variantId()).append(':')
                    .append(count.count()).append(',');
        }
        return key.toString();
    }
}

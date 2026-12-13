package com.agsl.elesora.substance.compound;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record ElementCount(int elementIndex, int variantId, int count) {
    public static final int MAIN_VARIANT = 0;

    public ElementCount(int elementIndex, int count) {
        this(elementIndex, MAIN_VARIANT, count);
    }

    public static ElementCount of(int elementIndex, int count) {
        return new ElementCount(elementIndex, MAIN_VARIANT, count);
    }

    public boolean mainVariant() {
        return variantId == MAIN_VARIANT;
    }

    public static final Codec<ElementCount> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("element").forGetter(ElementCount::elementIndex),
            Codec.INT.optionalFieldOf("variant", MAIN_VARIANT).forGetter(ElementCount::variantId),
            Codec.INT.fieldOf("count").forGetter(ElementCount::count)
    ).apply(instance, ElementCount::new));

    public static final StreamCodec<FriendlyByteBuf, ElementCount> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.elementIndex());
                buf.writeVarInt(value.variantId());
                buf.writeVarInt(value.count());
            },
            buf -> new ElementCount(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
}

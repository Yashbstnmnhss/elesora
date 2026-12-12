package com.agsl.elesora.substance.compound;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record ElementCount(int elementIndex, int count) {
    public static final Codec<ElementCount> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("element").forGetter(ElementCount::elementIndex),
            Codec.INT.fieldOf("count").forGetter(ElementCount::count)
    ).apply(instance, ElementCount::new));

    public static final StreamCodec<FriendlyByteBuf, ElementCount> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.elementIndex());
                buf.writeVarInt(value.count());
            },
            buf -> new ElementCount(buf.readVarInt(), buf.readVarInt()));
}

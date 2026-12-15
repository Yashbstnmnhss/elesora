package com.agsl.elesora.materialize.form;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record HeatData(double temperature) {
    public static final Codec<HeatData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("temperature").forGetter(HeatData::temperature)
    ).apply(instance, HeatData::new));

    public static final StreamCodec<FriendlyByteBuf, HeatData> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> buf.writeDouble(value.temperature()),
            buf -> new HeatData(buf.readDouble()));
}

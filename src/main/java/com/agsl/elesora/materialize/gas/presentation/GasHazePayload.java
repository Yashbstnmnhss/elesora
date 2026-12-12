package com.agsl.elesora.materialize.gas.presentation;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public record GasHazePayload(float red, float green, float blue, float alpha)
        implements CustomPacketPayload {
    public static final Type<GasHazePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "gas_haze"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GasHazePayload> CODEC =
            StreamCodec.of((buffer, value) -> {
                buffer.writeFloat(value.red());
                buffer.writeFloat(value.green());
                buffer.writeFloat(value.blue());
                buffer.writeFloat(value.alpha());
            }, buffer -> new GasHazePayload(buffer.readFloat(), buffer.readFloat(),
                    buffer.readFloat(), buffer.readFloat()));

    @Override
    public @NotNull Type<GasHazePayload> type() {
        return TYPE;
    }
}

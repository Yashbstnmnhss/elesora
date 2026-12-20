package com.agsl.elesora.materialize.gas.presentation;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record GasRenderPayload(List<Cell> cells) implements CustomPacketPayload {
    public static final Type<GasRenderPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "gas_render"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GasRenderPayload> CODEC =
            StreamCodec.of((buffer, value) -> {
                buffer.writeVarInt(value.cells().size());
                for (Cell cell : value.cells()) {
                    buffer.writeVarInt(cell.x());
                    buffer.writeVarInt(cell.y());
                    buffer.writeVarInt(cell.z());
                    buffer.writeInt(cell.color());
                    buffer.writeFloat(cell.alpha());
                    buffer.writeFloat(cell.size());
                    buffer.writeFloat(cell.ionized());
                }
            }, buffer -> {
                int count = buffer.readVarInt();
                List<Cell> cells = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    cells.add(new Cell(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                            buffer.readInt(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));
                }
                return new GasRenderPayload(List.copyOf(cells));
            });

    @Override
    public @NotNull Type<GasRenderPayload> type() {
        return TYPE;
    }

    public record Cell(int x, int y, int z, int color, float alpha, float size, float ionized) {
    }
}

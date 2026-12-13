package com.agsl.elesora.materialize.liquid.presentation;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public record LiquidFieldPayload(List<Cell> cells) implements CustomPacketPayload {
    public record Cell(int x, int y, int z, float volume, int tint) {
    }

    public static final Type<LiquidFieldPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "liquid_field"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LiquidFieldPayload> CODEC =
            StreamCodec.of((buffer, value) -> {
                buffer.writeVarInt(value.cells().size());
                for (Cell cell : value.cells()) {
                    buffer.writeVarInt(cell.x());
                    buffer.writeVarInt(cell.y());
                    buffer.writeVarInt(cell.z());
                    buffer.writeFloat(cell.volume());
                    buffer.writeInt(cell.tint());
                }
            }, buffer -> {
                int count = buffer.readVarInt();
                List<Cell> cells = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    cells.add(new Cell(buffer.readVarInt(), buffer.readVarInt(),
                            buffer.readVarInt(), buffer.readFloat(), buffer.readInt()));
                }
                return new LiquidFieldPayload(List.copyOf(cells));
            });

    @Override
    public @NotNull Type<LiquidFieldPayload> type() {
        return TYPE;
    }
}

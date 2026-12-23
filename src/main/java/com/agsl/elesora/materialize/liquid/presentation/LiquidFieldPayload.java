package com.agsl.elesora.materialize.liquid.presentation;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record LiquidFieldPayload(List<Cell> cells) implements CustomPacketPayload {
    public static final LiquidFieldPayload EMPTY = new LiquidFieldPayload(List.of());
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
                    buffer.writeVarInt(cell.layers().size());
                    for (Layer layer : cell.layers()) {
                        buffer.writeFloat(layer.height());
                        buffer.writeInt(layer.tint());
                    }
                    buffer.writeBoolean(cell.water());
                    buffer.writeBoolean(cell.hot());
                }
            }, buffer -> {
                int count = buffer.readVarInt();
                List<Cell> cells = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    int x = buffer.readVarInt();
                    int y = buffer.readVarInt();
                    int z = buffer.readVarInt();
                    float volume = buffer.readFloat();
                    int tint = buffer.readInt();
                    int layerCount = buffer.readVarInt();
                    List<Layer> layers = new ArrayList<>(layerCount);
                    for (int layer = 0; layer < layerCount; layer++) {
                        layers.add(new Layer(buffer.readFloat(), buffer.readInt()));
                    }
                cells.add(new Cell(x, y, z, volume, tint, List.copyOf(layers),
                        buffer.readBoolean(), buffer.readBoolean()));
                }
                return new LiquidFieldPayload(List.copyOf(cells));
            });

    @Override
    public @NotNull Type<LiquidFieldPayload> type() {
        return TYPE;
    }

    public record Cell(int x, int y, int z, float volume, int tint, List<Layer> layers,
                       boolean water, boolean hot) {
        public Cell(int x, int y, int z, float volume, int tint, List<Layer> layers) {
            this(x, y, z, volume, tint, layers, false, false);
        }

        public Cell(int x, int y, int z, float volume, int tint, List<Layer> layers, boolean water) {
            this(x, y, z, volume, tint, layers, water, false);
        }
    }

    public record Layer(float height, int tint) {
    }
}

package com.agsl.elesora.materialize.liquid.presentation;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record LiquidViewPayload(LiquidView view) implements CustomPacketPayload {
    public static final Type<LiquidViewPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "liquid_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LiquidViewPayload> CODEC =
            StreamCodec.of((buffer, payload) -> write(buffer, payload.view()),
                    buffer -> new LiquidViewPayload(read(buffer)));

    public LiquidViewPayload {
        view = view == null ? LiquidView.empty() : view;
    }

    public static void write(FriendlyByteBuf buffer, LiquidView view) {
        buffer.writeVarInt(view.cells().size());
        for (LiquidView.Cell cell : view.cells()) {
            buffer.writeLong(cell.packedPos());
            buffer.writeDouble(cell.volume());
            buffer.writeDouble(cell.fraction());
            buffer.writeVarInt(cell.vanillaLevel());
            buffer.writeBoolean(cell.source());
            buffer.writeBoolean(cell.aqueous());
            buffer.writeBoolean(cell.hot());
            buffer.writeDouble(cell.waterLikeFraction());
            buffer.writeDouble(cell.temperature());
            buffer.writeVarInt(cell.phaseCount());
            buffer.writeInt(cell.tint());
            buffer.writeVarInt(cell.layers().size());
            for (LiquidView.Layer layer : cell.layers()) {
                buffer.writeDouble(layer.volume());
                buffer.writeInt(layer.tint());
            }
        }
    }

    public static LiquidView read(FriendlyByteBuf buffer) {
        int count = Math.max(0, buffer.readVarInt());
        List<LiquidView.Cell> cells = new ArrayList<>(Math.min(count, 65536));
        for (int index = 0; index < count; index++) {
            long packedPos = buffer.readLong();
            double volume = buffer.readDouble();
            double fraction = buffer.readDouble();
            int vanillaLevel = buffer.readVarInt();
            boolean source = buffer.readBoolean();
            boolean aqueous = buffer.readBoolean();
            boolean hot = buffer.readBoolean();
            double waterLikeFraction = buffer.readDouble();
            double temperature = buffer.readDouble();
            int phaseCount = buffer.readVarInt();
            int tint = buffer.readInt();
            int layerCount = Math.max(0, buffer.readVarInt());
            List<LiquidView.Layer> layers = new ArrayList<>(Math.min(layerCount, 1024));
            for (int layer = 0; layer < layerCount; layer++) {
                layers.add(new LiquidView.Layer(buffer.readDouble(), buffer.readInt()));
            }
            cells.add(new LiquidView.Cell(packedPos, volume, fraction, vanillaLevel, source,
                    aqueous, hot, waterLikeFraction, temperature, phaseCount, tint, layers));
        }
        return new LiquidView(cells);
    }

    public LiquidFieldPayload fieldPayload() {
        List<LiquidFieldPayload.Cell> cells = new ArrayList<>(view.cells().size());
        for (LiquidView.Cell cell : view.cells()) {
            BlockPos pos = BlockPos.of(cell.packedPos());
            double rawVolume = Double.isFinite(cell.volume()) ? Math.max(0.0, cell.volume()) : 0.0;
            double scale = rawVolume > 1.0 ? 1.0 / rawVolume : 1.0;
            float volume = (float) Math.min(1.0, rawVolume);
            List<LiquidFieldPayload.Layer> layers = new ArrayList<>();
            for (LiquidView.Layer layer : cell.layers()) {
                float height = (float) (layer.volume() * scale);
                if (height > 0.0F) {
                    layers.add(new LiquidFieldPayload.Layer(height, layer.tint()));
                }
            }
            if (layers.isEmpty() && volume > 0.0F) {
                layers.add(new LiquidFieldPayload.Layer(volume, cell.tint()));
            }
            cells.add(new LiquidFieldPayload.Cell(pos.getX(), pos.getY(), pos.getZ(),
                    volume, cell.tint(), List.copyOf(layers), cell.aqueous(), cell.hot()));
        }
        return new LiquidFieldPayload(List.copyOf(cells));
    }

    @Override
    public @NotNull Type<LiquidViewPayload> type() {
        return TYPE;
    }
}

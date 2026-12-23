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
        }
    }

    public static LiquidView read(FriendlyByteBuf buffer) {
        int count = Math.max(0, buffer.readVarInt());
        List<LiquidView.Cell> cells = new ArrayList<>(Math.min(count, 65536));
        for (int index = 0; index < count; index++) {
            cells.add(new LiquidView.Cell(
                    buffer.readLong(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readVarInt(),
                    buffer.readBoolean(),
                    buffer.readBoolean(),
                    buffer.readBoolean(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readVarInt(),
                    buffer.readInt()));
        }
        return new LiquidView(cells);
    }

    public LiquidFieldPayload fieldPayload() {
        List<LiquidFieldPayload.Cell> cells = new ArrayList<>(view.cells().size());
        for (LiquidView.Cell cell : view.cells()) {
            BlockPos pos = BlockPos.of(cell.packedPos());
            float volume = (float) Math.max(0.0, Math.min(1.0, cell.volume()));
            int tint = cell.tint();
            List<LiquidFieldPayload.Layer> layers = volume > 0.0F
                    ? List.of(new LiquidFieldPayload.Layer(volume, tint)) : List.of();
            cells.add(new LiquidFieldPayload.Cell(pos.getX(), pos.getY(), pos.getZ(),
                    volume, tint, layers, cell.aqueous()));
        }
        return new LiquidFieldPayload(List.copyOf(cells));
    }

    @Override
    public @NotNull Type<LiquidViewPayload> type() {
        return TYPE;
    }
}

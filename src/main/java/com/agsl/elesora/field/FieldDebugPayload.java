package com.agsl.elesora.field;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record FieldDebugPayload(List<Cell> cells, int scale, EnclosureView enclosure, List<Label> labels,
                                List<Box> boxes) implements CustomPacketPayload {
    public FieldDebugPayload(List<Cell> cells, int scale, EnclosureView enclosure) {
        this(cells, scale, enclosure, List.of(), List.of());
    }

    public FieldDebugPayload(List<Cell> cells, int scale, EnclosureView enclosure, List<Label> labels) {
        this(cells, scale, enclosure, labels, List.of());
    }

    public record Cell(BlockPos pos, float temperature, float gas, int color) {
        public Cell(BlockPos pos, float temperature, float gas) {
            this(pos, temperature, gas, 0);
        }
    }

    public record Label(BlockPos pos, String text, int color) {
    }

    public record Box(BlockPos min, BlockPos max, int color) {
    }

    public record EnclosureView(boolean sealed, int volume, float temperature, float pressure,
                                BlockPos min, BlockPos max, List<BlockPos> walls, List<BlockPos> containers) {
        public static final EnclosureView EMPTY = new EnclosureView(false, 0, 0.0F, 0.0F,
                BlockPos.ZERO, BlockPos.ZERO, List.of(), List.of());
    }

    public static final Type<FieldDebugPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "field_debug"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FieldDebugPayload> CODEC = new StreamCodec<>() {
        @Override
        public FieldDebugPayload decode(RegistryFriendlyByteBuf buf) {
            int scale = buf.readVarInt();
            int size = buf.readVarInt();
            List<Cell> cells = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                cells.add(new Cell(buf.readBlockPos(), buf.readFloat(), buf.readFloat(), buf.readInt()));
            }
            boolean sealed = buf.readBoolean();
            int volume = buf.readVarInt();
            float temperature = buf.readFloat();
            float pressure = buf.readFloat();
            BlockPos min = buf.readBlockPos();
            BlockPos max = buf.readBlockPos();
            List<BlockPos> walls = readPositions(buf);
            List<BlockPos> containers = readPositions(buf);
            List<Label> labels = new ArrayList<>();
            int labelCount = buf.readVarInt();
            for (int i = 0; i < labelCount; i++) {
                labels.add(new Label(buf.readBlockPos(), buf.readUtf(), buf.readInt()));
            }
            List<Box> boxes = new ArrayList<>();
            int boxCount = buf.readVarInt();
            for (int i = 0; i < boxCount; i++) {
                boxes.add(new Box(buf.readBlockPos(), buf.readBlockPos(), buf.readInt()));
            }
            return new FieldDebugPayload(List.copyOf(cells), scale,
                    new EnclosureView(sealed, volume, temperature, pressure, min, max, walls, containers),
                    List.copyOf(labels), List.copyOf(boxes));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, FieldDebugPayload payload) {
            buf.writeVarInt(payload.scale());
            buf.writeVarInt(payload.cells().size());
            for (Cell cell : payload.cells()) {
                buf.writeBlockPos(cell.pos());
                buf.writeFloat(cell.temperature());
                buf.writeFloat(cell.gas());
                buf.writeInt(cell.color());
            }
            EnclosureView view = payload.enclosure() == null ? EnclosureView.EMPTY : payload.enclosure();
            buf.writeBoolean(view.sealed());
            buf.writeVarInt(view.volume());
            buf.writeFloat(view.temperature());
            buf.writeFloat(view.pressure());
            buf.writeBlockPos(view.min());
            buf.writeBlockPos(view.max());
            writePositions(buf, view.walls());
            writePositions(buf, view.containers());
            buf.writeVarInt(payload.labels().size());
            for (Label label : payload.labels()) {
                buf.writeBlockPos(label.pos());
                buf.writeUtf(label.text());
                buf.writeInt(label.color());
            }
            buf.writeVarInt(payload.boxes().size());
            for (Box box : payload.boxes()) {
                buf.writeBlockPos(box.min());
                buf.writeBlockPos(box.max());
                buf.writeInt(box.color());
            }
        }
    };

    private static List<BlockPos> readPositions(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<BlockPos> positions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            positions.add(buf.readBlockPos());
        }
        return List.copyOf(positions);
    }

    private static void writePositions(RegistryFriendlyByteBuf buf, List<BlockPos> positions) {
        buf.writeVarInt(positions.size());
        for (BlockPos pos : positions) {
            buf.writeBlockPos(pos);
        }
    }

    @Override
    public Type<FieldDebugPayload> type() {
        return TYPE;
    }
}

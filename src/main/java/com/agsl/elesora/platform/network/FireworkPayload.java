package com.agsl.elesora.platform.network;

import com.agsl.elesora.binding.firework.FireworkSnapshot;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record FireworkPayload(Map<ResourceLocation, FireworkSnapshot> snapshots)
        implements CustomPacketPayload {
    public static final Type<FireworkPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "firework_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FireworkPayload> CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull FireworkPayload decode(RegistryFriendlyByteBuf buf) {
                    int size = buf.readVarInt();
                    Map<ResourceLocation, FireworkSnapshot> snapshots = new LinkedHashMap<>();
                    for (int i = 0; i < size; i++) {
                        ResourceLocation id = buf.readResourceLocation();
                        String shape = buf.readUtf(96);
                        double symmetry = buf.readDouble();
                        double energy = buf.readDouble();
                        double cohesion = buf.readDouble();
                        int colors = buf.readVarInt();
                        long seed = buf.readLong();
                        int rays = buf.readVarInt();
                        int layers = buf.readVarInt();
                        int flight = buf.readVarInt();
                        boolean trail = buf.readBoolean();
                        boolean twinkle = buf.readBoolean();
                        int tints = buf.readVarInt();
                        List<Integer> tint = new ArrayList<>(tints);
                        for (int tintIndex = 0; tintIndex < tints; tintIndex++) {
                            tint.add(buf.readVarInt());
                        }
                        snapshots.put(id, new FireworkSnapshot(id, shape,
                                new FireworkSnapshot.Params(symmetry, energy, cohesion, colors),
                                seed, rays, layers, colors, flight, trail, twinkle,
                                List.copyOf(tint)));
                    }
                    return new FireworkPayload(Map.copyOf(snapshots));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, FireworkPayload payload) {
                    buf.writeVarInt(payload.snapshots().size());
                    for (Map.Entry<ResourceLocation, FireworkSnapshot> entry
                            : payload.snapshots().entrySet()) {
                        FireworkSnapshot snapshot = entry.getValue();
                        buf.writeResourceLocation(entry.getKey());
                        buf.writeUtf(snapshot.shape(), 96);
                        buf.writeDouble(snapshot.params().symmetry());
                        buf.writeDouble(snapshot.params().energy());
                        buf.writeDouble(snapshot.params().cohesion());
                        buf.writeVarInt(snapshot.params().colors());
                        buf.writeLong(snapshot.seed());
                        buf.writeVarInt(snapshot.rays());
                        buf.writeVarInt(snapshot.layers());
                        buf.writeVarInt(snapshot.flight());
                        buf.writeBoolean(snapshot.trail());
                        buf.writeBoolean(snapshot.twinkle());
                        buf.writeVarInt(snapshot.tint().size());
                        for (Integer color : snapshot.tint()) {
                            buf.writeVarInt(color);
                        }
                    }
                }
            };

    public FireworkPayload {
        snapshots = Map.copyOf(snapshots);
    }

    @Override
    public @NotNull Type<FireworkPayload> type() {
        return TYPE;
    }
}

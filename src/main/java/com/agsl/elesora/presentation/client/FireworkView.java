package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.platform.network.FireworkPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class FireworkView {
    private static volatile Map<ResourceLocation, FireworkSnapshot> snapshots = Map.of();

    private FireworkView() {
    }

    public static void accept(FireworkPayload payload) {
        snapshots = payload.snapshots();
    }

    public static FireworkSnapshot of(ResourceLocation id) {
        return snapshots.get(id);
    }

    public static Map<ResourceLocation, FireworkSnapshot> all() {
        return snapshots;
    }

    public static void clear() {
        snapshots = Map.of();
    }
}

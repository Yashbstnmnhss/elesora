package com.agsl.elesora.materialize.transaction;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

public final class InventoryTransactionService {
    private static final Map<MinecraftServer, InventoryTransactionCoordinator> SERVERS = new WeakHashMap<>();

    private InventoryTransactionService() {
    }

    public static synchronized void start(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        Path file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("elesora_inventory.wal");
        if (SERVERS.containsKey(server)) {
            throw new IllegalStateException("Inventory transaction service was already initialized");
        }
        InventoryTransactionCoordinator coordinator = new InventoryTransactionCoordinator(file);
        if (!coordinator.available() || coordinator.hasPending()) {
            throw new IllegalStateException("Inventory transaction recovery requires offline review: " + file);
        }
        SERVERS.put(server, coordinator);
    }

    public static synchronized void stop(ServerStoppedEvent event) {
        SERVERS.remove(event.getServer());
    }

    public static synchronized Optional<InventoryTransactionCoordinator> get(MinecraftServer server) {
        return Optional.ofNullable(SERVERS.get(server));
    }
}

package com.agsl.elesora.field;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import com.agsl.elesora.Config;

public final class FieldDebugSessions {
    private static final int INTERVAL = 10;

    private record Session(int radius, int cellSize, long next) {
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private FieldDebugSessions() {
    }

    public static boolean toggle(ServerPlayer player, int radius) {
        UUID id = player.getUUID();
        if (SESSIONS.remove(id) != null) {
            PacketDistributor.sendToPlayer(player,
                    new FieldDebugPayload(List.of(), 1, FieldDebugPayload.EnclosureView.EMPTY));
            return false;
        }
        enable(player, radius);
        return true;
    }

    public static void enable(ServerPlayer player, int radius) {
        UUID id = player.getUUID();
        if (SESSIONS.containsKey(id)) {
            return;
        }
        int cellSize = Config.FIELD_CELL_SIZE.get();
        send(player, radius, cellSize);
        long now = player.serverLevel().getGameTime();
        SESSIONS.put(id, new Session(radius, cellSize, now + INTERVAL));
    }

    public static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<>(SESSIONS.keySet())) {
            Session session = SESSIONS.get(id);
            if (session == null) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || player.isRemoved()) {
                SESSIONS.remove(id);
                continue;
            }
            long now = player.serverLevel().getGameTime();
            if (now >= session.next()) {
                send(player, session.radius(), session.cellSize());
                SESSIONS.put(id, new Session(session.radius(), session.cellSize(), now + INTERVAL));
            }
        }
    }

    public static void clear() {
        SESSIONS.clear();
    }

    private static void send(ServerPlayer player, int radius, int cellSize) {
        FieldDebugPayload payload = FieldCells.sample(player.serverLevel(), player.blockPosition(),
                radius, cellSize);
        PacketDistributor.sendToPlayer(player, payload);
    }
}

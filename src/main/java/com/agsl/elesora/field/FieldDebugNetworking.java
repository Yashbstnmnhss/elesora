package com.agsl.elesora.field;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import com.agsl.elesora.client.FieldDebugRenderer;

public final class FieldDebugNetworking {
    private FieldDebugNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(FieldDebugPayload.TYPE, FieldDebugPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> FieldDebugRenderer.accept(payload)));
    }
}

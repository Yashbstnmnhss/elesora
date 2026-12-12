package com.agsl.elesora.field;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import com.agsl.elesora.client.BindingTooltip;
import com.agsl.elesora.client.FieldDebugRenderer;
import com.agsl.elesora.client.GasFog;
import com.agsl.elesora.client.GasVolumeState;

public final class FieldDebugNetworking {
    private FieldDebugNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(FieldDebugPayload.TYPE, FieldDebugPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> FieldDebugRenderer.accept(payload)));
        registrar.playToClient(com.agsl.elesora.materialize.gas.GasHazePayload.TYPE,
                com.agsl.elesora.materialize.gas.GasHazePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> GasFog.accept(payload)));
        registrar.playToClient(com.agsl.elesora.materialize.gas.GasRenderPayload.TYPE,
                com.agsl.elesora.materialize.gas.GasRenderPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> GasVolumeState.accept(payload)));
        registrar.playToClient(BindingSnapshotPayload.TYPE, BindingSnapshotPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> BindingTooltip.accept(payload)));
    }
}

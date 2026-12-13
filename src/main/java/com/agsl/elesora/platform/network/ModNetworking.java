package com.agsl.elesora.platform.network;

import com.agsl.elesora.materialize.gas.presentation.GasHazePayload;
import com.agsl.elesora.materialize.gas.presentation.GasRenderPayload;
import com.agsl.elesora.presentation.client.BindingTooltip;
import com.agsl.elesora.presentation.client.GasFog;
import com.agsl.elesora.presentation.client.GasVolumeState;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {
    private ModNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(GasHazePayload.TYPE, GasHazePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> GasFog.accept(payload)));
        registrar.playToClient(GasRenderPayload.TYPE, GasRenderPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> GasVolumeState.accept(payload)));
        registrar.playToClient(BindingSnapshotPayload.TYPE, BindingSnapshotPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> BindingTooltip.accept(payload)));

        registrar.playToClient(
                com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload.TYPE,
                com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.agsl.elesora.presentation.client.LiquidFieldState
                                .accept(payload)));


    }
}

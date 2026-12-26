package com.agsl.elesora.platform.network;

import com.agsl.elesora.materialize.gas.presentation.GasHazePayload;
import com.agsl.elesora.materialize.gas.presentation.GasRenderPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {
    private ModNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("8");
        registrar.playToClient(GasHazePayload.TYPE, GasHazePayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptHaze(payload)));
        registrar.playToClient(GasRenderPayload.TYPE, GasRenderPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptGasVolume(payload)));
        registrar.playToClient(BindingSnapshotPayload.TYPE, BindingSnapshotPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptBindings(payload)));
        registrar.playToClient(ElementTablePayload.TYPE, ElementTablePayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptElementTable(payload)));
        registrar.playToClient(LiquidFieldPayload.TYPE, LiquidFieldPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptLiquidField(payload)));
        registrar.playToClient(LiquidViewPayload.TYPE, LiquidViewPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptLiquidView(payload)));
        registrar.playToClient(FireworkPayload.TYPE, FireworkPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientPayloadBridge.acceptFireworks(payload)));
    }
}

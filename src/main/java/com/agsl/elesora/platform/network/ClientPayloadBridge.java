package com.agsl.elesora.platform.network;

import com.agsl.elesora.materialize.gas.presentation.GasHazePayload;
import com.agsl.elesora.materialize.gas.presentation.GasRenderPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewPayload;

import java.util.function.Consumer;

public final class ClientPayloadBridge {
    private static volatile Consumer<GasHazePayload> haze = payload -> {
    };
    private static volatile Consumer<GasRenderPayload> gasVolume = payload -> {
    };
    private static volatile Consumer<BindingSnapshotPayload> bindings = payload -> {
    };
    private static volatile Consumer<ElementTablePayload> elementTable = payload -> {
    };
    private static volatile Consumer<LiquidFieldPayload> liquid = payload -> {
    };
    private static volatile Consumer<LiquidViewPayload> liquidView = payload -> {
    };
    private static volatile Consumer<FireworkPayload> fireworks = payload -> {
    };

    private ClientPayloadBridge() {
    }

    public static void bind(Consumer<GasHazePayload> hazeHandler,
                            Consumer<GasRenderPayload> gasVolumeHandler,
                            Consumer<BindingSnapshotPayload> bindingHandler,
                            Consumer<ElementTablePayload> elementTableHandler,
                            Consumer<LiquidFieldPayload> liquidHandler,
                            Consumer<LiquidViewPayload> liquidViewHandler,
                            Consumer<FireworkPayload> fireworkHandler) {
        haze = orNoop(hazeHandler);
        gasVolume = orNoop(gasVolumeHandler);
        bindings = orNoop(bindingHandler);
        elementTable = orNoop(elementTableHandler);
        liquid = orNoop(liquidHandler);
        liquidView = orNoop(liquidViewHandler);
        fireworks = orNoop(fireworkHandler);
    }

    public static void acceptHaze(GasHazePayload payload) {
        haze.accept(payload);
    }

    public static void acceptGasVolume(GasRenderPayload payload) {
        gasVolume.accept(payload);
    }

    public static void acceptBindings(BindingSnapshotPayload payload) {
        bindings.accept(payload);
    }

    public static void acceptElementTable(ElementTablePayload payload) {
        elementTable.accept(payload);
    }

    public static void acceptLiquidField(LiquidFieldPayload payload) {
        liquid.accept(payload);
    }

    public static void acceptLiquidView(LiquidViewPayload payload) {
        liquidView.accept(payload);
    }

    public static void acceptFireworks(FireworkPayload payload) {
        fireworks.accept(payload);
    }

    private static <T> Consumer<T> orNoop(Consumer<T> handler) {
        return handler == null ? payload -> {
        } : handler;
    }
}

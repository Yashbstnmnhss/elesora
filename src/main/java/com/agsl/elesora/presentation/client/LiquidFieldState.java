package com.agsl.elesora.presentation.client;

import java.util.List;

import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;

public final class LiquidFieldState {
    private static volatile List<LiquidFieldPayload.Cell> cells = List.of();

    private LiquidFieldState() {
    }

    public static void accept(LiquidFieldPayload payload) {
        cells = payload.cells();
    }

    public static List<LiquidFieldPayload.Cell> cells() {
        return cells;
    }
}

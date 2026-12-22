package com.agsl.elesora.presentation.client;

import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.presentation.SubstanceTint;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class LiquidLayerTooltip {
    private LiquidLayerTooltip() {
    }

    public static LiquidLayerChips of(ElementTable table, ContentCell cell) {
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        if (layers.isEmpty() || cell.volume() <= 0.0) {
            return new LiquidLayerChips(List.of());
        }
        List<LiquidLayerChips.Chip> chips = new ArrayList<>(layers.size());
        for (LiquidLayers.Layer layer : layers) {
            int tint = SubstanceTint.of(table, ContentCell.mixture(layer.amounts()));
            chips.add(new LiquidLayerChips.Chip(tint, layer.volume() / cell.volume(),
                    label(layer)));
        }
        return new LiquidLayerChips(chips);
    }

    public static LiquidLayerChips of(LiquidFieldPayload.Cell cell) {
        if (cell == null || cell.layers().isEmpty()) {
            return new LiquidLayerChips(List.of());
        }
        double total = 0.0;
        for (LiquidFieldPayload.Layer layer : cell.layers()) {
            total += Math.max(0.0, layer.height());
        }
        if (total <= 0.0) {
            return new LiquidLayerChips(List.of());
        }
        List<LiquidLayerChips.Chip> chips = new ArrayList<>(cell.layers().size());
        for (LiquidFieldPayload.Layer layer : cell.layers()) {
            chips.add(new LiquidLayerChips.Chip(layer.tint(),
                    Math.max(0.0, layer.height()) / total, ""));
        }
        return new LiquidLayerChips(chips);
    }

    public static boolean layered(LiquidFieldPayload.Cell cell) {
        return cell != null && cell.layers().size() >= 2;
    }

    private static String label(LiquidLayers.Layer layer) {
        if (layer.species().size() == 1) {
            return layer.species().getFirst().formula();
        }
        return Component.translatable("elesora.tooltip.liquid.layer_species",
                layer.species().size()).getString();
    }
}

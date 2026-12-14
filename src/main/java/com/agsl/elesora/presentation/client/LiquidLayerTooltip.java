package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.presentation.SubstanceTint;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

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
            int tint = SubstanceTint.of(table, mixture(layer.amounts()));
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
        return layer.species().size() + " species";
    }

    private static List<ElementCount> mixture(Map<CompositionData, Double> amounts) {
        Map<Integer, Double> totals = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            for (ElementCount count : entry.getKey().counts()) {
                totals.merge(count.elementIndex(), count.count() * entry.getValue(),
                        Double::sum);
            }
        }
        List<ElementCount> merged = new ArrayList<>(totals.size());
        for (Map.Entry<Integer, Double> entry : totals.entrySet()) {
            int atoms = (int) Math.round(entry.getValue());
            if (atoms > 0) {
                merged.add(new ElementCount(entry.getKey(), atoms));
            }
        }
        return merged;
    }
}

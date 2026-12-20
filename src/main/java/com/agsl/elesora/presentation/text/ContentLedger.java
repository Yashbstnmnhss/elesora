package com.agsl.elesora.presentation.text;

import com.agsl.elesora.materialize.liquid.ContentCell;

import java.util.List;
import java.util.Locale;

public final class ContentLedger {
    private ContentLedger() {
    }

    public static List<Entry> entries(ContentCell cell, int limit) {
        if (cell == null || cell.empty() || limit <= 0) {
            return List.of();
        }
        return cell.moles().entrySet().stream().limit(limit)
                .map(entry -> new Entry(entry.getKey().formula(), entry.getValue()))
                .toList();
    }

    public static String amount(double value) {
        return Double.isFinite(value) && value > 0.0
                ? String.format(Locale.ROOT, "%.3g", value) : "?";
    }

    public record Entry(String formula, double amount) {
    }
}

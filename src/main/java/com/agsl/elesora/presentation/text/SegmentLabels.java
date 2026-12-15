package com.agsl.elesora.presentation.text;

import java.util.function.ToIntFunction;

public final class SegmentLabels {
    private SegmentLabels() {
    }

    public static String percent(double fraction) {
        return Math.round(Math.max(0.0, Math.min(1.0, fraction)) * 100.0) + "%";
    }

    public static String inBar(String symbol, String percent, int room, ToIntFunction<String> width) {
        String safeSymbol = symbol == null ? "" : symbol;
        String safePercent = percent == null ? "" : percent;
        String full = safeSymbol.isEmpty() ? safePercent : safeSymbol + " " + safePercent;
        int available = room - 3;
        if (width.applyAsInt(full) <= available) {
            return full;
        }
        if (width.applyAsInt(safePercent) <= available) {
            return safePercent;
        }
        if (width.applyAsInt(safeSymbol) <= available) {
            return safeSymbol;
        }
        return "";
    }

    public static String below(String symbol, String percent, int room, ToIntFunction<String> width) {
        String safeSymbol = symbol == null ? "" : symbol;
        String safePercent = percent == null ? "" : percent;
        String full = safeSymbol.isEmpty() ? safePercent : safeSymbol + " " + safePercent;
        if (safeSymbol.length() <= 3 && width.applyAsInt(full) <= room - 3) {
            return "";
        }
        if (width.applyAsInt(full) <= room - 2) {
            return full;
        }
        if (width.applyAsInt(safeSymbol) <= room - 2) {
            return safeSymbol;
        }
        return "";
    }
}

package com.agsl.elesora.presentation.text;

import java.util.List;
import java.util.function.ToIntFunction;

public final class SegmentLabels {
    private static final int NARROW = 44;

    private SegmentLabels() {
    }

    public static String percent(double fraction) {
        return Math.round(Math.max(0.0, Math.min(1.0, fraction)) * 100.0) + "%";
    }

    public static String legend(String symbol, String percent) {
        String safeSymbol = symbol == null ? "" : symbol;
        String safePercent = percent == null ? "" : percent;
        if (safeSymbol.isEmpty()) {
            return safePercent;
        }
        return safePercent.isEmpty() ? safeSymbol : safeSymbol + " " + safePercent;
    }

    public static boolean needsLegend(List<SegmentBar.Segment> segments, int width) {
        for (SegmentBar.Segment segment : segments) {
            if ("?".equals(segment.label())) {
                continue;
            }
            if (segment.label().length() > 3) {
                return true;
            }
            if (segment.known() && segment.fraction() * width < NARROW) {
                return true;
            }
        }
        return false;
    }

    public static int contrastText(int rgb) {
        int red = rgb >> 16 & 0xFF;
        int green = rgb >> 8 & 0xFF;
        int blue = rgb & 0xFF;
        return red * 299 + green * 587 + blue * 114 > 140000 ? 0xFF101010 : 0xFFFFFFFF;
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
}

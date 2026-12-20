package com.agsl.elesora.presentation.text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

public final class SegmentLegend {
    private static final int SWATCH = 4;
    private static final int GAP = 3;
    private static final int ITEM_GAP = 6;
    private static final int MAX_ROWS = 2;

    private SegmentLegend() {
    }

    public record Item(int x, int row, int color, boolean known, String text, boolean marker) {
    }

    public record Layout(List<Item> items, int rows, int hidden) {
        public Layout {
            items = List.copyOf(items);
        }
    }

    public static Layout arrange(List<SegmentBar.Segment> segments, boolean showPercent, int width,
                                 ToIntFunction<String> measure) {
        if (segments.isEmpty() || width <= 0) {
            return new Layout(List.of(), 0, segments.size());
        }
        var items = new ArrayList<Item>();
        int row = 0;
        int x = 0;
        int index = 0;
        for (; index < segments.size(); index++) {
            var segment = segments.get(index);
            String symbol = PartNames.label(segment.label());
            String percent = showPercent && segment.known() ? SegmentLabels.percent(segment.fraction()) : "";
            String label = fit(SegmentLabels.legend(symbol, percent), Math.max(0, width - SWATCH - GAP), measure);
            int itemWidth = SWATCH + (label.isEmpty() ? 0 : GAP + measure.applyAsInt(label));
            if (itemWidth > width) {
                break;
            }
            if (x > 0 && x + itemWidth > width) {
                row++;
                x = 0;
            }
            if (row >= MAX_ROWS) {
                break;
            }
            items.add(new Item(x, row, segment.color(), segment.known(), label, true));
            x += itemWidth + ITEM_GAP;
        }
        int hidden = segments.size() - index;
        if (hidden > 0) {
            int lastRow = items.isEmpty() ? 0 : items.getLast().row();
            while (true) {
                String more = fit("+" + hidden, width, measure);
                int start = items.isEmpty() || items.getLast().row() != lastRow ? 0
                        : end(items.getLast(), measure) + ITEM_GAP;
                if (start + measure.applyAsInt(more) <= width) {
                    if (!more.isEmpty()) {
                        items.add(new Item(start, lastRow, 0, false, more, false));
                    }
                    break;
                }
                items.removeLast();
                hidden++;
            }
        }
        int rows = items.isEmpty() ? 0 : items.getLast().row() + 1;
        return new Layout(items, rows, hidden);
    }

    private static int end(Item item, ToIntFunction<String> measure) {
        return item.x() + (item.marker() ? SWATCH : 0)
                + (item.marker() && !item.text().isEmpty() ? GAP : 0) + measure.applyAsInt(item.text());
    }

    private static String fit(String text, int width, ToIntFunction<String> measure) {
        if (measure.applyAsInt(text) <= width) {
            return text;
        }
        String ellipsis = "…";
        if (measure.applyAsInt(ellipsis) > width) {
            return "";
        }
        int end = text.length();
        while (end > 0) {
            end = text.offsetByCodePoints(end, -1);
            String candidate = text.substring(0, end) + ellipsis;
            if (measure.applyAsInt(candidate) <= width) {
                return candidate;
            }
        }
        return ellipsis;
    }
}

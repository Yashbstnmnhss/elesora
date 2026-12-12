package com.agsl.elesora.substance.element;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PeriodicLayout {
    private static final int WIDTH = 18;

    private PeriodicLayout() {
    }

    public static List<PeriodicCell> layout(ElementTable table) {
        List<PeriodicCell> cells = new ArrayList<>();
        double min = table.elements().stream().mapToDouble(Element::affinity).min().orElse(0.0);
        double max = table.elements().stream().mapToDouble(Element::affinity).max().orElse(1.0);
        double span = Math.max(0.0001, max - min);
        int fRow = table.periods() + 2;

        for (int period = 1; period <= table.periods(); period++) {
            List<Element> row = table.period(period);
            List<Element> ordered = new ArrayList<>(row);
            ordered.sort(Comparator.comparingDouble(Element::affinity).thenComparingInt(Element::index));

            boolean[] used = new boolean[WIDTH];
            Map<Integer, Integer> columnOfIndex = new HashMap<>();
            for (Element element : ordered) {
                int target = (int) Math.round((element.affinity() - min) / span * (WIDTH - 1));
                target = Math.max(0, Math.min(WIDTH - 1, target));
                int chosen = nearestFree(used, target);
                used[chosen] = true;
                columnOfIndex.put(element.index(), chosen);
            }

            for (int column = 0; column < WIDTH; column++) {
                int index = -1;
                for (Map.Entry<Integer, Integer> entry : columnOfIndex.entrySet()) {
                    if (entry.getValue() == column) {
                        index = entry.getKey();
                        break;
                    }
                }
                cells.add(new PeriodicCell(index, column, period - 1, false, index < 0));
            }

            if (row.size() > WIDTH) {
                List<Element> extras = ordered.subList(WIDTH, ordered.size());
                int rows = (extras.size() + WIDTH - 1) / WIDTH;
                for (int r = 0; r < rows; r++) {
                    for (int column = 0; column < WIDTH; column++) {
                        int position = r * WIDTH + column;
                        int index = position < extras.size() ? extras.get(position).index() : -1;
                        cells.add(new PeriodicCell(index, column, fRow + r, true, index < 0));
                    }
                }
                fRow += rows;
            }
        }
        return List.copyOf(cells);
    }

    public static boolean hasInnerTransition(ElementTable table) {
        for (int period = 1; period <= table.periods(); period++) {
            if (table.period(period).size() > WIDTH) {
                return true;
            }
        }
        return false;
    }

    private static int nearestFree(boolean[] used, int target) {
        for (int distance = 0; distance < WIDTH; distance++) {
            int left = target - distance;
            if (left >= 0 && !used[left]) {
                return left;
            }
            int right = target + distance;
            if (right < WIDTH && !used[right]) {
                return right;
            }
        }
        return 0;
    }
}

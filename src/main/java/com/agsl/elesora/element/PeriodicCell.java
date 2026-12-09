package com.agsl.elesora.element;

public record PeriodicCell(int elementIndex, int column, int row, boolean detached, boolean placeholder) {
    public PeriodicCell(int elementIndex, int column, int row, boolean detached) {
        this(elementIndex, column, row, detached, false);
    }
}

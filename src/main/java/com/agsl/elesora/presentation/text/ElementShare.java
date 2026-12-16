package com.agsl.elesora.presentation.text;

public record ElementShare(String symbol, int count, int color, double fraction, boolean known) {
    public int percent() {
        return (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * 100.0);
    }

    public String display() {
        return known ? symbol : "?";
    }
}

package com.agsl.elesora.discovery;

public record MotifLabel(String id, String kind) {
    public String display() {
        int colon = id.lastIndexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }
}

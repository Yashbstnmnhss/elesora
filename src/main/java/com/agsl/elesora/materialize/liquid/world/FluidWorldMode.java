package com.agsl.elesora.materialize.liquid.world;

import net.minecraft.util.StringRepresentable;

public enum FluidWorldMode implements StringRepresentable {
    FINITE("finite");

    private final String name;

    FluidWorldMode(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}

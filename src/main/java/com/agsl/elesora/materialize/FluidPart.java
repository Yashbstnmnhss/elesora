package com.agsl.elesora.materialize;

import net.minecraft.world.level.saveddata.SavedData;

public abstract class FluidPart extends SavedData {
    private FluidCheckpoint owner;

    final void attach(FluidCheckpoint checkpoint) {
        owner = checkpoint;
        super.setDirty(false);
    }

    @Override
    public final void setDirty(boolean dirty) {
        if (owner == null) {
            super.setDirty(dirty);
        } else if (dirty) {
            owner.setDirty();
        }
    }
}

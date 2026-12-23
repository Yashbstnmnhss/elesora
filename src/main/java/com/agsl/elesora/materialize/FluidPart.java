package com.agsl.elesora.materialize;

import net.minecraft.world.level.saveddata.SavedData;

public abstract class FluidPart extends SavedData {
    private SavedData owner;

    final void attach(FluidCheckpoint checkpoint) {
        attach((SavedData) checkpoint);
    }

    public final void attach(SavedData parent) {
        owner = parent;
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

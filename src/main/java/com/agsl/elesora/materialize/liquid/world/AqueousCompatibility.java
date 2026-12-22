package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;

public final class AqueousCompatibility {
    private AqueousCompatibility() {
    }

    public static boolean projectedWaterlogged(boolean waterloggable, AqueousView view) {
        return waterloggable && view != null && view.waterloggedProjection();
    }

    public static boolean irrigates(AqueousView view) {
        return view != null && view.canIrrigate();
    }

    public static boolean supportsEntity(AqueousView view) {
        return view != null && view.canDrown();
    }

    public static boolean supportsBoat(AqueousView view) {
        return view != null && view.supportsBoating();
    }

    public static boolean hardensConcrete(AqueousView view) {
        return view != null && view.hardensConcrete();
    }

    public static boolean extinguishesFire(AqueousView view) {
        return view != null && view.extinguishesFire();
    }

    public static boolean spongeAbsorbable(AqueousView view) {
        return view != null && view.spongeAbsorbable();
    }
}

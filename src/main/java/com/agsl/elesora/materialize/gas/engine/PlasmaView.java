package com.agsl.elesora.materialize.gas.engine;

public record PlasmaView(boolean anchored, double mobileIonizedMoles, double mobileIonizationEnergy) {
    public boolean present() {
        return anchored || mobileIonizedMoles > 0.0;
    }

    public static PlasmaView of(boolean anchored, GasGrid.Node node) {
        double moles = 0.0;
        double energy = 0.0;
        if (node != null) {
            for (GasParcel parcel : node.parts().values()) {
                moles += parcel.ionizedMoles();
                energy += parcel.ionizationEnergy();
            }
        }
        return new PlasmaView(anchored, moles, energy);
    }
}

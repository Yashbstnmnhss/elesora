package com.agsl.elesora.discovery;

import java.util.ArrayList;
import java.util.List;

public final class ManualView {
    public static final String UNKNOWN = "?";

    private ManualView() {
    }

    public static String describe(DiscoveryLedger ledger, CompoundIdentity identity) {
        Identification identification = ledger.identificationOf(identity).orElse(null);
        if (identification == null || identification.isEmpty()) {
            return UNKNOWN;
        }
        StringBuilder result = new StringBuilder();
        for (MotifLabel label : identification.labels()) {
            if (result.length() > 0) {
                result.append(", ");
            }
            result.append(label.display());
        }
        return result.toString();
    }

    public static List<String> lines(DiscoveryLedger ledger) {
        List<String> result = new ArrayList<>();
        for (CompoundIdentity identity : ledger.ids()) {
            result.add(describe(ledger, identity));
        }
        return List.copyOf(result);
    }
}

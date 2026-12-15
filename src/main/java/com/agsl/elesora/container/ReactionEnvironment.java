package com.agsl.elesora.container;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public interface ReactionEnvironment {
    double temperature();

    double pressure();

    double volume();

    Map<String, Integer> contents();

    Boundary boundary();

    String wallMaterial();

    String catalystSurface();

    static ReactionEnvironment fixed(double temperature, double pressure) {
        return fixed(temperature, pressure, 0.0, Map.of(), Boundary.OPEN, "", "");
    }

    static ReactionEnvironment fixed(double temperature, double pressure, double volume,
                                     Map<String, Integer> contents, Boundary boundary,
                                     String wallMaterial, String catalystSurface) {
        return new Fixed(temperature, pressure, volume, contents, boundary,
                wallMaterial, catalystSurface);
    }

    record Fixed(double temperature, double pressure, double volume,
                 Map<String, Integer> contents, Boundary boundary,
                 String wallMaterial, String catalystSurface) implements ReactionEnvironment {
        public Fixed {
            contents = contents == null
                    ? Map.of()
                    : Collections.unmodifiableMap(new TreeMap<>(contents));
            boundary = boundary == null ? Boundary.OPEN : boundary;
            wallMaterial = wallMaterial == null ? "" : wallMaterial;
            catalystSurface = catalystSurface == null ? "" : catalystSurface;
        }
    }
}

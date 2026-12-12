package com.agsl.elesora.debug;

import java.util.List;

/**
 * Debug-only reference values for gas behaviour. This is <b>not</b> a gameplay registry:
 * nothing in the physics reads it, gases in the world are still defined by the density,
 * colour and temperature they were injected with. It exists so a tester can see what to
 * expect from each gas, and so {@code /elesora gas compare} can spawn a controllable A/B row.
 *
 * <p>Density is on the field scale where {@code 0.5} = air, computed as
 * {@code 0.5 * molarMass / 28.97}. Diffusivity is a relative mixing speed (air = 1).</p>
 */
public final class GasReference {
    public record Entry(String id, String formula, String label, int color, double molarMass,
                        double density, double diffusivity, String behavior) {
    }

    private static final List<Entry> ENTRIES = List.of(
            entry("hydrogen", "H2", "Hydrogen", 0x66CCFF, 2.02, 2.0,
                    "强上升，扩散快，容易从顶部散掉"),
            entry("methane", "CH4", "Methane", 0x66DD99, 16.04, 1.6,
                    "上升，扩散较快，易在顶部积累"),
            entry("ammonia", "NH3", "Ammonia", 0x99EEAA, 17.03, 1.4,
                    "上升，扩散中等"),
            entry("steam", "H2O", "Steam", 0xDDF4FF, 18.02, 1.8,
                    "上升，扩散很快，冷却后可下沉"),
            entry("nitrogen", "N2", "Nitrogen", 0x55DD55, 28.01, 1.0,
                    "接近中性：悬停后向四周摊开"),
            entry("oxygen", "O2", "Oxygen", 0x77AAFF, 32.00, 0.9,
                    "略重于空气，缓慢下沉并摊开"),
            entry("carbon_dioxide", "CO2", "Carbon dioxide", 0xFF9944, 44.01, 0.7,
                    "下沉，扩散慢，容易在地面形成层"),
            entry("chlorine", "Cl2", "Chlorine", 0xDDE555, 70.90, 0.5,
                    "明显下沉，扩散慢，贴地堆积"),
            entry("sulfur_hexafluoride", "SF6", "Sulfur hexafluoride", 0xBB88FF, 146.06, 0.3,
                    "最难扩散，迅速沉底，几乎铺成一层"));

    private GasReference() {
    }

    private static Entry entry(String id, String formula, String label, int color,
                               double molarMass, double diffusivity, String behavior) {
        double density = 0.5 * molarMass / 28.97;
        return new Entry(id, formula, label, color, molarMass, density, diffusivity, behavior);
    }

    public static List<Entry> all() {
        return ENTRIES;
    }

    public static Entry byId(String id) {
        for (Entry entry : ENTRIES) {
            if (entry.id().equalsIgnoreCase(id)) {
                return entry;
            }
        }
        return null;
    }
}

package com.agsl.elesora.binding.growth;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public final class PlantForm {
    private PlantForm() {
    }

    public record Traits(String organ, String environment, String kingdom, int backbone) {
    }

    public record Species(ResourceLocation id, Traits traits) {
    }

    public static List<String> organAxis() {
        return BiologyRulesHolder.get().plantOrgans();
    }

    public static List<String> environments() {
        return BiologyRulesHolder.get().plantEnvironments();
    }

    public static List<String> kingdoms() {
        return BiologyRulesHolder.get().kingdoms();
    }

    public static boolean valid(Traits traits) {
        BiologyRules rules = BiologyRulesHolder.get();
        return rules.plantOrgans().contains(traits.organ())
                && rules.plantEnvironments().contains(traits.environment())
                && rules.kingdoms().contains(traits.kingdom())
                && traits.backbone() >= 1 && traits.backbone() <= 3;
    }

    public static String formulaKey(Traits traits) {
        return traits.kingdom() + ":" + traits.organ() + ":" + traits.environment()
                + ":" + traits.backbone();
    }

    public static String formulaKeyOf(Species species) {
        return formulaKey(species.traits());
    }

    public static Traits view(ResourceLocation species, Map<ResourceLocation, Traits> projections) {
        return projections.get(species);
    }
}

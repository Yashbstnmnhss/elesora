package com.agsl.elesora.binding.firework;

import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record FireworkInput(
        ResourceLocation id,
        List<ElementCount> composition,
        Map<Integer, ElementProfile> profiles,
        Set<ResourceLocation> tags,
        List<ResourceLocation> parts,
        int gunpowderParts,
        List<ResourceLocation> dyeParts,
        double flightPerGunpowder,
        List<Integer> tint
) {
    public static FireworkInput of(ResourceLocation id, List<ElementCount> composition,
                                   Map<Integer, ElementProfile> profiles, Set<ResourceLocation> tags,
                                   List<ResourceLocation> parts, int gunpowderParts,
                                   List<ResourceLocation> dyeParts, double flightPerGunpowder,
                                   List<Integer> tint) {
        return new FireworkInput(id, List.copyOf(composition), Map.copyOf(profiles), Set.copyOf(tags),
                List.copyOf(parts), gunpowderParts, List.copyOf(dyeParts), flightPerGunpowder,
                List.copyOf(tint));
    }
}

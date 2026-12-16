package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.VolumeHolder;
import com.agsl.elesora.binding.VolumeModel;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

final class DropBiologySource {
    private DropBiologySource() {
    }

    static List<ElementCount> composition(ResourceLocation target) {
        ElementTable table = ElementTableHolder.get();
        BiologyRules rules = BiologyRulesHolder.get();
        if (table == null || rules == null || OrganHolder.size() == 0) {
            return null;
        }
        Set<String> tags = itemTags(target);
        List<OrganSpec> matches = OrganHolder.matches(target, tags);
        if (matches.size() > 1) {
            Elesora.LOGGER.warn("biology drop: '{}' hits {} organs; using generic profile",
                    target, matches.size());
            return null;
        }
        double bulk;
        try {
            bulk = VolumeModel.volumeOf(target);
        } catch (RuntimeException | LinkageError error) {
            bulk = VolumeHolder.get().fallback();
        }
        Biomass.Composition generated = Biomass.generated(target);
        if (generated != null && generated.resolved()) {
            return generated.counts();
        }
        Biomass.Composition value = Biomass.of(table, target, tags, null, null, bulk, rules);
        if (value.resolved()) {
            return value.counts();
        }
        List<ElementCount> trace = Biomass.trace(table, rules);
        return trace.isEmpty() ? null : trace;
    }

    private static Set<String> itemTags(ResourceLocation target) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(target)) {
                return Set.of();
            }
            Item item = BuiltInRegistries.ITEM.get(target);
            TreeSet<String> tags = new TreeSet<>();
            item.builtInRegistryHolder().tags().forEach(tag -> tags.add(tag.location().toString()));
            return Set.copyOf(tags);
        } catch (RuntimeException | LinkageError error) {
            return Set.of();
        }
    }
}

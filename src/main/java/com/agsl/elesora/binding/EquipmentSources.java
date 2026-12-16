package com.agsl.elesora.binding;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EquipmentSources {
    private EquipmentSources() {
    }

    public static List<EquipmentSpec> tier(List<GeneratedSpec> generated) {
        List<EquipmentSpec> result = new ArrayList<>();
        if (!enabled(generated, "item/tier", "elesora:tier")) {
            return result;
        }
        Map<Tier, ResourceLocation> seen = new LinkedHashMap<>();
        for (ResourceLocation id : items()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (!(item instanceof TieredItem tiered)) {
                continue;
            }
            Tier tier = tiered.getTier();
            if (seen.containsKey(tier)) {
                continue;
            }
            seen.put(tier, id);
            result.add(new EquipmentSpec(id, EquipmentSpec.TIER, tier.getUses(), tier.getSpeed(),
                    tier.getAttackDamageBonus(), tier.getEnchantmentValue(), Map.of(), 0.0, 0.0, List.of()));
        }
        return List.copyOf(result);
    }

    public static List<EquipmentSpec> armor(List<GeneratedSpec> generated) {
        List<EquipmentSpec> result = new ArrayList<>();
        if (!enabled(generated, "item/armor", "elesora:armor")) {
            return result;
        }
        Map<ArmorMaterial, ResourceLocation> seen = new LinkedHashMap<>();
        for (ResourceLocation id : items()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (!(item instanceof ArmorItem armor)) {
                continue;
            }
            ArmorMaterial material = armor.getMaterial().value();
            if (seen.containsKey(material)) {
                continue;
            }
            seen.put(material, id);
            Map<String, Integer> defense = new LinkedHashMap<>();
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                defense.put(type.getSerializedName(), material.getDefense(type));
            }
            int durability = new ItemStack(item).getMaxDamage();
            result.add(new EquipmentSpec(id, EquipmentSpec.ARMOR, durability, 0.0, 0.0,
                    material.enchantmentValue(), Map.copyOf(defense), material.toughness(),
                    material.knockbackResistance(), List.of()));
        }
        return List.copyOf(result);
    }

    private static List<ResourceLocation> items() {
        List<ResourceLocation> result = new ArrayList<>(BuiltInRegistries.ITEM.keySet());
        result.sort(Comparator.comparing(ResourceLocation::toString));
        return result;
    }

    private static boolean enabled(List<GeneratedSpec> generated, String source, String type) {
        for (GeneratedSpec spec : generated) {
            if (source.equals(spec.source()) && type.equals(spec.type())) {
                return true;
            }
        }
        return false;
    }
}

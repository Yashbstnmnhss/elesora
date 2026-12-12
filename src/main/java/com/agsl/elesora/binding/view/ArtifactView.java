package com.agsl.elesora.binding.view;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;

public final class ArtifactView {
    private ArtifactView() {
    }

    public static boolean isArtifact(ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return false;
        }
        ItemStack stack = BuiltInRegistries.ITEM.get(id).getDefaultInstance();
        return stack.has(DataComponents.TOOL)
                || stack.getMaxDamage() > 0
                || stack.getItem() instanceof Equipable;
    }
}

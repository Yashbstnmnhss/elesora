package com.agsl.elesora.binding.view;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MilkBucketItem;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SolidBucketItem;

public final class ContainerView {
    public record Content(String shell, ResourceLocation shellId, String content, int hash) {
        public boolean present() {
            return content != null;
        }
    }

    public static final Content NONE = new Content(null, null, null, 0);

    private ContainerView() {
    }

    public static Content of(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == null) {
            return NONE;
        }
        if (item instanceof MobBucketItem || item instanceof SolidBucketItem) {
            return new Content("shell", ResourceLocation.parse("minecraft:bucket"),
                    id.getPath(), id.hashCode());
        }
        if (item instanceof BucketItem bucket) {
            ResourceLocation fluid = BuiltInRegistries.FLUID.getKey(bucket.content);
            if (fluid == null || fluid.getPath().equals("empty")) {
                return NONE;
            }
            return new Content("shell", ResourceLocation.parse("minecraft:bucket"),
                    fluid.getPath(), fluid.hashCode() * 31 + id.hashCode());
        }
        if (item instanceof MilkBucketItem) {
            return new Content("shell", ResourceLocation.parse("minecraft:bucket"), "milk", id.hashCode());
        }
        if (item instanceof PotionItem) {
            String content = "solution";
            int hash = 17;
            try {
                ItemStack stack = item.getDefaultInstance();
                var contents = stack.get(DataComponents.POTION_CONTENTS);
                if (contents != null && contents.potion().isPresent()) {
                    ResourceLocation potion = contents.potion().get().unwrapKey()
                            .map(key -> key.location()).orElse(null);
                    if (potion != null) {
                        content = potion.getPath();
                        hash = potion.hashCode();
                    }
                }
                if (contents != null) {
                    for (var effect : contents.getAllEffects()) {
                        hash = hash * 31 + effect.hashCode();
                    }
                }
            } catch (RuntimeException error) {
                hash = 17;
            }
            return new Content("shell", ResourceLocation.parse("minecraft:glass_bottle"),
                    content, hash * 31 + id.hashCode());
        }
        return NONE;
    }
}

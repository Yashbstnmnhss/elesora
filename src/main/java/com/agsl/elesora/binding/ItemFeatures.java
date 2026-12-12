package com.agsl.elesora.binding;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

public final class ItemFeatures {
    private ItemFeatures() {
    }

    public static Map<String, Double> of(ResourceLocation id) {
        Map<String, Double> features = new HashMap<>();
        Item item = BuiltInRegistries.ITEM.get(id);
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            ResourceLocation source = SourceBlocks.blockOf(id);
            if (source != null) {
                block = BuiltInRegistries.BLOCK.get(source);
            }
        }
        double hardness = 0.0;
        double blast = 0.0;
        double light = 0.0;
        double friction = 1.0;
        double open = 0.0;
        double pitch = 0.0;
        double volume = 0.0;
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        if (block != Blocks.AIR) {
            BlockState state = block.defaultBlockState();
            hardness = Math.max(0.0, block.defaultDestroyTime());
            blast = block.getExplosionResistance();
            light = state.getLightEmission();
            friction = block.getFriction();
            open = state.canOcclude() ? 0.0 : 1.0;
            pitch = state.getSoundType().getPitch();
            volume = state.getSoundType().getVolume();
            int rgb = block.defaultMapColor().calculateRGBColor(MapColor.Brightness.NORMAL);
            red = ((rgb >> 16) & 0xFF) / 255.0;
            green = ((rgb >> 8) & 0xFF) / 255.0;
            blue = (rgb & 0xFF) / 255.0;
        }
        var stack = item.getDefaultInstance();
        double nutrition = 0.0;
        double saturation = 0.0;
        var foodData = stack.get(DataComponents.FOOD);
        if (foodData != null) {
            nutrition = Math.min(1.0, foodData.nutrition() / 20.0);
            saturation = Math.min(1.0, foodData.saturation() / 20.0);
        }
        double durability = Math.min(1.0, stack.getMaxDamage() / 2000.0);
        double stackSize = item.getDefaultMaxStackSize() / 64.0;
        double tool = isTool(item) ? 1.0 : 0.0;
        double organic = isOrganic(item, block) ? 1.0 : 0.0;
        features.put("hardness", Math.min(1.0, hardness / 8.0));
        features.put("blast", Math.min(1.0, blast / 30.0));
        features.put("light", light / 15.0);
        features.put("roughness", Math.max(0.0, 1.0 - friction));
        features.put("pitch", Math.min(1.0, pitch / 2.0));
        features.put("volume", Math.min(1.0, volume));
        features.put("red", red);
        features.put("green", green);
        features.put("blue", blue);
        features.put("open", open);
        features.put("nutrition", nutrition);
        features.put("saturation", saturation);
        features.put("durability", durability);
        features.put("stack", stackSize);
        features.put("tool", tool);
        features.put("organic", organic);
        features.put("yield", Math.min(1.0,
                SourceBlocks.yieldOf(id) / Math.max(1.0e-6, Coefficients.value("yield_scale", id, 4.0))));
        return Map.copyOf(features);
    }

    private static boolean isTool(Item item) {
        var holder = item.builtInRegistryHolder();
        return holder.is(ItemTags.PICKAXES) || holder.is(ItemTags.AXES)
                || holder.is(ItemTags.SHOVELS) || holder.is(ItemTags.HOES)
                || holder.is(ItemTags.SWORDS);
    }

    private static boolean isOrganic(Item item, Block block) {
        var holder = item.builtInRegistryHolder();
        if (holder.is(ItemTags.LOGS) || holder.is(ItemTags.PLANKS) || holder.is(ItemTags.LEAVES)
                || holder.is(ItemTags.WOOL) || holder.is(ItemTags.FLOWERS)
                || holder.is(ItemTags.FISHES) || holder.is(ItemTags.SAPLINGS)) {
            return true;
        }
        if (block == Blocks.AIR) {
            return false;
        }
        var blockHolder = block.builtInRegistryHolder();
        return blockHolder.is(BlockTags.LOGS) || blockHolder.is(BlockTags.LEAVES)
                || blockHolder.is(BlockTags.WOOL) || blockHolder.is(BlockTags.CROPS)
                || blockHolder.is(BlockTags.FLOWERS);
    }
}

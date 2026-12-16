package com.agsl.elesora.platform.command.mvp;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

final class MvpTargets {
    private MvpTargets() {
    }

    static ItemStack held(CommandSourceStack source) {
        if (source.getEntity() instanceof LivingEntity living) {
            return living.getMainHandItem();
        }
        return ItemStack.EMPTY;
    }

    static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    static Set<String> itemTags(ResourceLocation id) {
        Set<String> result = new LinkedHashSet<>();
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
        if (item.isEmpty()) {
            return result;
        }
        item.get().builtInRegistryHolder().tags()
                .forEach(tag -> result.add(tag.location().toString()));
        return result;
    }

    static ResourceLocation blockIdAt(CommandSourceStack source, BlockPos pos) {
        Block block = source.getLevel().getBlockState(pos).getBlock();
        return BuiltInRegistries.BLOCK.getKey(block);
    }

    static ResourceLocation dimension(CommandSourceStack source) {
        return source.getLevel().dimension().location();
    }

    static boolean matchesTag(ResourceLocation id, ResourceLocation tag) {
        TagKey<Block> blockKey = TagKey.create(Registries.BLOCK, tag);
        var blockHolders = BuiltInRegistries.BLOCK.getTag(blockKey);
        if (blockHolders.isPresent()) {
            for (var holder : blockHolders.get()) {
                if (BuiltInRegistries.BLOCK.getKey(holder.value()).equals(id)) {
                    return true;
                }
            }
        }
        TagKey<Item> itemKey = TagKey.create(Registries.ITEM, tag);
        var itemHolders = BuiltInRegistries.ITEM.getTag(itemKey);
        if (itemHolders.isPresent()) {
            for (var holder : itemHolders.get()) {
                if (BuiltInRegistries.ITEM.getKey(holder.value()).equals(id)) {
                    return true;
                }
            }
        }
        return false;
    }
}

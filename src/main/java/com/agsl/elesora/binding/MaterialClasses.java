package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.List;

public record MaterialClasses(
        List<ClassRule> itemTools,
        List<ClassRule> blockTools,
        List<ClassRule> itemGroups,
        List<ClassRule> blockGroups,
        List<String> organicItems,
        List<String> organicBlocks
) {
    public static final MaterialClasses EMPTY = new MaterialClasses(
            List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    public static final Codec<MaterialClasses> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ClassRule.CODEC.listOf().optionalFieldOf("item_tools", List.of()).forGetter(MaterialClasses::itemTools),
            ClassRule.CODEC.listOf().optionalFieldOf("block_tools", List.of()).forGetter(MaterialClasses::blockTools),
            ClassRule.CODEC.listOf().optionalFieldOf("item_groups", List.of()).forGetter(MaterialClasses::itemGroups),
            ClassRule.CODEC.listOf().optionalFieldOf("block_groups", List.of()).forGetter(MaterialClasses::blockGroups),
            Codec.STRING.listOf().optionalFieldOf("organic_items", List.of()).forGetter(MaterialClasses::organicItems),
            Codec.STRING.listOf().optionalFieldOf("organic_blocks", List.of()).forGetter(MaterialClasses::organicBlocks)
    ).apply(instance, MaterialClasses::new));

    public String itemTool(ItemStack stack) {
        return first(itemTools, stack);
    }

    public String itemGroup(ItemStack stack) {
        return first(itemGroups, stack);
    }

    public String blockTool(Block block) {
        return firstBlock(blockTools, block);
    }

    public String blockGroup(Block block) {
        return firstBlock(blockGroups, block);
    }

    public boolean organicItem(ItemStack stack) {
        return matchesAny(organicItems, stack);
    }

    public boolean organicBlock(Block block) {
        return matchesAnyBlock(organicBlocks, block);
    }

    private static String first(List<ClassRule> rules, ItemStack stack) {
        for (ClassRule rule : rules) {
            if (matchesAny(rule.tags(), stack)) {
                return rule.name();
            }
        }
        return "none";
    }

    private static String firstBlock(List<ClassRule> rules, Block block) {
        for (ClassRule rule : rules) {
            if (matchesAnyBlock(rule.tags(), block)) {
                return rule.name();
            }
        }
        return "none";
    }

    public static boolean matchesAny(List<String> tags, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        var holder = stack.getItem().builtInRegistryHolder();
        for (String tag : tags) {
            TagKey<Item> key = itemTag(tag);
            if (key != null && holder.is(key)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesAnyBlock(List<String> tags, Block block) {
        if (block == null) {
            return false;
        }
        var holder = block.builtInRegistryHolder();
        for (String tag : tags) {
            ResourceLocation id = tagId(tag);
            if (id != null && holder.is(TagKey.create(Registries.BLOCK, id))) {
                return true;
            }
        }
        return false;
    }

    private static TagKey<Item> itemTag(String tag) {
        ResourceLocation id = tagId(tag);
        return id == null ? null : TagKey.create(Registries.ITEM, id);
    }

    private static ResourceLocation tagId(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        return ResourceLocation.tryParse(tag.startsWith("#") ? tag.substring(1) : tag);
    }

    public ItemStack bestTool(String className) {
        Item best = null;
        int bestDamage = -1;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            ItemStack stack = item.getDefaultInstance();
            if (!className.equals(itemTool(stack))) {
                continue;
            }
            int damage = stack.getMaxDamage();
            if (damage > bestDamage) {
                bestDamage = damage;
                best = item;
            }
        }
        return best == null ? ItemStack.EMPTY : best.getDefaultInstance();
    }
}

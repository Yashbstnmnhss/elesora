package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class Predicates {
    private Predicates() {
    }

    public static boolean test(JsonElement element, ResourceLocation context) {
        if (element == null || element.isJsonNull() || context == null) {
            return false;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (test(child, context)) {
                    return true;
                }
            }
            return false;
        }
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        String type = object.has("type") ? object.get("type").getAsString() : "";
        if (type.contains(":")) {
            type = type.substring(type.indexOf(':') + 1);
        }
        return switch (type) {
            case "item_id" -> object.has("id") && context.toString().equals(object.get("id").getAsString());
            case "has_tag" -> hasTag(context, object, true);
            case "lacks_tag" -> hasTag(context, object, false);
            case "not", "inverted" -> !test(object.get("term"), context);
            case "all_of" -> all(object, context);
            case "any_of" -> any(object, context);
            case "match_block" -> matchBlock(context, object);
            default -> false;
        };
    }

    private static boolean matchBlock(ResourceLocation context, JsonObject object) {
        Item item = BuiltInRegistries.ITEM.get(context);
        if (item == null) {
            return false;
        }
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            return false;
        }
        JsonElement blocks = object.get("blocks");
        if (blocks == null || blocks.isJsonNull()) {
            return false;
        }
        if (blocks.isJsonArray()) {
            for (JsonElement child : blocks.getAsJsonArray()) {
                if (blockMatches(block, child.getAsString())) {
                    return true;
                }
            }
            return false;
        }
        return blockMatches(block, blocks.getAsString());
    }

    private static boolean blockMatches(Block block, String raw) {
        if (raw.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(raw.substring(1));
            return tag != null && block.builtInRegistryHolder().is(TagKey.create(Registries.BLOCK, tag));
        }
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id != null && block.builtInRegistryHolder().is(id);
    }

    private static boolean all(JsonObject object, ResourceLocation context) {
        JsonElement terms = object.get("terms");
        if (terms == null || !terms.isJsonArray()) {
            return false;
        }
        for (JsonElement element : terms.getAsJsonArray()) {
            if (!test(element, context)) {
                return false;
            }
        }
        return true;
    }

    private static boolean any(JsonObject object, ResourceLocation context) {
        JsonElement terms = object.get("terms");
        if (terms == null || !terms.isJsonArray()) {
            return false;
        }
        for (JsonElement element : terms.getAsJsonArray()) {
            if (test(element, context)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasTag(ResourceLocation context, JsonObject object, boolean expected) {
        if (!object.has("tag")) {
            return false;
        }
        String tag = object.get("tag").getAsString();
        if (tag.startsWith("#")) {
            tag = tag.substring(1);
        }
        ResourceLocation tagId = ResourceLocation.tryParse(tag);
        Item item = BuiltInRegistries.ITEM.get(context);
        if (tagId == null || item == null) {
            return false;
        }
        return item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tagId)) == expected;
    }
}

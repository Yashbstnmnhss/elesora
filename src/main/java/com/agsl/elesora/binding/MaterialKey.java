package com.agsl.elesora.binding;

import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import com.agsl.elesora.thermo.Phase;

public final class MaterialKey {
    private record Rule<T>(TagKey<T> tag, String label) {
    }

    private static final List<Rule<Block>> BLOCK_TOOLS = List.of(
            new Rule<>(BlockTags.MINEABLE_WITH_PICKAXE, "pickaxe"),
            new Rule<>(BlockTags.MINEABLE_WITH_AXE, "axe"),
            new Rule<>(BlockTags.MINEABLE_WITH_SHOVEL, "shovel"),
            new Rule<>(BlockTags.MINEABLE_WITH_HOE, "hoe"));

    private static final List<Rule<Item>> ITEM_TOOLS = List.of(
            new Rule<>(ItemTags.PICKAXES, "pickaxe"),
            new Rule<>(ItemTags.AXES, "axe"),
            new Rule<>(ItemTags.SHOVELS, "shovel"),
            new Rule<>(ItemTags.HOES, "hoe"),
            new Rule<>(ItemTags.SWORDS, "sword"));

    private static final List<Rule<Item>> ITEM_GROUPS = List.of(
            new Rule<>(ItemTags.PLANKS, "planks"),
            new Rule<>(ItemTags.LOGS, "logs"),
            new Rule<>(ItemTags.WOOL, "wool"),
            new Rule<>(ItemTags.LEAVES, "leaves"),
            new Rule<>(ItemTags.SAND, "sand"),
            new Rule<>(ItemTags.COALS, "coal"),
            new Rule<>(ItemTags.FISHES, "fish"),
            new Rule<>(ItemTags.FLOWERS, "flower"),
            new Rule<>(ItemTags.DECORATED_POT_SHERDS, "sherd"));

    private static final List<Rule<Block>> BLOCK_GROUPS = List.of(
            new Rule<>(BlockTags.BASE_STONE_OVERWORLD, "stone"),
            new Rule<>(BlockTags.DIRT, "soil"),
            new Rule<>(BlockTags.SAND, "sand"),
            new Rule<>(BlockTags.LEAVES, "leaves"),
            new Rule<>(BlockTags.LOGS, "logs"),
            new Rule<>(BlockTags.WOOL, "wool"));

    public record Key(String id, Map<String, Double> profile, Phase phase) {
    }

    private MaterialKey() {
    }

    public static Key of(ResourceLocation itemId) {
        Item item = BuiltInRegistries.ITEM.get(itemId);
        Block block = Block.byItem(item);
        if (block == Blocks.AIR) {
            return itemKey(item);
        }
        BlockState state = block.defaultBlockState();
        double hardness = Math.max(0.0, block.defaultDestroyTime());
        double blast = block.getExplosionResistance();
        double friction = block.getFriction();
        String id = "elesora:mat/" + soundKey(state.getSoundType())
                + "_" + firstBlock(BLOCK_TOOLS, block)
                + "_" + firstItem(ITEM_GROUPS, item)
                + "_" + firstBlock(BLOCK_GROUPS, block)
                + "_" + (state.canOcclude() ? "solid" : "open")
                + "_" + band(hardness);
        PropertyRules rules = PropertyRulesHolder.get();
        return new Key(id, Map.of(
                "cohesion", rules.cohesionOf(hardness) + Math.min(4.0, blast * 0.25),
                "energy", rules.energyOf(state.getLightEmission()) + (1.0 - friction) * 2.0,
                "reactivity", rules.baseReactivity()), Phase.SOLID);
    }

    private static Key itemKey(Item item) {
        String id = "elesora:mat/item_" + firstItem(ITEM_TOOLS, item)
                + "_" + firstItem(ITEM_GROUPS, item)
                + "_" + band(item.getDefaultMaxStackSize());
        return new Key(id, ObjectRulesHolder.get().profile(), null);
    }

    private static String soundKey(SoundType sound) {
        ResourceLocation id = BuiltInRegistries.SOUND_EVENT.getKey(sound.getBreakSound());
        if (id == null) {
            return "unknown";
        }
        String path = id.getPath();
        int dot = path.indexOf('.');
        return dot < 0 ? path : path.substring(0, dot);
    }

    private static <T> String firstBlock(List<Rule<Block>> rules, Block block) {
        var holder = block.builtInRegistryHolder();
        for (Rule<Block> rule : rules) {
            if (holder.is(rule.tag())) {
                return rule.label();
            }
        }
        return "none";
    }

    private static String firstItem(List<Rule<Item>> rules, Item item) {
        var holder = item.builtInRegistryHolder();
        for (Rule<Item> rule : rules) {
            if (holder.is(rule.tag())) {
                return rule.label();
            }
        }
        return "none";
    }

    private static String band(double value) {
        int step = value <= 0.0 ? 0 : Math.min(7, 1 + (int) Math.floor(Math.log(value) / Math.log(2.0)));
        return switch (step) {
            case 0 -> "0";
            case 1 -> "1";
            case 2 -> "2";
            case 3 -> "3";
            case 4 -> "4";
            case 5 -> "5";
            case 6 -> "6";
            case 7 -> "7";
            default -> "x";
        };
    }
}

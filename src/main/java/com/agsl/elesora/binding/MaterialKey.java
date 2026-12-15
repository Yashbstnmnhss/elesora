package com.agsl.elesora.binding;

import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

public final class MaterialKey {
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
        MaterialClasses classes = MaterialClassesHolder.get();
        ItemStack stack = item.getDefaultInstance();
        String id = "elesora:mat/block_" + classes.blockTool(block)
                + "_" + classes.itemGroup(stack)
                + "_" + classes.blockGroup(block)
                + "_" + (state.canOcclude() ? "solid" : "open")
                + "_" + band(hardness);
        PropertyRules rules = PropertyRulesHolder.get();
        return new Key(id, Map.of(
                "cohesion", rules.cohesionOf(hardness) + Math.min(4.0, blast * 0.25),
                "energy", rules.energyOf(state.getLightEmission()) + (1.0 - friction) * 2.0,
                "reactivity", rules.baseReactivity()), Phase.SOLID);
    }

    private static Key itemKey(Item item) {
        ItemStack stack = item.getDefaultInstance();
        MaterialClasses classes = MaterialClassesHolder.get();
        String id = "elesora:mat/item_" + classes.itemTool(stack)
                + "_" + classes.itemGroup(stack)
                + "_" + band(item.getDefaultMaxStackSize());
        return new Key(id, ObjectRulesHolder.get().profile(), null);
    }

    public static int variantOf(Item item) {
        return Math.floorMod(identityHash(item), 3);
    }

    public static int identityHash(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? 0 : id.toString().hashCode();
    }

    private static String band(double value) {
        int step = value <= 0.0 ? 0 : Math.min(7, 1 + (int) Math.floor(Math.log(value) / Math.log(2.0)));
        return Integer.toString(step);
    }

    private static String band(int value) {
        int step = value <= 0 ? 0 : Math.min(7, 1 + (int) Math.floor(Math.log(value) / Math.log(2.0)));
        return Integer.toString(step);
    }

    public record Key(String id, Map<String, Double> profile, Phase phase) {
    }
}

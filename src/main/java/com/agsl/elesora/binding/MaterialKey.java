package com.agsl.elesora.binding;

import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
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
        String id = "elesora:mat/" + soundClass(state.getSoundType())
                + "_" + classes.blockTool(block)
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
        int nutrition = 0;
        int saturation = 0;
        var foodData = stack.get(DataComponents.FOOD);
        if (foodData != null) {
            nutrition = Math.min(20, foodData.nutrition());
            saturation = Math.min(4, Math.round(foodData.saturation()));
        }
        int durability = durabilityBand(stack);
        MaterialClasses classes = MaterialClassesHolder.get();
        String id = "elesora:mat/item_" + classes.itemTool(stack)
                + "_" + classes.itemGroup(stack)
                + "_" + band(item.getDefaultMaxStackSize())
                + "_n" + nutrition
                + "_s" + saturation
                + "_d" + durability
                + "_t" + tagSignature(item);
        return new Key(id, ObjectRulesHolder.get().profile(), null);
    }

    public static int variantOf(Item item) {
        return Math.floorMod(tagSignature(item), 3);
    }

    public static int identityHash(Item item) {
        return tagSignature(item);
    }

    private static int durabilityBand(ItemStack stack) {
        int damage = stack.getMaxDamage();
        return damage <= 0 ? 0 : damage < 100 ? 1 : damage < 500 ? 2 : damage < 2000 ? 3 : 4;
    }

    public static int tagSignature(Item item) {
        List<String> ids = new ArrayList<>();
        item.builtInRegistryHolder().tags().forEach(tag -> ids.add(tag.location().toString()));
        ids.sort(String::compareTo);
        int hash = 17;
        for (String id : ids) {
            hash = hash * 31 + id.hashCode();
        }
        return Math.floorMod(hash, 97);
    }

    private static String soundClass(SoundType sound) {
        ResourceLocation id = BuiltInRegistries.SOUND_EVENT.getKey(sound.getBreakSound());
        if (id == null) {
            return "unknown";
        }
        String path = id.getPath();
        int dot = path.indexOf('.');
        return dot < 0 ? path : path.substring(0, dot);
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

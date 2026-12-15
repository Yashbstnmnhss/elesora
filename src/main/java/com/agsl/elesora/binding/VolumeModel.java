package com.agsl.elesora.binding;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class VolumeModel {
    private static final double MIN_VOLUME = 0.02;

    private VolumeModel() {
    }

    public static double volumeOf(ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return VolumeHolder.get().fallback();
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        Block block = Block.byItem(item);
        if (block != Blocks.AIR) {
            return blockVolume(block);
        }
        List<Map.Entry<String, Double>> tags = new ArrayList<>(VolumeHolder.get().tags().entrySet());
        tags.sort(Map.Entry.comparingByKey());
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
        for (Map.Entry<String, Double> entry : tags) {
            if (!entry.getKey().startsWith("#")) {
                ResourceLocation exact = ResourceLocation.tryParse(entry.getKey());
                if (exact != null && exact.equals(itemId)) {
                    return Math.max(1.0e-9, Math.min(1.0, entry.getValue()));
                }
            }
        }
        for (Map.Entry<String, Double> entry : tags) {
            if (!entry.getKey().startsWith("#")) {
                continue;
            }
            ResourceLocation tagId = ResourceLocation.tryParse(stripHash(entry.getKey()));
            if (tagId == null) {
                continue;
            }
            if (item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tagId))) {
                return clamp(entry.getValue(), id);
            }
        }
        return VolumeHolder.get().fallback();
    }

    public static double blockVolume(Block block) {
        BlockState state = block.defaultBlockState();
        double volume = shapeVolume(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        if (volume <= 0.0) {
            volume = shapeVolume(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        }
        if (volume <= 0.0) {
            volume = shapeVolume(state.getVisualShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO,
                    CollisionContext.empty()));
        }
        return clamp(volume, null);
    }

    public static boolean isEmptyShape(ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return false;
        }
        Block block = Block.byItem(BuiltInRegistries.ITEM.get(id));
        if (block == Blocks.AIR) {
            return false;
        }
        BlockState state = block.defaultBlockState();
        return shapeVolume(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) <= 0.0
                && shapeVolume(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) <= 0.0;
    }

    private static double shapeVolume(VoxelShape shape) {
        double total = 0.0;
        for (AABB box : shape.toAabbs()) {
            total += (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
        }
        return total;
    }

    private static double clamp(double value, ResourceLocation context) {
        if (value <= 0.0) {
            return VolumeHolder.get().fallback();
        }
        double min = Coefficients.value("volume_min", context, MIN_VOLUME);
        return Math.max(min, Math.min(1.0, value));
    }

    private static String stripHash(String tag) {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }
}

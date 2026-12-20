package com.agsl.elesora.presentation.text;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Set;

public final class PartNames {
    private static final Set<String> ROLES = Set.of("head", "handle", "binding", "shell",
            "content", "bulk", "mixture", "base", "finish");

    private PartNames() {
    }

    public static String role(String part) {
        if (part == null || part.isEmpty()) {
            return "";
        }
        int space = part.indexOf(' ');
        return label(space <= 0 ? part : part.substring(0, space));
    }

    public static String line(String part) {
        if (part == null || part.isEmpty()) {
            return "";
        }
        int space = part.indexOf(' ');
        String role = space <= 0 ? part : part.substring(0, space);
        String rest = space <= 0 ? "" : part.substring(space);
        if (("content".equals(role) || "shell".equals(role)) && !rest.isBlank()) {
            String value = rest.trim();
            String named = registryName(value);
            if (!named.equals(value)) {
                return label(role) + " " + named;
            }
        }
        return label(role) + rest;
    }

    public static String label(String role) {
        if (role != null && role.contains(":")) {
            return registryName(role);
        }
        if (role == null || !ROLES.contains(role)) {
            return role == null ? "" : role.replace('_', ' ');
        }
        String key = "elesora.part." + role;
        try {
            Language language = Language.getInstance();
            return language.has(key) ? language.getOrDefault(key) : role;
        } catch (RuntimeException | LinkageError ignored) {
            return role;
        }
    }

    private static String registryName(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            return value;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item != Items.AIR) {
            return item.getDefaultInstance().getHoverName().getString();
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block != Blocks.AIR) {
            return block.getName().getString();
        }
        Fluid fluid = BuiltInRegistries.FLUID.get(id);
        if (fluid != Fluids.EMPTY) {
            return fluid.getFluidType().getDescription().getString();
        }
        return value;
    }
}

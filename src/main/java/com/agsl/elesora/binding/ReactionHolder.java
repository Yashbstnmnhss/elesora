package com.agsl.elesora.binding;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class ReactionHolder {
    private static volatile Map<ResourceLocation, ReactionSpec> byId = Map.of();
    private static volatile Map<ResourceLocation, ReactionSpec> byProduct = Map.of();

    private ReactionHolder() {
    }

    public static void set(List<ReactionSpec> reactions) {
        Map<ResourceLocation, ReactionSpec> ids = new LinkedHashMap<>();
        Map<ResourceLocation, ReactionSpec> products = new LinkedHashMap<>();
        for (ReactionSpec reaction : reactions) {
            ids.put(reaction.id(), reaction);
            products.put(reaction.product(), reaction);
        }
        byId = Collections.unmodifiableMap(ids);
        byProduct = Collections.unmodifiableMap(products);
    }

    public static ReactionSpec byId(ResourceLocation id) {
        return byId.get(id);
    }

    public static ReactionSpec byProduct(ResourceLocation product) {
        return byProduct.get(product);
    }

    public static int size() {
        return byId.size();
    }

    public static List<ReactionSpec> reactions() {
        return List.copyOf(byId.values());
    }

    public static void clear() {
        byId = Map.of();
        byProduct = Map.of();
    }
}

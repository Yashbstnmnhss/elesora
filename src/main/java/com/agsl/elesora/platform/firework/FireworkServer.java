package com.agsl.elesora.platform.firework;

import com.agsl.elesora.Config;
import com.agsl.elesora.binding.Coefficients;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.firework.ElementProfile;
import com.agsl.elesora.binding.firework.FireworkBudget;
import com.agsl.elesora.binding.firework.FireworkInput;
import com.agsl.elesora.binding.firework.FireworkRules;
import com.agsl.elesora.binding.firework.FireworkRulesHolder;
import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.binding.firework.Fireworks;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.platform.network.FireworkPayload;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class FireworkServer {
    private static final ResourceLocation STARS = ResourceLocation.parse("elesora:firework/star");
    private static final ResourceLocation ROCKETS = ResourceLocation.parse("elesora:firework/rocket");

    private FireworkServer() {
    }

    public static void sync(MinecraftServer server, ServerPlayer only) {
        FireworkPayload payload = snapshot();
        if (payload.snapshots().isEmpty()) {
            return;
        }
        if (only != null) {
            PacketDistributor.sendToPlayer(only, payload);
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static FireworkPayload snapshot() {
        FireworkRules rules = FireworkRulesHolder.get();
        if (rules.shapes().isEmpty()) {
            return new FireworkPayload(Map.of());
        }
        FireworkBudget budget = FireworkBudget.of(Config.FIREWORK_RAY_LAYER_BUDGET.get(),
                Config.FIREWORK_MAX_LAYERS.get(), Config.FIREWORK_MAX_COLORS.get());
        Map<Integer, ElementProfile> profiles = profiles();
        Set<ResourceLocation> gunpowderMembers = tagMembers(rules.gunpowderTag());
        Set<ResourceLocation> dyeMembers = tagMembers(rules.dyeTag());
        List<ResourceLocation> candidateTags = rules.observableTags();
        List<ResourceLocation> items = new ArrayList<>();
        items.addAll(itemsOf(STARS));
        items.addAll(itemsOf(ROCKETS));
        Map<ResourceLocation, FireworkSnapshot> result = new TreeMap<>();
        for (ResourceLocation id : items) {
            Item item = BuiltInRegistries.ITEM.get(id);
            List<ResourceLocation> parts = PartLedger.partsOf(id);
            List<ResourceLocation> gunpowderParts = Fireworks.partsInTag(parts, gunpowderMembers);
            List<ResourceLocation> dyeParts = Fireworks.partsInTag(parts, dyeMembers);
            List<Integer> tint = new ArrayList<>();
            for (ResourceLocation part : dyeParts) {
                tint.add(ColorRules.colorOf(part));
            }
            double perGunpowder = Coefficients.value("firework_flight_per_gunpowder", id, 1.0);
            FireworkInput input = FireworkInput.of(id, CompositionStore.get(id), profiles,
                    matchedTags(item, candidateTags), parts, gunpowderParts.size(), dyeParts,
                    perGunpowder, tint);
            result.put(id, Fireworks.compute(input, rules, budget));
        }
        return new FireworkPayload(Map.copyOf(result));
    }

    private static Map<Integer, ElementProfile> profiles() {
        Map<Integer, ElementProfile> result = new HashMap<>();
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return Map.of();
        }
        for (Element element : table.elements()) {
            result.put(element.index(), new ElementProfile(element.valence(), element.energy(),
                    element.cohesion()));
        }
        return Map.copyOf(result);
    }

    private static List<ResourceLocation> itemsOf(ResourceLocation tagId) {
        List<ResourceLocation> result = new ArrayList<>();
        BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tagId)).ifPresent(set -> {
            for (var holder : set) {
                result.add(BuiltInRegistries.ITEM.getKey(holder.value()));
            }
        });
        return result;
    }

    private static Set<ResourceLocation> tagMembers(String rawTag) {
        ResourceLocation tagId = Fireworks.parseTag(rawTag);
        if (tagId == null) {
            return Set.of();
        }
        Set<ResourceLocation> result = new LinkedHashSet<>();
        BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tagId)).ifPresent(set -> {
            for (var holder : set) {
                result.add(BuiltInRegistries.ITEM.getKey(holder.value()));
            }
        });
        return Set.copyOf(result);
    }

    private static Set<ResourceLocation> matchedTags(Item item, List<ResourceLocation> candidates) {
        Set<ResourceLocation> result = new LinkedHashSet<>();
        for (ResourceLocation id : candidates) {
            if (item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, id))) {
                result.add(id);
            }
        }
        return Set.copyOf(result);
    }
}

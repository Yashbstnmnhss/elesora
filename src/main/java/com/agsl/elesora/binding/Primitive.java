package com.agsl.elesora.binding;

import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.compile.SolubleExtraction;
import com.agsl.elesora.binding.compile.ReplicaCompile;
import com.agsl.elesora.binding.compile.ThermalTransform;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.binding.source.SourceHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.*;

public final class Primitive {
    private Primitive() {
    }

    public static Choice of(ResourceLocation id, int baseCap) {
        PrimitiveSpec override = PrimitiveSpec.Holder.match(id);
        if (override != null) {
            Kind overrideKind = Kind.valueOf(override.kind());
            return new Choice(overrideKind, null, overrideKind == Kind.ANCHOR ? 2 : baseCap);
        }
        if (ReplicaCompile.frozen(id) || SolubleExtraction.packedSolution(id) != null
                || ThermalTransform.wetAssembly(ElementTableHolder.get(), id, CompositionStore::get) != null) {
            return new Choice(Kind.COMPOSITE, null, 0);
        }
        if (FoodSystem.observable(id) != null) {
            FoodSystem.Cooking cooking = FoodSystem.cooking(RecipeGraph.edgesOf(id));
            if (cooking != null) {
                return new Choice(cooking.kind(), cooking.base(), baseCap);
            }
        }
        ResourceLocation physical = SubstanceGroups.physicalSource(id);
        if (physical != null) {
            return new Choice(Kind.VARIANT, physical, baseCap);
        }
        ResourceLocation chemical = SubstanceGroups.chemicalBase(id);
        if (chemical != null) {
            return new Choice(Kind.STATE, chemical, baseCap);
        }
        ReactionSpec reaction = ReactionHolder.byProduct(id);
        if (reaction != null) {
            Kind reactionKind = Kind.valueOf(reaction.primitive());
            return new Choice(reactionKind,
                    reactionKind == Kind.STATE ? reaction.base() : null, baseCap);
        }
        if (RecipeGraph.hasSingleCraftingSlot(id)) {
            return new Choice(Kind.EXTRACT, null, baseCap);
        }
        if (RecipeGraph.multiKind(id)) {
            return new Choice(Kind.COMPOSITE, null, 0);
        }
        if (RecipeGraph.derived(id)) {
            boolean contraction = singleKindInput(id);
            return new Choice(contraction ? Kind.EXTRACT : Kind.FORM, null, baseCap);
        }
        if (pureMaterial(id)) {
            return new Choice(Kind.FORM, null, Math.min(baseCap <= 0 ? 2 : baseCap, 2));
        }
        if (LootSourceHolder.isWorldObtainable(id) || LootSourceHolder.isEntityDrop(id)
                || SourceHolder.has(id) || Composites.applied(id)) {
            return new Choice(Kind.SUBSTANCE, null, baseCap);
        }
        return new Choice(Kind.UNSOURCED, null, baseCap);
    }

    private static boolean singleKindInput(ResourceLocation id) {
        Set<String> kinds = new HashSet<>();
        for (RecipeGraph.Edge edge : RecipeGraph.primaryEdges(id)) {
            for (RecipeGraph.Slot slot : edge.slots()) {
                if (slot.candidates().isEmpty()) {
                    continue;
                }
                kinds.add(MaterialIdentity.of(slot.candidates().getFirst()));
            }
            break;
        }
        return kinds.size() == 1;
    }

    public static int capOf(Choice choice, ResourceLocation target, int baseCap) {
        return switch (choice.kind()) {
            case COMPOSITE, CONTENT, STATE -> 0;
            case ANCHOR, FORM -> pureMaterial(target)
                    ? Math.min(choice.cap() <= 0 ? 2 : choice.cap(), 2)
                    : choice.cap();
            default -> pureMaterial(target) ? Math.min(baseCap <= 0 ? 2 : baseCap, 2) : baseCap;
        };
    }

    public static boolean mineralSource(ResourceLocation target) {
        String key = target.toString();
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(target)) {
            if (edge.slots().size() != 1 || edge.selfReferential()) {
                continue;
            }
            for (ResourceLocation input : edge.slots().getFirst().candidates()) {
                Bundle ore = BundleHolder.bundleOf(input);
                if (ore != null && !ore.single() && ore.fractions().containsKey(key)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean pureMaterial(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        for (var tag : item.builtInRegistryHolder().tags().toList()) {
            ResourceLocation tagId = tag.location();
            if (!tagId.getNamespace().equals("c")) {
                continue;
            }
            String path = tagId.getPath();
            if (path.startsWith("ingots/") || path.startsWith("nuggets/") || path.startsWith("gems/")
                    || path.startsWith("dusts/") || path.startsWith("raw_materials/")
                    || path.startsWith("storage_blocks/")) {
                return true;
            }
        }
        return false;
    }

    public enum Kind {
        SUBSTANCE,
        FORM,
        COMPOSITE,
        EXTRACT,
        CONTENT,
        ANCHOR,
        VARIANT,
        STATE,
        UNSOURCED
    }

    public record Choice(Kind kind, ResourceLocation source, int cap) {
    }
}
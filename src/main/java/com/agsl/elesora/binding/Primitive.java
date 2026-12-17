package com.agsl.elesora.binding;

import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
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

    public static List<ElementCount> reshape(ElementTable table, ResourceLocation target,
                                             List<ElementCount> composition) {
        if (composition == null || composition.isEmpty()) {
            return composition;
        }
        List<ElementCount> result = composition;
        String rawClass = rawMaterialClass(target);
        if (rawClass == null && mineralSource(target)) {
            rawClass = target.toString();
        }
        if (rawClass == null && Anchors.anchored(target)) {
            rawClass = Anchors.originOf(target) + ":" + target.getPath();
        }
        if (rawClass != null) {
            result = rawShape(table, rawClass, result);
        }
        return List.copyOf(result);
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

    private static List<ElementCount> rawShape(ElementTable table, String rawClass,
                                               List<ElementCount> composition) {
        int primary = Math.floorMod(rawClass.hashCode(), table.elements().size());
        List<ElementCount> shaped = new ArrayList<>();
        shaped.add(new ElementCount(primary, 2));
        ElementCount runner = null;
        for (ElementCount count : composition) {
            if (count.elementIndex() != primary && (runner == null || count.count() > runner.count())) {
                runner = count;
            }
        }
        if (runner != null) {
            shaped.add(new ElementCount(runner.elementIndex(), 1));
        }
        shaped.sort(Comparator.comparingInt(ElementCount::elementIndex));
        return shaped;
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

    private static String rawMaterialClass(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().tags()
                .map(tag -> tag.location())
                .filter(tag -> tag.getNamespace().equals("c") && tag.getPath().startsWith("raw_materials/"))
                .map(tag -> tag.getPath().substring("raw_materials/".length()))
                .sorted().findFirst().orElse(null);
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
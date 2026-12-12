package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class Primitive {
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

    private Primitive() {
    }

    public static Choice of(ResourceLocation id, int baseCap) {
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
            if ("coating".equals(reaction.kind())) {
                return new Choice(Kind.COMPOSITE, null, baseCap);
            }
            return new Choice(Kind.STATE, reaction.base(), baseCap);
        }
        ContainerView.Content content = ContainerView.of(id);
        if (content.present()) {
            return new Choice(Kind.CONTENT, null, baseCap);
        }
        if (Anchors.anchored(id)) {
            return new Choice(Kind.ANCHOR, null, 2);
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
        String kind = null;
        Set<String> kinds = new HashSet<>();
        for (RecipeGraph.Edge edge : RecipeGraph.primaryEdges(id)) {
            for (RecipeGraph.Slot slot : edge.slots()) {
                if (slot.candidates().isEmpty()) {
                    continue;
                }
                String candidate = MaterialKey.of(slot.candidates().get(0)).id();
                kinds.add(candidate);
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
        ContainerView.Content content = ContainerView.of(target);
        if (content.present()) {
            result = contentShape(table, content, result);
        }
        String rawClass = rawMaterialClass(target);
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

    private static List<ElementCount> contentShape(ElementTable table, ContainerView.Content content,
                                                   List<ElementCount> composition) {
        int size = composition.size();
        int slot = Math.floorMod(content.hash(), size);
        int elements = Math.max(1, table.elements().size());
        int replacement = Math.floorMod(content.hash() / Math.max(1, size), elements);
        List<ElementCount> shaped = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            ElementCount count = composition.get(i);
            int element = i == slot ? replacement : count.elementIndex();
            boolean duplicate = false;
            for (ElementCount other : shaped) {
                if (other.elementIndex() == element) {
                    duplicate = true;
                    break;
                }
            }
            shaped.add(duplicate
                    ? new ElementCount(count.elementIndex(), count.count() + 1)
                    : new ElementCount(element, count.count()));
        }
        return shaped;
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
        shaped.sort((left, right) -> Integer.compare(left.elementIndex(), right.elementIndex()));
        return shaped;
    }

    private static String rawMaterialClass(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == null) {
            return null;
        }
        for (var tag : item.builtInRegistryHolder().tags().toList()) {
            ResourceLocation tagId = tag.location();
            if (tagId.getNamespace().equals("c") && tagId.getPath().startsWith("raw_materials/")) {
                return tagId.getPath().substring("raw_materials/".length());
            }
        }
        return null;
    }

    private static boolean pureMaterial(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == null) {
            return false;
        }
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
}
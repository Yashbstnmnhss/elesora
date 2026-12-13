package com.agsl.elesora.content;

import com.mojang.serialization.MapCodec;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.agsl.elesora.Elesora;

public final class PredicateConditions {
    public static final DeferredRegister<LootItemConditionType> TYPES =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, Elesora.MODID);

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> ITEM =
            TYPES.register("item", () -> new LootItemConditionType(ItemCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> TAG =
            TYPES.register("tag", () -> new LootItemConditionType(TagCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> ITEM_ID =
            TYPES.register("item_id", () -> new LootItemConditionType(ItemIdCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> IS_CONTAINER =
            TYPES.register("is_container", () -> new LootItemConditionType(ContainerCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> IS_ANCHOR =
            TYPES.register("is_anchor", () -> new LootItemConditionType(AnchorCondition.CODEC));

    private PredicateConditions() {
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    public record ItemCondition(ItemPredicate predicate) implements LootItemCondition {
        public static final MapCodec<ItemCondition> CODEC =
                ItemPredicate.CODEC.fieldOf("predicate")
                        .xmap(ItemCondition::new, ItemCondition::predicate);

        @Override
        public LootItemConditionType getType() {
            return ITEM.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty() && predicate.test(stack);
        }
    }

    public record ContainerCondition() implements LootItemCondition {
        public static final MapCodec<ContainerCondition> CODEC =
                MapCodec.unit(ContainerCondition::new);

        @Override
        public LootItemConditionType getType() {
            return IS_CONTAINER.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            return com.agsl.elesora.binding.view.ContainerView
                    .of(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))
                    .present();
        }
    }

    public record AnchorCondition() implements LootItemCondition {
        public static final MapCodec<AnchorCondition> CODEC =
                MapCodec.unit(AnchorCondition::new);

        @Override
        public LootItemConditionType getType() {
            return IS_ANCHOR.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            return com.agsl.elesora.binding.Anchors
                    .anchored(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
    }

    public record ItemIdCondition(net.minecraft.resources.ResourceLocation id)
            implements LootItemCondition {
        public static final MapCodec<ItemIdCondition> CODEC =
                net.minecraft.resources.ResourceLocation.CODEC.fieldOf("id")
                        .xmap(ItemIdCondition::new, ItemIdCondition::id);

        @Override
        public LootItemConditionType getType() {
            return ITEM_ID.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty()
                    && id.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getKey(stack.getItem()));
        }
    }

    public record TagCondition(TagKey<Item> tag) implements LootItemCondition {
        public static final MapCodec<TagCondition> CODEC =
                TagKey.codec(Registries.ITEM).fieldOf("tag")
                        .xmap(TagCondition::new, TagCondition::tag);

        @Override
        public LootItemConditionType getType() {
            return TAG.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty() && stack.is(tag);
        }
    }
}

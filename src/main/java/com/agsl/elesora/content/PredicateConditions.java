package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.Anchors;
import com.agsl.elesora.binding.view.ContainerView;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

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

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> TARGET_TAG =
            TYPES.register("target_tag", () -> new LootItemConditionType(TargetTagCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> LACKS_TAG =
            TYPES.register("lacks_tag", () -> new LootItemConditionType(LacksTagCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> BLOCK_ITEM =
            TYPES.register("block_item", () -> new LootItemConditionType(BlockItemCondition.CODEC));

    private static final Codec<TagKey<Item>> ITEM_TAG = Codec.STRING.xmap(
            value -> TagKey.create(Registries.ITEM, ResourceLocation.parse(
                    value.startsWith("#") ? value.substring(1) : value)),
            tag -> tag.location().toString());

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
            return ContainerView.of(BuiltInRegistries.ITEM.getKey(stack.getItem())).present();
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
            return Anchors.anchored(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
    }

    public record ItemIdCondition(ResourceLocation id) implements LootItemCondition {
        public static final MapCodec<ItemIdCondition> CODEC =
                ResourceLocation.CODEC.fieldOf("id")
                        .xmap(ItemIdCondition::new, ItemIdCondition::id);

        @Override
        public LootItemConditionType getType() {
            return ITEM_ID.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty()
                    && id.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
    }

    public record TagCondition(TagKey<Item> tag) implements LootItemCondition {
        public static final MapCodec<TagCondition> CODEC =
                ITEM_TAG.fieldOf("tag").xmap(TagCondition::new, TagCondition::tag);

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

    public record TargetTagCondition(TagKey<Item> tag) implements LootItemCondition {
        public static final MapCodec<TargetTagCondition> CODEC =
                ITEM_TAG.fieldOf("tag").xmap(TargetTagCondition::new, TargetTagCondition::tag);

        @Override
        public LootItemConditionType getType() {
            return TARGET_TAG.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty() && stack.is(tag);
        }
    }

    public record BlockItemCondition() implements LootItemCondition {
        public static final MapCodec<BlockItemCondition> CODEC = MapCodec.unit(BlockItemCondition::new);

        @Override
        public LootItemConditionType getType() {
            return BLOCK_ITEM.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem;
        }
    }

    public record LacksTagCondition(TagKey<Item> tag) implements LootItemCondition {
        public static final MapCodec<LacksTagCondition> CODEC =
                ITEM_TAG.fieldOf("tag").xmap(LacksTagCondition::new, LacksTagCondition::tag);

        @Override
        public LootItemConditionType getType() {
            return LACKS_TAG.get();
        }

        @Override
        public boolean test(LootContext context) {
            ItemStack stack = context.getParamOrNull(LootContextParams.TOOL);
            return stack != null && !stack.isEmpty() && !stack.is(tag);
        }
    }
}

package com.agsl.elesora.binding.view;

import java.util.Map;
import java.util.Optional;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

public final class ContainerView {
    public record Content(String shell, ResourceLocation shellId, String content, int hash) {
        public boolean present() {
            return content != null;
        }
    }

    private record Extracted(String name, int hash) {
    }

    @FunctionalInterface
    private interface Reader {
        Extracted read(ContainerViewSpec spec, ItemStack stack, ResourceLocation id);
    }

    @FunctionalInterface
    private interface Matcher {
        boolean matches(ContainerViewSpec spec, Item item);
    }

    public static final Content NONE = new Content(null, null, null, 0);
    private static final int SEED = 17;

    private static final Map<String, Reader> READERS = Map.of(
            "fluid", ContainerView::fluid,
            "potion", ContainerView::potion,
            "component", ContainerView::component);

    private static final Map<String, Matcher> MATCHERS = Map.of(
            "tag", ContainerView::tagged,
            "component", ContainerView::componentTag);

    private ContainerView() {
    }

    public static Content of(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == null) {
            return NONE;
        }
        for (ContainerViewSpec spec : ContainerViewSpec.Holder.all()) {
            if (!MATCHERS.getOrDefault(spec.selector(), ContainerView::item).matches(spec, item)) {
                continue;
            }
            Extracted extracted = READERS.getOrDefault(spec.reader(), ContainerView::literal)
                    .read(spec, item.getDefaultInstance(), id);
            if (extracted == null) {
                return NONE;
            }
            return new Content("shell", spec.shell(), extracted.name(),
                    extracted.hash() * 31 + id.hashCode());
        }
        return NONE;
    }

    private static boolean tagged(ContainerViewSpec spec, Item item) {
        ResourceLocation tag = ResourceLocation.tryParse(spec.target().replace("#", ""));
        return tag != null && item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tag));
    }

    private static boolean componentTag(ContainerViewSpec spec, Item item) {
        ResourceLocation id = ResourceLocation.tryParse(spec.target());
        DataComponentType<?> type = id == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.get(id);
        return type != null && item.getDefaultInstance().has(type);
    }

    private static boolean item(ContainerViewSpec spec, Item item) {
        return spec.target().equals(item.builtInRegistryHolder().key().location().toString());
    }

    private static Extracted literal(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        String name = spec.name() != null ? spec.name()
                : spec.reader().equals("item") ? id.getPath() : spec.reader();
        return new Extracted(name, SEED);
    }

    private static Extracted fluid(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        Optional<FluidStack> contained = FluidUtil.getFluidContained(stack);
        if (contained.isEmpty()) {
            return null;
        }
        ResourceLocation fluid = BuiltInRegistries.FLUID.getKey(contained.get().getFluid());
        if (fluid == null || fluid.getPath().equals("empty")) {
            return null;
        }
        return new Extracted(fluid.getPath(), fluid.hashCode() * 31 + id.hashCode());
    }

    private static Extracted potion(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion == null) {
            return null;
        }
        String name = id.getPath();
        int hash = SEED;
        if (potion.potion().isPresent()) {
            ResourceLocation potionId = potion.potion().get().unwrapKey()
                    .map(key -> key.location()).orElse(null);
            if (potionId != null) {
                name = potionId.getPath();
                hash = potionId.hashCode();
            }
        }
        for (var effect : potion.getAllEffects()) {
            hash = hash * 31 + effect.hashCode();
        }
        return new Extracted(name, hash);
    }

    private static Extracted component(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        ResourceLocation componentId = ResourceLocation.tryParse(spec.component() == null
                ? spec.target() : spec.component());
        DataComponentType<?> type = componentId == null
                ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.get(componentId);
        Object value = type == null ? null : stack.get(type);
        return new Extracted(id.getPath(), value == null ? SEED : value.hashCode());
    }
}

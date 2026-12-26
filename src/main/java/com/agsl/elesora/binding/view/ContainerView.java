package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.PotionContentRules;
import com.agsl.elesora.binding.Predicates;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.Set;

public final class ContainerView {
    public static final Content NONE = new Content(null, null, null);
    private static final Map<String, Reader> READERS = Map.of(
            "fluid", ContainerView::fluid,
            "potion", ContainerView::potion,
            "item", ContainerView::item);

    private ContainerView() {
    }

    public static Content of(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == null) {
            return NONE;
        }
        for (ContainerViewSpec spec : ContainerViewSpec.Holder.all()) {
            if (!Predicates.test(spec.predicate(), id)) {
                continue;
            }
            String content = READERS.getOrDefault(spec.reader(), ContainerView::literal)
                    .read(spec, item.getDefaultInstance(), id);
            if (content == null) {
                return NONE;
            }
            return new Content("shell", spec.shell(), content, spec.additives(), spec.contentOnlyAdditives(), spec.portions());
        }
        FoodSystem.Content food = FoodSystem.content(id);
        if (food != null) {
            return new Content("shell", food.shell(), food.content());
        }
        return NONE;
    }

    public static boolean hasReader(ResourceLocation id, String reader) {
        for (ContainerViewSpec spec : ContainerViewSpec.Holder.all()) {
            if (Predicates.test(spec.predicate(), id)) {
                return reader.equals(spec.reader());
            }
        }
        return false;
    }

    public static ResourceLocation shellOf(ResourceLocation id) {
        for (ContainerViewSpec spec : ContainerViewSpec.Holder.all()) {
            if (Predicates.test(spec.predicate(), id)) {
                return spec.shell();
            }
        }
        FoodSystem.Content food = FoodSystem.content(id);
        return food == null ? null : food.shell();
    }

    public static List<ResourceLocation> itemsForShell(ResourceLocation shellId, String reader) {
        var items = new TreeSet<ResourceLocation>();
        for (ContainerViewSpec spec : ContainerViewSpec.Holder.all()) {
            if (!spec.shell().equals(shellId) || !reader.equals(spec.reader())
                    && !("fluid".equals(reader) && spec.fluidCarrier())) {
                continue;
            }
            for (ResourceLocation id : BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
                if (Predicates.test(spec.predicate(), id)) {
                    items.add(id);
                }
            }
        }
        return List.copyOf(items);
    }

    private static String literal(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        return spec.name() != null ? spec.name() : spec.reader();
    }

    private static String item(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        return id.getPath();
    }

    private static String fluid(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        Optional<FluidStack> contained = FluidUtil.getFluidContained(stack);
        if (contained.isEmpty()) {
            return null;
        }
        ResourceLocation fluid = BuiltInRegistries.FLUID.getKey(contained.get().getFluid());
        if (fluid == null || fluid.getPath().equals("empty")) {
            return null;
        }
        return fluid.getPath();
    }

    private static String potion(ContainerViewSpec spec, ItemStack stack, ResourceLocation id) {
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion == null) {
            return null;
        }
        List<String> effects = new ArrayList<>();
        for (var effect : potion.getAllEffects()) {
            effect.getEffect().unwrapKey()
                    .map(key -> key.location().toString())
                    .ifPresent(effects::add);
        }
        effects.sort(String::compareTo);
        return PotionContentRules.contentFor(effects);
    }

    @FunctionalInterface
    private interface Reader {
        String read(ContainerViewSpec spec, ItemStack stack, ResourceLocation id);
    }

    public record Content(String shell, ResourceLocation shellId, String content, List<ResourceLocation> additives, Set<ResourceLocation> contentOnlyAdditives, int portions) {
        public Content(String shell, ResourceLocation shellId, String content) {
            this(shell, shellId, content, List.of(), Set.of(), 1);
        }

        public Content {
            additives = List.copyOf(additives);
            contentOnlyAdditives = Set.copyOf(contentOnlyAdditives);
            if (portions < 1 || portions > 64) {
                throw new IllegalArgumentException("invalid content portions");
            }
        }
        public boolean present() {
            return content != null;
        }
    }
}

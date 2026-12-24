package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.form.FormItem;
import com.agsl.elesora.materialize.liquid.CompoundSampleItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Elesora.MODID);
    private static final Map<ResourceLocation, DeferredItem<FormItem>> FORM_ITEMS = new LinkedHashMap<>();

    public static final DeferredItem<Item> ELEBOOK = ITEMS.registerSimpleItem("elebook",
            new Item.Properties().stacksTo(1));

    public static final DeferredItem<CompoundSampleItem> COMPOUND_SAMPLE =
            ITEMS.register("compound_sample",
                    () -> new CompoundSampleItem(new Item.Properties().stacksTo(16)));

    public static final DeferredItem<MilkBucketItem> MILK_BUCKET =
            ITEMS.register("milk_bucket", () -> new MilkBucketItem(
                    new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));

    static {
        for (String form : List.of("raw", "nugget", "dust", "gem", "ingot", "plate", "rod", "brick", "shard")) {
            ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form);
            FORM_ITEMS.put(formId, ITEMS.register("form_" + form,
                    () -> new FormItem(formId, new Item.Properties())));
        }
    }

    private ModItems() {
    }

    public static Item formItem(ResourceLocation formId) {
        DeferredItem<FormItem> item = FORM_ITEMS.get(formId);
        return item == null ? null : item.get();
    }

    public static Item[] formItems() {
        return FORM_ITEMS.values().stream().map(DeferredItem::get).toArray(Item[]::new);
    }

    public static Map<ResourceLocation, DeferredItem<FormItem>> formHolders() {
        return Collections.unmodifiableMap(FORM_ITEMS);
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}

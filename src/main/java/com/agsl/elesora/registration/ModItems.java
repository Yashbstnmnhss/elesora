package com.agsl.elesora.registration;

import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.agsl.elesora.Elesora;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Elesora.MODID);
    public static final DeferredItem<Item> DEBUG_ANALYZER = ITEMS.registerSimpleItem("debug_analyzer", new Item.Properties());
    public static final DeferredItem<Item> ELEBOOK = ITEMS.registerItem("elebook", ElebookItem::new,
            new Item.Properties().stacksTo(1));

    private ModItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}

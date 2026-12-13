package com.agsl.elesora.registration;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.VialItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Elesora.MODID);
    public static final DeferredItem<Item> ELEBOOK = ITEMS.registerSimpleItem("elebook",
            new Item.Properties().stacksTo(1));

    public static final DeferredItem<VialItem> VIAL = ITEMS.register("vial",
            () -> new VialItem(new Item.Properties().stacksTo(1)));

    private ModItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}

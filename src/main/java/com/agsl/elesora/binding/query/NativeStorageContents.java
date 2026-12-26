package com.agsl.elesora.binding.query;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class NativeStorageContents {
    private NativeStorageContents() {}

    public record Stored(String kind,int slot,ResourceLocation item,int count) {}

    public static List<Stored> of(ItemStack stack) {
        if(stack==null || stack.isEmpty()) return List.of();
        var found=new ArrayList<Stored>();
        var container=stack.get(DataComponents.CONTAINER);
        if(container!=null) {
            for(int slot=0;slot<container.getSlots();slot++) {
                var item=container.getStackInSlot(slot);
                if(!item.isEmpty()) found.add(new Stored("container",slot,BuiltInRegistries.ITEM.getKey(item.getItem()),item.getCount()));
            }
        }
        var bundle=stack.get(DataComponents.BUNDLE_CONTENTS);
        if(bundle!=null) {
            int slot=0;
            for(var item:bundle.itemsCopy()) {
                if(!item.isEmpty()) found.add(new Stored("bundle",slot,BuiltInRegistries.ITEM.getKey(item.getItem()),item.getCount()));
                slot++;
            }
        }
        return List.copyOf(found);
    }
}

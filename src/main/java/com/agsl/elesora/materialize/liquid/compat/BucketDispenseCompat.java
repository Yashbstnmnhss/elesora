package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

public final class BucketDispenseCompat {
    private BucketDispenseCompat() {
    }

    public static boolean handles(ItemStack stack) {
        return anchorFor(stack) != null;
    }

    public static ItemStack pickup(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !FluidServerRuntime.active(level)) {
            return ItemStack.EMPTY;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return ItemStack.EMPTY;
        }
        FluidContent content = FluidServerRuntime.cell(level, pos);
        double full = LiquidGeometry.fullVolume();
        if (content.empty() || VolumeModel.volume(table, content) < full - 1.0e-9) {
            return ItemStack.EMPTY;
        }
        Item item = bucketItem(table, content);
        if (item == null) {
            return ItemStack.EMPTY;
        }
        FluidServerRuntime.commit(level, Map.of(pos, FluidContent.EMPTY));
        ItemStack result = new ItemStack(item);
        result.set(ElesoraComponents.CONTENT_CELL.get(),
                new ContentCell(full, content.amounts(), content.temperature()));
        return result;
    }

    public static boolean place(ServerLevel level, BlockPos pos, ItemStack container) {
        if (level == null || pos == null || container == null || container.isEmpty()
                || !FluidServerRuntime.active(level)) {
            return false;
        }
        FluidRules.Anchor anchor = anchorFor(container);
        if (anchor == null) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return false;
        }
        FluidContent incoming = contentFor(table, container, anchor);
        if (incoming.empty()) {
            return false;
        }
        double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
        if (!(capacity > 0.0)) {
            return false;
        }
        FluidContent current = FluidServerRuntime.cell(level, pos);
        double incomingVolume = VolumeModel.volume(table, incoming);
        if (VolumeModel.volume(table, current) + incomingVolume > capacity + 1.0e-9) {
            return false;
        }
        FluidContent next = LiquidTransfer.credit(table, current, incoming, capacity);
        if (next == null) {
            return false;
        }
        FluidServerRuntime.commit(level, Map.of(pos, next));
        boolean hot = FluidProperties.of(table, incoming).hot();
        level.playSound(null, pos, hot ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY,
                SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    private static FluidContent contentFor(ElementTable table, ItemStack container,
                                           FluidRules.Anchor anchor) {
        ContentCell stored = container.get(ElesoraComponents.CONTENT_CELL.get());
        if (stored != null && !stored.empty()) {
            return new FluidContent(stored.moles(), stored.temperature());
        }
        ResourceLocation itemId = ResourceLocation.tryParse(anchor.item());
        if (itemId == null) {
            return FluidContent.EMPTY;
        }
        CompositionData species = WaterSpecies.fromItem(itemId, table);
        if (species.empty()) {
            return FluidContent.EMPTY;
        }
        return WorldgenWaterBaseline.sourceCell(table, species, anchor.temperature(),
                LiquidGeometry.fullVolume());
    }

    private static Item bucketItem(ElementTable table, FluidContent content) {
        FluidRules.Anchor anchor = FluidRules.get().anchor(
                FluidProperties.of(table, content).hot() ? "hot" : "neutral");
        if (anchor == null) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(anchor.item());
        return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    private static FluidRules.Anchor anchorFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        FluidRules rules = FluidRules.get();
        for (String role : new String[]{"neutral", "hot"}) {
            FluidRules.Anchor anchor = rules.anchor(role);
            if (anchor == null) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(anchor.item());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null && stack.getItem() == item) {
                return anchor;
            }
        }
        return null;
    }
}

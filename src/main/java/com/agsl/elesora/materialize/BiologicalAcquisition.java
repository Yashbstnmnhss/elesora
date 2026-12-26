package com.agsl.elesora.materialize;

import com.agsl.elesora.binding.LootSourceHolder;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.content.ElesoraComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** Actual native output observation, not an individual chemical ledger. */
public record BiologicalAcquisition(long worldIdentity, String action, ResourceLocation source) {
    public BiologicalAcquisition {
        if (source == null || !java.util.Set
                .of("shear", "hive_comb", "hive_honey", "death_drop", "crop_harvest", "crop_early_drop")
                .contains(action))
            throw new IllegalArgumentException("Invalid biological acquisition");
    }

    public static final Codec<BiologicalAcquisition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("world").forGetter(BiologicalAcquisition::worldIdentity),
            Codec.STRING.fieldOf("action").forGetter(BiologicalAcquisition::action),
            ResourceLocation.CODEC.fieldOf("source").forGetter(BiologicalAcquisition::source))
            .apply(i, BiologicalAcquisition::new));
    public static final StreamCodec<FriendlyByteBuf, BiologicalAcquisition> STREAM_CODEC = StreamCodec
            .of((buf, value) -> {
                buf.writeLong(value.worldIdentity);
                buf.writeUtf(value.action, 32);
                buf.writeResourceLocation(value.source);
            }, buf -> new BiologicalAcquisition(buf.readLong(), buf.readUtf(32), buf.readResourceLocation()));

    public String observation() {
        return action + "|" + source + "|binding=" + worldIdentity;
    }

    private static void mark(Level level, ItemStack stack, String action, ResourceLocation source) {
        if (!(level instanceof ServerLevel server) || stack.isEmpty()
                || stack.has(ElesoraComponents.BIOLOGICAL_ACQUISITION.get()))
            return;
        var snapshot = BindingSavedData.get(server.getServer().overworld());
        if (snapshot.hasSnapshot())
            stack.set(ElesoraComponents.BIOLOGICAL_ACQUISITION.get(),
                    new BiologicalAcquisition(snapshot.witnessFingerprint(), action, source));
    }

    public static void sheep(Sheep sheep, ItemStack result) {
        if (result.is(ItemTags.WOOL))
            mark(sheep.level(), result, "shear", BuiltInRegistries.ENTITY_TYPE.getKey(sheep.getType()));
    }

    public static ItemStack hive(Level level, BlockPos pos, ItemStack output) {
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof BeehiveBlock && state.getValue(BeehiveBlock.HONEY_LEVEL) >= 5
                && (output.is(Items.HONEYCOMB) || output.is(Items.HONEY_BOTTLE)))
            mark(level, output, output.is(Items.HONEYCOMB) ? "hive_comb" : "hive_honey",
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        return output;
    }

    public static void crop(net.neoforged.neoforge.event.level.BlockDropsEvent event) {
        var state = event.getState();
        var block = state.getBlock();
        boolean mature;
        if (block instanceof net.minecraft.world.level.block.CropBlock crop)
            mature = crop.isMaxAge(state);
        else if (block instanceof net.minecraft.world.level.block.NetherWartBlock)
            mature = state.getValue(
                    net.minecraft.world.level.block.NetherWartBlock.AGE) == net.minecraft.world.level.block.NetherWartBlock.MAX_AGE;
        else if (block instanceof net.minecraft.world.level.block.CocoaBlock)
            mature = state.getValue(
                    net.minecraft.world.level.block.CocoaBlock.AGE) == net.minecraft.world.level.block.CocoaBlock.MAX_AGE;
        else
            return;
        var source = BuiltInRegistries.BLOCK.getKey(block);
        for (var drop : event.getDrops()) {
            var stack = drop.getItem().copy();
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (com.agsl.elesora.binding.query.CompositionStore.identityOf(id).filter(
                    value -> value.traits().values().containsKey(ResourceLocation.parse("elesora:biological_organ")))
                    .isPresent()) {
                mark(event.getLevel(), stack, mature ? "crop_harvest" : "crop_early_drop", source);
                drop.setItem(stack);
            }
        }
    }

    public static void death(LivingDropsEvent event) {
        var entity = event.getEntity();
        var type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        for (var drop : event.getDrops()) {
            var stack = drop.getItem();
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            // Do not confuse arbitrary carried gear with biological output.
            if (LootSourceHolder.sourceEntitiesOf(id).contains(type)
                    && com.agsl.elesora.binding.query.CompositionStore.identityOf(id).filter(value -> value.traits()
                            .values().containsKey(ResourceLocation.parse("elesora:biological_organ"))).isPresent()) {
                var copy = stack.copy();
                mark(entity.level(), copy, "death_drop", type);
                drop.setItem(copy);
            }
        }
    }
}

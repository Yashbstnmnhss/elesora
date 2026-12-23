package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

public final class CauldronCompat {
    private CauldronCompat() {
    }

    public static InteractionResult use(ServerLevel level, BlockPos pos, Player player,
                                        InteractionHand hand) {
        if (level == null || pos == null || player == null || hand == null) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return InteractionResult.PASS;
        }
        BlockState state = level.getBlockState(pos);
        if (!CauldronWater.isWaterCauldron(state)) {
            return InteractionResult.PASS;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return InteractionResult.PASS;
        }
        if (held.is(Items.GLASS_BOTTLE)) {
            return fillBottle(level, pos, player, hand, held, table);
        }
        if (held.is(Items.POTION)) {
            PotionContents contents = held.get(DataComponents.POTION_CONTENTS);
            if (contents != null && contents.is(Potions.WATER)) {
                return emptyBottle(level, pos, player, hand, held, table);
            }
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult fillBottle(ServerLevel level, BlockPos pos, Player player,
                                                InteractionHand hand, ItemStack held,
                                                ElementTable table) {
        FluidContent content = FluidServerRuntime.cell(level, pos);
        double volume = VolumeModel.volume(table, content);
        double unit = CauldronWater.unit();
        if (volume + 1.0e-9 < unit) {
            return InteractionResult.CONSUME;
        }
        LiquidTransfer.Split split = LiquidTransfer.split(table, content, unit);
        if (split.portion().empty()) {
            return InteractionResult.CONSUME;
        }
        FluidServerRuntime.commit(level, Map.of(pos, split.remaining()));
        ItemStack result = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, result));
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult emptyBottle(ServerLevel level, BlockPos pos, Player player,
                                                 InteractionHand hand, ItemStack held,
                                                 ElementTable table) {
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            return InteractionResult.PASS;
        }
        FluidContent current = FluidServerRuntime.cell(level, pos);
        double full = LiquidGeometry.fullVolume();
        double unit = CauldronWater.unit();
        if (VolumeModel.volume(table, current) + unit > full + 1.0e-9) {
            return InteractionResult.CONSUME;
        }
        double temperature = FluidRules.get().anchor("neutral") == null
                ? 300.0 : FluidRules.get().anchor("neutral").temperature();
        FluidContent portion = WorldgenWaterBaseline.sourceCell(table, water, temperature, unit);
        if (portion.empty()) {
            return InteractionResult.PASS;
        }
        FluidContent next = LiquidTransfer.credit(table, current, portion, full);
        if (next == null) {
            return InteractionResult.CONSUME;
        }
        FluidServerRuntime.commit(level, Map.of(pos, next));
        player.setItemInHand(hand, ItemUtils.createFilledResult(held, player,
                new ItemStack(Items.GLASS_BOTTLE)));
        level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }
}

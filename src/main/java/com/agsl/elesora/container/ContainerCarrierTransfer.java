package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCarrier;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ContainerCarrierTransfer {
    public static final TagKey<Item> CARRIER = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "container_carrier"));
    private static final double EPS = 1.0e-9;

    private ContainerCarrierTransfer() {
    }

    public static ItemInteractionResult apply(ContainerStateBlockEntity container,
                                              ItemStack stack, Player player) {
        if (!(container.getLevel() instanceof ServerLevel server) || server.isClientSide) {
            return ItemInteractionResult.FAIL;
        }
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        ContentCell carried = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (carried != null && !carried.empty()) {
            return deposit(server, container, stack, carried, player);
        }
        if (!compatible(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (hasContent(stack)) {
            return refuse(player, "carrier not empty");
        }
        return withdraw(server, container, stack, player);
    }

    private static ItemInteractionResult deposit(ServerLevel server,
                                                 ContainerStateBlockEntity container,
                                                 ItemStack stack, ContentCell carried,
                                                 Player player) {
        if (!container.cell().empty()) {
            return refuse(player, "container not empty");
        }
        double capacity = container.capacity();
        if (capacity <= 0.0) {
            return refuse(player, "container has no capacity");
        }
        if (carried.volume() > capacity + EPS) {
            return refuse(player, "cell exceeds container capacity");
        }
        BlockPos pos = container.getBlockPos();
        container.setCell(carried);
        ContentField.get(server).put(pos, carried);
        LiquidFieldManager.sync(server, pos);
        stack.remove(ElesoraComponents.CONTENT_CELL.get());
        stack.remove(ElesoraComponents.COMPOSITION.get());
        sound(server, pos, SoundEvents.BOTTLE_EMPTY);
        if (player != null) {
            player.sendSystemMessage(Component.translatable("elesora.container.deposited"));
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult withdraw(ServerLevel server,
                                                  ContainerStateBlockEntity container,
                                                  ItemStack stack, Player player) {
        if (container.capacity() <= 0.0) {
            return refuse(player, "container has no capacity");
        }
        ContentCell stored = ContainerStateSavedData.get(server).state(container.spaceId());
        if (stored.empty()) {
            return refuse(player, "container is empty");
        }
        BlockPos pos = container.getBlockPos();
        container.setCell(ContentCell.EMPTY);
        ContentField.get(server).put(pos, ContentCell.EMPTY);
        LiquidFieldManager.sync(server, pos);
        stack.set(ElesoraComponents.CONTENT_CELL.get(), stored);
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(stored));
        sound(server, pos, SoundEvents.BOTTLE_FILL);
        if (player != null) {
            player.sendSystemMessage(Component.translatable("elesora.container.withdrawn"));
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult refuse(Player player, String reason) {
        if (player != null) {
            player.sendSystemMessage(Component.translatable("elesora.container.refuse", reason));
        }
        return ItemInteractionResult.CONSUME;
    }

    private static boolean compatible(ItemStack stack) {
        if (stack.getItem() instanceof ContentCarrier) {
            return true;
        }
        return stack.getItem().builtInRegistryHolder().is(CARRIER);
    }

    private static boolean hasContent(ItemStack stack) {
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (cell != null && !cell.empty()) {
            return true;
        }
        var sample = stack.get(ElesoraComponents.COMPOSITION.get());
        return sample != null && !sample.empty();
    }

    private static void sound(ServerLevel server, BlockPos pos, SoundEvent event) {
        server.playSound(null, pos, event, SoundSource.BLOCKS, 1.0F, 1.0F);
    }
}

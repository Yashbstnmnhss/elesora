package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.CarrierExchange;
import com.agsl.elesora.materialize.liquid.ContentCarrier;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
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

    private ContainerCarrierTransfer() {
    }

    public static ItemInteractionResult apply(ContainerStateBlockEntity container,
                                              ItemStack stack, Player player) {
        if (!(container.getLevel() instanceof ServerLevel server) || server.isClientSide) {
            return ItemInteractionResult.FAIL;
        }
        return container.carrierGuard().run(() -> transfer(server, container, stack, player),
                ItemInteractionResult.CONSUME);
    }

    private static ItemInteractionResult transfer(ServerLevel server, ContainerStateBlockEntity container,
                                                   ItemStack stack, Player player) {
        if (stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return ItemInteractionResult.FAIL;
        }
        ContentCell carried = stack.get(ElesoraComponents.CONTENT_CELL.get());
        CarrierTransferPhases.Gate gate = CarrierTransferPhases.gate(
                stack.isEmpty(), carried != null && !carried.empty(),
                compatible(stack), hasContent(stack));
        return switch (gate) {
            case PASS -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            case REFUSE_NOT_EMPTY -> refuse(player, "carrier not empty");
            case DEPOSIT -> deposit(server, container, stack, carried, player);
            case WITHDRAW -> withdraw(server, container, stack, player);
        };
    }

    private static ItemInteractionResult deposit(ServerLevel server,
                                                 ContainerStateBlockEntity container,
                                                 ItemStack stack, ContentCell carried,
                                                 Player player) {
        ContentCell current = container.cell();
        double capacity = container.capacity();
        CarrierTransferPhases.DepositPlan plan = CarrierTransferPhases.planDeposit(
                current.empty(), capacity, carried.volume());
        if (!plan.accepted()) {
            return refuse(player, plan.refusal());
        }
        BlockPos pos = container.getBlockPos();
        if (!commitSafe(carried, stack.get(ElesoraComponents.CONTENT_CELL.get()),
                current, container.cell(), capacity, container.capacity())) {
            return refuse(player, "carrier or container changed");
        }
        container.setCell(carried);
        stack.remove(ElesoraComponents.CONTENT_CELL.get());
        stack.remove(ElesoraComponents.COMPOSITION.get());
        CarrierExchange.put(server, pos, carried);
        container.publishCarrierChange(server);
        sound(server, pos, SoundEvents.BOTTLE_EMPTY);
        if (player != null) {
            player.sendSystemMessage(Component.translatable("elesora.container.deposited"));
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult withdraw(ServerLevel server,
                                                  ContainerStateBlockEntity container,
                                                  ItemStack stack, Player player) {
        double capacity = container.capacity();
        ContentCell stored = capacity <= 0.0 ? ContentCell.EMPTY
                : ContainerStateSavedData.get(server).state(container.spaceId());
        CarrierTransferPhases.WithdrawPlan plan = CarrierTransferPhases.planWithdraw(
                capacity, stored.empty(), stored.volume());
        if (!plan.accepted()) {
            return refuse(player, plan.refusal());
        }
        BlockPos pos = container.getBlockPos();
        ContentCell nowStored = capacity <= 0.0 ? ContentCell.EMPTY
                : ContainerStateSavedData.get(server).state(container.spaceId());
        if (!commitSafe(stored, nowStored, null,
                stack.get(ElesoraComponents.CONTENT_CELL.get()),
                capacity, container.capacity())) {
            return refuse(player, "container or carrier changed");
        }
        var sample = LiquidCarrier.sampleOf(stored);
        container.setCell(ContentCell.EMPTY);
        stack.set(ElesoraComponents.CONTENT_CELL.get(), stored);
        stack.set(ElesoraComponents.COMPOSITION.get(), sample);
        CarrierExchange.clear(server, pos);
        container.publishCarrierChange(server);
        sound(server, pos, SoundEvents.BOTTLE_FILL);
        if (player != null) {
            player.sendSystemMessage(Component.translatable("elesora.container.withdrawn"));
        }
        return ItemInteractionResult.SUCCESS;
    }

    public static boolean commitSafe(ContentCell sourceBefore, ContentCell sourceNow,
                                     ContentCell targetBefore, ContentCell targetNow,
                                     double capacityBefore, double capacityNow) {
        return same(sourceBefore, sourceNow) && same(targetBefore, targetNow)
                && capacityBefore == capacityNow;
    }

    private static boolean same(ContentCell first, ContentCell second) {
        return first == null ? second == null : first.equals(second);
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

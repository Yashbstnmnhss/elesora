package com.agsl.elesora.materialize;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidBucketInteraction;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidExchangeGameTests {
    private FluidExchangeGameTests() {}

    @GameTest(template = "empty", batch = "serial_chunk_receipts")
    public static void chunkAndPlayerRecoverEitherSaveOrder(GameTestHelper helper) {
        var level = helper.getLevel();
        var chunk = level.getChunkAt(helper.absolutePos(new BlockPos(1, 1, 1)));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var type = ElesoraComponents.EXCHANGES.get();
        var previous = chunk.getData(type).copy();
        var personal = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy();
        var held = new ItemStack(Items.HONEYCOMB, 2);
        player.setItemInHand(InteractionHand.OFF_HAND, held);
        var receipt = PlayerFluidExchange.prepare(level, chunk, player, type, held);
        held.shrink(1);
        receipt.commit(held);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, personal);
        held.setCount(2);
        for (int expected : new int[]{1, 2}) {
            if (expected == 2) {
                chunk.setData(type, previous);
            }
            for (int i = 0; i < 2; i++) {
                if (!PlayerFluidExchange.reconcileChunk(level, chunk, player, type)
                        || player.getOffhandItem().getCount() != expected) {
                    helper.fail("Chunk recovery mismatch " + expected);
                    return;
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "serial_fluid_receipts")
    public static void bucketRecoveryChecksEverySlotBeforeChangingEither(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        var species = new CompositionData("sample", CompositionStore.get(ResourceLocation.parse("minecraft:water_bucket")));
        var original = new ContentCell(0.25, Map.of(species, 0.75), 310);
        var checkpoint = FluidCheckpoint.get(level);
        checkpoint.field().put(pos, original);
        var oldWorld = checkpoint.history(player.getStringUUID()).copy();
        var oldPlayer = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy();
        var hand = InteractionHand.OFF_HAND;
        player.setItemInHand(hand, new ItemStack(Items.BUCKET, 2));
        int destination = inventory.getFreeSlot();
        LiquidBucketInteraction.use(level, pos, player, hand);
        if (!checkpoint.field().cell(pos).empty() || player.getItemInHand(hand).getCount() != 1
                || !inventory.getItem(destination).is(Items.WATER_BUCKET)) {
            helper.fail("Stacked bucket did not transfer one unit");
            return;
        }
        var filled = inventory.getItem(destination).copy();
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, oldPlayer);
        player.setItemInHand(hand, new ItemStack(Items.BUCKET, 2));
        inventory.setItem(destination, new ItemStack(Items.STONE));
        if (PlayerFluidExchange.reconcile(level, player) || player.getItemInHand(hand).getCount() != 2
                || !inventory.getItem(destination).is(Items.STONE)) {
            helper.fail("Conflict modified the inventory");
            return;
        }
        inventory.setItem(destination, ItemStack.EMPTY);
        if (!PlayerFluidExchange.reconcile(level, player) || !PlayerFluidExchange.reconcile(level, player)
                || !ItemStack.matches(filled, inventory.getItem(destination))
                || !original.equals(inventory.getItem(destination).get(ElesoraComponents.CONTENT_CELL.get()))
                || player.getItemInHand(hand).getCount() != 1) {
            helper.fail("Stale player did not recover exactly once");
            return;
        }
        checkpoint.record(player.getStringUUID(), oldWorld);
        checkpoint.field().put(pos, original);
        if (!PlayerFluidExchange.reconcile(level, player) || !PlayerFluidExchange.reconcile(level, player)
                || !inventory.getItem(destination).isEmpty() || player.getItemInHand(hand).getCount() != 2) {
            helper.fail("Stale world did not undo delivery exactly once");
            return;
        }
        for (int i = 0; i < inventory.items.size(); i++) {
            inventory.setItem(i, new ItemStack(Items.STONE));
        }
        LiquidBucketInteraction.use(level, pos, player, hand);
        if (!checkpoint.field().cell(pos).equals(original) || player.getItemInHand(hand).getCount() != 2) {
            helper.fail("Full inventory consumed fluid");
            return;
        }
        checkpoint.field().put(pos, ContentCell.EMPTY);
        helper.succeed();
    }
}

package com.agsl.elesora.materialize;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.mojang.authlib.GameProfile;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.LiquidBucketInteraction;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockState originalState = level.getBlockState(pos);
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(124L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
            FluidContent original = WorldgenWaterBaseline.sourceCell(table, water, 310.0, capacity);
            if (original.empty()) {
                helper.fail("reservoir fixture cell missing");
                return;
            }
            FluidServerRuntime.commit(level, Map.of(pos, original));
            var checkpoint = FluidCheckpoint.get(level);
            var oldWorld = checkpoint.history(player.getStringUUID()).copy();
            var oldPlayer = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy();
            InteractionHand hand = InteractionHand.OFF_HAND;
            player.setItemInHand(hand, new ItemStack(Items.BUCKET, 2));
            int destination = inventory.getFreeSlot();
            LiquidBucketInteraction.use(level, pos, player, hand);
            if (!FluidServerRuntime.cell(level, pos).empty()
                    || player.getItemInHand(hand).getCount() != 1
                    || !inventory.getItem(destination).is(Items.WATER_BUCKET)) {
                helper.fail("Stacked bucket did not transfer one unit");
                return;
            }
            var filled = inventory.getItem(destination).copy();
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, oldPlayer);
            player.setItemInHand(hand, new ItemStack(Items.BUCKET, 2));
            inventory.setItem(destination, new ItemStack(Items.STONE));
            if (PlayerFluidExchange.reconcile(level, player)
                    || player.getItemInHand(hand).getCount() != 2
                    || !inventory.getItem(destination).is(Items.STONE)) {
                helper.fail("Conflict modified the inventory");
                return;
            }
            inventory.setItem(destination, ItemStack.EMPTY);
            if (!PlayerFluidExchange.reconcile(level, player)
                    || !PlayerFluidExchange.reconcile(level, player)
                    || !ItemStack.matches(filled, inventory.getItem(destination))
                    || player.getItemInHand(hand).getCount() != 1) {
                helper.fail("Stale player did not recover exactly once");
                return;
            }
            checkpoint.record(player.getStringUUID(), oldWorld);
            FluidServerRuntime.commit(level, Map.of(pos, original));
            if (!PlayerFluidExchange.reconcile(level, player)
                    || !PlayerFluidExchange.reconcile(level, player)
                    || !inventory.getItem(destination).isEmpty()
                    || player.getItemInHand(hand).getCount() != 2) {
                helper.fail("Stale world did not undo delivery exactly once");
                return;
            }
            for (int slot = 0; slot < inventory.items.size(); slot++) {
                inventory.setItem(slot, new ItemStack(Items.STONE));
            }
            LiquidBucketInteraction.use(level, pos, player, hand);
            if (!FluidServerRuntime.cell(level, pos).equals(original)
                    || player.getItemInHand(hand).getCount() != 2) {
                helper.fail("Full inventory consumed fluid");
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(pos, originalState, 2);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_fluid_exchange_player_file_rollback")
    public static void playerFileRollbackRestoresSampledVariantsOnLogin(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = newPlayer(level);
        BlockPos source = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(source.below(), Blocks.STONE.defaultBlockState());
        ContentField field = ContentField.get(level);
        field.put(source, ContentCell.EMPTY);
        CompositionData light = new CompositionData("X2v0", List.of(new ElementCount(0, 0, 2)));
        CompositionData heavy = new CompositionData("X2v1", List.of(new ElementCount(0, 1, 2)));
        field.put(source, new ContentCell(1.0, Map.of(light, 1.5, heavy, 0.5), 420.0));

        Path file = playerDataPath(level, player);
        ItemStack bottle = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, bottle);
        try {
            NbtIo.writeCompressed(playerData(player), file);
            byte[] old = Files.readAllBytes(file);
            if (!bottle.useOn(useOn(player, InteractionHand.MAIN_HAND, source)).consumesAction()) {
                helper.fail("Real useOn did not take a sample");
                return;
            }
            ContentCell expectedCell = bottle.get(ElesoraComponents.CONTENT_CELL.get());
            CompositionData expectedComposition = bottle.get(ElesoraComponents.COMPOSITION.get());
            if (expectedCell == null || expectedCell.moles().size() != 2 || expectedComposition == null) {
                helper.fail("Sample did not carry two variants: " + expectedCell);
                return;
            }
            NbtIo.writeCompressed(playerData(player), file);
            Files.write(file, old);
            loadPlayerData(player, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
            ItemStack staleHand = player.getMainHandItem();
            if (!staleHand.is(ModItems.COMPOUND_SAMPLE.get())
                    || staleHand.get(ElesoraComponents.CONTENT_CELL.get()) != null
                    || !persistedHistory(player, "elesora_fluid_" + level.dimension().location()).isEmpty()) {
                helper.fail("Player file rollback did not reload the stale inventory or history");
                return;
            }

            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
            CompoundTag afterLogin = playerData(player);
            LevelChunk chunk = level.getChunkAt(source);
            NeoForge.EVENT_BUS.post(new ChunkWatchEvent.Sent(player, chunk, level));
            CompoundTag afterFirst = playerData(player);
            NeoForge.EVENT_BUS.post(new ChunkWatchEvent.Sent(player, chunk, level));
            CompoundTag afterSecond = playerData(player);
            if (!afterLogin.equals(afterFirst) || !afterFirst.equals(afterSecond)) {
                helper.fail("Login or repeated chunk sent changed a settled exchange");
                return;
            }

            ItemStack hand = player.getMainHandItem();
            ContentCell restored = hand.get(ElesoraComponents.CONTENT_CELL.get());
            if (!hand.is(ModItems.COMPOUND_SAMPLE.get()) || hand.getCount() != 1 || restored == null
                    || !expectedCell.equals(restored)
                    || !expectedComposition.equals(hand.get(ElesoraComponents.COMPOSITION.get()))
                    || !ItemStack.matches(hand, player.getInventory().getSelected())
                    || !player.getOffhandItem().isEmpty()
                    || player.getInventory().getItem(player.getInventory().selected).getCount() != 1) {
                helper.fail("Recovered hand or slot differs from the sampled one: " + hand + " restored=" + restored);
                return;
            }
            if (restored.moles().size() != 2
                    || restored.moles().keySet().stream()
                            .flatMap(species -> species.counts().stream())
                            .map(ElementCount::variantId).distinct().count() != 2
                    || Math.abs(restored.moles().get(light) - expectedCell.moles().get(light)) > 1.0e-9
                    || Math.abs(restored.moles().get(heavy) - expectedCell.moles().get(heavy)) > 1.0e-9) {
                helper.fail("Per-variant mol changed across login recovery: " + restored.moles());
                return;
            }
            if (!field.cell(source).empty() || !level.getBlockState(source).is(Blocks.AIR)
                    || !level.getBlockState(source.below()).is(Blocks.STONE)) {
                helper.fail("Sampling left an unexpected block or cell: " + field.cell(source));
                return;
            }
        } catch (IOException e) {
            helper.fail("Player data file round trip failed: " + e);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = "serial_fluid_exchange_chunk_file_rollback")
    public static void chunkFileRollbackRestoresPlacedAndWaxedStacksOnTwoSentEvents(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = newPlayer(level);
        BlockPos support = helper.absolutePos(new BlockPos(2, 2, 2)).offset(20480, 0, 20480);
        BlockPos target = support.above();
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
        ChunkPos chunkPos = new ChunkPos(target);
        CompositionData base = new CompositionData("Cu3v0", List.of(new ElementCount(0, 0, 3)));
        CompositionData film = new CompositionData("W4v1", List.of(new ElementCount(1, 1, 4)));
        level.getChunkSource().save(true);
        CompoundTag oldChunk = level.getChunkSource().chunkMap.read(chunkPos).join().orElse(null);
        if (oldChunk == null) {
            helper.fail("No saved chunk NBT to roll back");
            return;
        }

        ItemStack copper = new ItemStack(Items.COPPER_BLOCK, 1);
        copper.set(ElesoraComponents.COMPOSITION.get(), base);
        ItemStack honey = new ItemStack(Items.HONEYCOMB, 1);
        honey.set(ElesoraComponents.COMPOSITION.get(), film);
        player.setItemInHand(InteractionHand.MAIN_HAND, copper);
        player.setItemInHand(InteractionHand.OFF_HAND, honey);
        if (!copper.useOn(useOn(player, InteractionHand.MAIN_HAND, support)).consumesAction()
                || !level.getBlockState(target).is(Blocks.COPPER_BLOCK)
                || !player.getMainHandItem().isEmpty()) {
            helper.fail("Single cell placement did not consume the copper stack");
            return;
        }
        if (!honey.useOn(useOn(player, InteractionHand.OFF_HAND, target)).consumesAction()
                || !level.getBlockState(target).is(Blocks.WAXED_COPPER_BLOCK)
                || !player.getOffhandItem().isEmpty()) {
            helper.fail("Real waxing did not consume the honeycomb stack");
            return;
        }
        level.getChunkSource().save(true);
        final CompoundTag rolledBack = oldChunk;

        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(40, () -> {
            if (level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z) != null) {
                helper.fail("Chunk was not unloaded; cannot verify rolled back exchange");
                return;
            }
            level.getChunkSource().chunkMap.write(chunkPos, rolledBack).join();
            LevelChunk chunk = level.getChunkAt(target);
            if (!level.getBlockState(target).is(Blocks.AIR) || !level.getBlockState(support).is(Blocks.STONE)) {
                helper.fail("Rolled back chunk file did not restore the previous block: " + level.getBlockState(target));
                return;
            }
            CompoundTag beforeLogin = playerData(player);
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
            CompoundTag afterLogin = playerData(player);
            NeoForge.EVENT_BUS.post(new ChunkWatchEvent.Sent(player, chunk, level));
            CompoundTag afterFirst = playerData(player);
            NeoForge.EVENT_BUS.post(new ChunkWatchEvent.Sent(player, chunk, level));
            CompoundTag afterSecond = playerData(player);
            if (!beforeLogin.equals(afterLogin) || afterLogin.equals(afterFirst) || !afterFirst.equals(afterSecond)) {
                helper.fail("Login or repeated chunk sent did not reconcile exactly once");
                return;
            }
            ItemStack main = player.getMainHandItem();
            ItemStack off = player.getOffhandItem();
            CompositionData mainComposition = main.get(ElesoraComponents.COMPOSITION.get());
            CompositionData offComposition = off.get(ElesoraComponents.COMPOSITION.get());
            if (!main.is(Items.COPPER_BLOCK) || main.getCount() != 1 || !base.equals(mainComposition)
                    || !off.is(Items.HONEYCOMB) || off.getCount() != 1 || !film.equals(offComposition)
                    || !ItemStack.matches(main, player.getInventory().getSelected())
                    || !ItemStack.matches(off, player.getInventory().getItem(Inventory.SLOT_OFFHAND))) {
                helper.fail("Recovered stacks or slots do not match placement and waxing: main=" + main + " off=" + off);
                return;
            }
            if (mainComposition.counts().stream().noneMatch(count -> count.variantId() == 0)
                    || offComposition.counts().stream().noneMatch(count -> count.variantId() == 1)) {
                helper.fail("Per-variant counts were lost on rollback: " + mainComposition + " / " + offComposition);
                return;
            }
            helper.succeed();
        });
    }

    private static ServerPlayer newPlayer(ServerLevel level) {
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "fluid-exchange-test"), ClientInformation.createDefault());
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static Path playerDataPath(ServerLevel level, ServerPlayer player) {
        return level.getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR)
                .resolve(player.getStringUUID() + ".dat");
    }

    private static CompoundTag playerData(ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.put("Inventory", player.getInventory().save(new ListTag()));
        tag.putInt("SelectedItemSlot", player.getInventory().selected);
        tag.put(Player.PERSISTED_NBT_TAG, player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy());
        return tag;
    }

    private static void loadPlayerData(ServerPlayer player, CompoundTag tag) {
        player.getInventory().load(tag.getList("Inventory", Tag.TAG_COMPOUND));
        player.getInventory().selected = tag.getInt("SelectedItemSlot");
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag.getCompound(Player.PERSISTED_NBT_TAG).copy());
        player.inventoryMenu.broadcastChanges();
    }

    private static CompoundTag persistedHistory(ServerPlayer player, String owner) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(owner);
    }

    private static UseOnContext useOn(Player player, InteractionHand hand, BlockPos target) {
        return new UseOnContext(player, hand,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false));
    }
}

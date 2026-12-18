package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModRecipes;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.LiquidVapour;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FormMaterializationGameTests {
    private static final List<String> ITEM_FORMS = List.of(
            "raw", "nugget", "dust", "gem", "ingot", "plate", "rod", "brick", "shard");
    private static final List<String> BLOCK_FORMS = List.of(
            "block", "slab", "stairs", "wall", "fence", "fence_gate", "door",
            "trapdoor", "pane", "bars", "pillar", "carpet", "cluster");

    private FormMaterializationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void craftingCountsSlotsAndKeepsVariants(GameTestHelper helper) {
        var grid = new SimpleContainer(2);
        var first = new ItemStack(Items.COPPER_BLOCK, 1);
        var second = new ItemStack(Items.COPPER_BLOCK, 1);
        first.set(ElesoraComponents.COMPOSITION.get(), new CompositionData("A", List.of(new ElementCount(0, 1))));
        second.set(ElesoraComponents.COMPOSITION.get(), new CompositionData("A", List.of(new ElementCount(0, 1, 1))));
        grid.setItem(0, first);
        grid.setItem(1, second);
        var id = ResourceLocation.parse("minecraft:copper_block");
        var one = CraftingComposition.compose(grid, id);
        grid.setItem(0, first.copyWithCount(32));
        var stacked = CraftingComposition.compose(grid, id);
        if (!one.equals(stacked) || stacked.counts().size() != 2
                || stacked.counts().getLast().variantId() != 1) {
            helper.fail("crafting composition depends on stack size or lost a variant");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void replacementDoesNotInheritFinish(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var assembled = new ItemStack(Items.WAXED_COPPER_BLOCK);
        var grid = new SimpleContainer(new ItemStack(Items.COPPER_BLOCK), new ItemStack(Items.HONEYCOMB));
        if (!CraftingComposition.attachFinish(grid, assembled)) {
            helper.fail("Missing finish");
            return;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, assembled.copy());
        player.setItemInHand(InteractionHand.OFF_HAND, assembled);
        assembled.useOn(new UseOnContext(player, InteractionHand.OFF_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos.below()), Direction.UP, pos.below(), false)));
        var tag = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH);
        String key = Long.toString(pos.asLong());
        if (!tag.contains(key) || !assembled.isEmpty() || player.getMainHandItem().getCount() != 1) {
            helper.fail("Offhand provenance missing");
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.WAXED_COPPER_BLOCK.defaultBlockState());
        var state = level.getBlockState(pos);
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
        if (tag.contains(key) || drops.size() != 1 || drops.getFirst().getItem().has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            helper.fail("A replacement inherited another block's finish");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scrapingKeepsTheOriginalBase(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var base = new ItemStack(Items.COPPER_BLOCK);
        var material = new CompositionData("base", List.of(new ElementCount(0, 1, 3)));
        var film = new CompositionData("film", List.of(new ElementCount(0, 1, 4)));
        base.set(ElesoraComponents.COMPOSITION.get(), material);
        var wax = new ItemStack(Items.HONEYCOMB);
        wax.set(ElesoraComponents.COMPOSITION.get(), film);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var chunk = level.getChunkAt(pos);
        var tag = chunk.getData(ElesoraComponents.PLACED_FINISH);
        long before = residueUnits(tag);
        for (var item : List.of(base, wax, new ItemStack(Items.IRON_AXE))) {
            var target = item == base ? pos.below() : pos;
            player.setItemInHand(InteractionHand.MAIN_HAND, item);
            item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
        }
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.COPPER_BLOCK) || !base.isEmpty() || !wax.isEmpty()) {
            helper.fail("Expected one placement, coating and scrape");
            return;
        }
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
        if (drops.size() != 1 || !material.equals(drops.getFirst().getItem().get(ElesoraComponents.COMPOSITION.get()))
                || residueUnits(tag) != before + 1) {
            helper.fail("Scrape changed base or residue " + tag);
            return;
        }
        helper.succeed();
    }

    private static long residueUnits(CompoundTag tag) {
        var rows = tag.getList("residue", Tag.TAG_COMPOUND);
        long units = 0;
        for (int i = 0; i < rows.size(); i++) {
            units += rows.getCompound(i).getLong("units");
        }
        return units;
    }

    @GameTest(template = "empty")
    public static void placedFinishSurvivesHarvest(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var marker = new CompositionData("trace", List.of(new ElementCount(0, 1, 2)));
        for (boolean direct : List.of(false, true)) {
            var pos = helper.absolutePos(new BlockPos(direct ? 3 : 1, 2, 2));
            var target = direct ? pos : pos.below();
            level.setBlockAndUpdate(target, direct ? Blocks.COPPER_BLOCK.defaultBlockState()
                    : Blocks.STONE.defaultBlockState());
            var wax = new ItemStack(Items.HONEYCOMB);
            wax.set(ElesoraComponents.COMPOSITION.get(), marker);
            var assembled = new ItemStack(Items.WAXED_COPPER_BLOCK);
            if (!CraftingComposition.attachFinish(new SimpleContainer(new ItemStack(Items.COPPER_BLOCK), wax), assembled)) {
                helper.fail("Missing finish projection");
                return;
            }
            var hand = (direct ? wax : assembled).copyWithCount(2);
            player.setItemInHand(InteractionHand.MAIN_HAND, hand);
            var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
            hand.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            var state = level.getBlockState(pos);
            if (!state.is(Blocks.WAXED_COPPER_BLOCK) || hand.getCount() != 1) {
                helper.fail("Placement did not consume exactly one input, direct=" + direct);
                return;
            }
            level.removeBlock(pos, false);
            state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos))
                    .stream().filter(entity -> entity.getItem().is(Items.WAXED_COPPER_BLOCK)).toList();
            if (drops.size() != 1 || !ItemStack.isSameItemSameComponents(assembled, drops.getFirst().getItem())) {
                helper.fail("Finish lost at harvest, direct=" + direct + " drops=" + drops.size());
                return;
            }
            drops.getFirst().discard();
        }
        helper.succeed();
    }

    private static CompositionData marked(String formula, List<ElementCount> counts, long hash) {
        return new CompositionData(formula, new SpeciesIdentity(counts, Optional.of(hash)));
    }

    private static ItemStack waxed(CompositionData base, CompositionData film) {
        var copper = new ItemStack(Items.COPPER_BLOCK);
        copper.set(ElesoraComponents.COMPOSITION.get(), base);
        var honey = new ItemStack(Items.HONEYCOMB);
        honey.set(ElesoraComponents.COMPOSITION.get(), film);
        var result = new ItemStack(Items.WAXED_COPPER_BLOCK);
        if (!CraftingComposition.attachFinish(new SimpleContainer(copper, honey), result)) {
            return ItemStack.EMPTY;
        }
        return result;
    }

    private static CompoundTag lastEntry(CompoundTag history, String uuid) {
        var entries = history.getCompound(uuid).getList("entries", Tag.TAG_COMPOUND);
        return entries.isEmpty() ? new CompoundTag() : entries.getCompound(entries.size() - 1);
    }

    private static UseOnContext useOn(ServerLevel level, Player player, InteractionHand hand, BlockPos target) {
        return new UseOnContext(player, hand, new BlockHitResult(
                Vec3.atCenterOf(target), Direction.UP, target, false));
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_finishInteractions")
    public static void finishOffhandPlacementRoundTrip(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        CompositionData base = marked("B3", List.of(new ElementCount(0, 1, 3)), 11L);
        CompositionData film = marked("F4", List.of(new ElementCount(0, 1, 4)), 22L);
        ItemStack assembled = waxed(base, film);
        if (assembled.isEmpty()) {
            helper.fail("offhand assembly missing");
            return;
        }
        FinishAssembly expectedParts = assembled.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        CompositionData expectedTotal = assembled.get(ElesoraComponents.COMPOSITION.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
        player.setItemInHand(InteractionHand.OFF_HAND, assembled.copyWithCount(1));
        InteractionResult result = player.getOffhandItem().useOn(
                useOn(level, player, InteractionHand.OFF_HAND, pos.below()));
        BlockState state = level.getBlockState(pos);
        if (!result.consumesAction() || !state.is(Blocks.WAXED_COPPER_BLOCK)
                || !player.getOffhandItem().isEmpty()) {
            helper.fail("offhand placement failed: result=" + result + " state=" + state
                    + " offhand=" + player.getOffhandItem());
            return;
        }
        String key = Long.toString(pos.asLong());
        var tag = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH);
        long residueBefore = residueUnits(tag);
        if (!tag.contains(key)) {
            helper.fail("offhand provenance missing");
            return;
        }
        var stored = tag.getCompound(key);
        FinishAssembly parts = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, stored.get("parts")).result().orElse(null);
        CompositionData total = CompositionData.CODEC.parse(NbtOps.INSTANCE,
                stored.getCompound("total")).result().orElse(null);
        if (!"minecraft:waxed_copper_block".equals(stored.getString("item")) || parts == null
                || total == null || !parts.equals(expectedParts) || !total.equals(expectedTotal)
                || !parts.base().identity().structureHash().equals(Optional.of(11L))
                || !parts.finish().identity().structureHash().equals(Optional.of(22L))) {
            helper.fail("offhand provenance changed: " + stored);
            return;
        }
        var existing = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).stream()
                .filter(entity -> !existing.contains(entity)).toList();
        if (drops.size() != 1 || !drops.getFirst().getItem().is(Items.WAXED_COPPER_BLOCK)
                || drops.getFirst().getItem().getCount() != 1) {
            helper.fail("offhand harvest drop count wrong: " + drops.size());
            return;
        }
        ItemStack drop = drops.getFirst().getItem();
        if (!expectedParts.equals(drop.get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                || !expectedTotal.equals(drop.get(ElesoraComponents.COMPOSITION.get()))) {
            helper.fail("offhand harvest lost assembly identity or composition");
            return;
        }
        if (residueUnits(tag) != residueBefore) {
            helper.fail("offhand placement changed residue: " + residueBefore + " -> " + residueUnits(tag));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_finishInteractions")
    public static void finishSingleItemDepletionCommitsExchange(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(14, 2, 10));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack hand = waxed(marked("B3", List.of(new ElementCount(0, 1, 3)), 11L),
                marked("F4", List.of(new ElementCount(0, 1, 4)), 22L));
        if (hand.isEmpty()) {
            helper.fail("single-item assembly missing");
            return;
        }
        hand.setCount(1);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        var chunk = level.getChunkAt(pos);
        CompoundTag before = lastEntry(chunk.getData(ElesoraComponents.EXCHANGES.get()), player.getStringUUID());
        InteractionResult result = hand.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos.below()));
        if (!result.consumesAction() || !hand.isEmpty()
                || !level.getBlockState(pos).is(Blocks.WAXED_COPPER_BLOCK)) {
            helper.fail("single item was not depleted: result=" + result + " hand=" + hand);
            return;
        }
        CompoundTag after = lastEntry(chunk.getData(ElesoraComponents.EXCHANGES.get()), player.getStringUUID());
        var changes = after.getList("slots", Tag.TAG_COMPOUND);
        if (changes.size() != 1 || changes.getCompound(0).getInt("slot") != player.getInventory().selected
                || changes.getCompound(0).getCompound("before").getInt("count") != 1
                || !changes.getCompound(0).getCompound("after").isEmpty()) {
            helper.fail("exchange did not record single-item depletion: " + after + " before=" + before);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_finishInteractions")
    public static void canceledUseDoesNotDeduct(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(18, 2, 10));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack hand = waxed(marked("B3", List.of(new ElementCount(0, 1, 3)), 11L),
                marked("F4", List.of(new ElementCount(0, 1, 4)), 22L));
        if (hand.isEmpty()) {
            helper.fail("cancel assembly missing");
            return;
        }
        hand.setCount(1);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        var chunk = level.getChunkAt(pos);
        String key = Long.toString(pos.asLong());
        var tag = chunk.getData(ElesoraComponents.PLACED_FINISH);
        CompoundTag before = lastEntry(chunk.getData(ElesoraComponents.EXCHANGES.get()), player.getStringUUID());
        Consumer<UseItemOnBlockEvent> cancel = event -> {
            if (event.getUsePhase() == UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK
                    && event.getPlayer() == player) {
                event.cancelWithResult(ItemInteractionResult.FAIL);
            }
        };
        NeoForge.EVENT_BUS.addListener(UseItemOnBlockEvent.class, cancel);
        InteractionResult result;
        try {
            result = hand.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos.below()));
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        if (result != InteractionResult.FAIL || !level.getBlockState(pos).isAir() || hand.getCount() != 1) {
            helper.fail("canceled use still placed or deducted: result=" + result
                    + " state=" + level.getBlockState(pos) + " hand=" + hand);
            return;
        }
        CompoundTag after = lastEntry(chunk.getData(ElesoraComponents.EXCHANGES.get()), player.getStringUUID());
        if (tag.contains(key) || !after.equals(before)) {
            helper.fail("canceled use wrote provenance or exchange: " + after + " before=" + before);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_finishInteractions")
    public static void finishCoatingKeepsVariantBaseAndResidue(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(22, 2, 10));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        CompositionData base = marked("B3", List.of(new ElementCount(0, 1, 3)), 11L);
        CompositionData film = marked("F4", List.of(new ElementCount(0, 1, 4)), 22L);
        ItemStack copper = new ItemStack(Items.COPPER_BLOCK);
        copper.set(ElesoraComponents.COMPOSITION.get(), base);
        player.setItemInHand(InteractionHand.MAIN_HAND, copper);
        InteractionResult placed = copper.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos.below()));
        if (!placed.consumesAction() || !level.getBlockState(pos).is(Blocks.COPPER_BLOCK)
                || !copper.isEmpty()) {
            helper.fail("variant base was not placed: result=" + placed + " hand=" + copper);
            return;
        }
        String key = Long.toString(pos.asLong());
        var tag = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH);
        CompositionData storedBase = CompositionData.CODEC.parse(NbtOps.INSTANCE,
                tag.getCompound(key).getCompound("total")).result().orElse(null);
        if (!base.equals(storedBase) || !storedBase.identity().structureHash().equals(Optional.of(11L))) {
            helper.fail("variant base lost its identity on placement: " + storedBase);
            return;
        }
        ItemStack honey = new ItemStack(Items.HONEYCOMB);
        honey.set(ElesoraComponents.COMPOSITION.get(), film);
        player.setItemInHand(InteractionHand.MAIN_HAND, honey);
        InteractionResult coated = honey.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos));
        if (!coated.consumesAction() || !level.getBlockState(pos).is(Blocks.WAXED_COPPER_BLOCK)
                || !honey.isEmpty()) {
            helper.fail("direct coating failed: result=" + coated + " hand=" + honey);
            return;
        }
        FinishAssembly parts = FinishAssembly.CODEC.parse(NbtOps.INSTANCE,
                tag.getCompound(key).get("parts")).result().orElse(null);
        if (parts == null || !parts.base().equals(base) || !parts.finish().equals(film)
                || !parts.base().identity().structureHash().equals(Optional.of(11L))
                || !parts.finish().identity().structureHash().equals(Optional.of(22L))) {
            helper.fail("coating changed part identity or structure hash: " + parts);
            return;
        }
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        InteractionResult scraped = axe.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos));
        BlockState scrapedState = level.getBlockState(pos);
        if (!scraped.consumesAction() || !scrapedState.is(Blocks.COPPER_BLOCK)) {
            helper.fail("scrape failed: result=" + scraped + " state=" + scrapedState);
            return;
        }
        var rows = tag.getList("residue", Tag.TAG_COMPOUND);
        boolean found = false;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            CompositionData material = CompositionData.CODEC.parse(NbtOps.INSTANCE,
                    row.getCompound("material")).result().orElse(null);
            if (film.equals(material) && row.getLong("units") == 1) {
                found = true;
            }
        }
        if (!found) {
            helper.fail("residue does not match the finish part: " + tag);
            return;
        }
        level.removeBlock(pos, false);
        scrapedState.getBlock().playerDestroy(level, player, pos, scrapedState, null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).stream().toList();
        if (drops.size() != 1 || !drops.getFirst().getItem().is(Items.COPPER_BLOCK)
                || !base.equals(drops.getFirst().getItem().get(ElesoraComponents.COMPOSITION.get()))) {
            helper.fail("scraped base lost its variant composition: " + drops);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_finishInteractions")
    public static void directCoatingUsesRealHoneycomb(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(26, 2, 10));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack copper = new ItemStack(Items.COPPER_BLOCK, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, copper);
        if (!copper.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos.below())).consumesAction()
                || !level.getBlockState(pos).is(Blocks.COPPER_BLOCK) || !copper.isEmpty()) {
            helper.fail("plain copper base was not placed");
            return;
        }
        CompositionData film = marked("F4", List.of(new ElementCount(0, 1, 4)), 22L);
        ItemStack honey = new ItemStack(Items.HONEYCOMB, 1);
        honey.set(ElesoraComponents.COMPOSITION.get(), film);
        player.setItemInHand(InteractionHand.MAIN_HAND, honey);
        InteractionResult result = honey.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos));
        BlockState state = level.getBlockState(pos);
        if (!result.consumesAction() || !state.is(Blocks.WAXED_COPPER_BLOCK) || !honey.isEmpty()) {
            helper.fail("honeycomb coating failed: result=" + result + " state=" + state);
            return;
        }
        String key = Long.toString(pos.asLong());
        var data = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH).getCompound(key);
        FinishAssembly parts = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, data.get("parts")).result().orElse(null);
        if (parts == null || !parts.finish().equals(film)
                || !parts.finish().identity().structureHash().equals(Optional.of(22L))) {
            helper.fail("direct coating lost the honeycomb identity: " + parts);
            return;
        }
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).stream().toList();
        if (drops.size() != 1 || !drops.getFirst().getItem().is(Items.WAXED_COPPER_BLOCK)
                || drops.getFirst().getItem().getCount() != 1
                || !parts.equals(drops.getFirst().getItem().get(ElesoraComponents.FINISH_ASSEMBLY.get()))) {
            helper.fail("direct coating harvest was wrong: " + drops);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_finishInteractions")
    public static void finishHarvestTwiceRejectsSecond(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(30, 2, 10));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack assembled = waxed(marked("B3", List.of(new ElementCount(0, 1, 3)), 11L),
                marked("F4", List.of(new ElementCount(0, 1, 4)), 22L));
        if (assembled.isEmpty()) {
            helper.fail("harvest assembly missing");
            return;
        }
        FinishAssembly expected = assembled.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, assembled.copyWithCount(1));
        if (!assembled.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos.below())).consumesAction()
                || !level.getBlockState(pos).is(Blocks.WAXED_COPPER_BLOCK)) {
            helper.fail("harvest placement failed");
            return;
        }
        BlockState state = level.getBlockState(pos);
        String key = Long.toString(pos.asLong());
        var tag = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH);
        long beforeResidue = residueUnits(tag);
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var first = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).stream().toList();
        if (first.size() != 1 || !expected.equals(first.getFirst().getItem().get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                || tag.contains(key)) {
            helper.fail("first harvest did not consume the single provenance: " + first);
            return;
        }
        first.forEach(ItemEntity::discard);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var second = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).stream().toList();
        if (second.size() != 1 || !second.getFirst().getItem().is(Items.WAXED_COPPER_BLOCK)
                || second.getFirst().getItem().has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || second.getFirst().getItem().has(ElesoraComponents.COMPOSITION.get())
                || residueUnits(tag) != beforeResidue) {
            helper.fail("second harvest was not rejected: " + second);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_formma_finishInteractions")
    public static void finishProvenanceSurvivesChunkUnload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)).offset(512, 0, 512);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack assembled = waxed(marked("B3", List.of(new ElementCount(0, 1, 3)), 11L),
                marked("F4", List.of(new ElementCount(0, 1, 4)), 22L));
        if (assembled.isEmpty()) {
            helper.fail("unload assembly missing");
            return;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, assembled.copyWithCount(1));
        if (!assembled.useOn(useOn(level, player, InteractionHand.MAIN_HAND, pos.below())).consumesAction()
                || !level.getBlockState(pos).is(Blocks.WAXED_COPPER_BLOCK)) {
            helper.fail("unload placement failed");
            return;
        }
        String key = Long.toString(pos.asLong());
        var expected = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH).getCompound(key).copy();
        if (expected.isEmpty()) {
            helper.fail("no provenance before unload");
            return;
        }
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(40, () -> {
            boolean unloaded = level.getChunkSource().getChunkNow(cx, cz) == null;
            if (!unloaded) {
                helper.fail("chunk was not unloaded; cannot verify persistence has="
                        + level.getChunkSource().hasChunk(cx, cz)
                        + " forced=" + level.getForcedChunks().contains(ChunkPos.asLong(cx, cz))
                        + " now=" + level.getChunkSource().getChunkNow(cx, cz));
                return;
            }
            var actual = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH).getCompound(key);
            if (!expected.equals(actual)) {
                helper.fail("provenance changed across chunk unload: " + expected + " -> " + actual);
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void dyedAssemblyRoundTrip(GameTestHelper helper) {
        var grid = new SimpleContainer(2);
        var marker = new CompositionData("trace", List.of(new ElementCount(0, 1, 2)));
        var dye = new ItemStack(Items.CYAN_DYE);
        dye.set(ElesoraComponents.COMPOSITION.get(), marker);
        grid.setItem(0, dye);
        grid.setItem(1, new ItemStack(Items.CANDLE));
        var result = new ItemStack(Items.CYAN_CANDLE);
        if (!CraftingComposition.attachFinish(grid, result)) {
            helper.fail("Missing recipe-derived finish");
            return;
        }
        var bad = result.copy();
        bad.set(ElesoraComponents.COMPOSITION.get(), marker);
        if (FormMaterializer.separateOne(bad).isPresent() || bad.getCount() != 1) {
            helper.fail("Conflicting assembly was consumed");
            return;
        }
        var stock = result.copyWithCount(2);
        var plan = FormMaterializer.planSeparation(stock).orElseThrow();
        plan.preview().finish().shrink(1);
        if (plan.commit(stock, false).isPresent() || stock.getCount() != 2) {
            helper.fail("refused separation consumed source");
            return;
        }
        var changed = stock.copyWithCount(1);
        if (plan.commit(changed, true).isPresent() || changed.getCount() != 1) {
            helper.fail("stale separation consumed changed source");
            return;
        }
        var separated = plan.commit(stock, true).orElseThrow();
        if (plan.commit(stock, true).isPresent()) {
            helper.fail("separation committed twice");
            return;
        }
        if (stock.getCount() != 1 || !separated.base().is(Items.CANDLE)
                || !separated.finish().is(Items.CYAN_DYE)
                || !marker.equals(separated.finish().get(ElesoraComponents.COMPOSITION.get()))) {
            helper.fail("Finish identity or quantity changed");
            return;
        }
        grid.setItem(0, separated.base());
        grid.setItem(1, separated.finish());
        var again = new ItemStack(Items.CYAN_CANDLE);
        if (!CraftingComposition.attachFinish(grid, again) || !ItemStack.isSameItemSameComponents(result, again)) {
            helper.fail("Reassembled item differs from original");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void finishFollowsActualSlots(GameTestHelper helper) {
        var grid = new SimpleContainer(2);
        var base = new ItemStack(Items.COPPER_BLOCK, 5);
        var finish = new ItemStack(Items.HONEYCOMB, 3);
        var marker = new CompositionData("trace", List.of(new ElementCount(0, 1, 2)));
        finish.set(ElesoraComponents.COMPOSITION.get(), marker);
        grid.setItem(0, finish);
        grid.setItem(1, base);
        var result = new ItemStack(Items.WAXED_COPPER_BLOCK);
        if (!CraftingComposition.attachFinish(grid, result)) {
            helper.fail("explicit finish inputs not recognized");
            return;
        }
        var parts = result.copy().get(ElesoraComponents.FINISH_ASSEMBLY.get());
        if (parts == null || !parts.finish().equals(marker)
                || !parts.counts().equals(result.get(ElesoraComponents.COMPOSITION.get()).counts())
                || finish.getCount() != 3 || base.getCount() != 5 || CraftingComposition.attachFinish(grid, result)) {
            helper.fail("finish identity, count or one-time attachment changed");
            return;
        }
        grid.setItem(1, new ItemStack(Items.COPPER_DOOR));
        var door = new ItemStack(Items.WAXED_COPPER_DOOR);
        if (!CraftingComposition.attachFinish(grid, door)) {
            helper.fail("finish was bound to the family block instead of the door");
            return;
        }
        grid.setItem(1, base);
        if (CraftingComposition.attachFinish(grid, new ItemStack(Items.WAXED_COPPER_DOOR))) {
            helper.fail("wrong shape accepted as finish substrate");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void itemFormsCarryMaterialThroughRoundTrip(GameTestHelper helper) {
        CompositionData material = validMaterial(ElementTableHolder.get(), ITEM_FORMS);
        if (material == null) {
            helper.fail("no material valid for all item forms");
            return;
        }
        for (String form : ITEM_FORMS) {
            ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form);
            ItemStack stack = FormMaterializer.item(formId, material).orElse(null);
            if (stack == null) {
                helper.fail("item form not materialized: " + form);
                return;
            }
            if (!(stack.getItem() instanceof FormItem item) || !item.formId().equals(formId)) {
                helper.fail("item form identity mismatch: " + form);
                return;
            }
            if (!material.equals(stack.get(ElesoraComponents.COMPOSITION.get()))) {
                helper.fail("item form lost composition: " + form);
                return;
            }
            FormMaterializer.Materialized extracted = FormMaterializer.extract(stack).orElse(null);
            if (extracted == null || !extracted.form().equals(formId) || !extracted.material().equals(material)) {
                helper.fail("item form extract failed: " + form);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void blockFormsSyncCompositionAndDropBack(GameTestHelper helper) {
        CompositionData material = validMaterial(ElementTableHolder.get(), BLOCK_FORMS);
        if (material == null) {
            helper.fail("no material valid for all block forms");
            return;
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos support = pos.below();
        for (String form : BLOCK_FORMS) {
            levelCleanup(helper, pos);
            helper.getLevel().setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
            ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form);
            ItemStack stack = FormMaterializer.blockItem(formId, material).orElse(null);
            if (stack == null) {
                helper.fail("block form not materialized: " + form);
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
            UseOnContext context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
            stack.getItem().useOn(context);
            Block expected = ModBlocks.formBlock(formId);
            BlockState state = helper.getLevel().getBlockState(pos);
            if (state.getBlock() != expected) {
                helper.fail("block form not placed: " + form + " got " + state.getBlock());
                return;
            }
            if (!(helper.getLevel().getBlockEntity(pos) instanceof FormBlockEntity entity)
                    || !material.equals(entity.composition())) {
                helper.fail("block form composition not synced: " + form);
                return;
            }
            if (form.equals("door")) {
                if (!(helper.getLevel().getBlockEntity(pos.above()) instanceof FormBlockEntity upper)
                        || !material.equals(upper.composition())) {
                    helper.fail("door upper half lost composition");
                    return;
                }
            }
            state.getBlock().playerDestroy(helper.getLevel(), player, pos, state,
                    helper.getLevel().getBlockEntity(pos), ItemStack.EMPTY);
            boolean recovered = false;
            for (ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(pos).inflate(1.5))) {
                FormMaterializer.Materialized extracted = FormMaterializer.extract(drop.getItem()).orElse(null);
                if (extracted != null && extracted.form().equals(formId)
                        && extracted.material().equals(material)) {
                    recovered = true;
                    drop.discard();
                    break;
                }
            }
            if (!recovered) {
                helper.fail("block form drop did not round-trip: " + form);
                return;
            }
            levelCleanup(helper, pos);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formBlockPropertiesProjectFromMaterial(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos lowPos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos highPos = helper.absolutePos(new BlockPos(3, 2, 1));
        helper.getLevel().setBlockAndUpdate(lowPos, Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(highPos, Blocks.STONE.defaultBlockState());
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        Block block = ModBlocks.formBlock(formId);
        helper.getLevel().setBlockAndUpdate(lowPos, block.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(highPos, block.defaultBlockState());
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData low = null;
        CompositionData high = null;
        FormProperties lowProps = null;
        FormProperties highProps = null;
        for (int index = 0; index < table.elements().size(); index++) {
            CompositionData candidate = new CompositionData("C2",
                    List.of(new ElementCount(index, 2)));
            FormProperties props = FormProperties.of(formId, candidate);
            if (!props.formValid()) {
                continue;
            }
            if (low == null) {
                low = candidate;
                lowProps = props;
            } else if (Math.abs(props.hardness() - lowProps.hardness()) > 1.0e-3
                    || Math.abs(props.blastResistance() - lowProps.blastResistance()) > 1.0e-3
                    || props.light() != lowProps.light()) {
                high = candidate;
                highProps = props;
                break;
            }
        }
        if (low == null || high == null) {
            helper.fail("no distinct valid material projections found");
            return;
        }
        if (!(helper.getLevel().getBlockEntity(lowPos) instanceof FormBlockEntity lowEntity)
                || !(helper.getLevel().getBlockEntity(highPos) instanceof FormBlockEntity highEntity)) {
            helper.fail("form block entities missing");
            return;
        }
        lowEntity.setComposition(low);
        highEntity.setComposition(high);
        BlockState lowState = helper.getLevel().getBlockState(lowPos);
        BlockState highState = helper.getLevel().getBlockState(highPos);
        if (!lowState.equals(highState) || lowState.getBlock() != block) {
            helper.fail("blockstate changed by material");
            return;
        }
        float lowProgress = lowState.getDestroyProgress(player, helper.getLevel(), lowPos);
        float highProgress = highState.getDestroyProgress(player, helper.getLevel(), highPos);
        if (highProps.hardness() > lowProps.hardness() && !(lowProgress > highProgress)) {
            helper.fail("hardness did not follow material: low=" + lowProgress + " high=" + highProgress);
            return;
        }
        float lowBlast = lowState.getExplosionResistance(helper.getLevel(), lowPos, null);
        float highBlast = highState.getExplosionResistance(helper.getLevel(), highPos, null);
        if (Math.abs(highBlast - (float) highProps.blastResistance()) > 1.0e-4
                || Math.abs(lowBlast - (float) lowProps.blastResistance()) > 1.0e-4) {
            helper.fail("blast resistance does not match projection");
            return;
        }
        int lowLight = lowState.getLightEmission(helper.getLevel(), lowPos);
        int highLight = highState.getLightEmission(helper.getLevel(), highPos);
        if (lowLight != lowProps.light() || highLight != highProps.light()) {
            helper.fail("light emission does not match projection");
            return;
        }
        float lowFriction = lowState.getFriction(helper.getLevel(), lowPos, null);
        float highFriction = highState.getFriction(helper.getLevel(), highPos, null);
        if (Math.abs(lowFriction - (float) lowProps.friction()) > 1.0e-4
                || Math.abs(highFriction - (float) highProps.friction()) > 1.0e-4) {
            helper.fail("friction does not match projection");
            return;
        }
        float lowPitch = lowState.getSoundType(helper.getLevel(), lowPos, null).getPitch();
        float highPitch = highState.getSoundType(helper.getLevel(), highPos, null).getPitch();
        if (Math.abs(lowPitch - (float) lowProps.soundPitch()) > 1.0e-4
                || Math.abs(highPitch - (float) highProps.soundPitch()) > 1.0e-4) {
            helper.fail("sound does not match projection");
            return;
        }
        if (!lowProps.formValid() || !highProps.formValid()) {
            helper.fail("block form validity failed");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_formHeatTransitionsToLiquidAndConservesLedger")
    public static void formHeatTransitionsToLiquidAndConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        FieldManager.clearGas(helper.getLevel());
        ContentField.get(helper.getLevel()).clear();
        HeatLedger.clear(helper.getLevel());
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        helper.getLevel().setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(helper.getLevel().getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        entity.setComposition(material);
        FormThermal.State base = FormThermal.state(table, material, 300.0, 1.0);
        double hot = Math.max(base.meltingPoint() + 5.0, base.meltingPoint() + 1.0);
        if (base.boilingPoint() > hot) {
            hot = (base.meltingPoint() + base.boilingPoint()) * 0.5;
        }
        entity.setTemperature(hot);
        ItemStack heatStack = new ItemStack(ModBlocks.formBlockItem(formId));
        FormHeat.apply(heatStack, hot, 300.0);
        if (FormHeat.temperatureOf(heatStack) == null) {
            helper.fail("item heat component was not applied");
            return;
        }
        FormHeat.apply(heatStack, 300.01, 300.0);
        if (FormHeat.temperatureOf(heatStack) != null) {
            helper.fail("cooled item kept heat component");
            return;
        }
        double before = HeatLedger.report(helper.getLevel()).total();
        if (!FormThermal.tryTransition(helper.getLevel(), pos, table)) {
            helper.fail("hot solid form did not transition phase");
            return;
        }
        if (!helper.getLevel().getBlockState(pos).isAir()) {
            helper.fail("solid form block survived phase transition");
            return;
        }
        boolean found = false;
        for (var cell : ContentField.get(helper.getLevel()).snapshot().values()) {
            if (cell.moles().keySet().stream().anyMatch(species -> species.counts().equals(material.counts()))) {
                found = true;
                break;
            }
        }
        if (!found) {
            helper.fail("phase transition did not materialize liquid material");
            return;
        }
        double after = HeatLedger.report(helper.getLevel()).total();
        if (Math.abs(after - before) > 1.0e-6) {
            helper.fail("phase transition broke heat ledger: " + before + " -> " + after);
            return;
        }
        ContentField.get(helper.getLevel()).clear();
        HeatLedger.clear(helper.getLevel());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formSolidHeatTracksLedgerAndArchive(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos phantom = helper.absolutePos(new BlockPos(2, 5, 2));
        BlockPos remote = pos.offset(2000000, 0, 2000000);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(phantom, Blocks.AIR.defaultBlockState());
        FormBlockArchive.remove(level, remote);
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        double base = HeatLedger.report(level).solids();
        level.setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        entity.setComposition(material);
        entity.setTemperature(340.0);
        double expected = FormHeat.capacity(table, entity) * entity.temperature();
        if (expected <= 0.0) {
            helper.fail("solid heat capacity is not positive");
            return;
        }
        double tolerance = Math.max(1.0e-4, Math.abs(expected) * 1.0e-9);
        double solids = HeatLedger.report(level).solids();
        if (Math.abs(solids - base - expected) > tolerance) {
            helper.fail("loaded solid heat not in ledger: base=" + base + " expected="
                    + expected + " got=" + solids);
            return;
        }
        if (Math.abs(FormBlockArchive.heatAt(level, pos) - expected) > tolerance) {
            helper.fail("solid heat was not archived: " + FormBlockArchive.heatAt(level, pos));
            return;
        }
        FormBlockArchive.update(level, remote, 4242.0);
        double unloaded = HeatLedger.report(level).solids();
        if (Math.abs(unloaded - solids - 4242.0) > tolerance) {
            helper.fail("unloaded solid heat was not counted: " + solids + " -> " + unloaded);
            return;
        }
        FormBlockArchive.remove(level, remote);
        FormBlockArchive.update(level, pos, expected * 2.0);
        FormBlockArchive.update(level, phantom, 123.0);
        int repaired = FormBlockArchive.reconcile(level);
        if (repaired < 2 || Math.abs(FormBlockArchive.heatAt(level, pos) - expected) > tolerance
                || FormBlockArchive.heatAt(level, phantom) != 0.0) {
            helper.fail("solid archive reconciliation failed: repaired=" + repaired
                    + " pos=" + FormBlockArchive.heatAt(level, pos)
                    + " phantom=" + FormBlockArchive.heatAt(level, phantom));
            return;
        }
        double totalBefore = HeatLedger.report(level).total();
        FormHeat.exchange(level, table, entity, 320.0);
        double totalAfter = HeatLedger.report(level).total();
        if (Math.abs(totalAfter - totalBefore) > tolerance) {
            helper.fail("solid heat exchange broke ledger: " + totalBefore + " -> " + totalAfter);
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(phantom, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formReactionUpdatesCompositionWithoutBlockstateChange(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table unavailable");
            return;
        }
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        helper.getLevel().setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(helper.getLevel().getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        CompositionData before = validMaterial(table, List.of("block"));
        if (before == null) {
            helper.fail("no material valid for block form");
            return;
        }
        List<ElementCount> productCounts = List.of(new ElementCount(0, 2), new ElementCount(1, 1));
        CompositionData product = new CompositionData("M2N", productCounts);
        entity.setComposition(before);
        BlockState stateBefore = helper.getLevel().getBlockState(pos);
        ReactionChannel channel = new ReactionChannel("formation", List.of(), List.of(),
                productCounts, productCounts, List.of(), -10.0, 1.0, 0.5, 1.0, true, List.of());
        CompositionData computed = FormReaction.productComposition(table, channel).orElse(null);
        if (computed == null || !computed.counts().equals(productCounts)) {
            helper.fail("reaction product composition was not derived from channel");
            return;
        }
        FormReaction.applyComposition(helper.getLevel(), table, entity, product, channel);
        if (!entity.composition().equals(product)) {
            helper.fail("reaction did not update block entity composition");
            return;
        }
        if (!helper.getLevel().getBlockState(pos).equals(stateBefore)) {
            helper.fail("reaction changed blockstate");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formConversionItemsConserveAtomsAndHeat(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData material = validMaterial(table, List.of("block", "ingot", "plate"));
        if (material == null) {
            helper.fail("no material valid for conversion");
            return;
        }
        ResourceLocation blockForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        ResourceLocation ingotForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot");
        ResourceLocation plateForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "plate");
        ItemStack block = FormMaterializer.blockItem(blockForm, material).orElse(null);
        if (block == null) {
            helper.fail("form block item missing");
            return;
        }
        block.set(ElesoraComponents.HEAT.get(), new HeatData(450.0));
        ItemStack ingots = FormConversion.convert(block, ingotForm).orElse(null);
        if (ingots == null || ingots.getCount() != 9
                || !material.equals(ingots.get(ElesoraComponents.COMPOSITION.get()))
                || !new HeatData(450.0).equals(ingots.get(ElesoraComponents.HEAT.get()))) {
            helper.fail("block did not convert to nine ingots with material and heat");
            return;
        }
        long inputAtoms = 2L * FormConversion.units(blockForm);
        long outputAtoms = 2L * FormConversion.units(ingotForm) * ingots.getCount();
        if (inputAtoms != outputAtoms) {
            helper.fail("conversion lost atoms: " + inputAtoms + " != " + outputAtoms);
            return;
        }
        ItemStack ingot = FormMaterializer.item(ingotForm, material).orElse(null);
        if (ingot == null) {
            helper.fail("form ingot item missing");
            return;
        }
        ItemStack plates = FormConversion.convert(ingot, plateForm).orElse(null);
        if (plates == null || plates.getCount() != 3) {
            helper.fail("ingot did not convert to three plates");
            return;
        }
        if (FormConversion.convert(ingot, blockForm).isPresent()) {
            helper.fail("single ingot converted to block fractionally");
            return;
        }
        ingot.setCount(9);
        ItemStack reversed = FormConversion.convertStack(ingot, blockForm, "crafting").orElse(null);
        if (reversed == null || reversed.getCount() != 1
                || !material.equals(reversed.get(ElesoraComponents.COMPOSITION.get()))) {
            helper.fail("nine ingots did not convert back to one block");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formConversionRecipeTransformsGridAndIsLoaded(GameTestHelper helper) {
        ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "form_conversion");
        RecipeHolder<?> holder = helper.getLevel().getRecipeManager().byKey(recipeId).orElse(null);
        if (holder == null || holder.value().getSerializer() != ModRecipes.FORM_CONVERSION.get()) {
            helper.fail("form conversion recipe was not loaded");
            return;
        }
        ElementTable table = ElementTableHolder.get();
        CompositionData material = validMaterial(table, List.of("block", "ingot"));
        if (material == null) {
            helper.fail("no material valid for conversion recipe");
            return;
        }
        ItemStack block = FormMaterializer.blockItem(
                ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block"), material).orElse(null);
        if (block == null) {
            helper.fail("form block item missing");
            return;
        }
        List<ItemStack> grid = List.of(block, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(3, 3, grid);
        FormConversionRecipe recipe = new FormConversionRecipe(CraftingBookCategory.MISC);
        if (!recipe.matches(input, helper.getLevel())) {
            helper.fail("form conversion recipe did not match block grid");
            return;
        }
        ItemStack output = recipe.assemble(input, helper.getLevel().registryAccess());
        FormMaterializer.Materialized extracted = FormMaterializer.extract(output).orElse(null);
        if (extracted == null || !extracted.form().equals(
                ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot"))
                || output.getCount() != 9
                || !extracted.material().equals(material)) {
            helper.fail("form conversion recipe output invalid: " + output);
            return;
        }
        block.set(ElesoraComponents.HEAT.get(), new HeatData(450.0));
        ItemStack cold = block.copy();
        cold.remove(ElesoraComponents.HEAT.get());
        List<ItemStack> mixed = List.of(block, cold, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        CraftingInput mixedInput = CraftingInput.of(3, 3, mixed);
        if (!recipe.matches(mixedInput, helper.getLevel())) {
            helper.fail("form conversion recipe did not match mixed heat grid");
            return;
        }
        ItemStack mixedOutput = recipe.assemble(mixedInput, helper.getLevel().registryAccess());
        HeatData mixedHeat = mixedOutput.get(ElesoraComponents.HEAT.get());
        if (mixedOutput.getCount() != 18 || mixedHeat == null
                || Math.abs(mixedHeat.temperature() - 375.0) > 1.0e-9) {
            helper.fail("form conversion recipe did not merge heat: count="
                    + mixedOutput.getCount() + " heat=" + mixedHeat);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formConnectionsAndFenceGateWork(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(1, 2, 1));
        Player placementPlayer = helper.makeMockPlayer(GameType.CREATIVE);
        placementPlayer.setYRot(180.0F);
        Block fence = ModBlocks.formBlock(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "fence"));
        BlockPos fenceA = base;
        BlockPos fenceB = base.east();
        place(level, placementPlayer, fenceA, fence);
        place(level, placementPlayer, fenceB, fence);
        BlockState fenceAState = level.getBlockState(fenceA);
        BlockState fenceBState = level.getBlockState(fenceB);
        if (!fenceAState.getValue(CrossCollisionBlock.EAST)
                || !fenceBState.getValue(CrossCollisionBlock.WEST)) {
            helper.fail("form fences did not connect to each other");
            return;
        }
        Block wall = ModBlocks.formBlock(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "wall"));
        BlockPos wallA = base.south();
        BlockPos wallB = base.south().east();
        place(level, placementPlayer, wallA, wall);
        place(level, placementPlayer, wallB, wall);
        if (level.getBlockState(wallA).getValue(WallBlock.EAST_WALL) == WallSide.NONE
                || level.getBlockState(wallB).getValue(WallBlock.WEST_WALL) == WallSide.NONE) {
            helper.fail("form walls did not connect to each other");
            return;
        }
        Block pane = ModBlocks.formBlock(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "pane"));
        BlockPos paneA = base.south(2);
        BlockPos wallC = base.south(2).east();
        place(level, placementPlayer, paneA, pane);
        place(level, placementPlayer, wallC, wall);
        if (!level.getBlockState(paneA).getValue(CrossCollisionBlock.EAST)) {
            helper.fail("form pane did not connect to form wall");
            return;
        }
        Block gate = ModBlocks.formBlock(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "fence_gate"));
        BlockPos gatePos = base.east(2);
        BlockPos gateFence = gatePos.east();
        place(level, placementPlayer, gatePos, gate);
        place(level, placementPlayer, gateFence, fence);
        if (!level.getBlockState(gateFence).getValue(CrossCollisionBlock.WEST)) {
            helper.fail("form fence did not connect to form fence gate: gate="
                    + level.getBlockState(gatePos) + " fence=" + level.getBlockState(gateFence));
            return;
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockState gateState = level.getBlockState(gatePos);
        gateState.useWithoutItem(level, player, new BlockHitResult(
                Vec3.atCenterOf(gatePos), Direction.NORTH, gatePos, false));
        if (!level.getBlockState(gatePos).getValue(FenceGateBlock.OPEN)) {
            helper.fail("form fence gate did not open on use");
            return;
        }
        level.getBlockState(gatePos).useWithoutItem(level, player, new BlockHitResult(
                Vec3.atCenterOf(gatePos), Direction.NORTH, gatePos, false));
        if (level.getBlockState(gatePos).getValue(FenceGateBlock.OPEN)) {
            helper.fail("form fence gate did not close on use");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formNamesAndValidityBindToMaterial(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = null;
        for (int index = 0; index < table.elements().size(); index++) {
            CompositionData candidate = new CompositionData("M",
                    List.of(new ElementCount(index, 2)));
            if (FormProperties.of(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot"),
                    candidate).formValid()) {
                material = candidate;
                break;
            }
        }
        if (material == null) {
            helper.fail("no valid material found");
            return;
        }
        ResourceLocation ingotForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot");
        ItemStack ingot = FormMaterializer.item(ingotForm, material).orElse(null);
        if (ingot == null || !ingot.getItem().getDescriptionId(ingot).equals("elesora.form.ingot")) {
            helper.fail("form item description key missing");
            return;
        }
        String name = ingot.getHoverName().getString();
        if (!name.contains(material.formula())
                && !ingot.getHoverName().toString().contains(material.formula())) {
            helper.fail("form item name is not material-bound: " + name);
            return;
        }
        CompositionData gasLike = new CompositionData("G", List.of(new ElementCount(0, 1)));
        if (FormMaterializer.item(ingotForm, gasLike).isPresent()
                && !FormProperties.of(ingotForm, gasLike).formValid()) {
            helper.fail("invalid material form was materialized");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_formItemHeatCoolsInWorldAndConservesLedger")
    public static void formItemHeatCoolsInWorldAndConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block", "ingot"));
        if (material == null) {
            helper.fail("no material valid for ingot form");
            return;
        }
        ResourceLocation ingotForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot");
        ItemStack stack = FormMaterializer.item(ingotForm, material).orElse(null);
        if (stack == null) {
            helper.fail("ingot form item missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        FormHeat.apply(stack, 450.0, 300.0);
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, stack);
        entity.setNoGravity(true);
        double initialItems = HeatLedger.report(level).items();
        if (!level.addFreshEntity(entity)) {
            helper.fail("heated item entity could not enter the test level");
            return;
        }
        double ambient = FieldManager.temperatureAt(level, entity.blockPosition());
        HeatLedger.Report before = HeatLedger.report(level);
        double expected = FormHeat.excessHeat(table, entity.getItem(), ambient);
        if (expected <= 0.0 || Math.abs(before.items() - initialItems - expected) > 1.0e-6) {
            helper.fail("hot item heat mismatch: initial=" + initialItems + " expected=" + expected
                    + " observed=" + before.items() + " ambient=" + ambient);
            return;
        }
        FormItemHeat.tickNow(level);
        HeatLedger.Report after = HeatLedger.report(level);
        Double temperature = FormHeat.temperatureOf(entity.getItem());
        if (temperature == null || temperature >= 450.0) {
            helper.fail("item entity did not cool: " + temperature + " ambient=" + ambient);
            return;
        }
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        if (Math.abs(after.total() - before.total()) > tolerance) {
            helper.fail("item cooling broke heat ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        if (after.items() >= before.items()) {
            helper.fail("item heat did not decrease: " + before.items() + " -> " + after.items());
            return;
        }
        entity.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void liquidSolidifiesIntoFormAndConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        for (double amount : List.of(0.25, 1.5)) {
            ContentCell original = ContentCell.of(material, amount, 1.0, 250.0);
            ContentField.get(level).put(pos, original);
            if (FormThermal.solidifyLiquid(level, pos, table)
                    || !ContentField.get(level).cell(pos).equals(original)) {
                helper.fail("non-unit liquid became one solid block: " + amount);
                return;
            }
        }
        ContentField.get(level).put(pos, ContentCell.of(material, 1.0, 1.0, 250.0));
        HeatLedger.Report before = HeatLedger.report(level);
        if (!FormThermal.solidifyLiquid(level, pos, table)) {
            helper.fail("cold liquid did not solidify");
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)
                || !entity.composition().equals(material)) {
            helper.fail("solidified liquid did not create a material form block");
            return;
        }
        if (!ContentField.get(level).cell(pos).empty()) {
            helper.fail("solidified liquid remained in the liquid field");
            return;
        }
        HeatLedger.Report after = HeatLedger.report(level);
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        if (Math.abs(after.total() - before.total()) > tolerance) {
            helper.fail("liquid solidification broke heat ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        if (Math.abs(after.latent() - before.latent()) <= 1.0e-6
                || after.environment() < before.environment() - tolerance) {
            helper.fail("solidification latent exchange was not recorded: latent "
                    + before.latent() + " -> " + after.latent() + " env "
                    + before.environment() + " -> " + after.environment());
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void gasDepositsIntoFormAndConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 4, 2));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        FieldManager.clearGas(level);
        String formula = GasSubstance.of(table, material.counts()).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                formula, 0.25, 200.0);
        if (FormThermal.depositGas(level, pos, table, formula, 0.25, 200.0)
                || FormThermal.depositGas(level, pos, table, formula, 1.0, 200.0)
                || Math.abs(FieldManager.gasSpeciesAt(level, pos, 1.0)
                .getOrDefault(formula, 0.0) - 0.25) > 1.0e-9) {
            helper.fail("partial gas deposit changed the gas inventory");
            return;
        }
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                formula, 0.75, 200.0);
        HeatLedger.Report before = HeatLedger.report(level);
        if (!FormThermal.depositGas(level, pos, table, formula, 1.0, 200.0)) {
            helper.fail("cold gas did not deposit");
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)
                || !entity.composition().counts().equals(material.counts())) {
            helper.fail("gas deposition did not create a material form block");
            return;
        }
        HeatLedger.Report after = HeatLedger.report(level);
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        if (Math.abs(after.total() - before.total()) > tolerance) {
            helper.fail("gas deposition broke heat ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        if (after.gas() >= before.gas()) {
            helper.fail("gas was not consumed by deposition");
            return;
        }
        if (Math.abs(after.latent() - before.latent()) <= 1.0e-6
                || after.environment() < before.environment() - tolerance) {
            helper.fail("deposition latent exchange was not recorded: latent "
                    + before.latent() + " -> " + after.latent() + " env "
                    + before.environment() + " -> " + after.environment());
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        FieldManager.clearGas(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void overheatedItemTransitionsAndConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block", "ingot"));
        if (material == null) {
            helper.fail("no material valid for ingot form");
            return;
        }
        ResourceLocation ingotForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot");
        ItemStack stack = FormMaterializer.item(ingotForm, material).orElse(null);
        if (stack == null) {
            helper.fail("ingot form item missing");
            return;
        }
        FormThermal.State state = FormThermal.state(table, material, 300.0, 1.0);
        double hot = state.meltingPoint() + 20.0;
        FormHeat.apply(stack, hot, 300.0);
        stack.set(ElesoraComponents.STRUCTURE.get(), new FormStructure(StructureKind.POLYCRYSTAL));
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var contents = stack.copy();
        contents.set(ElesoraComponents.CONTENT_CELL.get(), ContentCell.of(material, 0.5, 0.25, 300));
        var assembly = stack.copy();
        assembly.set(ElesoraComponents.FINISH_ASSEMBLY.get(), new FinishAssembly(material, material, List.of()));
        for (var protectedStack : List.of(contents, assembly)) {
            var snapshot = protectedStack.copy();
            if (FormThermal.overheatItem(level, table, protectedStack, pos, hot)
                    || !ItemStack.matches(snapshot, protectedStack)) {
                helper.fail("overheated item lost its independent contents or assembly");
                return;
            }
        }
        if (FormThermal.state(table, material, hot, 1.0).phase() == Phase.LIQUID) {
            var occupied = ContentCell.of(material, 1.0, 0.75, 300);
            ContentField.get(level).put(pos, occupied);
            var probe = stack.copy();
            if (FormThermal.overheatItem(level, table, probe, pos, hot)
                    || probe.getCount() != 1 || !ContentField.get(level).cell(pos).equals(occupied)) {
                helper.fail("overheated item changed when liquid target refused it");
                return;
            }
        }
        ContentField.get(level).put(pos, ContentCell.EMPTY);
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, stack);
        entity.setNoGravity(true);
        level.addFreshEntity(entity);
        HeatLedger.Report before = HeatLedger.report(level);
        FormItemHeat.tickNow(level);
        HeatLedger.Report after = HeatLedger.report(level);
        if (entity.isAlive() && !entity.getItem().isEmpty()) {
            helper.fail("overheated solid item survived phase transition: " + entity.getItem());
            return;
        }
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        if (Math.abs(after.total() - before.total()) > tolerance) {
            helper.fail("overheated item transition broke heat ledger: " + before.total()
                    + " -> " + after.total());
            return;
        }
        ContentField.get(level).put(pos, ContentCell.EMPTY);
        if (entity.isAlive()) {
            entity.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formPhysicalProjectionConservesMassAndVolume(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block", "ingot"));
        if (material == null) {
            helper.fail("no material valid for block and ingot");
            return;
        }
        ResourceLocation blockForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        ResourceLocation ingotForm = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "ingot");
        double blockMass = FormPhysical.mass(table, material, blockForm);
        double ingotMass = FormPhysical.mass(table, material, ingotForm);
        if (blockMass <= 0.0 || ingotMass <= 0.0) {
            helper.fail("physical mass projection was not positive");
            return;
        }
        int blockUnits = FormConversion.units(blockForm);
        int ingotUnits = FormConversion.units(ingotForm);
        if (!FormPhysical.conservesMass(blockUnits, ingotUnits * 9, 1.0e-9)
                || Math.abs(blockMass - ingotMass * 9.0) > 1.0e-6) {
            helper.fail("mass projection did not follow form units: block=" + blockMass
                    + " nineIngots=" + ingotMass * 9.0);
            return;
        }
        var blockQuantity = FormPhysical.quantity(table, material, blockForm, 1).orElseThrow();
        var ingotQuantity = FormPhysical.quantity(table, material, ingotForm, 9).orElseThrow();
        if (blockQuantity.moles() != ingotQuantity.moles() || blockQuantity.mass() != ingotQuantity.mass()
                || FormPhysical.quantity(table, material, ingotForm, 0).isPresent()) {
            helper.fail("form calibration changed during equivalent conversion");
            return;
        }
        double blockVolume = FormPhysical.volume(blockForm);
        double ingotVolume = FormPhysical.volume(ingotForm);
        if (blockVolume <= 0.0 || ingotVolume <= 0.0) {
            helper.fail("physical volume projection was not positive");
            return;
        }
        if (!FormPhysical.conservesVolume(blockForm, 1, ingotForm, 9, 0.15)) {
            helper.fail("block/ingot volume projection diverged: block=" + blockVolume
                    + " nineIngots=" + ingotVolume * 9.0);
            return;
        }
        if (FormPhysical.volumeOfUnits(blockForm, blockUnits) != blockVolume
                && Math.abs(FormPhysical.volumeOfUnits(blockForm, blockUnits) - blockVolume) > 1.0e-9) {
            helper.fail("volumeOfUnits did not preserve full-block volume");
            return;
        }
        ItemStack stack = FormMaterializer.blockItem(blockForm, material).orElse(null);
        if (stack == null || Math.abs(FormPhysical.volume(stack) - blockVolume) > 1.0e-9
                || FormPhysical.quantity(stack, table).isEmpty()
                || Math.abs(FormPhysical.quantity(stack, table).orElseThrow().mass() - blockMass) > 1.0e-6) {
            helper.fail("stack physical projection mismatch");
            return;
        }
        ItemStack withContent = stack.copy();
        withContent.set(ElesoraComponents.CONTENT_CELL.get(), ContentCell.of(material, 1.0, 0.5));
        ItemStack withFinish = stack.copy();
        withFinish.set(ElesoraComponents.FINISH_ASSEMBLY.get(), new FinishAssembly(material, material, List.of()));
        if (FormPhysical.quantity(withContent, table).isPresent()
                || FormPhysical.quantity(withFinish, table).isPresent()) {
            helper.fail("physical projection must be unknown for stacks with separate contents or finish");
            return;
        }
        double unitVolume = blockVolume / blockUnits;
        double blockDensity = FormPhysical.density(table, material, blockForm);
        List<String> allForms = new java.util.ArrayList<>(ITEM_FORMS);
        allForms.addAll(BLOCK_FORMS);
        for (String form : allForms) {
            ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form);
            int units = FormConversion.units(formId);
            double volume = FormPhysical.volume(formId);
            if (units <= 0 || volume <= 0.0) {
                helper.fail("form missing units/volume projection: " + form
                        + " units=" + units + " volume=" + volume);
                return;
            }
            double ratio = volume / units;
            if (Math.abs(ratio - unitVolume) > unitVolume * 1.0e-6) {
                helper.fail("form units/volume ratio mismatch: " + form
                        + " ratio=" + ratio + " expected=" + unitVolume);
                return;
            }
            double density = FormPhysical.density(table, material, formId);
            if (Math.abs(density - blockDensity) > Math.max(1.0e-6, Math.abs(blockDensity) * 1.0e-6)) {
                helper.fail("form density diverged from units/volume: " + form + " " + density);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_sealedContainerBlocksSaturatedVaporTransition")
    public static void sealedContainerBlocksSaturatedVaporTransition(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        FormThermal.State state = FormThermal.state(table, material, 300.0, 1.0);
        double hot = state.boilingPoint() + 50.0;
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(3, 3, 3));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos current = center.offset(dx, dy, dz);
                    boolean boundary = Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy != 0;
                    level.setBlockAndUpdate(current,
                            boundary ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        String formula = GasSubstance.of(table, material.counts()).formula();
        hot = Math.min(4999.0, state.boilingPoint() + 50.0);
        FieldManager.clearGas(level);
        boolean prepared = false;
        for (double amount = 1.0e-3; amount <= 1.0e9; amount *= 10.0) {
            FieldManager.clearGas(level);
            FieldManager.injectGas(level, center.getX() + 0.5, center.getY() + 0.5,
                    center.getZ() + 0.5, formula, amount, hot);
            double pressure = FieldManager.state(level).gasPressureAt(center.getX() + 0.5,
                    center.getY() + 0.5, center.getZ() + 0.5);
            double saturation = LiquidVapour.saturationPressure(table, formula, hot);
            double partial = FieldManager.state(level).gasPartialPressure(center.getX() + 0.5,
                    center.getY() + 0.5, center.getZ() + 0.5, 2.0, formula);
            FormThermal.State probeState = FormThermal.state(table, material, hot, pressure);
            if (probeState.phase() == Phase.GAS && partial >= saturation) {
                prepared = true;
                break;
            }
        }
        if (!prepared) {
            FieldManager.clearGas(level);
            FieldManager.injectGas(level, center.getX() + 0.5, center.getY() + 0.5,
                    center.getZ() + 0.5, formula, 1.0e6, hot);
            FormThermal.State artificial = new FormThermal.State(Phase.GAS,
                    state.meltingPoint(), state.boilingPoint(), state.heatCapacity(),
                    state.latentEnergy());
            if (!FormThermal.saturationLimited(level, center, table, material, artificial, hot)) {
                helper.fail("test setup did not reach saturation");
                return;
            }
            prepared = true;
            ResourceLocation formIdFallback = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
            level.setBlockAndUpdate(center, ModBlocks.formBlock(formIdFallback).defaultBlockState());
            if (!(level.getBlockEntity(center) instanceof FormBlockEntity entityFallback)) {
                helper.fail("form block entity missing");
                return;
            }
            entityFallback.setComposition(material);
            entityFallback.setTemperature(hot);
            if (FormThermal.tryTransition(level, center, table)
                    && level.getBlockState(center).getBlock() instanceof FormBlock) {
                helper.fail("sealed saturated vapor still transitioned");
                return;
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        level.setBlockAndUpdate(center.offset(dx, dy, dz),
                                Blocks.AIR.defaultBlockState());
                    }
                }
            }
            FieldManager.clearGas(level);
            HeatLedger.clear(level);
            helper.succeed();
            return;
        }
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        level.setBlockAndUpdate(center, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(center) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        entity.setComposition(material);
        entity.setTemperature(hot);
        double before = HeatLedger.report(level).total();
        if (FormThermal.tryTransition(level, center, table)) {
            helper.fail("sealed saturated vapor still transitioned to gas");
            return;
        }
        if (!(level.getBlockState(center).getBlock() instanceof FormBlock)) {
            helper.fail("block was removed despite saturation constraint");
            return;
        }
        double after = HeatLedger.report(level).total();
        if (Math.abs(after - before) > Math.max(1.0e-3, Math.abs(before) * 1.0e-9)) {
            helper.fail("saturation constraint broke heat ledger");
            return;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlockAndUpdate(center.offset(dx, dy, dz),
                            Blocks.AIR.defaultBlockState());
                }
            }
        }
        FieldManager.clearGas(level);
        HeatLedger.clear(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_formma_latentHeatPinsTemperatureUntilTransitionCompletes")
    public static void latentHeatPinsTemperatureUntilTransitionCompletes(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        FormThermal.State state = FormThermal.state(table, material, 300.0, 1.0);
        if (state.heatCapacity() <= 1.0e-9 || state.latentEnergy() <= 1.0e-9) {
            helper.fail("invalid thermal state");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        entity.setComposition(material);
        double half = state.meltingPoint()
                + 0.5 * state.latentEnergy() / state.heatCapacity();
        entity.setTemperature(half);
        double before = HeatLedger.report(level).total();
        if (FormThermal.tryTransition(level, pos, table)) {
            helper.fail("phase transition completed before latent heat was supplied");
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity pinned)) {
            helper.fail("block was removed during latent plateau");
            return;
        }
        if (Math.abs(pinned.temperature() - state.meltingPoint()) > 1.0e-4) {
            helper.fail("temperature was not pinned at Tm: " + pinned.temperature()
                    + " vs " + state.meltingPoint());
            return;
        }
        if (pinned.phaseChangeProgress() <= 0.0 || pinned.phaseChangeProgress() >= 1.0) {
            helper.fail("latent progress out of range: " + pinned.phaseChangeProgress());
            return;
        }
        double after = HeatLedger.report(level).total();
        if (Math.abs(after - before) > Math.max(1.0e-3, Math.abs(before) * 1.0e-9)) {
            helper.fail("latent plateau broke heat ledger: " + before + " -> " + after);
            return;
        }
        CompoundTag saved = pinned.saveWithFullMetadata(level.registryAccess());
        FormBlockEntity loaded = new FormBlockEntity(pos, level.getBlockState(pos));
        loaded.loadWithComponents(saved, level.registryAccess());
        if (Math.abs(loaded.phaseChangeProgress() - pinned.phaseChangeProgress()) > 1.0e-9
                || Math.abs(loaded.phaseChangeTarget() - pinned.phaseChangeTarget()) > 1.0e-9) {
            helper.fail("latent plateau state did not persist");
            return;
        }
        pinned.setTemperature(state.meltingPoint()
                + 2.0 * state.latentEnergy() / state.heatCapacity());
        double completionBefore = HeatLedger.report(level).total();
        if (!FormThermal.tryTransition(level, pos, table)) {
            helper.fail("phase transition did not complete after latent heat");
            return;
        }
        if (!level.getBlockState(pos).isAir()) {
            helper.fail("solid block survived completed phase transition");
            return;
        }
        double completionAfter = HeatLedger.report(level).total();
        if (Math.abs(completionAfter - completionBefore)
                > Math.max(1.0e-3, Math.abs(completionBefore) * 1.0e-9)) {
            helper.fail("completed phase transition broke heat ledger");
            return;
        }
        ContentField.get(level).clear();
        HeatLedger.clear(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void conductiveFormTransmitsRedstoneWithAttenuation(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        CompositionData conductor = null;
        CompositionData insulator = null;
        for (int index = 0; index < table.elements().size(); index++) {
            for (int count = 1; count <= 3; count++) {
                CompositionData candidate = new CompositionData("M" + count,
                        List.of(new ElementCount(index, count)));
                FormProperties properties = FormProperties.of(formId, candidate);
                if (!properties.formValid()) {
                    continue;
                }
                if (conductor == null && FormElectrical.conductive(properties)) {
                    conductor = candidate;
                } else if (insulator == null && !FormElectrical.conductive(properties)) {
                    insulator = candidate;
                }
            }
        }
        if (conductor == null || insulator == null) {
            helper.fail("conductive/insulating form materials not found");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 3, 4));
        BlockPos second = pos.east();
        BlockPos signalPos = pos.west();
        for (BlockPos clear : List.of(pos, second, signalPos, signalPos.west())) {
            level.setBlockAndUpdate(clear, Blocks.AIR.defaultBlockState());
        }
        Block formBlock = ModBlocks.formBlock(formId);
        level.setBlockAndUpdate(pos, formBlock.defaultBlockState());
        level.setBlockAndUpdate(second, formBlock.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity firstEntity)
                || !(level.getBlockEntity(second) instanceof FormBlockEntity secondEntity)) {
            helper.fail("form block entities missing");
            return;
        }
        firstEntity.setComposition(conductor);
        secondEntity.setComposition(conductor);
        level.setBlockAndUpdate(signalPos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        BlockState firstState = level.getBlockState(pos);
        int signal = firstState.getSignal(level, pos, Direction.WEST);
        FormProperties properties = FormProperties.of(formId, conductor);
        int expected = FormElectrical.transmit(properties, 15);
        if (signal != expected || signal <= 0 || signal >= 15) {
            helper.fail("conductive form signal mismatch: got " + signal + " expected " + expected);
            return;
        }
        int chained = level.getBlockState(second).getSignal(level, second, Direction.WEST);
        if (chained <= 0 || chained > signal) {
            helper.fail("conductive form chain did not attenuate: first=" + signal
                    + " second=" + chained);
            return;
        }
        BlockPos insulatingPos = pos.south(2);
        BlockPos insulatingSignal = insulatingPos.west();
        level.setBlockAndUpdate(insulatingPos, formBlock.defaultBlockState());
        if (!(level.getBlockEntity(insulatingPos) instanceof FormBlockEntity insulatingEntity)) {
            helper.fail("insulating form block entity missing");
            return;
        }
        insulatingEntity.setComposition(insulator);
        level.setBlockAndUpdate(insulatingSignal, Blocks.REDSTONE_BLOCK.defaultBlockState());
        if (level.getBlockState(insulatingPos).getSignal(level, insulatingPos, Direction.WEST) != 0) {
            helper.fail("non-conductive form emitted redstone signal");
            return;
        }
        for (BlockPos clear : List.of(pos, second, signalPos, insulatingPos, insulatingSignal)) {
            level.setBlockAndUpdate(clear, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void explosiveFormDetonatesOnNeighborSignal(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData explosive = null;
        for (int index = 0; index < table.elements().size() && explosive == null; index++) {
            for (int count = 1; count <= 3; count++) {
                CompositionData candidate = new CompositionData("M" + count,
                        List.of(new ElementCount(index, count)));
                if (FormProperties.of(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block"),
                        candidate).formValid()
                        && FormExplosive.explosive(FormProperties.of(
                        ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block"), candidate))) {
                    explosive = candidate;
                    break;
                }
            }
        }
        if (explosive == null) {
            helper.fail("no explosive form material found");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 4, 5));
        BlockPos signalPos = pos.east();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(signalPos, Blocks.AIR.defaultBlockState());
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        level.setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        entity.setComposition(explosive);
        level.setBlockAndUpdate(signalPos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        if (level.getBlockState(pos).getBlock() == ModBlocks.formBlock(formId)) {
            helper.fail("explosive form did not detonate on redstone signal");
            return;
        }
        for (BlockPos cleanup : BlockPos.betweenClosed(pos.offset(-4, -4, -4), pos.offset(4, 4, 4))) {
            level.setBlockAndUpdate(cleanup, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reversePartnerReleaseConservesMassHeatAndBudget(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        List<ElementCount> counts = material.counts();
        int atomsPerMolecule = counts.stream().mapToInt(ElementCount::count).sum();
        String formula = GasSubstance.of(table, counts).formula();
        CompositionData partner = new CompositionData(formula, counts);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        List<BlockPos> neighbors = FormReaction.diffusionTargets(pos, 6);
        for (BlockPos neighbor : neighbors) {
            level.setBlockAndUpdate(neighbor, Blocks.AIR.defaultBlockState());
            ContentField.get(level).put(neighbor, ContentCell.EMPTY);
        }
        FieldManager.clearGas(level);
        double tolerance = 1.0e-3;
        double gasBefore = HeatLedger.report(level).total();
        FormReaction.ReleaseResult gas = FormReaction.releasePartner(level, pos, table, partner,
                Phase.GAS, 2.0, 300.0, 3);
        if (!gas.released() || gas.slots() != 3) {
            helper.fail("gas reverse release did not use diffusion budget: " + gas);
            return;
        }
        double gasMoles = FieldManager.state(level).gasSpeciesAt(pos.getX() + 0.5,
                pos.getY() + 0.5, pos.getZ() + 0.5, 3.0).getOrDefault(formula, 0.0);
        if (Math.abs(gasMoles * atomsPerMolecule - 2.0 * atomsPerMolecule) > tolerance) {
            helper.fail("gas reverse release lost element count: " + gasMoles);
            return;
        }
        double gasAfter = HeatLedger.report(level).total();
        if (Math.abs(gasAfter - gasBefore) > Math.max(1.0e-3, Math.abs(gasBefore) * 1.0e-9)) {
            helper.fail("gas reverse release broke heat ledger");
            return;
        }
        FieldManager.clearGas(level);
        double liquidBefore = HeatLedger.report(level).total();
        FormReaction.ReleaseResult liquid = FormReaction.releasePartner(level, pos, table, partner,
                Phase.LIQUID, 2.0, 300.0, 2);
        if (!liquid.released() || liquid.slots() != 2) {
            helper.fail("liquid reverse release did not use diffusion budget: " + liquid);
            return;
        }
        double liquidMoles = 0.0;
        for (var entry : ContentField.get(level).snapshot().entrySet()) {
            if (entry.getKey().distManhattan(pos) > 1) {
                continue;
            }
            for (var species : entry.getValue().moles().entrySet()) {
                if (species.getKey().counts().equals(counts)) {
                    liquidMoles += species.getValue();
                }
            }
        }
        if (Math.abs(liquidMoles - 2.0) > tolerance) {
            helper.fail("liquid reverse release lost moles: " + liquidMoles);
            return;
        }
        double liquidAfter = HeatLedger.report(level).total();
        if (Math.abs(liquidAfter - liquidBefore) > Math.max(1.0e-3, Math.abs(liquidBefore) * 1.0e-9)) {
            helper.fail("liquid reverse release broke heat ledger");
            return;
        }
        for (BlockPos neighbor : neighbors) {
            ContentField.get(level).put(neighbor, ContentCell.EMPTY);
        }
        double solidBefore = HeatLedger.report(level).total();
        for (double amount : List.of(0.5, 3.0)) {
            FormReaction.ReleaseResult rejected = FormReaction.releasePartner(level, pos, table,
                    partner, Phase.SOLID, amount, 300.0, 2);
            if (rejected.released() || rejected.moles() != 0.0) {
                helper.fail("invalid solid release committed: " + rejected);
                return;
            }
        }
        FormReaction.ReleaseResult solid = FormReaction.releasePartner(level, pos, table, partner,
                Phase.SOLID, 2.0, 300.0, 2);
        if (!solid.released() || solid.slots() != 2) {
            helper.fail("solid reverse release did not use diffusion budget: " + solid);
            return;
        }
        int placedAtoms = 0;
        for (BlockPos neighbor : neighbors) {
            if (level.getBlockEntity(neighbor) instanceof FormBlockEntity released
                    && released.composition().counts().equals(counts)) {
                placedAtoms += atomsPerMolecule;
            }
        }
        if (placedAtoms != 2 * atomsPerMolecule) {
            helper.fail("solid reverse release lost element count: " + placedAtoms);
            return;
        }
        double solidAfter = HeatLedger.report(level).total();
        if (Math.abs(solidAfter - solidBefore) > Math.max(1.0e-3, Math.abs(solidBefore) * 1.0e-9)) {
            helper.fail("solid reverse release broke heat ledger");
            return;
        }
        for (BlockPos neighbor : neighbors) {
            level.setBlockAndUpdate(neighbor, Blocks.STONE.defaultBlockState());
        }
        double fallbackBefore = HeatLedger.report(level).total();
        FormReaction.ReleaseResult blocked = FormReaction.releasePartner(level, pos, table, partner,
                Phase.SOLID, 1.0, 300.0, 2);
        if (blocked.released() || blocked.slots() != 0) {
            helper.fail("blocked solid reverse release did not fall back: " + blocked);
            return;
        }
        double fallbackAfter = HeatLedger.report(level).total();
        if (Math.abs(fallbackAfter - fallbackBefore)
                > Math.max(1.0e-3, Math.abs(fallbackBefore) * 1.0e-9)) {
            helper.fail("blocked reverse release broke heat ledger");
            return;
        }
        for (BlockPos neighbor : neighbors) {
            level.setBlockAndUpdate(neighbor, Blocks.AIR.defaultBlockState());
        }
        FieldManager.clearGas(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reactionStatePersistsOnBlockEntity(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        CompositionData product = new CompositionData("P", material.counts());
        entity.setComposition(material);
        entity.applyReaction(product, material, 1);
        entity.setReactionProgress(0.25);
        entity.setCatalystState(0.4, 0.7);
        entity.setDiffusionGradientUsed(3.0);
        CompoundTag tag = entity.saveWithFullMetadata(level.registryAccess());
        FormBlockEntity loaded = new FormBlockEntity(pos, level.getBlockState(pos));
        loaded.loadWithComponents(tag, level.registryAccess());
        if (!product.equals(loaded.composition()) || !material.equals(loaded.reverseComposition())
                || loaded.reactionDirection() != 1
                || Math.abs(loaded.reactionProgress() - 0.25) > 1.0e-9
                || Math.abs(loaded.catalystOccupancy() - 0.4) > 1.0e-9
                || Math.abs(loaded.catalystIntegrity() - 0.7) > 1.0e-9
                || Math.abs(loaded.diffusionGradientUsed() - 3.0) > 1.0e-9) {
            helper.fail("reaction state did not survive block entity round-trip");
            return;
        }
        FormReaction.regenerateCatalyst(loaded);
        if (loaded.catalystOccupancy() >= 0.4 || loaded.catalystIntegrity() <= 0.7) {
            helper.fail("catalyst regeneration did not recover occupancy/integrity");
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        levelCleanup(helper, pos);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void formStructurePersistsAndClearsOnRemelt(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("element table unavailable");
            return;
        }
        CompositionData material = validMaterial(table, List.of("block"));
        if (material == null) {
            helper.fail("no material valid for block form");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity entity)) {
            helper.fail("form block entity missing");
            return;
        }
        entity.setComposition(material);
        entity.setStructure(StructureKind.POLYCRYSTAL);
        if (entity.structure() != StructureKind.POLYCRYSTAL) {
            helper.fail("structure was not stored on form block entity");
            return;
        }
        FormThermal.State state = FormThermal.state(table, material,
                entity.temperature(), 1.0);
        entity.setTemperature(state.meltingPoint() + 5.0);
        FormThermal.updateStructure(table, entity, entity.temperature(), entity.temperature(), 20);
        if (entity.structure() != null) {
            helper.fail("remelt above Tm did not clear structure");
            return;
        }
        entity.setStructure(StructureKind.POLYCRYSTAL);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockState blockState = level.getBlockState(pos);
        blockState.getBlock().playerDestroy(level, player, pos, blockState, entity, ItemStack.EMPTY);
        boolean recovered = false;
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(1.5))) {
            FormStructure structure = drop.getItem().get(ElesoraComponents.STRUCTURE.get());
            if (structure != null && structure.kind() == StructureKind.POLYCRYSTAL) {
                recovered = true;
                drop.discard();
                break;
            }
        }
        if (!recovered) {
            helper.fail("dropped form item lost structure component");
            return;
        }
        levelCleanup(helper, pos);
        helper.succeed();
    }

    private static CompositionData validMaterial(ElementTable table, List<String> forms) {
        if (table == null) {
            return null;
        }
        for (int index = 0; index < table.elements().size(); index++) {
            for (int count = 1; count <= 3; count++) {
                CompositionData candidate = new CompositionData("M" + count,
                        List.of(new ElementCount(index, count)));
                boolean valid = true;
                for (String form : forms) {
                    if (!FormProperties.of(ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form),
                            candidate).formValid()) {
                        valid = false;
                        break;
                    }
                }
                if (valid) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static void place(ServerLevel level, Player player, BlockPos pos, Block block) {
        BlockPos support = pos.below();
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        ItemStack stack = new ItemStack(block.asItem());
        BlockPlaceContext context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND,
                stack, new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false));
        BlockState state = block.getStateForPlacement(context);
        level.setBlockAndUpdate(pos, state == null ? block.defaultBlockState() : state);
    }

    private static void levelCleanup(GameTestHelper helper, BlockPos pos) {
        helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        for (ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(2.0))) {
            drop.discard();
        }
    }
}

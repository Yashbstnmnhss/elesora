package com.agsl.elesora.platform;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class InteropMatrixGameTests {
    private static final List<String> EVENTS = new ArrayList<>();
    private static final List<String> PISTON_LOG = new ArrayList<>();
    private static volatile boolean recording;
    private static volatile boolean pistonLogging;
    private static volatile boolean cancelUse;
    private static volatile String eventTag = "";

    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, (UseItemOnBlockEvent event) -> {
            if (cancelUse && recording
                    && event.getUsePhase() == UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK) {
                event.setCanceled(true);
                record("useCanceled");
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (UseItemOnBlockEvent event) -> {
            record("use:" + event.getUsePhase());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent event) -> {
            record(event instanceof BlockEvent.EntityMultiPlaceEvent ? "multiPlace" : "place");
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.NeighborNotifyEvent event) -> {
            record("notify@" + posKey(event.getPos()));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockDropsEvent event) -> {
            record("drops@" + posKey(event.getPos()));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ExplosionEvent.Start event) -> {
            record("explodeStart");
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ExplosionEvent.Detonate event) -> {
            record("explodeDetonate");
        });
    }

    private InteropMatrixGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void doorHalves(GameTestHelper helper) {
        eventTag = "S1";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.COPPER_DOOR, Items.HONEYCOMB, Items.WAXED_COPPER_DOOR,
                marker("baseA", 1, 2), marker("filmA", 2, 3));
        if (hand == null) {
            helper.fail("door finish assembly unavailable");
            return;
        }
        hand.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        place(hand, player, InteractionHand.MAIN_HAND, pos.below());
        List<String> errors = new ArrayList<>();
        String events = events();
        BlockState lower = level.getBlockState(pos);
        BlockState upper = level.getBlockState(pos.above());
        int held = hand.getCount();
        boolean dataLower = hasData(level, pos);
        boolean dataUpper = hasData(level, pos.above());
        level.removeBlock(pos, false);
        lower.getBlock().playerDestroy(level, player, pos, lower, null, new ItemStack(Items.DIAMOND_PICKAXE));
        String drops = drops(level, pos);
        long residue = residue(level, pos);
        BlockState upperAfter = level.getBlockState(pos.above());
        recording = false;
        evidence("S1", "events=" + events, "handAfter=" + held, "lower=" + lower,
                "upper=" + upper, "upperAfterBreak=" + upperAfter,
                "dataLower=" + dataLower, "dataUpper=" + dataUpper,
                "drops=" + drops, "residue=" + residue);
        if (!events.contains("multiPlace") || events.contains(">place@")) {
            errors.add("expected multi-block place event, got " + events);
        }
        if (held != 1) {
            errors.add("door placement consumed wrong count: " + held);
        }
        if (!lower.is(Blocks.WAXED_COPPER_DOOR) || !upper.is(Blocks.WAXED_COPPER_DOOR)
                || upper.getValue(DoorBlock.HALF) != DoubleBlockHalf.UPPER) {
            errors.add("door halves not placed: " + lower + " / " + upper);
        }
        if (dataLower || dataUpper) {
            errors.add("door placement stored provenance");
        }
        if (!drops.contains("waxed_copper_doorx1") || drops.contains("finish=")) {
            errors.add("door drop not vanilla: " + drops);
        }
        if (residue != 0) {
            errors.add("door residue=" + residue);
        }
        finish(helper, errors);
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void doubleSlab(GameTestHelper helper) {
        eventTag = "S2";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.CUT_COPPER_SLAB, Items.HONEYCOMB, Items.WAXED_CUT_COPPER_SLAB,
                marker("baseB", 1, 2), marker("filmB", 2, 3));
        if (hand == null) {
            helper.fail("slab finish assembly unavailable");
            return;
        }
        hand.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        place(hand, player, InteractionHand.MAIN_HAND, pos.below());
        BlockState first = level.getBlockState(pos);
        boolean dataAfterFirst = hasData(level, pos);
        place(hand, player, InteractionHand.MAIN_HAND, pos);
        List<String> errors = new ArrayList<>();
        String events = events();
        BlockState doubled = level.getBlockState(pos);
        int held = hand.getCount();
        boolean dataAfterSecond = hasData(level, pos);
        level.removeBlock(pos, false);
        doubled.getBlock().playerDestroy(level, player, pos, doubled, null, new ItemStack(Items.DIAMOND_PICKAXE));
        String dropList = drops(level, pos);
        long residue = residue(level, pos);
        recording = false;
        evidence("S2", "events=" + events, "handAfter=" + held, "first=" + first,
                "doubled=" + doubled, "dataAfterFirst=" + dataAfterFirst,
                "dataAfterSecond=" + dataAfterSecond,
                "drops=" + dropList, "residue=" + residue);
        if (!first.getValue(SlabBlock.TYPE).equals(net.minecraft.world.level.block.state.properties.SlabType.BOTTOM)
                || doubled.getValue(SlabBlock.TYPE) != net.minecraft.world.level.block.state.properties.SlabType.DOUBLE) {
            errors.add("slab did not stack into a double slab: " + first + " / " + doubled);
        }
        if (held != 0) {
            errors.add("double slab consumed wrong count: " + held);
        }
        if (!dataAfterFirst || !dataAfterSecond) {
            errors.add("slab provenance missing: first=" + dataAfterFirst + " second=" + dataAfterSecond);
        }
        if (!dropList.contains("waxed_cut_copper_slabx2") || dropList.contains("finish=")) {
            errors.add("double slab drop not vanilla: " + dropList);
        }
        if (residue != 0) {
            errors.add("slab residue=" + residue);
        }
        finish(helper, errors);
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void repeatedCandle(GameTestHelper helper) {
        eventTag = "S3";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.CANDLE, Items.CYAN_DYE, Items.CYAN_CANDLE,
                marker("baseC", 1, 2), marker("filmC", 2, 3));
        if (hand == null) {
            helper.fail("candle finish assembly unavailable");
            return;
        }
        hand.setCount(4);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        List<Integer> counts = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            place(hand, player, InteractionHand.MAIN_HAND, i == 0 ? pos.below() : pos);
            counts.add(level.getBlockState(pos).getValue(BlockStateProperties.CANDLES));
        }
        List<String> errors = new ArrayList<>();
        String events = events();
        BlockState state = level.getBlockState(pos);
        int held = hand.getCount();
        boolean data = hasData(level, pos);
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        String dropList = drops(level, pos);
        long residue = residue(level, pos);
        recording = false;
        evidence("S3", "events=" + events, "handAfter=" + held, "candleCounts=" + counts,
                "state=" + state, "data=" + data, "drops=" + dropList, "residue=" + residue);
        if (!counts.equals(List.of(1, 2, 3))) {
            errors.add("candle counts wrong: " + counts);
        }
        if (held != 1) {
            errors.add("candle placement consumed wrong count: " + held);
        }
        if (!data) {
            errors.add("first candle placement lost provenance");
        }
        if (!dropList.contains("cyan_candlex3") || dropList.contains("finish=")) {
            errors.add("candle stack drop not vanilla: " + dropList);
        }
        if (residue != 0) {
            errors.add("candle residue=" + residue);
        }
        finish(helper, errors);
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_h1r6_interop")
    public static void pistonMove(GameTestHelper helper) {
        eventTag = "S4";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.west(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.west(2), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.COPPER_BLOCK, Items.HONEYCOMB, Items.WAXED_COPPER_BLOCK,
                marker("baseD", 1, 2), marker("filmD", 2, 3));
        if (hand == null) {
            helper.fail("block finish assembly unavailable");
            return;
        }
        hand.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        place(hand, player, InteractionHand.MAIN_HAND, pos.below());
        boolean dataBefore = hasData(level, pos);
        level.setBlockAndUpdate(pos.west(), Blocks.PISTON.defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(pos.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
        String setupEvents = events();
        PISTON_LOG.clear();
        pistonLogging = true;
        helper.runAfterDelay(8, () -> {
            List<String> errors = new ArrayList<>();
            pistonLogging = false;
            List<String> own = List.of(posKey(pos), posKey(pos.east()), posKey(pos.west()),
                    posKey(pos.west(2)));
            List<String> pistonEvents = new ArrayList<>();
            for (String entry : PISTON_LOG) {
                if (entry.startsWith("notify@") && own.contains(entry.substring("notify@".length()))) {
                    pistonEvents.add(entry);
                }
            }
            String events = setupEvents + ">" + String.join(">", pistonEvents);
            BlockState source = level.getBlockState(pos);
            BlockState target = level.getBlockState(pos.east());
            boolean dataSource = hasData(level, pos);
            boolean dataTarget = hasData(level, pos.east());
            level.removeBlock(pos.east(), false);
            target.getBlock().playerDestroy(level, player, pos.east(), target, null,
                    new ItemStack(Items.DIAMOND_PICKAXE));
            String dropList = drops(level, pos.east());
            long residue = residue(level, pos.east()) + residue(level, pos);
            recording = false;
            evidence("S4", "events=" + events, "source=" + source, "target=" + target,
                    "dataBefore=" + dataBefore, "dataSource=" + dataSource, "dataTarget=" + dataTarget,
                    "drops=" + dropList, "residue=" + residue);
            if ((!source.isAir() && !source.is(Blocks.PISTON_HEAD))
                    || !target.is(Blocks.WAXED_COPPER_BLOCK)) {
                errors.add("piston did not move the waxed block: source=" + source + " target=" + target);
            }
            if (!dataBefore || dataSource || dataTarget) {
                errors.add("piston provenance state: before=" + dataBefore
                        + " source=" + dataSource + " target=" + dataTarget);
            }
            if (!dropList.contains("waxed_copper_blockx1") || dropList.contains("finish=")) {
                errors.add("piston drop not vanilla: " + dropList);
            }
            if (residue != 0) {
                errors.add("piston residue=" + residue);
            }
            finish(helper, errors);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void explosion(GameTestHelper helper) {
        eventTag = "S5";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.COPPER_BLOCK, Items.HONEYCOMB, Items.WAXED_COPPER_BLOCK,
                marker("baseE", 1, 2), marker("filmE", 2, 3));
        if (hand == null) {
            helper.fail("block finish assembly unavailable");
            return;
        }
        hand.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        place(hand, player, InteractionHand.MAIN_HAND, pos.below());
        boolean dataBefore = hasData(level, pos);
        level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                2.0F, Level.ExplosionInteraction.TNT);
        List<String> errors = new ArrayList<>();
        String events = events();
        BlockState after = level.getBlockState(pos);
        boolean dataAfter = hasData(level, pos);
        String dropList = drops(level, pos);
        long residue = residue(level, pos);
        recording = false;
        evidence("S5", "events=" + events, "stateAfter=" + after,
                "dataBefore=" + dataBefore, "dataAfter=" + dataAfter,
                "drops=" + dropList, "residue=" + residue);
        if (!after.isAir()) {
            errors.add("waxed block survived explosion: " + after);
        }
        if (!dataBefore || dataAfter) {
            errors.add("explosion provenance state: before=" + dataBefore + " after=" + dataAfter);
        }
        if (!events.contains("explodeDetonate")) {
            errors.add("explosion detonate event missing: " + events);
        }
        if (dropList.contains("finish=")) {
            errors.add("explosion drop carried finish: " + dropList);
        }
        if (residue != 0) {
            errors.add("explosion residue=" + residue);
        }
        finish(helper, errors);
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void creativeClearThenReplay(GameTestHelper helper) {
        eventTag = "S6";
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack creativeStack = assembly(Items.COPPER_BLOCK, Items.HONEYCOMB, Items.WAXED_COPPER_BLOCK,
                marker("baseF", 1, 2), marker("filmF", 2, 3));
        ItemStack survivalStack = assembly(Items.COPPER_BLOCK, Items.HONEYCOMB, Items.WAXED_COPPER_BLOCK,
                marker("baseF", 1, 2), marker("filmF", 2, 3));
        if (creativeStack == null || survivalStack == null) {
            helper.fail("block finish assembly unavailable");
            return;
        }
        Player creative = helper.makeMockPlayer(GameType.CREATIVE);
        Player survival = helper.makeMockPlayer(GameType.SURVIVAL);
        creative.getAbilities().instabuild = true;
        creative.getAbilities().mayBuild = true;
        creativeStack.setCount(2);
        survivalStack.setCount(2);
        creative.setItemInHand(InteractionHand.MAIN_HAND, creativeStack);
        survival.setItemInHand(InteractionHand.MAIN_HAND, survivalStack);
        EVENTS.clear();
        recording = true;
        place(creativeStack, creative, InteractionHand.MAIN_HAND, pos.below());
        int creativeHeld = creativeStack.getCount();
        boolean creativeData = hasData(level, pos);
        level.removeBlock(pos, false);
        boolean clearedData = hasData(level, pos);
        place(survivalStack, survival, InteractionHand.MAIN_HAND, pos.below());
        int survivalHeld = survivalStack.getCount();
        boolean replayData = hasData(level, pos);
        BlockState state = level.getBlockState(pos);
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, survival, pos, state, null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        String dropList = drops(level, pos);
        long residue = residue(level, pos);
        String events = events();
        recording = false;
        evidence("S6", "events=" + events, "creativeHeld=" + creativeHeld,
                "creativeData=" + creativeData, "clearedData=" + clearedData,
                "survivalHeld=" + survivalHeld, "replayData=" + replayData,
                "state=" + state, "drops=" + dropList, "residue=" + residue);
        List<String> errors = new ArrayList<>();
        if (creativeHeld != 2 || creativeData) {
            errors.add("creative placement changed state: held=" + creativeHeld + " data=" + creativeData);
        }
        if (clearedData) {
            errors.add("creative clear left provenance");
        }
        if (survivalHeld != 1 || !replayData) {
            errors.add("survival replay failed: held=" + survivalHeld + " data=" + replayData);
        }
        if (!dropList.contains("finish=filmF")) {
            errors.add("replayed drop missing finish assembly: " + dropList);
        }
        if (residue != 0) {
            errors.add("creative residue=" + residue);
        }
        finish(helper, errors);
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void samePositionReplacement(GameTestHelper helper) {
        eventTag = "S7";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.COPPER_BLOCK, Items.HONEYCOMB, Items.WAXED_COPPER_BLOCK,
                marker("baseG", 1, 2), marker("filmG", 2, 3));
        if (hand == null) {
            helper.fail("block finish assembly unavailable");
            return;
        }
        hand.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        place(hand, player, InteractionHand.MAIN_HAND, pos.below());
        int held = hand.getCount();
        boolean dataBefore = hasData(level, pos);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        BlockState replacement = level.getBlockState(pos);
        boolean dataAfter = hasData(level, pos);
        level.removeBlock(pos, false);
        replacement.getBlock().playerDestroy(level, player, pos, replacement, null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        String dropList = drops(level, pos);
        long residue = residue(level, pos);
        String events = events();
        recording = false;
        evidence("S7", "events=" + events, "handAfter=" + held,
                "dataBefore=" + dataBefore, "replacement=" + replacement,
                "dataAfter=" + dataAfter, "drops=" + dropList, "residue=" + residue);
        List<String> errors = new ArrayList<>();
        if (held != 1 || !dataBefore) {
            errors.add("initial placement failed: held=" + held + " data=" + dataBefore);
        }
        if (!replacement.is(Blocks.STONE) || dataAfter) {
            errors.add("same-position replacement failed: state=" + replacement + " data=" + dataAfter);
        }
        if (!dropList.contains("cobblestone") || dropList.contains("finish=")) {
            errors.add("replacement drop carried finish: " + dropList);
        }
        if (residue != 0) {
            errors.add("replacement residue=" + residue);
        }
        finish(helper, errors);
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_h1r6_interop")
    public static void bypassModCancel(GameTestHelper helper) {
        eventTag = "S8";
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        ItemStack hand = assembly(Items.COPPER_BLOCK, Items.HONEYCOMB, Items.WAXED_COPPER_BLOCK,
                marker("baseH", 1, 2), marker("filmH", 2, 3));
        if (hand == null) {
            helper.fail("block finish assembly unavailable");
            return;
        }
        hand.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        EVENTS.clear();
        recording = true;
        cancelUse = true;
        place(hand, player, InteractionHand.MAIN_HAND, pos.below());
        cancelUse = false;
        String cancelEvents = events();
        int heldCancel = hand.getCount();
        BlockState canceledState = level.getBlockState(pos);
        boolean cancelData = hasData(level, pos);
        level.setBlockAndUpdate(pos, Blocks.WAXED_COPPER_BLOCK.defaultBlockState());
        BlockState bypassState = level.getBlockState(pos);
        boolean bypassData = hasData(level, pos);
        level.removeBlock(pos, false);
        bypassState.getBlock().playerDestroy(level, player, pos, bypassState, null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        String dropList = drops(level, pos);
        long residue = residue(level, pos);
        String events = events();
        recording = false;
        evidence("S8", "cancelEvents=" + cancelEvents, "events=" + events,
                "handAfterCancel=" + heldCancel, "canceledState=" + canceledState,
                "cancelData=" + cancelData, "bypassState=" + bypassState,
                "bypassData=" + bypassData, "drops=" + dropList, "residue=" + residue);
        List<String> errors = new ArrayList<>();
        if (!cancelEvents.contains("useCanceled") || !canceledState.isAir() || heldCancel != 2 || cancelData) {
            errors.add("mod cancellation did not suppress placement/held: events=" + cancelEvents
                    + " state=" + canceledState + " held=" + heldCancel + " data=" + cancelData);
        }
        if (!bypassState.is(Blocks.WAXED_COPPER_BLOCK) || bypassData) {
            errors.add("bypass placement stored provenance: state=" + bypassState + " data=" + bypassData);
        }
        if (!dropList.contains("waxed_copper_blockx1") || dropList.contains("finish=")) {
            errors.add("bypass drop not vanilla: " + dropList);
        }
        if (residue != 0) {
            errors.add("bypass residue=" + residue);
        }
        finish(helper, errors);
    }

    private static void place(ItemStack stack, Player player, InteractionHand hand, BlockPos target) {
        stack.useOn(new UseOnContext(player, hand,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
    }

    private static CompositionData marker(String formula, int variant, int count) {
        return new CompositionData(formula, List.of(new ElementCount(0, variant, count)));
    }

    private static ItemStack assembly(Item substrate, Item finish, Item output,
                                      CompositionData base, CompositionData film) {
        ItemStack result = new ItemStack(output);
        ItemStack first = new ItemStack(substrate);
        first.set(ElesoraComponents.COMPOSITION.get(), base);
        ItemStack second = new ItemStack(finish);
        second.set(ElesoraComponents.COMPOSITION.get(), film);
        return CraftingComposition.attachFinish(new SimpleContainer(first, second), result) ? result : null;
    }

    private static String posKey(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private static boolean hasData(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        if (!chunk.hasData(ElesoraComponents.PLACED_FINISH)) {
            return false;
        }
        return chunk.getData(ElesoraComponents.PLACED_FINISH).contains(Long.toString(pos.asLong()));
    }

    private static long residue(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        if (!chunk.hasData(ElesoraComponents.PLACED_FINISH)) {
            return 0;
        }
        CompoundTag tag = chunk.getData(ElesoraComponents.PLACED_FINISH);
        var rows = tag.getList("residue", Tag.TAG_COMPOUND);
        long units = 0;
        for (int i = 0; i < rows.size(); i++) {
            units += rows.getCompound(i).getLong("units");
        }
        return units;
    }

    private static String drops(ServerLevel level, BlockPos pos) {
        List<String> items = new ArrayList<>();
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5))) {
            ItemStack stack = entity.getItem();
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            StringBuilder detail = new StringBuilder();
            var parts = stack.get(ElesoraComponents.FINISH_ASSEMBLY.get());
            if (parts != null) {
                detail.append("finish=").append(parts.finish().formula());
            }
            var total = stack.get(ElesoraComponents.COMPOSITION.get());
            if (total != null) {
                detail.append("total=").append(total.formula());
            }
            items.add(id + "x" + stack.getCount() + (detail.length() == 0 ? "" : "{" + detail + "}"));
        }
        items.sort(String::compareTo);
        return "n=" + items.size() + "[" + String.join(",", items) + "]";
    }

    private static void record(String name) {
        if (recording) {
            EVENTS.add(eventTag + ":" + name);
        }
        if (pistonLogging) {
            PISTON_LOG.add(name);
        }
    }

    private static String events() {
        return events(eventTag);
    }

    private static String events(String tag) {
        List<String> tagged = new ArrayList<>();
        for (String entry : EVENTS) {
            if (entry.startsWith(tag + ":")) {
                tagged.add(entry.substring(tag.length() + 1));
            }
        }
        return String.join(">", tagged);
    }

    private static void evidence(String id, String... fields) {
        System.out.println("H1R6I|" + id + "|" + String.join("|", fields));
    }

    private static void finish(GameTestHelper helper, List<String> errors) {
        if (!errors.isEmpty()) {
            helper.fail(String.join(" ; ", errors));
            return;
        }
        helper.succeed();
    }
}

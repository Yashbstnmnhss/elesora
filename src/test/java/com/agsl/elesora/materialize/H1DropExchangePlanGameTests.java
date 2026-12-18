package com.agsl.elesora.materialize;

import com.agsl.elesora.Elesora;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropExchangePlanGameTests {
    private static final int SLOT_A = 2;
    private static final int SLOT_B = 27;
    private static final int SLOT_SELECTED = 7;

    private H1DropExchangePlanGameTests() {}

    private record Stacks(ItemStack a0, ItemStack a1, ItemStack a2, ItemStack a3,
                          ItemStack b0, ItemStack b1, ItemStack b2, ItemStack b3) {
    }

    private record History(CompoundTag one, CompoundTag two, CompoundTag three) {
    }

    private static Stacks stacks() {
        return new Stacks(
                new ItemStack(Items.STONE, 1),
                new ItemStack(Items.GRANITE, 2),
                new ItemStack(Items.DIORITE, 3),
                new ItemStack(Items.ANDESITE, 4),
                new ItemStack(Items.DIRT, 5),
                new ItemStack(Items.SAND, 6),
                new ItemStack(Items.GRAVEL, 7),
                new ItemStack(Items.CLAY_BALL, 8));
    }

    private static CompoundTag serialized(ServerLevel level, ItemStack stack) {
        return (CompoundTag) stack.saveOptional(level.registryAccess());
    }

    private static CompoundTag change(ServerLevel level, int slot, ItemStack before, ItemStack after) {
        var tag = new CompoundTag();
        tag.putInt("slot", slot);
        tag.put("before", serialized(level, before));
        tag.put("after", serialized(level, after));
        return tag;
    }

    private static ListTag changes(CompoundTag... changes) {
        var list = new ListTag();
        for (var change : changes) {
            list.add(change);
        }
        return list;
    }

    private static History history(ServerLevel level, Stacks stacks) {
        var one = PlayerFluidExchange.append(new CompoundTag(), changes(
                change(level, SLOT_B, stacks.b0(), stacks.b1()),
                change(level, SLOT_A, stacks.a0(), stacks.a1())));
        var two = PlayerFluidExchange.append(one, changes(
                change(level, SLOT_A, stacks.a1(), stacks.a2()),
                change(level, SLOT_B, stacks.b1(), stacks.b2())));
        var three = PlayerFluidExchange.append(two, changes(
                change(level, SLOT_B, stacks.b2(), stacks.b3()),
                change(level, SLOT_A, stacks.a2(), stacks.a3())));
        return new History(one, two, three);
    }

    private static String owner(ServerLevel level) {
        return "elesora_fluid_" + level.dimension().location();
    }

    private static ServerPlayer newPlayer(ServerLevel level) {
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "drop-exchange-plan-test"),
                ClientInformation.createDefault());
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void setPersistedHistory(ServerPlayer player, String owner, CompoundTag history) {
        var data = player.getPersistentData();
        var root = data.contains(Player.PERSISTED_NBT_TAG)
                ? data.getCompound(Player.PERSISTED_NBT_TAG).copy()
                : new CompoundTag();
        root.put(owner, history.copy());
        data.put(Player.PERSISTED_NBT_TAG, root);
    }

    private static CompoundTag persistedHistory(ServerPlayer player, String owner) {
        var data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) {
            return new CompoundTag();
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG).getCompound(owner);
    }

    private static ItemStack[] snapshot(ServerPlayer player) {
        var inventory = player.getInventory();
        var stacks = new ItemStack[inventory.items.size()];
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = inventory.getItem(i).copy();
        }
        return stacks;
    }

    private static boolean sameSnapshot(ServerPlayer player, ItemStack[] expected) {
        var inventory = player.getInventory();
        if (inventory.items.size() != expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (!ItemStack.matches(expected[i], inventory.getItem(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesExpected(ServerPlayer player, ItemStack[] before,
                                           Map<Integer, ItemStack> overrides) {
        var inventory = player.getInventory();
        for (int i = 0; i < before.length; i++) {
            var expected = overrides.containsKey(i) ? overrides.get(i) : before[i];
            if (!ItemStack.matches(expected, inventory.getItem(i))) {
                return false;
            }
        }
        return true;
    }

    private static void fillBaseline(ServerPlayer player, ItemStack a, ItemStack b) {
        var inventory = player.getInventory();
        inventory.selected = SLOT_SELECTED;
        inventory.setItem(SLOT_A, a.copy());
        inventory.setItem(SLOT_B, b.copy());
        inventory.setItem(SLOT_SELECTED, new ItemStack(Items.STICK, 9));
    }

    @GameTest(template = "empty", batch = "serial_h1_drop_exchange_plan_forward")
    public static void loginAppliesInterleavedForwardPlan(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = newPlayer(level);
        var stacks = stacks();
        var history = history(level, stacks);
        var checkpoint = FluidCheckpoint.get(level);
        fillBaseline(player, stacks.a1(), stacks.b1());
        var before = snapshot(player);
        checkpoint.record(player.getStringUUID(), history.three().copy());
        setPersistedHistory(player, owner(level), history.one());

        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));

        if (!matchesExpected(player, before,
                Map.of(SLOT_A, stacks.a3(), SLOT_B, stacks.b3()))) {
            helper.fail("Forward login plan did not apply expected per-slot after stacks");
            return;
        }
        if (player.getInventory().selected != SLOT_SELECTED
                || !persistedHistory(player, owner(level)).equals(history.three())) {
            helper.fail("Forward login plan changed selection or did not persist world history");
            return;
        }
        var afterLogin = snapshot(player);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
        if (!sameSnapshot(player, afterLogin)
                || !persistedHistory(player, owner(level)).equals(history.three())) {
            helper.fail("Repeated login changed a settled forward plan");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "serial_h1_drop_exchange_plan_backward")
    public static void loginAppliesInterleavedBackwardPlan(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = newPlayer(level);
        var stacks = stacks();
        var history = history(level, stacks);
        var checkpoint = FluidCheckpoint.get(level);
        fillBaseline(player, stacks.a3(), stacks.b3());
        var before = snapshot(player);
        checkpoint.record(player.getStringUUID(), history.one().copy());
        setPersistedHistory(player, owner(level), history.three());

        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));

        if (!matchesExpected(player, before,
                Map.of(SLOT_A, stacks.a1(), SLOT_B, stacks.b1()))) {
            helper.fail("Backward login plan did not apply expected per-slot before stacks");
            return;
        }
        if (player.getInventory().selected != SLOT_SELECTED
                || !persistedHistory(player, owner(level)).equals(history.one())) {
            helper.fail("Backward login plan changed selection or did not persist world history");
            return;
        }
        var afterLogin = snapshot(player);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
        if (!sameSnapshot(player, afterLogin)
                || !persistedHistory(player, owner(level)).equals(history.one())) {
            helper.fail("Repeated login changed a settled backward plan");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "serial_h1_drop_exchange_plan_reject")
    public static void loginRejectedPlanLeavesInventoryAndHistoryUnchanged(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var stacks = stacks();
        var history = history(level, stacks);

        var missingId = history.three().copy();
        var entries = missingId.getList("entries", Tag.TAG_COMPOUND);
        entries.getCompound(1).remove("id");
        if (!checkRejectedLogin(helper, level, stacks, history, missingId, "missing id")) {
            return;
        }

        var wrongType = history.three().copy();
        entries = wrongType.getList("entries", Tag.TAG_COMPOUND);
        entries.getCompound(1).putString("id", "2");
        if (!checkRejectedLogin(helper, level, stacks, history, wrongType, "wrong id type")) {
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "serial_h1_drop_exchange_plan_corrupt_boundary")
    public static void matchingCorruptHistoriesCannotAuthorizeExchange(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = newPlayer(level);
        var stacks = stacks();
        var history = history(level, stacks).one().copy();
        history.getList("entries", Tag.TAG_COMPOUND).getCompound(0).remove("id");
        fillBaseline(player, stacks.a1(), stacks.b1());
        var before = snapshot(player);
        var checkpoint = FluidCheckpoint.get(level);
        checkpoint.record(player.getStringUUID(), history.copy());
        setPersistedHistory(player, owner(level), history);
        if (PlayerFluidExchange.reconcile(level, player)) {
            helper.fail("matching corrupt histories were accepted");
            return;
        }
        var called = new boolean[1];
        var result = PlayerFluidExchange.execute(level, player, InteractionHand.MAIN_HAND, () -> {
            called[0] = true;
            return InteractionResult.CONSUME;
        });
        if (result != InteractionResult.FAIL || called[0] || !sameSnapshot(player, before)
                || !persistedHistory(player, owner(level)).equals(history)) {
            helper.fail("corrupt history allowed an operation or changed inventory");
            return;
        }
        player.getPersistentData().putString(Player.PERSISTED_NBT_TAG, "corrupt");
        if (PlayerFluidExchange.reconcile(level, player)
                || PlayerFluidExchange.execute(level, player, InteractionHand.MAIN_HAND, () -> {
                    called[0] = true;
                    return InteractionResult.CONSUME;
                }) != InteractionResult.FAIL || called[0] || !sameSnapshot(player, before)
                || !player.getPersistentData().getString(Player.PERSISTED_NBT_TAG).equals("corrupt")) {
            helper.fail("corrupt persisted data was treated as empty history");
            return;
        }
        var maxed = history(level, stacks).one().copy();
        maxed.getList("entries", Tag.TAG_COMPOUND).getCompound(0).putLong("id", Long.MAX_VALUE);
        checkpoint.record(player.getStringUUID(), maxed.copy());
        player.getPersistentData().remove(Player.PERSISTED_NBT_TAG);
        setPersistedHistory(player, owner(level), maxed);
        if (!PlayerFluidExchange.reconcile(level, player)
                || PlayerFluidExchange.execute(level, player, InteractionHand.MAIN_HAND, () -> {
                    called[0] = true;
                    return InteractionResult.CONSUME;
                }) != InteractionResult.FAIL || called[0] || !sameSnapshot(player, before)) {
            helper.fail("exhausted sequence authorized an unrecordable operation");
            return;
        }
        helper.succeed();
    }

    private static boolean checkRejectedLogin(GameTestHelper helper, ServerLevel level, Stacks stacks,
                                              History history, CompoundTag world, String label) {
        ServerPlayer player = newPlayer(level);
        var checkpoint = FluidCheckpoint.get(level);
        fillBaseline(player, stacks.a1(), stacks.b1());
        var before = snapshot(player);
        var local = history.one().copy();
        checkpoint.record(player.getStringUUID(), world.copy());
        setPersistedHistory(player, owner(level), local);

        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));

        if (!sameSnapshot(player, before)) {
            helper.fail("Rejected login plan (" + label + ") modified inventory slots");
            return false;
        }
        if (!persistedHistory(player, owner(level)).equals(local)) {
            helper.fail("Rejected login plan (" + label + ") modified persisted player history");
            return false;
        }
        return true;
    }
}

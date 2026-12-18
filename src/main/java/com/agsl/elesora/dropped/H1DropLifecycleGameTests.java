package com.agsl.elesora.dropped;

import com.agsl.elesora.Elesora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropLifecycleGameTests {
    private static final AABB TOUCH = new AABB(0.0625, 0.0, 0.0625, 0.9375, 0.25, 0.9375);
    private static final BlockPos PLATE = new BlockPos(2, 3, 2);
    private static final BlockPos SUPPORT = new BlockPos(2, 2, 2);

    private H1DropLifecycleGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void vanillaSignalInvariantUnderReadOnlyObservation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int[] counts = {0, 1, 2, 10, 11, 15, 16};
        signalCase(level, helper, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, 15, "light", counts, 1);
        signalCase(level, helper, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, 150, "heavy", counts, 1);
        signalCase(level, helper, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, 150, "heavy_cap", new int[]{150}, 1);
        signalCase(level, helper, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, 15, "one_stack_64", new int[]{1}, 64);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void scalingDevicesObserversAndTps(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int[] devices = {1, 8, 32};
        int[] observers = {1, 2, 4, 8};
        int[] rounds = {5, 5, 5};
        List<BlockPos> plates = new ArrayList<>();
        List<ItemEntity> all = new ArrayList<>();
        for (int count : devices) {
            plates.clear();
            all.clear();
            for (int i = 0; i < count; i++) {
                BlockPos pos = helper.absolutePos(new BlockPos(i % 8, 3, i / 8));
                level.setBlockAndUpdate(new BlockPos(pos.getX(), pos.getY() - 1, pos.getZ()),
                        Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(pos, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
                plates.add(pos);
                for (int j = 0; j < 8; j++) {
                    all.add(addItem(level, pos, 1, 32767));
                }
            }
            int[] before = signals(level, plates, all);
            long[] checksum = new long[1];
            for (int observerCount : observers) {
                long[] samples = new long[rounds[0]];
                for (int r = 0; r < samples.length; r++) {
                    samples[r] = observe(level, plates, observerCount, checksum);
                }
                Arrays.sort(samples);
                int[] after = signals(level, plates, all);
                boolean same = Arrays.equals(before, after);
                Elesora.LOGGER.info("H1DROPPERF_SCALE devices={} observers={} entries={} rounds={} "
                                + "ns_min={} ns_p50={} ns_max={} checksum={} signalsSame={}",
                        count, observerCount, count * 8 * observerCount, samples.length,
                        samples[0], samples[samples.length / 2], samples[samples.length - 1],
                        checksum[0], same);
                if (!same) {
                    helper.fail("observation changed plate signals devices=" + count
                            + " observers=" + observerCount);
                    cleanup(level, plates, all);
                    return;
                }
            }
            cleanup(level, plates, all);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void unloadReloadKeepsSignalAndInventory(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos plate = helper.absolutePos(PLATE);
        BlockPos support = helper.absolutePos(SUPPORT);
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(plate, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE.defaultBlockState());

        int[] sizes = {1, 32, 64};
        List<ItemEntity> entities = new ArrayList<>();
        ListTag saved = new ListTag();
        for (int size : sizes) {
            ItemEntity entity = addItem(level, plate, size, 32767);
            entities.add(entity);
            CompoundTag tag = (CompoundTag) entity.getItem().save(level.registryAccess());
            saved.add(tag);
        }
        int inventoryBefore = inventory(entities);
        int signalBefore = pressAndRead(level, plate, entities.get(0));

        for (ItemEntity entity : entities) {
            entity.discard();
        }
        entities.clear();
        level.setBlockAndUpdate(plate, Blocks.AIR.defaultBlockState());

        level.setBlockAndUpdate(plate, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
        for (Tag tag : saved) {
            ItemStack stack = ItemStack.parseOptional(level.registryAccess(), (CompoundTag) tag);
            entities.add(addItem(level, plate, stack.getCount(), 32767));
        }
        int inventoryAfter = inventory(entities);
        int signalAfter = pressAndRead(level, plate, entities.get(0));
        Elesora.LOGGER.info("H1DROPPERF_RELOAD signalBefore={} signalAfter={} inventoryBefore={} "
                        + "inventoryAfter={} entities={}",
                signalBefore, signalAfter, inventoryBefore, inventoryAfter, entities.size());
        if (signalBefore != signalAfter || inventoryBefore != inventoryAfter) {
            helper.fail("reload changed signal or inventory " + signalBefore + "/" + signalAfter
                    + " " + inventoryBefore + "/" + inventoryAfter);
            cleanup(level, List.of(plate), entities);
            return;
        }
        cleanup(level, List.of(plate), entities);
        level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void pickupTransitionChangesSignalAndInventory(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos plate = helper.absolutePos(PLATE);
        BlockPos support = helper.absolutePos(SUPPORT);
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(plate, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());

        List<ItemEntity> entities = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            entities.add(addItem(level, plate, 1, 32767));
        }
        int signalBefore = pressAndRead(level, plate, entities.get(0));
        int inventoryBefore = 0;
        int removed = 2;
        for (int i = 0; i < removed; i++) {
            ItemEntity entity = entities.remove(entities.size() - 1);
            inventoryBefore += entity.getItem().getCount();
            entity.discard();
        }
        level.setBlockAndUpdate(plate, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState());
        int signalAfter = pressAndRead(level, plate, entities.get(0));
        int expectedBefore = expected(6, 15);
        int expectedAfter = expected(6 - removed, 15);
        Elesora.LOGGER.info("H1DROPPERF_PICKUP signalBefore={} signalAfter={} expectedBefore={} "
                        + "expectedAfter={} pickedIntoInventory={} remainingEntities={}",
                signalBefore, signalAfter, expectedBefore, expectedAfter,
                inventoryBefore, entities.size());
        if (signalBefore != expectedBefore || signalAfter != expectedAfter) {
            helper.fail("pickup transition signal " + signalBefore + "->" + signalAfter
                    + " expected " + expectedBefore + "->" + expectedAfter);
            cleanup(level, List.of(plate), entities);
            return;
        }
        cleanup(level, List.of(plate), entities);
        level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    private static void signalCase(ServerLevel level, GameTestHelper helper, Block block, int maxWeight,
                                   String label, int[] counts, int stackSize) {
        BlockPos plate = helper.absolutePos(PLATE);
        BlockPos support = helper.absolutePos(SUPPORT);
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        for (int count : counts) {
            level.setBlockAndUpdate(plate, block.defaultBlockState());
            List<ItemEntity> entities = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                entities.add(addItem(level, plate, stackSize, 32767));
            }
            int expected = expected(count, maxWeight);
            int actual = count == 0 ? level.getBlockState(plate).getSignal(level, plate, Direction.UP)
                    : pressAndRead(level, plate, entities.get(0));
            long[] checksum = new long[1];
            long offNs = observe(level, List.of(plate), 1, checksum);
            int afterOff = level.getBlockState(plate).getSignal(level, plate, Direction.UP);
            long onNs = observe(level, List.of(plate), 1, checksum);
            int afterOn = level.getBlockState(plate).getSignal(level, plate, Direction.UP);
            Elesora.LOGGER.info("H1DROPPERF_SIGNAL label={} entities={} stackSize={} expected={} "
                            + "vanilla={} displayOff={} displayOn={} offNs={} onNs={} checksum={}",
                    label, count, stackSize, expected, actual, afterOff, afterOn, offNs, onNs,
                    checksum[0]);
            if (actual != expected || afterOff != expected || afterOn != expected
                    || afterOff != afterOn || afterOn != actual) {
                helper.fail("signal mismatch label=" + label + " count=" + count
                        + " expected=" + expected + " vanilla=" + actual
                        + " displayOff=" + afterOff + " displayOn=" + afterOn);
                cleanup(level, List.of(plate), entities);
                return;
            }
            cleanup(level, List.of(plate), entities);
        }
        level.setBlockAndUpdate(plate, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
    }

    private static ItemEntity addItem(ServerLevel level, BlockPos pos, int count, int pickupDelay) {
        ItemStack stack = new ItemStack(Items.IRON_INGOT, count);
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.125,
                pos.getZ() + 0.5, stack);
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        entity.setPickUpDelay(pickupDelay);
        entity.setUnlimitedLifetime();
        level.addFreshEntity(entity);
        return entity;
    }

    private static List<Entity> touching(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(Entity.class, TOUCH.move(pos),
                EntitySelector.NO_SPECTATORS.and(entity -> !entity.isIgnoringBlockTriggers()));
    }

    private static int expected(int count, int maxWeight) {
        int capped = Math.min(count, maxWeight);
        return capped <= 0 ? 0 : Mth.ceil((float) capped / (float) maxWeight * 15.0F);
    }

    private static int pressAndRead(ServerLevel level, BlockPos pos, Entity probe) {
        BlockState state = level.getBlockState(pos);
        state.entityInside(level, pos, probe);
        return level.getBlockState(pos).getSignal(level, pos, Direction.UP);
    }

    private static int[] signals(ServerLevel level, List<BlockPos> plates, List<ItemEntity> all) {
        int[] result = new int[plates.size()];
        for (int i = 0; i < plates.size(); i++) {
            BlockPos pos = plates.get(i);
            List<Entity> touching = touching(level, pos);
            Entity probe = touching.isEmpty() ? all.get(i * 8) : touching.get(0);
            result[i] = probe == null ? level.getBlockState(pos).getSignal(level, pos, Direction.UP)
                    : pressAndRead(level, pos, probe);
        }
        return result;
    }

    private static long observe(ServerLevel level, List<BlockPos> plates, int observers, long[] checksum) {
        long start = System.nanoTime();
        long sum = 0L;
        for (int observer = 0; observer < observers; observer++) {
            for (BlockPos pos : plates) {
                for (Entity entity : touching(level, pos)) {
                    if (entity instanceof ItemEntity item) {
                        sum += item.getItem().getCount();
                        sum += entity.getId();
                    }
                }
            }
        }
        checksum[0] = sum;
        return System.nanoTime() - start;
    }

    private static int inventory(List<ItemEntity> entities) {
        int total = 0;
        for (ItemEntity entity : entities) {
            total += entity.getItem().getCount();
        }
        return total;
    }

    private static void cleanup(ServerLevel level, List<BlockPos> plates, List<ItemEntity> entities) {
        for (ItemEntity entity : entities) {
            entity.discard();
        }
        for (BlockPos pos : plates) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

}

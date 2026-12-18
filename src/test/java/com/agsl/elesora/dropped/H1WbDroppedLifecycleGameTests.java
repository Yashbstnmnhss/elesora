package com.agsl.elesora.dropped;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1WbDroppedLifecycleGameTests {
    private static final String BATCH = "serial_h1_wb_d02_dropped_lifecycle";
    private static final String TAG = "H1WB_D02";
    private static final String EVIDENCE_FILE = "h1-wb-d02-dropped-lifecycle-gametest.txt";
    private static final UUID FIXED_TARGET = UUID.fromString("00000000-0000-0000-0000-00000000d020");

    private H1WbDroppedLifecycleGameTests() {
    }

    private static synchronized void record(String scenario, String line) {
        String text = scenario + " | " + line;
        Elesora.LOGGER.info("{} {}", TAG, text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve(EVIDENCE_FILE);
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("{} save failed {}", TAG, error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static FinishAssembly assembly() {
        CompositionData base = new CompositionData("B2",
                new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.of(7102L)));
        CompositionData finish = new CompositionData("F3",
                new SpeciesIdentity(List.of(new ElementCount(0, 2, 3)), Optional.of(7203L)));
        return new FinishAssembly(base, finish,
                List.of(ResourceLocation.withDefaultNamespace("iron_ingot"),
                        ResourceLocation.withDefaultNamespace("copper_ingot")));
    }

    private static CompositionData whole(FinishAssembly parts) {
        return new CompositionData("B2F3", new SpeciesIdentity(parts.counts(), Optional.empty()));
    }

    private static ItemStack fixtureStack(int count) {
        FinishAssembly parts = assembly();
        ItemStack stack = new ItemStack(Items.IRON_INGOT, count);
        stack.set(ElesoraComponents.COMPOSITION.get(), whole(parts));
        stack.set(ElesoraComponents.FINISH_ASSEMBLY.get(), parts);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("h1-wb-d02"));
        return stack;
    }

    private static ItemStack otherCompositionStack(int count) {
        ItemStack stack = fixtureStack(count);
        stack.set(ElesoraComponents.COMPOSITION.get(), new CompositionData("ALT7",
                new SpeciesIdentity(List.of(new ElementCount(0, 1, 7)), Optional.of(9999L))));
        return stack;
    }

    private static boolean sameStack(ItemStack expected, ItemStack actual) {
        if (expected.isEmpty() && actual.isEmpty()) {
            return true;
        }
        if (expected.isEmpty() != actual.isEmpty()) {
            return false;
        }
        return expected.getCount() == actual.getCount()
                && ItemStack.isSameItemSameComponents(expected, actual);
    }

    private static String compositionText(CompositionData data) {
        if (data == null) {
            return "null";
        }
        return data.formula() + ":" + data.canonicalKey();
    }

    private static String finishText(FinishAssembly parts) {
        if (parts == null) {
            return "null";
        }
        return parts.base().formula() + ":" + parts.base().canonicalKey() + "+"
                + parts.finish().formula() + ":" + parts.finish().canonicalKey();
    }

    private static String stackText(ItemStack stack) {
        if (stack == null) {
            return "null";
        }
        if (stack.isEmpty()) {
            return "EMPTY";
        }
        return "item=" + BuiltInRegistries.ITEM.getKey(stack.getItem())
                + " count=" + stack.getCount()
                + " components=" + stack.getComponentsPatch()
                + " summary[composition=" + compositionText(stack.get(ElesoraComponents.COMPOSITION.get()))
                + ",finish=" + finishText(stack.get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                + ",content=" + stack.get(ElesoraComponents.CONTENT_CELL.get())
                + ",heat=" + stack.get(ElesoraComponents.HEAT.get())
                + ",structure=" + stack.get(ElesoraComponents.STRUCTURE.get()) + "]";
    }

    private static String entityText(ItemEntity entity, String holder) {
        if (entity == null) {
            return "holder=" + holder + " entity=null";
        }
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        String target = entity.getTarget() == null ? "null" : entity.getTarget().toString();
        String thrower = tag.hasUUID("Thrower") ? tag.getUUID("Thrower").toString() : "null";
        return "holder=" + holder + " entityId=" + entity.getId() + " uuid=" + entity.getUUID()
                + " alive=" + entity.isAlive() + " removed=" + entity.isRemoved()
                + " age=" + entity.getAge() + " pickupDelay=" + tag.getShort("PickupDelay")
                + " lifespan=" + tag.getInt("Lifespan")
                + " target=" + target + " thrower=" + thrower + " " + stackText(entity.getItem());
    }

    private static int matchingCount(Inventory inventory, ItemStack template) {
        int total = 0;
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            ItemStack stack = inventory.getItem(index);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(template, stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static String inventoryText(Inventory inventory, ItemStack template) {
        int nonEmpty = 0;
        int totalItems = 0;
        int matching = 0;
        List<String> slots = new ArrayList<>();
        ItemStack sample = ItemStack.EMPTY;
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            ItemStack stack = inventory.getItem(index);
            if (stack.isEmpty()) {
                continue;
            }
            nonEmpty++;
            totalItems += stack.getCount();
            if (ItemStack.isSameItemSameComponents(template, stack)) {
                matching += stack.getCount();
                slots.add(index + "x" + stack.getCount());
                if (sample.isEmpty()) {
                    sample = stack;
                }
            }
        }
        return "inventory[nonEmptySlots=" + nonEmpty + " totalItems=" + totalItems
                + " matchCount=" + matching + " matchSlots=" + slots
                + " matchSample=" + stackText(sample) + "]";
    }

    private static void fillPlayerInventory(Player player) {
        Inventory inventory = player.getInventory();
        for (int index = 0; index < 36; index++) {
            inventory.setItem(index, new ItemStack(Items.STONE, 64));
        }
        inventory.setItem(40, new ItemStack(Items.STONE, 64));
    }

    private static String containerText(Container container) {
        List<String> slots = new ArrayList<>();
        for (int index = 0; index < container.getContainerSize(); index++) {
            ItemStack stack = container.getItem(index);
            if (!stack.isEmpty()) {
                slots.add(index + ":" + stackText(stack));
            }
        }
        return "container[slots=" + slots + "]";
    }

    private static ItemEntity spawn(ServerLevel level, BlockPos pos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, stack.copy());
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        level.addFreshEntity(entity);
        return entity;
    }

    private static ItemEntity spawnAboveHopper(ServerLevel level, BlockPos hopperPos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, hopperPos.getX() + 0.5, hopperPos.getY() + 1.2,
                hopperPos.getZ() + 0.5, stack.copy());
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        level.addFreshEntity(entity);
        return entity;
    }

    private static void cleanupEntities(List<ItemEntity> entities) {
        for (ItemEntity entity : entities) {
            if (entity != null) {
                entity.discard();
            }
        }
    }

    private static void cleanupHopper(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = BATCH)
    public static void creationRoundTripAndEmptyDiscard(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack expected = fixtureStack(5);
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, expected.copy());
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        entity.setPickUpDelay(10);
        boolean added = level.addFreshEntity(entity);
        record("creation", "step=created " + entityText(entity, "entity#" + entity.getId())
                + " added=" + added);
        if (!check(helper, added, "creation addFreshEntity returned false")) {
            entity.discard();
            return;
        }
        if (!check(helper, entity.isAlive() && !entity.isRemoved()
                        && sameStack(expected, entity.getItem())
                        && entity.getTarget() == null && entity.getOwner() == null,
                "creation changed stack or owner: " + entityText(entity, "entity"))) {
            entity.discard();
            return;
        }
        ItemEntity emptyEntity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.5,
                pos.getZ() + 0.5, ItemStack.EMPTY);
        emptyEntity.setNoGravity(true);
        emptyEntity.setDeltaMovement(0.0, 0.0, 0.0);
        boolean emptyAdded = level.addFreshEntity(emptyEntity);
        record("creation", "step=create_empty_input " + entityText(emptyEntity, "entity#" + emptyEntity.getId())
                + " added=" + emptyAdded);
        helper.runAfterDelay(2, () -> {
            try {
                record("creation", "step=after_ticks failurePath=empty_input "
                        + entityText(emptyEntity, "none"));
                record("creation", "step=after_ticks " + entityText(entity, "entity#" + entity.getId()));
                check(helper, entity.isAlive() && !entity.isRemoved()
                                && sameStack(expected, entity.getItem()) && entity.getAge() >= 1,
                        "creation main entity did not survive: " + entityText(entity, "entity"));
                check(helper, !emptyEntity.isAlive() && emptyEntity.isRemoved(),
                        "empty item entity was not discarded: " + entityText(emptyEntity, "none"));
            } finally {
                cleanupEntities(List.of(entity, emptyEntity));
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 140, batch = BATCH)
    public static void mergeMergeableAndRejectDifferentOrOverflow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos posA = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos posB = posA.east(3);
        BlockPos posC = posA.south(3);
        level.setBlockAndUpdate(posA, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(posB, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(posC, Blocks.AIR.defaultBlockState());
        ItemStack template = fixtureStack(1);
        ItemStack other = otherCompositionStack(1);
        ItemEntity a = spawn(level, posA, template.copyWithCount(20));
        ItemEntity b = spawn(level, posA, template.copyWithCount(30));
        ItemEntity d1 = spawn(level, posB, template.copyWithCount(20));
        ItemEntity d2 = spawn(level, posB, other.copyWithCount(30));
        ItemEntity o1 = spawn(level, posC, template.copyWithCount(40));
        ItemEntity o2 = spawn(level, posC, template.copyWithCount(30));
        List<ItemEntity> all = new ArrayList<>(List.of(a, b, d1, d2, o1, o2));
        record("merge", "step=before_same_components pair=20+30 " + entityText(a, "entity#" + a.getId())
                + " || " + entityText(b, "entity#" + b.getId()));
        record("merge", "step=before_different_components pair=20+30 " + entityText(d1, "entity#" + d1.getId())
                + " || " + entityText(d2, "entity#" + d2.getId()));
        record("merge", "step=before_overflow pair=40+30 " + entityText(o1, "entity#" + o1.getId())
                + " || " + entityText(o2, "entity#" + o2.getId()));
        helper.runAfterDelay(45, () -> {
            try {
                List<ItemEntity> mainAlive = new ArrayList<>();
                for (ItemEntity entity : List.of(a, b)) {
                    if (entity.isAlive() && !entity.isRemoved()) {
                        mainAlive.add(entity);
                    }
                }
                record("merge", "step=after_same_components alive=" + mainAlive.size() + " "
                        + entityText(a, "entity#" + a.getId()) + " || "
                        + entityText(b, "entity#" + b.getId()));
                check(helper, mainAlive.size() == 1,
                        "mergeable pair did not result in one entity: " + entityText(a, "a")
                                + " " + entityText(b, "b"));
                ItemEntity survivor = mainAlive.getFirst();
                check(helper, sameStack(template.copyWithCount(50), survivor.getItem())
                                && survivor.getTarget() == null && survivor.getOwner() == null,
                        "merged survivor mismatch: " + entityText(survivor, "survivor"));

                record("merge", "step=after_different_components failurePath=component_mismatch "
                        + entityText(d1, "entity#" + d1.getId()) + " || "
                        + entityText(d2, "entity#" + d2.getId()));
                check(helper, d1.isAlive() && !d1.isRemoved() && d2.isAlive() && !d2.isRemoved()
                                && sameStack(template.copyWithCount(20), d1.getItem())
                                && sameStack(other.copyWithCount(30), d2.getItem()),
                        "different-component pair merged or changed");
                record("merge", "step=after_overflow failurePath=stack_limit "
                        + entityText(o1, "entity#" + o1.getId()) + " || "
                        + entityText(o2, "entity#" + o2.getId()));
                check(helper, o1.isAlive() && !o1.isRemoved() && o2.isAlive() && !o2.isRemoved()
                                && sameStack(template.copyWithCount(40), o1.getItem())
                                && sameStack(template.copyWithCount(30), o2.getItem()),
                        "overflow pair merged or changed");
            } finally {
                cleanupEntities(all);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void splitConservesCountAndExposesContinuousComponentGap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.east(1), Blocks.AIR.defaultBlockState());
        ItemStack template = fixtureStack(1);
        List<ItemEntity> entities = new ArrayList<>();
        try {
            ItemEntity source = spawn(level, pos, template.copyWithCount(10));
            entities.add(source);
            record("split", "step=before_entity_split " + entityText(source, "entity#" + source.getId()));
            ItemStack sourceStack = source.getItem();
            ItemStack split = sourceStack.split(4);
            source.setItem(sourceStack);
            ItemEntity part = spawn(level, pos.east(1), split);
            entities.add(part);
            record("split", "step=after_entity_split source=" + entityText(source, "entity#" + source.getId())
                    + " || part=" + entityText(part, "entity#" + part.getId()));
            check(helper, source.isAlive() && !source.isRemoved() && part.isAlive() && !part.isRemoved()
                            && sameStack(template.copyWithCount(6), source.getItem())
                            && sameStack(template.copyWithCount(4), part.getItem())
                            && source.getItem().getCount() + part.getItem().getCount() == 10,
                    "entity split changed count or components");

            ItemStack zeroSource = template.copyWithCount(10);
            record("split", "step=before_zero_split " + stackText(zeroSource));
            ItemStack zero = zeroSource.split(0);
            record("split", "step=after_zero_split failurePath=zero_amount source="
                    + stackText(zeroSource) + " split=" + stackText(zero));
            check(helper, zero.isEmpty() && sameStack(template.copyWithCount(10), zeroSource),
                    "zero split mutated source or returned items");

            ItemStack overSource = template.copyWithCount(10);
            record("split", "step=before_over_split " + stackText(overSource));
            ItemStack over = overSource.split(99);
            record("split", "step=after_over_split failurePath=amount_clamped source="
                    + stackText(overSource) + " split=" + stackText(over));
            check(helper, overSource.isEmpty() && sameStack(template.copyWithCount(10), over),
                    "over split did not clamp to available count");

            CompositionData species = new CompositionData("C3",
                    new SpeciesIdentity(List.of(new ElementCount(0, 3, 3)), Optional.of(8103L)));
            ContentCell cell = ContentCell.of(species, 1.0, 0.5, 310.0);
            ItemStack continuous = fixtureStack(2);
            continuous.set(ElesoraComponents.CONTENT_CELL.get(), cell);
            record("split", "step=before_continuous_split " + stackText(continuous));
            ItemStack continuousPart = continuous.split(1);
            ContentCell leftCell = continuous.get(ElesoraComponents.CONTENT_CELL.get());
            ContentCell rightCell = continuousPart.get(ElesoraComponents.CONTENT_CELL.get());
            boolean duplicated = leftCell != null && leftCell.equals(rightCell);
            record("split", "step=after_continuous_split source=" + stackText(continuous)
                    + " || part=" + stackText(continuousPart)
                    + " duplicated=" + duplicated
                    + " gap=" + (duplicated ? "content_cell_copied_to_both_halves" : "none"));
            check(helper, continuous.getCount() == 1 && continuousPart.getCount() == 1
                            && continuous.getCount() + continuousPart.getCount() == 2
                            && continuous.has(ElesoraComponents.COMPOSITION.get())
                            && continuousPart.has(ElesoraComponents.COMPOSITION.get())
                            && continuous.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                            && continuousPart.has(ElesoraComponents.FINISH_ASSEMBLY.get()),
                    "continuous split changed count or per-item components");
        } finally {
            cleanupEntities(entities);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void playerPickupSuccessDelayTargetFullAndPartial(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack template = fixtureStack(1);
        List<ItemEntity> entities = new ArrayList<>();
        try {
            Player success = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemEntity e1 = spawn(level, pos, template.copyWithCount(10));
            entities.add(e1);
            record("pickup", "step=before_success " + entityText(e1, "entity#" + e1.getId())
                    + " " + inventoryText(success.getInventory(), template));
            e1.playerTouch(success);
            record("pickup", "step=after_success owner=player:" + success.getStringUUID()
                    + " " + entityText(e1, "discarded-entity")
                    + " " + inventoryText(success.getInventory(), template));
            check(helper, !e1.isAlive() && e1.isRemoved()
                            && matchingCount(success.getInventory(), template) == 10,
                    "pickup success did not transfer whole stack");

            Player delayed = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemEntity e2 = spawn(level, pos, template.copyWithCount(3));
            entities.add(e2);
            e2.setPickUpDelay(5);
            UUID otherTarget = UUID.fromString("00000000-0000-0000-0000-00000000d021");
            e2.setTarget(otherTarget);
            record("pickup", "step=before_delay_target_failure " + entityText(e2, "entity#" + e2.getId())
                    + " " + inventoryText(delayed.getInventory(), template));
            e2.playerTouch(delayed);
            record("pickup", "step=after_delay_target_failure failurePath=delay_and_target "
                    + entityText(e2, "entity#" + e2.getId())
                    + " " + inventoryText(delayed.getInventory(), template));
            check(helper, e2.isAlive() && !e2.isRemoved()
                            && sameStack(template.copyWithCount(3), e2.getItem())
                            && matchingCount(delayed.getInventory(), template) == 0,
                    "pickup ignored delay or target guard");
            e2.setPickUpDelay(0);
            e2.setTarget(null);
            record("pickup", "step=before_delay_target_retry " + entityText(e2, "entity#" + e2.getId()));
            e2.playerTouch(delayed);
            record("pickup", "step=after_delay_target_retry owner=player:" + delayed.getStringUUID()
                    + " " + entityText(e2, "discarded-entity")
                    + " " + inventoryText(delayed.getInventory(), template));
            check(helper, !e2.isAlive() && e2.isRemoved()
                            && matchingCount(delayed.getInventory(), template) == 3,
                    "pickup retry after clearing delay/target failed");

            Player full = helper.makeMockPlayer(GameType.SURVIVAL);
            fillPlayerInventory(full);
            ItemEntity e3 = spawn(level, pos, template.copyWithCount(5));
            entities.add(e3);
            record("pickup", "step=before_full_inventory " + entityText(e3, "entity#" + e3.getId())
                    + " " + inventoryText(full.getInventory(), template));
            e3.playerTouch(full);
            record("pickup", "step=after_full_inventory failurePath=no_space "
                    + entityText(e3, "entity#" + e3.getId())
                    + " " + inventoryText(full.getInventory(), template));
            check(helper, e3.isAlive() && !e3.isRemoved()
                            && sameStack(template.copyWithCount(5), e3.getItem())
                            && matchingCount(full.getInventory(), template) == 0,
                    "full inventory pickup changed entity or added items");
            full.getInventory().setItem(0, ItemStack.EMPTY);
            record("pickup", "step=before_full_inventory_retry " + entityText(e3, "entity#" + e3.getId()));
            e3.playerTouch(full);
            record("pickup", "step=after_full_inventory_retry owner=player:" + full.getStringUUID()
                    + " " + entityText(e3, "discarded-entity")
                    + " " + inventoryText(full.getInventory(), template));
            check(helper, !e3.isAlive() && e3.isRemoved()
                            && matchingCount(full.getInventory(), template) == 5
                            && sameStack(template.copyWithCount(5), full.getInventory().getItem(0)),
                    "pickup retry after freeing slot failed");

            Player partial = helper.makeMockPlayer(GameType.SURVIVAL);
            fillPlayerInventory(partial);
            partial.getInventory().setItem(35, template.copyWithCount(61));
            ItemEntity e4 = spawn(level, pos, template.copyWithCount(5));
            entities.add(e4);
            record("pickup", "step=before_partial_space " + entityText(e4, "entity#" + e4.getId())
                    + " " + inventoryText(partial.getInventory(), template));
            e4.playerTouch(partial);
            record("pickup", "step=after_partial_space failurePath=partial_capacity "
                    + entityText(e4, "entity#" + e4.getId())
                    + " " + inventoryText(partial.getInventory(), template));
            check(helper, matchingCount(partial.getInventory(), template) == 64
                            && e4.isAlive() && !e4.isRemoved()
                            && sameStack(template.copyWithCount(2), e4.getItem())
                            && matchingCount(partial.getInventory(), template)
                            + e4.getItem().getCount() == 66,
                    "partial pickup did not conserve count or components");
        } finally {
            cleanupEntities(entities);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = BATCH)
    public static void hopperDisabledFullPartialAndWhole(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos hopperPos = helper.absolutePos(new BlockPos(3, 2, 3));
        cleanupHopper(level, hopperPos);
        level.setBlockAndUpdate(hopperPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(hopperPos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(hopperPos.east(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(hopperPos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        HopperBlockEntity hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        if (!check(helper, hopper != null, "hopper block entity missing")) {
            cleanupHopper(level, hopperPos);
            return;
        }
        if (!check(helper, !level.getBlockState(hopperPos).getValue(HopperBlock.ENABLED),
                "hopper was not disabled by redstone signal")) {
            cleanupHopper(level, hopperPos);
            return;
        }
        ItemStack template = fixtureStack(1);
        List<ItemEntity> entities = new ArrayList<>();
        try {
            ItemEntity e1 = spawnAboveHopper(level, hopperPos, template.copyWithCount(5));
            entities.add(e1);
            e1.setPickUpDelay(32767);
            e1.setTarget(FIXED_TARGET);
            record("hopper", "step=before_disabled " + entityText(e1, "entity#" + e1.getId())
                    + " " + containerText(hopper));
            HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
            record("hopper", "step=after_disabled failurePath=hopper_disabled "
                    + entityText(e1, "entity#" + e1.getId()) + " " + containerText(hopper));
            check(helper, e1.isAlive() && !e1.isRemoved()
                            && sameStack(template.copyWithCount(5), e1.getItem())
                            && hopper.isEmpty(),
                    "disabled hopper moved items or changed entity");

            level.setBlockAndUpdate(hopperPos.east(), Blocks.AIR.defaultBlockState());
            if (!check(helper, level.getBlockState(hopperPos).getValue(HopperBlock.ENABLED),
                    "hopper did not enable after removing redstone")) {
                return;
            }
            hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
            if (!check(helper, hopper != null, "enabled hopper block entity missing")) {
                return;
            }
            for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
                hopper.setItem(slot, new ItemStack(Items.STONE, 64));
            }
            hopper.setChanged();
            record("hopper", "step=before_full " + entityText(e1, "entity#" + e1.getId())
                    + " " + containerText(hopper));
            hopper.setCooldown(0);
            HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
            record("hopper", "step=after_full failurePath=hopper_full "
                    + entityText(e1, "entity#" + e1.getId()) + " " + containerText(hopper));
            check(helper, e1.isAlive() && !e1.isRemoved()
                            && sameStack(template.copyWithCount(5), e1.getItem())
                            && hopperFullOfStone(hopper),
                    "full hopper moved items or changed entity");

            for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
                hopper.setItem(slot, ItemStack.EMPTY);
            }
            hopper.setChanged();
            record("hopper", "step=before_whole_receive " + entityText(e1, "entity#" + e1.getId())
                    + " " + containerText(hopper));
            hopper.setCooldown(0);
            HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
            record("hopper", "step=after_whole_receive " + entityText(e1, "discarded-entity")
                    + " " + containerText(hopper));
            check(helper, !e1.isAlive() && e1.isRemoved()
                            && sameStack(template.copyWithCount(5), hopper.getItem(0)),
                    "hopper did not receive whole stack with components");

            for (int slot = 1; slot < hopper.getContainerSize(); slot++) {
                hopper.setItem(slot, new ItemStack(Items.STONE, 64));
            }
            hopper.setItem(0, template.copyWithCount(62));
            hopper.setChanged();
            ItemEntity e2 = spawnAboveHopper(level, hopperPos, template.copyWithCount(5));
            entities.add(e2);
            record("hopper", "step=before_partial_receive " + entityText(e2, "entity#" + e2.getId())
                    + " " + containerText(hopper));
            hopper.setCooldown(0);
            HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
            record("hopper", "step=after_partial_receive failurePath=partial_capacity "
                    + entityText(e2, "entity#" + e2.getId()) + " " + containerText(hopper));
            check(helper, sameStack(template.copyWithCount(64), hopper.getItem(0))
                            && e2.isAlive() && !e2.isRemoved()
                            && sameStack(template.copyWithCount(3), e2.getItem())
                            && hopper.getItem(0).getCount() + e2.getItem().getCount() == 67,
                    "partial hopper receive did not conserve count or components");

            hopper.setItem(2, ItemStack.EMPTY);
            hopper.setChanged();
            record("hopper", "step=before_partial_retry " + entityText(e2, "entity#" + e2.getId())
                    + " " + containerText(hopper));
            hopper.setCooldown(0);
            HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
            record("hopper", "step=after_partial_retry " + entityText(e2, "discarded-entity")
                    + " " + containerText(hopper));
            check(helper, !e2.isAlive() && e2.isRemoved()
                            && sameStack(template.copyWithCount(3), hopper.getItem(2)),
                    "hopper partial retry did not receive remaining stack");
        } finally {
            cleanupEntities(entities);
            cleanupHopper(level, hopperPos);
        }
        helper.succeed();
    }

    private static boolean hopperFullOfStone(HopperBlockEntity hopper) {
        for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
            ItemStack stack = hopper.getItem(slot);
            if (!stack.is(Items.STONE) || stack.getCount() != 64) {
                return false;
            }
        }
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void lifespanExpiryAndUnlimitedFailurePath(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.east(2), Blocks.AIR.defaultBlockState());
        ItemStack template = fixtureStack(1);
        ItemEntity expiring = spawn(level, pos, template.copyWithCount(4));
        expiring.setPickUpDelay(32767);
        expiring.makeFakeItem();
        ItemEntity unlimited = spawn(level, pos.east(2), template.copyWithCount(3));
        unlimited.setUnlimitedLifetime();
        unlimited.setPickUpDelay(32767);
        record("lifespan", "step=before_expiring " + entityText(expiring, "entity#" + expiring.getId()));
        record("lifespan", "step=before_unlimited " + entityText(unlimited, "entity#" + unlimited.getId()));
        helper.runAfterDelay(3, () -> {
            try {
                record("lifespan", "step=after_expiring failurePath=none_expected "
                        + entityText(expiring, "none"));
                record("lifespan", "step=after_unlimited failurePath=unlimited_lifetime "
                        + entityText(unlimited, "entity#" + unlimited.getId()));
                check(helper, !expiring.isAlive() && expiring.isRemoved(),
                        "expiring item did not disappear: " + entityText(expiring, "none"));
                check(helper, unlimited.isAlive() && !unlimited.isRemoved()
                                && sameStack(template.copyWithCount(3), unlimited.getItem())
                                && unlimited.getAge() == -32768,
                        "unlimited lifetime item expired or changed: "
                                + entityText(unlimited, "entity#" + unlimited.getId()));
                record("lifespan", "step=gap expired_entity_receiver=none_open_boundary");
            } finally {
                cleanupEntities(List.of(expiring, unlimited));
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 320, batch = BATCH)
    public static void chunkUnloadReloadPreservesEntityFields(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)).offset(4096, 0, 4096);
        ChunkPos chunk = new ChunkPos(pos);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        Player thrower = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack template = fixtureStack(1);
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, template.copyWithCount(12));
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        entity.setPickUpDelay(32767);
        entity.setUnlimitedLifetime();
        entity.setTarget(FIXED_TARGET);
        entity.setThrower(thrower);
        boolean added = level.addFreshEntity(entity);
        if (!check(helper, added, "chunk fixture item entity was not added")) {
            cleanupEntities(List.of(entity));
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
            return;
        }
        UUID entityUuid = entity.getUUID();
        CompoundTag beforeTag = entity.saveWithoutId(new CompoundTag());
        record("chunkreload", "step=before_save chunk=" + chunk.x + "," + chunk.z
                + " loaded=" + (level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null)
                + " " + entityText(entity, "entity#" + entity.getId()));
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(60, () -> {
            boolean unloaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null;
            record("chunkreload", "step=after_unload_attempt chunk=" + chunk.x + "," + chunk.z
                    + " loaded=" + !unloaded + " worldEntityPresent=" + (level.getEntity(entityUuid) != null)
                    + " " + entityText(entity, "detached-old-entity"));
            if (!unloaded) {
                cleanupEntities(List.of(entity));
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
                helper.fail("chunk did not unload has=" + level.getChunkSource().hasChunk(chunk.x, chunk.z));
                return;
            }
            if (!check(helper, level.getEntity(entityUuid) == null && entity.isRemoved(),
                    "entity still live after chunk unload")) {
                cleanupEntities(List.of(entity));
                return;
            }
            record("chunkreload", "step=unloaded owner=chunk-storage(not-loaded) count=not-loaded "
                    + "gap=unloaded_inventory_not_directly_readable removedReason=" + entity.getRemovalReason());
            level.save(null, true, false);
            level.setChunkForced(chunk.x, chunk.z, true);
            level.getChunkAt(pos);
            helper.runAfterDelay(5, () -> verifyChunkReload(helper, level, pos, chunk, template,
                    entityUuid, beforeTag, thrower, entity, 1));
        });
    }

    private static void verifyChunkReload(GameTestHelper helper, ServerLevel level, BlockPos pos, ChunkPos chunk,
                                          ItemStack template, UUID entityUuid, CompoundTag beforeTag,
                                          Player thrower, ItemEntity oldEntity, int attempt) {
        if (!level.areEntitiesLoaded(chunk.toLong()) && attempt < 40) {
            helper.runAfterDelay(5, () -> verifyChunkReload(helper, level, pos, chunk, template,
                    entityUuid, beforeTag, thrower, oldEntity, attempt + 1));
            return;
        }
        List<ItemEntity> loaded = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(2.0));
        try {
            record("chunkreload", "step=reloaded attempt=" + attempt
                    + " chunk=" + chunk.x + "," + chunk.z
                    + " loaded=" + (level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null)
                    + " fullStatus=" + level.getChunk(chunk.x, chunk.z).getFullStatus()
                    + " entitiesLoaded=" + level.areEntitiesLoaded(chunk.toLong())
                    + " entities=" + loaded.size() + " "
                    + (loaded.isEmpty() ? "none" : entityText(loaded.getFirst(), "reloaded-entity")));
            check(helper, loaded.size() == 1, "reload produced entity count " + loaded.size());
            ItemEntity reloaded = loaded.getFirst();
            CompoundTag afterTag = reloaded.saveWithoutId(new CompoundTag());
            check(helper, reloaded.getUUID().equals(entityUuid),
                    "reloaded entity uuid mismatch expected=" + entityUuid
                            + " actual=" + reloaded.getUUID());
            check(helper, sameStack(template.copyWithCount(12), reloaded.getItem()),
                    "reloaded stack mismatch: " + entityText(reloaded, "reloaded-entity"));
            check(helper, FIXED_TARGET.equals(reloaded.getTarget()),
                    "reloaded target mismatch: " + reloaded.getTarget());
            check(helper, afterTag.hasUUID("Thrower")
                            && afterTag.getUUID("Thrower").equals(thrower.getUUID()),
                    "reloaded thrower mismatch");
            check(helper, reloaded.getAge() == beforeTag.getShort("Age")
                            && afterTag.getShort("Age") == beforeTag.getShort("Age")
                            && afterTag.getShort("PickupDelay")
                            == beforeTag.getShort("PickupDelay")
                            && afterTag.getInt("Lifespan") == beforeTag.getInt("Lifespan"),
                    "reloaded lifecycle fields changed age=" + reloaded.getAge()
                            + " pickupDelay=" + afterTag.getShort("PickupDelay")
                            + " lifespan=" + afterTag.getInt("Lifespan"));
            record("chunkreload", "step=reloaded_verified attempt=" + attempt
                    + " owner=reloaded-entity#" + reloaded.getId()
                    + " age=" + afterTag.getShort("Age")
                    + " pickupDelay=" + afterTag.getShort("PickupDelay")
                    + " lifespan=" + afterTag.getInt("Lifespan")
                    + " target=" + reloaded.getTarget()
                    + " thrower=" + afterTag.getUUID("Thrower"));
        } finally {
            cleanupEntities(loaded.isEmpty() ? List.of(oldEntity) : mergeLists(loaded, oldEntity));
            level.setChunkForced(chunk.x, chunk.z, false);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    private static List<ItemEntity> mergeLists(List<ItemEntity> loaded, ItemEntity old) {
        List<ItemEntity> all = new ArrayList<>(loaded);
        all.add(old);
        return all;
    }
}

package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1WbWorkstationBoundaryGameTests {
    private static final String TAG = "H1WB_E03";
    private static final CompositionData SPECIES =
            new CompositionData("AB", List.of(ElementCount.of(3, 2)));

    private H1WbWorkstationBoundaryGameTests() {
    }

    private static synchronized void record(String stage, String line) {
        String text = TAG + " | " + stage + " | " + line;
        Elesora.LOGGER.info("{} {}", TAG, text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-wb-e03-workstation-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("{} record failed {}", TAG, error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static boolean near(double actual, double expected) {
        return Double.isFinite(actual) && Double.isFinite(expected)
                && Math.abs(actual - expected) <= 1.0e-9;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.9f", value);
    }

    private static String cellText(ContentCell cell) {
        if (cell == null) {
            return "null";
        }
        return "v=" + fmt(cell.volume())
                + "|moles=" + fmt(cell.totalMoles())
                + "|speciesAB=" + fmt(cell.moles().getOrDefault(SPECIES, 0.0))
                + "|species=" + cell.moles().size()
                + "|T=" + fmt(cell.temperature());
    }

    private static String stackText(ItemStack stack) {
        if (stack == null) {
            return "null";
        }
        return "item=" + stack.getItem()
                + "|count=" + stack.getCount()
                + "|content=" + cellText(stack.get(ElesoraComponents.CONTENT_CELL.get()))
                + "|composition=" + (stack.get(ElesoraComponents.COMPOSITION.get()) == null
                ? "null" : stack.get(ElesoraComponents.COMPOSITION.get()).displayOrderKey());
    }

    private static String targetText(ServerLevel level, BlockPos pos, String id) {
        ContainerStateSavedData data = ContainerStateSavedData.get(level);
        ContainerStateHolder.View view = ContainerStateHolder.view(id);
        return "space=" + id
                + "|saved=" + cellText(data.state(id))
                + "|field=" + cellText(ContentField.get(level).cell(pos))
                + "|holder=" + (view == null ? "null" : cellText(view.cell()))
                + "|state=" + level.getBlockState(pos);
    }

    private static String furnaceSlots(FurnaceBlockEntity furnace) {
        return "slot0=" + stackText(furnace.getItem(0))
                + "|slot1=" + stackText(furnace.getItem(1))
                + "|slot2=" + stackText(furnace.getItem(2));
    }

    private static ItemStack loadedCarrier(ContentCell cell) {
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), SPECIES);
        stack.set(ElesoraComponents.CONTENT_CELL.get(), cell);
        return stack;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    private static void purge(ServerLevel level, BlockPos pos) {
        ContainerStateSavedData.get(level).remove(ContainerSpace.of(pos));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ContentField.get(level).put(pos, ContentCell.EMPTY);
    }

    @GameTest(template = "empty", timeoutTicks = 100,
            batch = "serial_h1wb_e03_workstationOwners")
    public static void workstationPutTakeOutAndRefusalsKeepVanillaFurnaceSlots(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos stonePos = helper.absolutePos(new BlockPos(3, 2, 2));
        String id = WorkstationContainer.spaceId(pos);
        String stoneId = WorkstationContainer.spaceId(stonePos);
        List<String> warnings = new ArrayList<>();
        ContainerSpace.setNotice(warnings::add);
        try {
            purge(level, pos);
            purge(level, stonePos);
            level.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
            level.setBlockAndUpdate(stonePos, Blocks.STONE.defaultBlockState());
            BlockState stateBefore = level.getBlockState(pos);
            BlockState stoneBefore = level.getBlockState(stonePos);
            BlockEntity entityBefore = level.getBlockEntity(pos);
            if (!check(helper, entityBefore instanceof FurnaceBlockEntity,
                    "furnace block entity was not created: " + entityBefore)) {
                return;
            }
            FurnaceBlockEntity furnace = (FurnaceBlockEntity) entityBefore;
            furnace.setItem(0, new ItemStack(Items.RAW_IRON, 2));
            furnace.setItem(1, new ItemStack(Items.COAL, 3));
            ItemStack slot0Before = furnace.getItem(0).copy();
            ItemStack slot1Before = furnace.getItem(1).copy();
            ItemStack slot2Before = furnace.getItem(2).copy();
            ContentCell cell = new ContentCell(0.5, Map.of(SPECIES, 3.0), 380.0);
            ItemStack source = loadedCarrier(cell);
            record("workstation-before",
                    "source=" + stackText(source)
                            + "|target={" + targetText(level, pos, id) + "}"
                            + "|vanillaSlots={" + furnaceSlots(furnace) + "}"
                            + "|stone={" + targetText(level, stonePos, stoneId) + "}");
            if (!check(helper, WorkstationContainer.supports(level, pos)
                            && WorkstationContainer.kind(level, pos).orElse(null)
                            == ContainerKind.FURNACE,
                    "furnace did not resolve as a workstation")) {
                return;
            }

            boolean emptyCellRefused = WorkstationContainer.set(level, pos, ContentCell.EMPTY);
            if (!check(helper, !emptyCellRefused
                            && WorkstationContainer.get(level, pos).empty()
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && level.getBlockState(pos).equals(stateBefore)
                            && ItemStack.matches(slot0Before, furnace.getItem(0))
                            && ItemStack.matches(slot1Before, furnace.getItem(1))
                            && ItemStack.matches(slot2Before, furnace.getItem(2)),
                    "empty cell refusal mutated target or vanilla slots")) {
                return;
            }
            record("workstation-refuse-empty-cell",
                    "source=caller cell=EMPTY|accepted=" + emptyCellRefused
                            + "|target={" + targetText(level, pos, id) + "}"
                            + "|vanillaSlots={" + furnaceSlots(furnace) + "}");

            boolean nullCellRefused = WorkstationContainer.set(level, pos, null);
            if (!check(helper, !nullCellRefused
                            && WorkstationContainer.get(level, pos).empty()
                            && level.getBlockState(pos).equals(stateBefore),
                    "null cell refusal mutated target")) {
                return;
            }
            record("workstation-refuse-null-cell",
                    "source=null|accepted=" + nullCellRefused
                            + "|target={" + targetText(level, pos, id) + "}");

            boolean nullLevelRefused = WorkstationContainer.set(null, pos, cell);
            if (!check(helper, !nullLevelRefused,
                    "null level was accepted by workstation set")) {
                return;
            }
            record("workstation-refuse-null-level",
                    "source=" + cellText(cell) + "|accepted=" + nullLevelRefused
                            + "|target={unknown}");

            warnings.clear();
            boolean stoneRefused = WorkstationContainer.set(level, stonePos, cell);
            boolean stoneWarned = warnings.stream().anyMatch(line -> line.contains(stoneId)
                    && line.contains("failed re-scan"));
            if (!check(helper, !stoneRefused && stoneWarned
                            && WorkstationContainer.get(level, stonePos).empty()
                            && ContainerStateSavedData.get(level).state(stoneId).empty()
                            && level.getBlockState(stonePos).equals(stoneBefore),
                    "unresolved block refusal failed: accepted=" + stoneRefused
                            + " warned=" + stoneWarned + " warnings=" + warnings)) {
                return;
            }
            record("workstation-refuse-unresolved-block",
                    "source=" + cellText(cell) + "|accepted=" + stoneRefused
                            + "|warned=" + stoneWarned
                            + "|target={" + targetText(level, stonePos, stoneId) + "}");

            boolean accepted = WorkstationContainer.set(level, pos, cell);
            ContentCell stored = WorkstationContainer.get(level, pos);
            ContainerStateHolder.View view = ContainerStateHolder.view(id);
            if (!check(helper, accepted && cell.equals(stored)
                            && cell.equals(ContainerStateSavedData.get(level).state(id))
                            && view != null && near(view.amount(SPECIES), 3.0)
                            && near(view.volume(), 0.5) && near(view.temperature(), 380.0)
                            && level.getBlockState(pos).equals(stateBefore)
                            && level.getBlockEntity(pos) == entityBefore
                            && ItemStack.matches(slot0Before, furnace.getItem(0))
                            && ItemStack.matches(slot1Before, furnace.getItem(1))
                            && ItemStack.matches(slot2Before, furnace.getItem(2)),
                    "workstation deposit failed or changed vanilla slots: accepted=" + accepted
                            + " stored=" + cellText(stored))) {
                return;
            }
            record("workstation-deposit",
                    "source={caller cell=" + cellText(cell) + "|itemApiUntouched=true"
                            + "|after=" + stackText(source) + "}"
                            + "|target={" + targetText(level, pos, id) + "}"
                            + "|vanillaSlots={" + furnaceSlots(furnace) + "}");

            boolean cleared = WorkstationContainer.clear(level, pos);
            ContainerStateHolder.View afterClearView = ContainerStateHolder.view(id);
            if (!check(helper, cleared
                            && WorkstationContainer.get(level, pos).empty()
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && (afterClearView == null || afterClearView.cell().empty())
                            && level.getBlockState(pos).equals(stateBefore)
                            && level.getBlockEntity(pos) == entityBefore
                            && ItemStack.matches(slot0Before, furnace.getItem(0))
                            && ItemStack.matches(slot1Before, furnace.getItem(1))
                            && ItemStack.matches(slot2Before, furnace.getItem(2)),
                    "workstation clear failed or changed vanilla slots")) {
                return;
            }
            record("workstation-take-out-clear",
                    "source={" + targetText(level, pos, id) + "}"
                            + "|cleared=" + cleared
                            + "|target=caller receives boolean only"
                            + "|vanillaSlots={" + furnaceSlots(furnace) + "}");

            boolean clearNullRefused = WorkstationContainer.clear(null, pos);
            if (!check(helper, !clearNullRefused,
                    "null level was accepted by workstation clear")) {
                return;
            }
            record("workstation-refuse-clear-null-level",
                    "source=workstation id=" + id + "|accepted=" + clearNullRefused
                            + "|target=null");
        } finally {
            ContainerSpace.resetNotice();
            purge(level, pos);
            purge(level, stonePos);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100,
            batch = "serial_h1wb_e03_carrierOwners")
    public static void carrierDepositWithdrawAndRefusalsKeepBlockAndOwners(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 2, 2));
        String id = WorkstationContainer.spaceId(pos);
        try {
            purge(level, pos);
            level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
            BlockState stateBefore = level.getBlockState(pos);
            if (!(level.getBlockEntity(pos) instanceof ContainerStateBlockEntity container)) {
                if (!check(helper, false, "container block entity was not created")) {
                    return;
                }
                return;
            }
            double capacity = container.capacity();
            if (!check(helper, capacity > 0.0
                            && ContainerCarrierTransfer.CARRIER != null,
                    "container capacity or carrier tag missing: " + capacity)) {
                return;
            }
            ContentCell cell = new ContentCell(0.5, Map.of(SPECIES, 3.0), 380.0);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack source = loadedCarrier(cell);
            player.setItemInHand(InteractionHand.MAIN_HAND, source);
            ContainerBlock block = ModBlocks.CONTAINER.get();
            record("carrier-before",
                    "source=" + stackText(player.getMainHandItem())
                            + "|target={" + targetText(level, pos, id) + "}"
                            + "|capacity=" + fmt(capacity));

            ItemInteractionResult deposit = block.useItemOn(player.getMainHandItem(),
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            ItemStack handAfterDeposit = player.getMainHandItem();
            ContainerStateBlockEntity afterDepositEntity = level.getBlockEntity(pos)
                    instanceof ContainerStateBlockEntity value ? value : null;
            if (!check(helper, deposit == ItemInteractionResult.SUCCESS
                            && handAfterDeposit.is(ModItems.COMPOUND_SAMPLE.get())
                            && handAfterDeposit.getCount() == 1
                            && handAfterDeposit.get(ElesoraComponents.CONTENT_CELL.get()) == null
                            && handAfterDeposit.get(ElesoraComponents.COMPOSITION.get()) == null
                            && cell.equals(ContainerStateSavedData.get(level).state(id))
                            && cell.equals(ContentField.get(level).cell(pos))
                            && afterDepositEntity != null && cell.equals(afterDepositEntity.cell())
                            && ContainerStateHolder.view(id) != null
                            && near(ContainerStateHolder.view(id).amount(SPECIES), 3.0)
                            && level.getBlockState(pos).equals(stateBefore),
                    "carrier deposit failed or duplicated/lost cell: result=" + deposit
                            + " hand=" + stackText(handAfterDeposit)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-deposit",
                    "source={" + stackText(source) + "}"
                            + "|target={" + targetText(level, pos, id) + "}"
                            + "|result=" + deposit);

            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            if (!check(helper, level.getBlockState(pos).isAir()
                            && level.getBlockEntity(pos) == null
                            && cell.equals(ContainerStateSavedData.get(level).state(id))
                            && ContentField.get(level).cell(pos).empty(),
                    "container break did not keep authority and clear visible field: "
                            + targetText(level, pos, id))) {
                return;
            }
            record("carrier-break",
                    "source=savedData kept=" + cellText(cell)
                            + "|target={" + targetText(level, pos, id) + "}");

            level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
            ContainerStateBlockEntity restored = level.getBlockEntity(pos)
                    instanceof ContainerStateBlockEntity value ? value : null;
            if (!check(helper, restored != null && id.equals(restored.spaceId())
                            && cell.equals(restored.cell())
                            && cell.equals(ContentField.get(level).cell(pos))
                            && cell.equals(ContainerStateSavedData.get(level).state(id))
                            && level.getBlockState(pos).equals(stateBefore),
                    "container replace did not reconnect owners: "
                            + targetText(level, pos, id))) {
                return;
            }
            record("carrier-replace",
                    "source=savedData restored=" + cellText(cell)
                            + "|target={" + targetText(level, pos, id) + "}");

            ContentCell extraCell = new ContentCell(0.25, Map.of(SPECIES, 1.0), 350.0);
            ItemStack extra = loadedCarrier(extraCell);
            player.setItemInHand(InteractionHand.MAIN_HAND, extra);
            ItemInteractionResult nonEmptyRefusal = block.useItemOn(extra,
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            if (!check(helper, nonEmptyRefusal == ItemInteractionResult.CONSUME
                            && extra.get(ElesoraComponents.CONTENT_CELL.get()) == extraCell
                            && extra.get(ElesoraComponents.COMPOSITION.get()) != null
                            && cell.equals(ContainerStateSavedData.get(level).state(id))
                            && cell.equals(ContentField.get(level).cell(pos))
                            && cell.equals(restored.cell())
                            && level.getBlockState(pos).equals(stateBefore),
                    "non-empty container refusal mutated owners: result=" + nonEmptyRefusal
                            + " source=" + stackText(extra)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-refuse-container-not-empty",
                    "reason=container not empty|result=" + nonEmptyRefusal
                            + "|source=" + stackText(extra)
                            + "|target={" + targetText(level, pos, id) + "}");

            ItemStack target = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, target);
            ItemInteractionResult withdraw = block.useItemOn(target,
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            ContentCell carried = target.get(ElesoraComponents.CONTENT_CELL.get());
            if (!check(helper, withdraw == ItemInteractionResult.SUCCESS
                            && cell.equals(carried)
                            && SPECIES.equals(target.get(ElesoraComponents.COMPOSITION.get()))
                            && target.is(ModItems.COMPOUND_SAMPLE.get())
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && ContentField.get(level).cell(pos).empty()
                            && (ContainerStateHolder.view(id) == null
                            || ContainerStateHolder.view(id).cell().empty())
                            && (level.getBlockEntity(pos)
                            instanceof ContainerStateBlockEntity now && now.cell().empty())
                            && level.getBlockState(pos).equals(stateBefore)
                            && near((carried == null ? 0.0 : carried.totalMoles())
                            + ContainerStateSavedData.get(level).state(id).totalMoles(),
                            cell.totalMoles()),
                    "carrier withdraw failed or duplicated/lost cell: result=" + withdraw
                            + " targetStack=" + stackText(target)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-withdraw",
                    "source={" + targetText(level, pos, id) + "}"
                            + "|target={" + stackText(target) + "}"
                            + "|result=" + withdraw);

            ItemStack emptyTarget = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, emptyTarget);
            ItemInteractionResult emptyContainerRefusal = block.useItemOn(emptyTarget,
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            if (!check(helper, emptyContainerRefusal == ItemInteractionResult.CONSUME
                            && emptyTarget.get(ElesoraComponents.CONTENT_CELL.get()) == null
                            && emptyTarget.get(ElesoraComponents.COMPOSITION.get()) == null
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && ContentField.get(level).cell(pos).empty()
                            && level.getBlockState(pos).equals(stateBefore),
                    "empty container withdraw refusal mutated owners: result="
                            + emptyContainerRefusal + " source=" + stackText(emptyTarget)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-refuse-container-empty",
                    "reason=container is empty|result=" + emptyContainerRefusal
                            + "|source=" + stackText(emptyTarget)
                            + "|target={" + targetText(level, pos, id) + "}");

            ContentCell overCell = new ContentCell(0.8, Map.of(SPECIES, 4.0), 360.0);
            ItemStack oversized = loadedCarrier(overCell);
            player.setItemInHand(InteractionHand.MAIN_HAND, oversized);
            ItemInteractionResult overCapacityRefusal = block.useItemOn(oversized,
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            if (!check(helper, overCapacityRefusal == ItemInteractionResult.CONSUME
                            && oversized.get(ElesoraComponents.CONTENT_CELL.get()) == overCell
                            && oversized.get(ElesoraComponents.COMPOSITION.get()) != null
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && ContentField.get(level).cell(pos).empty()
                            && level.getBlockState(pos).equals(stateBefore),
                    "over-capacity refusal mutated owners: result=" + overCapacityRefusal
                            + " source=" + stackText(oversized)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-refuse-exceeds-capacity",
                    "reason=cell exceeds container capacity|result=" + overCapacityRefusal
                            + "|source=" + stackText(oversized)
                            + "|target={" + targetText(level, pos, id) + "}");

            ItemStack stick = new ItemStack(Items.STICK, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, stick);
            ItemInteractionResult passThrough = block.useItemOn(stick,
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            if (!check(helper, passThrough
                            == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                            && stick.is(Items.STICK) && stick.getCount() == 2
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && ContentField.get(level).cell(pos).empty()
                            && level.getBlockState(pos).equals(stateBefore),
                    "non-carrier item did not pass through unchanged: result=" + passThrough
                            + " source=" + stackText(stick)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-pass-through-non-carrier",
                    "result=" + passThrough + "|source=" + stackText(stick)
                            + "|target={" + targetText(level, pos, id) + "}");

            ItemStack compositionOnly = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
            compositionOnly.set(ElesoraComponents.COMPOSITION.get(), SPECIES);
            player.setItemInHand(InteractionHand.MAIN_HAND, compositionOnly);
            ItemInteractionResult occupiedRefusal = block.useItemOn(compositionOnly,
                    level.getBlockState(pos), level, pos, player, InteractionHand.MAIN_HAND,
                    hit(pos));
            if (!check(helper, occupiedRefusal == ItemInteractionResult.CONSUME
                            && compositionOnly.get(ElesoraComponents.CONTENT_CELL.get()) == null
                            && SPECIES.equals(compositionOnly.get(
                            ElesoraComponents.COMPOSITION.get()))
                            && ContainerStateSavedData.get(level).state(id).empty()
                            && ContentField.get(level).cell(pos).empty()
                            && level.getBlockState(pos).equals(stateBefore),
                    "occupied carrier refusal mutated owners: result=" + occupiedRefusal
                            + " source=" + stackText(compositionOnly)
                            + " target={" + targetText(level, pos, id) + "}")) {
                return;
            }
            record("carrier-refuse-carrier-not-empty",
                    "reason=carrier not empty|result=" + occupiedRefusal
                            + "|source=" + stackText(compositionOnly)
                            + "|target={" + targetText(level, pos, id) + "}");
        } finally {
            purge(level, pos);
        }
        helper.succeed();
    }
}

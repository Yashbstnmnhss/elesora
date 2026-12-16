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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class ContainerCarrierGameTests {
    private static final CompositionData SPECIES =
            new CompositionData("AB", List.of(new ElementCount(0, 2)));
    private static final double VOLUME = 0.5;
    private static final double MOLES = 3.0;
    private static final double TEMPERATURE = 380.0;

    private ContainerCarrierGameTests() {
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 1.0e-6;
    }

    private static void reset(ServerLevel level, BlockPos pos) {
        ContainerStateSavedData.get(level).remove(ContainerSpace.of(pos));
        ContainerStateHolder.clear();
        ContentField.get(level).put(pos, ContentCell.EMPTY);
    }

    private static ContainerStateBlockEntity place(GameTestHelper helper, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof ContainerStateBlockEntity container)) {
            helper.fail("container block entity was not created");
            return null;
        }
        return container;
    }

    private static ItemStack loadedCarrier() {
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), SPECIES);
        stack.set(ElesoraComponents.CONTENT_CELL.get(),
                new ContentCell(VOLUME, Map.of(SPECIES, MOLES), TEMPERATURE));
        return stack;
    }

    private static ItemStack emptyCarrier() {
        return new ItemStack(ModItems.COMPOUND_SAMPLE.get());
    }

    private static boolean cellMatches(ContentCell cell, double volume, double moles) {
        return !cell.empty()
                && near(cell.volume(), volume)
                && near(cell.totalMoles(), moles)
                && near(cell.moles().getOrDefault(SPECIES, 0.0), moles);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void depositMovesWholeCellIntoAuthorityAndMirrorsToField(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        reset(level, pos);
        ContainerStateBlockEntity container = place(helper, pos);
        if (container == null) {
            return;
        }
        String id = ContainerSpace.of(pos);
        ItemStack stack = loadedCarrier();
        if (ContainerCarrierTransfer.apply(container, stack, null)
                != ItemInteractionResult.SUCCESS) {
            helper.fail("deposit was refused");
            return;
        }
        if (stack.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("deposit left a duplicate cell on the stack");
            return;
        }
        if (!cellMatches(ContainerStateSavedData.get(level).state(id), VOLUME, MOLES)) {
            helper.fail("deposit did not write the whole cell to SavedData");
            return;
        }
        ContainerStateHolder.View view = ContainerStateHolder.view(id);
        if (view == null || !near(view.amount(SPECIES), MOLES)) {
            helper.fail("deposit did not publish to the read-only view");
            return;
        }
        if (!cellMatches(ContentField.get(level).cell(pos), VOLUME, MOLES)) {
            helper.fail("deposit did not mirror the cell for rendering");
            return;
        }
        reset(level, pos);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void withdrawMovesWholeCellBackAndClearsAuthorityAndField(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        reset(level, pos);
        ContainerStateBlockEntity container = place(helper, pos);
        if (container == null) {
            return;
        }
        String id = ContainerSpace.of(pos);
        ItemStack source = loadedCarrier();
        ContainerCarrierTransfer.apply(container, source, null);
        ItemStack target = emptyCarrier();
        if (ContainerCarrierTransfer.apply(container, target, null)
                != ItemInteractionResult.SUCCESS) {
            helper.fail("withdraw was refused");
            return;
        }
        ContentCell taken = target.get(ElesoraComponents.CONTENT_CELL.get());
        if (!cellMatches(taken == null ? ContentCell.EMPTY : taken, VOLUME, MOLES)) {
            helper.fail("withdraw did not write the whole cell to the carrier");
            return;
        }
        if (target.get(ElesoraComponents.COMPOSITION.get()) == null) {
            helper.fail("withdraw did not write the composition view to the carrier");
            return;
        }
        if (!ContainerStateSavedData.get(level).state(id).empty()
                || !ContentField.get(level).cell(pos).empty()) {
            helper.fail("withdraw left a cell in authority or field");
            return;
        }
        ContainerStateHolder.View view = ContainerStateHolder.view(id);
        if (view != null && !near(view.amount(SPECIES), 0.0)) {
            helper.fail("withdraw did not clear the read-only view");
            return;
        }
        reset(level, pos);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void itemAndContainerTotalsAreConservedAndRefusalsDoNotMutate(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 2, 4));
        reset(level, pos);
        ContainerStateBlockEntity container = place(helper, pos);
        if (container == null) {
            return;
        }
        String id = ContainerSpace.of(pos);
        ItemStack stack = loadedCarrier();
        ContentCell carried = stack.get(ElesoraComponents.CONTENT_CELL.get());
        double expectedMoles = carried.totalMoles();
        double expectedVolume = carried.volume();

        ContainerCarrierTransfer.apply(container, stack, null);
        double afterDeposit = ContainerStateSavedData.get(level).state(id).totalMoles()
                + stack.getOrDefault(ElesoraComponents.CONTENT_CELL.get(), ContentCell.EMPTY)
                        .totalMoles();
        if (!near(afterDeposit, expectedMoles)
                || !near(ContentField.get(level).cell(pos).volume(), expectedVolume)) {
            helper.fail("deposit broke mole or volume conservation");
            return;
        }

        ItemStack nonEmpty = loadedCarrier();
        nonEmpty.set(ElesoraComponents.CONTENT_CELL.get(),
                new ContentCell(0.1, Map.of(SPECIES, 1.0), 350.0));
        ContentCell beforeRefusal = ContainerStateSavedData.get(level).state(id);
        if (ContainerCarrierTransfer.apply(container, nonEmpty, null)
                == ItemInteractionResult.SUCCESS
                || ContainerStateSavedData.get(level).state(id) != beforeRefusal) {
            helper.fail("refusal mutated the authoritative cell");
            return;
        }

        ItemStack target = emptyCarrier();
        ContainerCarrierTransfer.apply(container, target, null);
        double afterWithdraw = ContainerStateSavedData.get(level).state(id).totalMoles()
                + target.get(ElesoraComponents.CONTENT_CELL.get()).totalMoles();
        if (!near(afterWithdraw, expectedMoles)
                || !near(target.get(ElesoraComponents.CONTENT_CELL.get()).volume(),
                        expectedVolume)) {
            helper.fail("withdraw broke mole or volume conservation");
            return;
        }
        reset(level, pos);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void breakAndReplaceKeepsSavedCellAndRestoresVisibleField(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 2, 5));
        reset(level, pos);
        ContainerStateBlockEntity container = place(helper, pos);
        if (container == null) {
            return;
        }
        String id = ContainerSpace.of(pos);
        ContainerCarrierTransfer.apply(container, loadedCarrier(), null);
        if (ContentField.get(level).cell(pos).empty()) {
            helper.fail("cell was not visible before the break");
            return;
        }

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        if (ContainerStateSavedData.get(level).state(id).empty()
                || !ContentField.get(level).cell(pos).empty()) {
            helper.fail("break did not keep SavedData and clear the field cell");
            return;
        }

        ContainerStateBlockEntity restored = place(helper, pos);
        if (restored == null) {
            return;
        }
        if (!cellMatches(restored.cell(), VOLUME, MOLES)
                || !cellMatches(ContentField.get(level).cell(pos), VOLUME, MOLES)) {
            helper.fail("reconnect did not restore the cell into the visible field");
            return;
        }
        reset(level, pos);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void clientViewCannotWriteCarrierCell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(6, 2, 6));
        reset(level, pos);
        ContainerStateBlockEntity container = place(helper, pos);
        if (container == null) {
            return;
        }
        String id = ContainerSpace.of(pos);
        ContainerCarrierTransfer.apply(container, loadedCarrier(), null);

        CompoundTag tag = container.getUpdateTag(level.registryAccess());
        ContainerStateBlockEntity client = new ContainerStateBlockEntity(pos,
                ModBlocks.CONTAINER.get().defaultBlockState());
        client.loadAdditional(tag, level.registryAccess());
        if (!cellMatches(client.cell(), VOLUME, MOLES)) {
            helper.fail("client view did not receive the synced cell");
            return;
        }
        client.setCell(ContentCell.of(SPECIES, 99.0, 0.25, 99.0));
        if (ContainerCarrierTransfer.apply(client, loadedCarrier(), null)
                == ItemInteractionResult.SUCCESS
                || !cellMatches(ContainerStateSavedData.get(level).state(id), VOLUME, MOLES)) {
            helper.fail("client write changed the authoritative cell");
            return;
        }
        reset(level, pos);
        helper.succeed();
    }
}

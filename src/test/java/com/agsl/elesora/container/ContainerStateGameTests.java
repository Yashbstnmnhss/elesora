package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class ContainerStateGameTests {
    private static final CompositionData SPECIES =
            new CompositionData("AB", List.of(ElementCount.of(3, 2)));

    private ContainerStateGameTests() {
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 1.0e-6;
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_contai_stateReconnectsAfterBlockIsReplacedAtSameSpace")
    public static void stateReconnectsAfterBlockIsReplacedAtSameSpace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ContainerStateSavedData.clear(level);
        ContainerStateHolder.clear();
        level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof ContainerStateBlockEntity container)) {
            helper.fail("container block entity was not created");
            return;
        }
        String id = ContainerSpace.of(pos);
        if (!id.equals(container.spaceId())) {
            helper.fail("space identity was not derived from the internal space");
            return;
        }
        if (container.capacity() <= 0.0) {
            helper.fail("container capacity was not loaded from binding data");
            return;
        }
        container.setCell(ContentCell.of(SPECIES, 3.0, 0.5, 380.0));
        if (!near(ContainerStateSavedData.get(level).state(id).totalMoles(), 3.0)) {
            helper.fail("state change was not written to the saved data index");
            return;
        }
        ContainerStateHolder.View published = ContainerStateHolder.view(id);
        if (published == null || !near(published.amount(SPECIES), 3.0)) {
            helper.fail("read-only holder did not publish the state change");
            return;
        }
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, container);
        if (drops.size() != 1 || drops.getFirst().getCount() != 1
                || !ItemStack.isSameItemSameComponents(drops.getFirst(),
                ModBlocks.CONTAINER_ITEM.get().getDefaultInstance())) {
            helper.fail("expected one empty container shell, got " + drops);
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
        BlockEntity replaced = level.getBlockEntity(pos);
        if (!(replaced instanceof ContainerStateBlockEntity restored)) {
            helper.fail("container block entity was not recreated");
            return;
        }
        if (!id.equals(restored.spaceId()) || !near(restored.cell().totalMoles(), 3.0)
                || !near(restored.cell().volume(), 0.5)
                || !near(restored.cell().temperature(), 380.0)) {
            helper.fail("state did not reconnect by internal space: " + restored.cell());
            return;
        }
        if (!near(ContainerStateHolder.view(id).amount(SPECIES), 3.0)) {
            helper.fail("reconnected state was not published to the read-only view");
            return;
        }
        ThermoSystem system = restored.thermoSystem(new Ambient(300.0, 1.0, 0.0, "overworld", 0.0F));
        if (!near(system.temperature(), 380.0)) {
            helper.fail("reconnected state did not drive a thermo system");
            return;
        }
        ContainerStateSavedData.clear(level);
        ContainerStateHolder.clear();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_contai_failedRescanDiscardsStateAndWarns")
    public static void failedRescanDiscardsStateAndWarns(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        ContainerStateSavedData.clear(level);
        List<String> warnings = new ArrayList<>();
        ContainerSpace.setNotice(warnings::add);
        level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof ContainerStateBlockEntity container)) {
            ContainerSpace.resetNotice();
            helper.fail("container block entity was not created");
            return;
        }
        String id = ContainerSpace.of(pos);
        container.setCell(ContentCell.of(SPECIES, 5.0, 0.5, 400.0));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        int discarded = ContainerStateSavedData.get(level).rescan(level);
        boolean warned = warnings.stream().anyMatch(line -> line.contains(id)
                && line.contains("failed re-scan"));
        ContainerSpace.resetNotice();
        if (discarded != 1 || !warned) {
            helper.fail("failed re-scan did not discard state with a warning: " + warnings);
            return;
        }
        if (!ContainerStateSavedData.get(level).state(id).empty()) {
            helper.fail("state survived a failed re-scan");
            return;
        }
        ContainerStateSavedData.clear(level);
        ContainerStateHolder.clear();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_contai_clientViewIsReadOnlyAndPreservesAmount")
    public static void clientViewIsReadOnlyAndPreservesAmount(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 2, 4));
        ContainerStateSavedData.clear(level);
        ContainerStateHolder.clear();
        level.setBlockAndUpdate(pos, ModBlocks.CONTAINER.get().defaultBlockState());
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof ContainerStateBlockEntity container)) {
            helper.fail("container block entity was not created");
            return;
        }
        String id = ContainerSpace.of(pos);
        container.setCell(ContentCell.of(SPECIES, 4.0, 0.5, 360.0));
        CompoundTag tag = container.getUpdateTag(level.registryAccess());
        ContainerStateBlockEntity client = new ContainerStateBlockEntity(pos,
                ModBlocks.CONTAINER.get().defaultBlockState());
        client.loadAdditional(tag, level.registryAccess());
        if (!near(client.cell().totalMoles(), 4.0) || !near(client.cell().volume(), 0.5)
                || !near(client.cell().temperature(), 360.0)) {
            helper.fail("client view did not receive the synced cell");
            return;
        }
        client.setCell(ContentCell.of(SPECIES, 99.0, 0.25, 99.0));
        if (!near(ContainerStateSavedData.get(level).state(id).totalMoles(), 4.0)) {
            helper.fail("client write changed the authoritative stored amount");
            return;
        }
        ContainerStateSavedData.clear(level);
        ContainerStateHolder.clear();
        helper.succeed();
    }
}

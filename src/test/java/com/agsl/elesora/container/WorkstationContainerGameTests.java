package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class WorkstationContainerGameTests {
    private static final CompositionData SPECIES =
            new CompositionData("AB", List.of(ElementCount.of(3, 2)));

    private WorkstationContainerGameTests() {
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 1.0e-6;
    }

    private static void reset(ServerLevel level) {
        ContainerStateSavedData.clear(level);
        ContainerStateHolder.clear();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void vanillaWorkstationAcceptsCell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        reset(level);
        level.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
        if (!WorkstationContainer.supports(level, pos)) {
            helper.fail("furnace did not resolve as a workstation");
            return;
        }
        if (WorkstationContainer.kind(level, pos).orElse(null) != ContainerKind.FURNACE) {
            helper.fail("furnace did not resolve to FURNACE");
            return;
        }
        String id = WorkstationContainer.spaceId(pos);
        ContentCell cell = ContentCell.of(SPECIES, 3.0, 0.5, 380.0);
        if (!WorkstationContainer.set(level, pos, cell)) {
            helper.fail("set on a resolved workstation was refused");
            return;
        }
        ContentCell stored = WorkstationContainer.get(level, pos);
        if (!near(stored.totalMoles(), 3.0) || !near(stored.volume(), 0.5)
                || !near(stored.temperature(), 380.0)) {
            helper.fail("cell did not round-trip: " + stored);
            return;
        }
        ContainerStateHolder.View published = ContainerStateHolder.view(id);
        if (published == null || !near(published.amount(SPECIES), 3.0)) {
            helper.fail("read-only holder did not publish the cell");
            return;
        }
        reset(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void stateReconnectsAfterReplacementAndNbtRoundTrip(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        reset(level);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        String id = WorkstationContainer.spaceId(pos);
        WorkstationContainer.set(level, pos, ContentCell.of(SPECIES, 4.0, 0.75, 360.0));
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        ContentCell restored = WorkstationContainer.get(level, pos);
        if (!near(restored.totalMoles(), 4.0) || !near(restored.volume(), 0.75)
                || !near(restored.temperature(), 360.0)) {
            helper.fail("state did not reconnect by internal space: " + restored);
            return;
        }
        CompoundTag tag = new CompoundTag();
        ContainerStateSavedData.get(level).save(tag, level.registryAccess());
        ContainerStateSavedData reloaded = ContainerStateSavedData.load(tag, level.registryAccess());
        ContentCell fromDisk = reloaded.state(id);
        if (!near(fromDisk.totalMoles(), 4.0) || !near(fromDisk.volume(), 0.75)) {
            helper.fail("state did not survive a save/load round-trip: " + fromDisk);
            return;
        }
        if (ContainerStateHolder.view(id) == null) {
            helper.fail("load did not publish the reloaded state");
            return;
        }
        reset(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void failedRescanWarnsAndDiscardsState(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 2, 4));
        reset(level);
        List<String> warnings = new ArrayList<>();
        ContainerSpace.setNotice(warnings::add);
        level.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
        String id = WorkstationContainer.spaceId(pos);
        WorkstationContainer.set(level, pos, ContentCell.of(SPECIES, 5.0, 0.5, 400.0));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        int discarded = ContainerStateSavedData.get(level).rescan(level);
        boolean warned = warnings.stream().anyMatch(line -> line.contains(id)
                && line.contains("failed re-scan"));
        boolean refused = !WorkstationContainer.set(level, pos,
                ContentCell.of(SPECIES, 1.0, 0.25, 350.0));
        boolean refusedWarned = warnings.stream().anyMatch(line -> line.contains(id)
                && line.contains("failed re-scan"));
        ContainerSpace.resetNotice();
        if (discarded != 1 || !warned || !refused || !refusedWarned) {
            helper.fail("failed re-scan did not discard and warn: discarded=" + discarded
                    + " warned=" + warned + " refused=" + refused + " warnings=" + warnings);
            return;
        }
        if (!WorkstationContainer.get(level, pos).empty()) {
            helper.fail("state survived a failed re-scan");
            return;
        }
        reset(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void thermoSystemComesFromContainerKind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos furnacePos = helper.absolutePos(new BlockPos(5, 2, 5));
        BlockPos barrelPos = helper.absolutePos(new BlockPos(6, 2, 6));
        reset(level);
        Ambient ambient = new Ambient(300.0, 1.0, 0.0, "overworld", 0.0F);
        level.setBlockAndUpdate(furnacePos, Blocks.FURNACE.defaultBlockState());
        level.setBlockAndUpdate(barrelPos, Blocks.BARREL.defaultBlockState());
        WorkstationContainer.set(level, furnacePos, ContentCell.of(SPECIES, 2.0, 0.5, 380.0));

        ThermoSystem furnace = WorkstationContainer.system(level, furnacePos, ambient);
        if (furnace.boundary() != ContainerKind.FURNACE.massBoundary()
                || furnace.thermal() != ContainerKind.FURNACE.thermalBoundary()
                || !near(furnace.temperature(), 380.0)) {
            helper.fail("furnace system did not come from its kind: " + furnace.boundary()
                    + " " + furnace.thermal() + " " + furnace.temperature());
            return;
        }
        ThermoSystem barrel = WorkstationContainer.system(level, barrelPos, ambient);
        if (barrel.boundary() != ContainerKind.BARREL.massBoundary()
                || barrel.thermal() != ContainerKind.BARREL.thermalBoundary()
                || !near(barrel.temperature(), 300.0 * ContainerKind.BARREL.temperatureFactor())) {
            helper.fail("barrel system did not come from its kind: " + barrel.boundary()
                    + " " + barrel.thermal() + " " + barrel.temperature());
            return;
        }
        reset(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void commandGetIsReadOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(7, 2, 7));
        reset(level);
        level.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
        String id = WorkstationContainer.spaceId(pos);
        WorkstationContainer.set(level, pos, ContentCell.of(SPECIES, 6.0, 0.5, 370.0));
        List<String> output = new ArrayList<>();
        CommandSource sink = new CommandSource() {
            @Override
            public void sendSystemMessage(Component component) {
                output.add(component.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        var source = new CommandSourceStack(sink, Vec3.atCenterOf(pos), Vec2.ZERO, level,
                4, "server", Component.literal("server"), level.getServer(), null);
        String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();
        level.getServer().getCommands().performPrefixedCommand(source,
                "elesora container get " + at);
        ContentCell after = ContainerStateSavedData.get(level).state(id);
        boolean printed = output.stream().anyMatch(line -> line.contains("space=" + id)
                && line.contains("kind=FURNACE") && line.contains("volume=")
                && line.contains("moles=") && line.contains("temperature=")
                && line.contains("boundary="));
        if (!printed) {
            helper.fail("container get did not print the state: " + output);
            return;
        }
        if (!near(after.totalMoles(), 6.0) || !near(after.volume(), 0.5)
                || !near(after.temperature(), 370.0)) {
            helper.fail("container get mutated stored state: " + after);
            return;
        }
        reset(level);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void setOnUnresolvedBlockIsRefusedWithWarn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(8, 2, 8));
        reset(level);
        List<String> warnings = new ArrayList<>();
        ContainerSpace.setNotice(warnings::add);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        boolean accepted = WorkstationContainer.set(level, pos,
                ContentCell.of(SPECIES, 2.0, 0.5, 350.0));
        ContainerSpace.resetNotice();
        if (accepted || warnings.stream().noneMatch(line -> line.contains(WorkstationContainer.spaceId(pos))
                && line.contains("failed re-scan"))) {
            helper.fail("set on an unmapped block was accepted or did not warn: " + warnings);
            return;
        }
        if (!WorkstationContainer.get(level, pos).empty()) {
            helper.fail("unmapped block retained a cell");
            return;
        }
        reset(level);
        helper.succeed();
    }
}

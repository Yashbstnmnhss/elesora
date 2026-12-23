package com.agsl.elesora;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class DebugSceneGateGameTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    private DebugSceneGateGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void previewDoesNotMutateAndConfirmDoes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos center = helper.absolutePos(CENTER);
        BlockPos floor = center.below();
        level.setBlockAndUpdate(floor, Blocks.DIAMOND_BLOCK.defaultBlockState());
        var source = server.createCommandSourceStack().withSuppressedOutput().withPermission(4);
        var dispatcher = server.getCommands().getDispatcher();
        int menu;
        int help;
        try {
            menu = dispatcher.execute("elesora", source);
            help = dispatcher.execute("elesora help", source);
        } catch (Exception error) {
            helper.fail("command menu failed: " + error.getMessage());
            return;
        }
        if (menu != 10 || help != 10) {
            helper.fail("command menu must show ten groups without duplicate aliases: "
                    + menu + "/" + help);
            return;
        }
        var root = dispatcher.getRoot().getChild("elesora");
        if (root.getChild("mvp").getRedirect() != root.getChild("inspect")
                || root.getChild("liquidcell").getRedirect() != root.getChild("liquid").getChild("cell")
                || root.getChild("audit").getRedirect() != root.getChild("binding").getChild("audit")) {
            helper.fail("legacy command paths do not reach their subsystems");
            return;
        }
        String at = center.getX() + " " + center.getY() + " " + center.getZ();
        server.getCommands().performPrefixedCommand(source, "elesora debug scene " + at + " 2");
        if (!level.getBlockState(floor).is(Blocks.DIAMOND_BLOCK)) {
            helper.fail("preview without confirm mutated the world: "
                    + level.getBlockState(floor).getBlock());
            return;
        }
        server.getCommands().performPrefixedCommand(source, "elesora debugscene " + at + " 2 confirm");
        if (!level.getBlockState(floor).is(Blocks.STONE)) {
            helper.fail("confirm did not build the scene floor: "
                    + level.getBlockState(floor).getBlock());
            return;
        }
        helper.succeed();
    }
}

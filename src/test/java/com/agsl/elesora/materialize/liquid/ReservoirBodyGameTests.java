package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class ReservoirBodyGameTests {
    private static final ReservoirRules.Entry WATER = new ReservoirRules.Entry(
            "#minecraft:water", ResourceLocation.parse("minecraft:water_bucket"),
            300.0, 1000.0, 1_000_000.0, 0.001, 0.1);

    private ReservoirBodyGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void sectionIndexSplitsOnBlockRemoval(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(new BlockPos(2, 2, 2));
        int x0 = SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(anchor.getX() + 512));
        int y0 = 256;
        int z0 = SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(anchor.getZ() + 512));
        for (int x = 0; x < 32; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    level.setBlock(new BlockPos(x0 + x, y0 + y, z0 + z),
                            Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
        BlockPos left = new BlockPos(x0 + 1, y0 + 1, z0 + 1);
        BlockPos right = new BlockPos(x0 + 17, y0 + 1, z0 + 1);
        String before = ReservoirBody.key(level, left, WATER);
        if (!before.equals(ReservoirBody.key(level, right, WATER))) {
            helper.fail("connected sections must share a body key: "
                    + before + " vs " + ReservoirBody.key(level, right, WATER));
            return;
        }
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                level.setBlockAndUpdate(new BlockPos(x0 + 15, y0 + y, z0 + z),
                        Blocks.STONE.defaultBlockState());
            }
        }
        String rightAfter = ReservoirBody.key(level, right, WATER);
        String leftAfter = ReservoirBody.key(level, left, WATER);
        if (leftAfter.equals(rightAfter)) {
            helper.fail("split sections still share a body key: " + leftAfter);
            return;
        }
        if (!leftAfter.equals(ReservoirBody.key(level, left, WATER))
                || !rightAfter.equals(ReservoirBody.key(level, right, WATER))) {
            helper.fail("body keys are unstable across repeated queries");
            return;
        }
        helper.succeed();
    }
}

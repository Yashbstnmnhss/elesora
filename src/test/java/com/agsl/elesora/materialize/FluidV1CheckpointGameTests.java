package com.agsl.elesora.materialize;

import com.agsl.elesora.Elesora;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1CheckpointGameTests {
    private FluidV1CheckpointGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 40, batch = "serial_fluidV1Ledger")
    public static void finiteCheckpointUsesPersistentSavedDataAndRoundTrips(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FluidCheckpoint first = FluidCheckpoint.get(level);
        FluidCheckpoint second = FluidCheckpoint.get(level);
        if (first != second) {
            helper.fail("checkpoint fetch returned different instances in same level");
            return;
        }
        CompoundTag saved = first.save(new CompoundTag(), level.registryAccess());
        FluidCheckpoint loaded = FluidCheckpoint.load(saved, level.registryAccess());
        if (loaded == null || loaded.gas() == null || loaded.heat() == null
                || loaded.environment() == null) {
            helper.fail("checkpoint save/load lost gas or heat ledger");
            return;
        }
        if (saved.getInt("version") != 3 || saved.contains("field")
                || saved.contains("reservoirs")) {
            helper.fail("v1 checkpoint still contains legacy field/reservoir sections: " + saved);
            return;
        }
        helper.succeed();
    }
}

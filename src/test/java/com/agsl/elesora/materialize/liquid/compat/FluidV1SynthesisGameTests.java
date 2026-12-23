package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ExtractionRules;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1SynthesisGameTests {
    private FluidV1SynthesisGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Synthesis")
    public static void retainedProductStallsAndResumesAfterDrain(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("reaction species or element table missing");
            return;
        }
        List<ElementCount> combined = new ArrayList<>(water.counts());
        combined.addAll(lava.counts());
        GasSubstance substance = GasSubstance.of(table, combined);
        CompositionData product = new CompositionData(substance.formula(), substance.counts());
        FluidRules originalFluid = FluidRules.get();
        ExtractionRules originalExtraction = ExtractionRules.Holder.get();
        FluidRules retainRule = new FluidRules(originalFluid.axes(), originalFluid.flow(),
                originalFluid.motion(), originalFluid.buoyancy(), originalFluid.fall(),
                originalFluid.canSwim(), originalFluid.canDrown(), originalFluid.anchors(),
                originalFluid.sounds(), originalFluid.effects(),
                new FluidRules.Evaporation(0.0), originalFluid.condensation(),
                originalFluid.phase(),
                List.of(new FluidRules.ReactionAnchor("minecraft:water_bucket",
                        "minecraft:lava_bucket", "hard", 24.0, 0.5, 0.5, "a", true)),
                originalFluid.mixing(), originalFluid.immersion());
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockPos> touched = box(pos);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(118L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
            FluidRules.set(retainRule);
            ExtractionRules.Holder.set(new ExtractionRules(0.2, 1.0, 2.0));
            data.commit(Map.of(pos, new FluidContent(Map.of(
                    water, 10.0, lava, 10.0), 300.0)));
            List<Double> productSeries = new ArrayList<>();
            for (int step = 0; step < 12; step++) {
                FluidServerRuntime.tick(level);
                productSeries.add(FluidServerRuntime.cell(level, pos).amounts()
                        .getOrDefault(product, 0.0));
            }
            double stalledProduct = productSeries.getLast();
            if (!(stalledProduct > 0.0)
                    || productSeries.getLast() - productSeries.get(productSeries.size() - 4)
                    >= 0.01) {
                helper.fail("synthesis reaction did not stall: " + productSeries);
                return;
            }
            FluidContent current = FluidServerRuntime.cell(level, pos);
            double before = current.amounts().getOrDefault(water, 0.0)
                    + current.amounts().getOrDefault(lava, 0.0);
            data.commit(Map.of(pos, current.withAmount(product, 0.0)));
            FluidServerRuntime.tick(level);
            FluidContent resumed = FluidServerRuntime.cell(level, pos);
            double after = resumed.amounts().getOrDefault(water, 0.0)
                    + resumed.amounts().getOrDefault(lava, 0.0);
            if (!(after < before - 1.0e-9)
                    || !(resumed.amounts().getOrDefault(product, 0.0) > 0.0)) {
                helper.fail("synthesis reaction did not resume after drain: reactants "
                        + before + " -> " + after + " product="
                        + resumed.amounts().getOrDefault(product, 0.0));
                return;
            }
            helper.succeed();
        } finally {
            FluidRules.set(originalFluid);
            ExtractionRules.Holder.set(originalExtraction);
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    private static List<BlockPos> box(BlockPos center) {
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    touched.add(center.offset(dx, dy, dz));
                }
            }
        }
        return touched;
    }
}

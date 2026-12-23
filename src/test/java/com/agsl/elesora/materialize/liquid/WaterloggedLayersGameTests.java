package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class WaterloggedLayersGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    private WaterloggedLayersGameTests() {
    }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mixingStaysInsideTheVoid(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(CENTER);
        BlockPos target = source.east();
        for (BlockPos pos : List.of(source, target)) {
            level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true));
        }
        double cap = ContentCapacity.of(level, source);
        LiquidFieldManager.add(level, source, species(table, new ElementCount(0, 2)), 4.0,
                cap);
        LiquidFieldManager.add(level, target, species(table, new ElementCount(1, 2)), 4.0,
                cap);
        LiquidFieldManager.mix(level, source, target, 0.5);
        if (LiquidFieldManager.cell(level, target).volume() > cap + 1.0e-6) {
            helper.fail("mixing overfilled the void");
            return;
        }
        if (!LiquidFieldManager.cell(level, target.east()).empty()
                || !LiquidFieldManager.cell(level, source.west()).empty()) {
            helper.fail("mixing leaked outside the two waterlogged blocks");
            return;
        }
        helper.succeed();
    }

    private static CompositionData species(ElementTable table, ElementCount count) {
        return species(table, List.of(count));
    }

    private static CompositionData species(ElementTable table, List<ElementCount> counts) {
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static CompositionData species(ResourceLocation anchor, ElementTable table) {
        List<ElementCount> counts = CompositionStore.get(anchor);
        if (counts.isEmpty()) {
            return null;
        }
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        double total = 0.0;
        for (double value : FieldManager.gasSpeciesAt(level, pos, 4.0).values()) {
            total += value;
        }
        return total;
    }
}

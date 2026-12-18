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
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class WaterloggedLayersGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    private WaterloggedLayersGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void immiscibleSpeciesStackInsideTheVoid(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        ElementCount first = new ElementCount(0, 2);
        ElementCount second = new ElementCount(1, 2);
        double gapLimit = FluidRules.get().mixing().polarityGap();
        double best = -1.0;
        for (int left = 0; left < table.elements().size(); left++) {
            for (int right = left + 1; right < table.elements().size(); right++) {
                CompositionData pure = species(table, new ElementCount(left, 2));
                CompositionData mixed = species(table, List.of(
                        new ElementCount(left, 1), new ElementCount(right, 1)));
                double gap = Math.abs(Solubility.polarityOf(table, pure)
                        - Solubility.polarityOf(table, mixed));
                if (gap > best) {
                    best = gap;
                    first = new ElementCount(left, 2);
                    second = new ElementCount(right, 1);
                }
            }
        }
        if (best <= gapLimit) {
            helper.fail("probe elements are not immiscible: gap=" + best);
            return;
        }
        CompositionData firstSpecies = species(table, first);
        CompositionData secondSpecies = species(table, List.of(
                new ElementCount(first.elementIndex(), 1),
                new ElementCount(second.elementIndex(), 1)));
        LiquidFieldManager.add(level, pos, firstSpecies, 2.0, cap * 0.5);
        LiquidFieldManager.add(level, pos, secondSpecies, 2.0, cap * 0.5);
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        if (layers.size() != 2) {
            helper.fail("waterlogged void did not keep two layers: " + layers.size());
            return;
        }
        double volume = 0.0;
        for (LiquidLayers.Layer layer : layers) {
            volume += layer.volume();
        }
        if (Math.abs(volume - cap) > 1.0e-6) {
            helper.fail("layers do not fill the void: " + volume + " vs " + cap);
            return;
        }
        if (!LiquidFieldManager.cell(level, pos.east()).empty()) {
            helper.fail("layered waterlogged liquid leaked to a neighbour");
            return;
        }
        Elesora.LOGGER.info("waterlogged layers: {} volumes={}", layers.size(),
                layers.stream().map(LiquidLayers.Layer::volume).toList());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void waterloggedVoidRunsReactionAnchors(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData water = species(ResourceLocation.parse("minecraft:water_bucket"), table);
        CompositionData lava = species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (water == null || lava == null) {
            helper.fail("water/lava anchors are missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, water, cap * 0.5, cap * 0.5);
        double before = LiquidFieldManager.cell(level, pos).totalMoles();
        double gasBefore = gasMoles(level, pos);
        LiquidFieldManager.add(level, pos, lava, cap * 0.5, cap * 0.5);
        LiquidFieldTicker.tick(level);
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        double gasAfter = gasMoles(level, pos);
        if (gasAfter <= gasBefore || cell.totalMoles() >= before + cap * 0.5 - 1.0e-6) {
            helper.fail("waterlogged reaction did not fire: liquid=" + before + "->"
                    + cell.totalMoles() + " gas=" + gasBefore + "->" + gasAfter);
            return;
        }
        if (!LiquidFieldManager.cell(level, pos.east()).empty()) {
            helper.fail("reacting waterlogged liquid leaked to a neighbour");
            return;
        }
        Elesora.LOGGER.info("waterlogged reaction: liquid {} -> {} gas {} -> {}", before,
                cell.totalMoles(), gasBefore, gasAfter);
        helper.succeed();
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

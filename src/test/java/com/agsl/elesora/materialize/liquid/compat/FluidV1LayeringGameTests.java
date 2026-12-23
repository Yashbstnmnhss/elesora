package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibrium;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewPayload;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1LayeringGameTests {
    private FluidV1LayeringGameTests() {
    }

    private record Pair(CompositionData first, CompositionData second) {
    }

    private static FluidRules withOverride(FluidRules rules, CompositionData first,
                                           CompositionData second) {
        FluidRules.Interaction current = rules.v1().interaction();
        List<FluidRules.Interaction.Override> overrides = new ArrayList<>(current.overrides());
        overrides.add(new FluidRules.Interaction.Override(first.formula(), second.formula(), 5.0));
        FluidRules.Interaction interaction = new FluidRules.Interaction(current.gasConstant(),
                current.molarVolume(), List.copyOf(overrides), current.criticalChi());
        return new FluidRules(rules.axes(), rules.flow(), rules.motion(), rules.buoyancy(),
                rules.fall(), rules.canSwim(), rules.canDrown(), rules.anchors(), rules.sounds(),
                rules.effects(), rules.evaporation(), rules.condensation(), rules.phase(),
                rules.reactions(), rules.mixing(), rules.immersion(),
                new FluidRules.V1(rules.v1().world(), rules.v1().trace(), rules.v1().waterRole(),
                        interaction, rules.v1().aqueous()));
    }

    private static Pair immisciblePair(ElementTable table) {
        List<Element> elements = table.elements();
        for (int first = 0; first < elements.size(); first++) {
            CompositionData a = new CompositionData(elements.get(first).symbol() + "1",
                    List.of(new ElementCount(first, 1)));
            double densityA = LiquidProperties.of(table, a.counts()).density();
            if (!(densityA > 0.0)) {
                continue;
            }
            for (int second = first + 1; second < elements.size(); second++) {
                CompositionData b = new CompositionData(elements.get(second).symbol() + "1",
                        List.of(new ElementCount(second, 1)));
                double densityB = LiquidProperties.of(table, b.counts()).density();
                if (densityB > 0.0 && Math.abs(densityA - densityB) > 1.0e-3) {
                    return new Pair(a, b);
                }
            }
        }
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Layering")
    public static void immiscibleCellExposesLayersToViewPayloadAndPersistence(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        LiquidCalibration.reset();
        Pair pair = immisciblePair(table);
        if (pair == null) {
            helper.fail("element table has no density-contrast element pair");
            return;
        }
        FluidRules originalRules = FluidRules.get();
        FluidRules.set(withOverride(originalRules, pair.first(), pair.second()));
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos below = pos.below();
        List<BlockPos> touched = List.of(pos, below);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos at : touched) {
            originals.add(level.getBlockState(at));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(101L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(below, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            double molarFirst = VolumeModel.molarVolume(table, pair.first());
            double molarSecond = VolumeModel.molarVolume(table, pair.second());
            double total = LiquidGeometry.fullVolume();
            double firstVolume = total * 0.5;
            double secondVolume = total - firstVolume;
            FluidContent mixed = new FluidContent(Map.of(
                    pair.first(), firstVolume / molarFirst,
                    pair.second(), secondVolume / molarSecond), 300.0);
            LiquidEquilibrium.Result equilibrium = LiquidEquilibrium.solve(table, mixed,
                    FluidRules.get().v1().interaction());
            if (equilibrium.phases().size() < 2) {
                helper.fail("selected pair did not split into phases: " + equilibrium.phases().size());
                return;
            }
            FluidServerRuntime.commit(level, Map.of(pos, mixed));
            var generated = FluidServerRuntime.snapshot(level);
            LiquidView view = LiquidViewBuilder.build(table, generated, Set.of(water), water,
                    LiquidGeometry.forLevel(level));
            LiquidView.Cell cell = null;
            for (LiquidView.Cell candidate : view.cells()) {
                if (candidate.packedPos() == pos.asLong()) {
                    cell = candidate;
                    break;
                }
            }
            if (cell == null || cell.phaseCount() < 2 || cell.layers().size() < 2) {
                helper.fail("layered view cell missing phases: "
                        + (cell == null ? "null" : "phaseCount=" + cell.phaseCount()
                        + " layers=" + cell.layers().size()));
                return;
            }
            double layerVolume = cell.layers().stream().mapToDouble(LiquidView.Layer::volume).sum();
            if (Math.abs(layerVolume - cell.volume()) > 1.0e-6) {
                helper.fail("view layers changed volume: " + layerVolume + " vs " + cell.volume());
                return;
            }
            var field = new LiquidViewPayload(view).fieldPayload();
            var fieldCell = field.cells().stream()
                    .filter(candidate -> candidate.x() == pos.getX()
                            && candidate.y() == pos.getY() && candidate.z() == pos.getZ())
                    .findFirst().orElse(null);
            if (fieldCell == null || fieldCell.layers().size() < 2) {
                helper.fail("field payload dropped layers: "
                        + (fieldCell == null ? "missing cell" : fieldCell.layers().size()));
                return;
            }
            LiquidWorld stored = new LiquidWorld();
            stored.commitChanges(Map.of(pos, mixed));
            CompoundTag saved = stored.save();
            LiquidWorld reloaded = LiquidWorld.load(saved);
            FluidContent recovered = reloaded.cell(pos);
            if (recovered.amounts().size() != 2
                    || Math.abs(VolumeModel.volume(table, recovered) - total) > 1.0e-9) {
                helper.fail("reloaded world lost layered species: " + recovered);
                return;
            }
            LiquidView reloadedView = LiquidViewBuilder.build(table,
                    Map.of(pos, recovered), Set.of(water), water, LiquidGeometry.forLevel(level));
            if (reloadedView.cells().getFirst().layers().size() < 2) {
                helper.fail("reloaded cell lost phase layers");
                return;
            }
            BlockState projected = level.getBlockState(pos);
            if (!(projected.getBlock() instanceof LiquidBlock)) {
                helper.fail("layered cell did not project liquid block: " + projected);
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            FluidRules.set(originalRules);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }
}

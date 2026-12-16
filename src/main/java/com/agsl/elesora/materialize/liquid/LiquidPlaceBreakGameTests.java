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
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidPlaceBreakGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    private LiquidPlaceBreakGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_breakingAWetBlockKeepsItsVolumeAsALevel")
    public static void breakingAWetBlockKeepsItsVolumeAsALevel(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        if (cap <= 0.0) {
            helper.fail("waterlogged stairs reports no capacity: " + cap);
            return;
        }
        LiquidFieldManager.add(level, pos, species(table, new ElementCount(0, 2)), 2.0, cap * 0.25);
        ContentCell before = LiquidFieldManager.cell(level, pos);
        if (before.volume() <= 0.0) {
            helper.fail("liquid never entered the void");
            return;
        }
        double volume = before.volume();
        double moles = before.totalMoles();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(2, () -> {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof SubstanceLiquidBlock)) {
                helper.fail("broken wet cell did not become a substance block: " + state);
                return;
            }
            int actual = state.getValue(LiquidBlock.LEVEL);
            int expected = LiquidVolume.toLevel(volume);
            if (actual != expected) {
                helper.fail("block LEVEL ignores the cell volume: volume=" + volume
                        + " expectedLevel=" + expected + " actualLevel=" + actual);
                return;
            }
            if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("substance block has no block entity");
                return;
            }
            if (Math.abs(holder.cell().totalMoles() - moles) > 1.0e-6) {
                helper.fail("moles changed across the conversion: " + moles + " -> "
                        + holder.cell().totalMoles());
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_aTwoSpeciesCellSurvivesTheBreakUnchanged")
    public static void aTwoSpeciesCellSurvivesTheBreakUnchanged(GameTestHelper helper) {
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
        double best = -1.0;
        for (int left = 0; left < table.elements().size(); left++) {
            for (int right = left + 1; right < table.elements().size(); right++) {
                double gap = Math.abs(density(table, new ElementCount(left, 2))
                        - density(table, new ElementCount(right, 2)));
                if (gap > best) {
                    best = gap;
                    first = new ElementCount(left, 2);
                    second = new ElementCount(right, 2);
                }
            }
        }
        LiquidFieldManager.add(level, pos, species(table, first), 2.0, cap * 0.5);
        LiquidFieldManager.add(level, pos, species(table, second), 2.0, cap * 0.5);
        ContentCell before = LiquidFieldManager.cell(level, pos);
        int speciesBefore = before.moles().size();
        double molesBefore = before.totalMoles();
        double volumeBefore = before.volume();
        if (speciesBefore < 2) {
            helper.fail("two immiscible species did not both stay in the void: " + speciesBefore);
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(2, () -> {
            if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("broken cell did not become a substance block entity: "
                        + level.getBlockState(pos));
                return;
            }
            ContentCell after = holder.cell();
            if (after.moles().size() != speciesBefore) {
                helper.fail("species count changed across the break: " + speciesBefore + " -> "
                        + after.moles().size());
                return;
            }
            if (Math.abs(after.totalMoles() - molesBefore) > 1.0e-6) {
                helper.fail("moles changed across the break: " + molesBefore + " -> "
                        + after.totalMoles());
                return;
            }
            if (Math.abs(after.volume() - volumeBefore) > 1.0e-3) {
                helper.fail("cell volume changed across the break: " + volumeBefore + " -> "
                        + after.volume());
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void immersionRespectsCanDrownRule(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        LiquidFieldManager.add(level, pos, species(table, new ElementCount(0, 2)), 2.0, 1.0);
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(
                net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY() - 1.0, pos.getZ() + 0.5);
        player.setAirSupply(100);
        FluidRules original = FluidRules.get();
        FluidRules noDrown = new FluidRules(original.axes(), original.flow(), original.motion(),
                original.buoyancy(), original.fall(), original.canSwim(), false,
                original.anchors(), original.sounds(), original.effects(),
                original.evaporation(), original.condensation(), original.phase(),
                original.reactions(), original.mixing(), original.immersion());
        try {
            FluidRules.set(noDrown);
            for (int step = 0; step < 5; step++) {
                LiquidImmersion.tick(player);
            }
            if (player.getAirSupply() != 100) {
                helper.fail("can_drown=false still drained air: " + player.getAirSupply());
                return;
            }
            player.setDeltaMovement(0.0, -0.5, 0.0);
            player.setSwimming(true);
            LiquidImmersion.tick(player);
            if (player.getDeltaMovement().y <= 0.0) {
                helper.fail("buoyancy did not lift the swimmer under can_drown=false");
                return;
            }
        } finally {
            FluidRules.set(original);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_convertedFluidBlockKeepsItsBlockEntityAndMoles")
    public static void convertedFluidBlockKeepsItsBlockEntityAndMoles(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(pos.relative(direction), Blocks.BARRIER.defaultBlockState());
        }
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        CompositionData species = new CompositionData("w31_probe",
                List.of(new ElementCount(0, 2)));
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        double before = LiquidFieldManager.cell(level, pos).totalMoles();
        double volumeBefore = LiquidFieldManager.cell(level, pos).volume();
        if (before <= 0.0) {
            helper.fail("liquid never entered the void");
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(1, () -> {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof SubstanceLiquidBlock)) {
                helper.fail("not converted: " + state);
                return;
            }
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("converted block has no SubstanceLiquidBlockEntity: " + be);
                return;
            }
            if (Math.abs(holder.cell().totalMoles() - before) > 1.0e-6) {
                helper.fail("BE moles lost on conversion: " + before + " -> "
                        + holder.cell().totalMoles() + " volume " + volumeBefore + " -> "
                        + holder.cell().volume() + " state=" + state);
                return;
            }
            helper.runAfterDelay(20, () -> {
                double after = speciesMoles(level, species);
                if (Math.abs(after - before) > 1.0e-6) {
                    helper.fail("moles left the ledger over ticks: " + before + " -> "
                            + after + " state=" + level.getBlockState(pos));
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_breakingWaterloggedBlockReleasesTheWholeCell")
    public static void breakingWaterloggedBlockReleasesTheWholeCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species(table, new ElementCount(0, 2)), 2.0,
                cap * 0.5);
        if (LiquidFieldManager.cell(level, pos).empty()) {
            helper.fail("liquid never entered the void");
            return;
        }
        double before = localMoles(level, pos, 5);
        level.destroyBlock(pos, false);
        helper.runAfterDelay(5, () -> {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()
                    && !(state.getBlock() instanceof SubstanceLiquidBlock)) {
                helper.fail("vanilla fluid left at the broken focus: " + state);
                return;
            }
            ContentCell focus = LiquidFieldManager.cell(level, pos);
            if (!focus.empty()) {
                helper.fail("focus content cell was not cleared: " + focus);
                return;
            }
            for (BlockPos nearby : BlockPos.betweenClosed(pos.offset(-1, -1, -1),
                    pos.offset(1, 1, 1))) {
                if (level.getFluidState(nearby).getType()
                        == net.minecraft.world.level.material.Fluids.WATER) {
                    helper.fail("vanilla water left at " + nearby + ": "
                            + level.getBlockState(nearby));
                    return;
                }
            }
            double after = localMoles(level, pos, 5);
            if (after > before + 1.0e-6) {
                helper.fail("break created moles: " + before + " -> " + after);
                return;
            }
            if (after < before - 1.0e-6) {
                helper.fail("break lost moles untraceably: " + before + " -> " + after);
                return;
            }
            helper.runAfterDelay(20, () -> {
                if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                        && !holder.cell().empty()) {
                    helper.fail("focus kept a leftover sliver: " + holder.cell());
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void placingWaterloggableBlockKeepsTheCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        ContentCell cell = new ContentCell(0.5,
                Map.of(species(table, new ElementCount(0, 2)), 2.0), 300.0);
        ContentField.get(level).put(pos, cell);
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot,
                Blocks.AIR.defaultBlockState(), null));
        ContentCell after = ContentField.get(level).cell(pos);
        if (!after.equals(cell)) {
            helper.fail("waterloggable placement did not keep the cell: " + after);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void convertedBlockOutflowTransfersTheActualCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species(table, new ElementCount(0, 2)), 2.0, cap * 0.5);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("converted block has no block entity: " + level.getBlockState(pos));
            return;
        }
        double volumeBefore = holder.cell().volume();
        ContentLedger.Audit before = ContentLedger.audit(level);
        FluidState fluid = level.getFluidState(pos);
        fluid.tick(level, pos);
        ContentLedger.Audit after = ContentLedger.audit(level);
        if (!after.balanced(before.totalMoles(), 1.0e-6)) {
            helper.fail("outflow changed the total mole ledger: before=" + before
                    + " after=" + after);
            return;
        }
        boolean transferred = false;
        for (Direction direction : Direction.values()) {
            if (level.getBlockEntity(pos.relative(direction))
                    instanceof SubstanceLiquidBlockEntity neighbour
                    && !neighbour.cell().empty()) {
                transferred = true;
                break;
            }
        }
        if (!transferred) {
            helper.fail("outflow created no neighbouring liquid cell");
            return;
        }
        if (holder.cell().volume() >= volumeBefore) {
            helper.fail("outflow left the source volume untouched: " + volumeBefore
                    + " -> " + holder.cell().volume());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void restoreNeverCreatesOverCapacityConcentration(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = species(table, new ElementCount(0, 2));
        ContentCell current = new ContentCell(0.8, Map.of(species, 8.0), 300.0);
        ContentField.get(level).put(pos, current);
        double envBefore = ContentLedger.environmentMoles(level);
        LiquidFieldManager.restore(level, pos, new ContentCell(0.5, Map.of(species, 5.0), 300.0));
        ContentCell after = LiquidFieldManager.cell(level, pos);
        double envAfter = ContentLedger.environmentMoles(level);
        if (after.volume() > LiquidVolume.FULL + 1.0e-9) {
            helper.fail("restore exceeded capacity: " + after.volume());
            return;
        }
        double accounted = after.totalMoles() + (envAfter - envBefore);
        if (accounted > 13.0 + 1.0e-6) {
            helper.fail("restore created moles: " + accounted);
            return;
        }
        if (accounted < 13.0 - 1.0e-6) {
            helper.fail("restore lost moles untraceably: " + accounted);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void mixingConservesVolumeAndMoles(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(CENTER);
        BlockPos b = a.east();
        for (BlockPos pos : List.of(a, b)) {
            level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true));
        }
        double cap = ContentCapacity.of(level, a);
        CompositionData first = species(table, new ElementCount(0, 2));
        CompositionData second = species(table, List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        LiquidFieldManager.add(level, a, first, 2.0, cap * 0.6);
        LiquidFieldManager.add(level, b, second, 1.0, cap * 0.3);
        double volumeBefore = LiquidFieldManager.cell(level, a).volume()
                + LiquidFieldManager.cell(level, b).volume();
        double molesBefore = LiquidFieldManager.cell(level, a).totalMoles()
                + LiquidFieldManager.cell(level, b).totalMoles();
        LiquidFieldManager.mix(level, a, b, 0.5);
        ContentCell afterA = LiquidFieldManager.cell(level, a);
        ContentCell afterB = LiquidFieldManager.cell(level, b);
        double volumeAfter = afterA.volume() + afterB.volume();
        double molesAfter = afterA.totalMoles() + afterB.totalMoles();
        if (Math.abs(volumeAfter - volumeBefore) > 1.0e-6) {
            helper.fail("mixing changed total volume: " + volumeBefore + " -> " + volumeAfter
                    + " a=" + afterA.volume() + " b=" + afterB.volume());
            return;
        }
        if (Math.abs(molesAfter - molesBefore) > 1.0e-6) {
            helper.fail("mixing changed total moles: " + molesBefore + " -> " + molesAfter);
            return;
        }
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, afterB);
        if (!layers.isEmpty()) {
            double layerVolume = 0.0;
            for (LiquidLayers.Layer layer : layers) {
                layerVolume += layer.volume();
            }
            if (Math.abs(layerVolume - afterB.volume()) > 1.0e-6) {
                helper.fail("layer volumes do not sum to the cell volume: " + layerVolume
                        + " vs " + afterB.volume());
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void mixTransfersThreeSpeciesInOneBatch(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 3) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(CENTER);
        BlockPos b = a.east();
        for (BlockPos pos : List.of(a, b)) {
            level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true));
        }
        double cap = ContentCapacity.of(level, a);
        CompositionData s0 = species(table, new ElementCount(0, 2));
        CompositionData s1 = species(table, List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        CompositionData s2 = species(table, List.of(
                new ElementCount(0, 1), new ElementCount(2, 1)));
        java.util.Map<CompositionData, Double> moles = new java.util.LinkedHashMap<>();
        moles.put(s0, 1.2);
        moles.put(s1, 0.8);
        moles.put(s2, 0.5);
        ContentField.get(level).put(a, new ContentCell(cap * 0.6, moles, 300.0));
        ContentField.get(level).put(b, ContentCell.EMPTY);
        LiquidFieldManager.mix(level, a, b, 0.5);
        ContentCell target = LiquidFieldManager.cell(level, b);
        for (java.util.Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            double expected = entry.getValue() * 0.5;
            double actual = target.moles().getOrDefault(entry.getKey(), 0.0);
            if (Math.abs(actual - expected) > 1.0e-6) {
                helper.fail("batch mix moved the wrong amount of " + entry.getKey().formula()
                        + ": expected " + expected + " got " + actual);
                return;
            }
        }
        if (Math.abs(target.totalMoles() - 1.25) > 1.0e-6) {
            helper.fail("batch mix total moles mismatch: " + target.totalMoles());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void crossLedgerAuditBalances(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double cap = ContentCapacity.of(level, pos);
        ContentCell cell = new ContentCell(cap * 0.5,
                Map.of(species(table, new ElementCount(0, 2)), 3.0), 300.0);
        ContentLedger.Audit before = ContentLedger.audit(level);
        ContentField.get(level).put(pos, cell);
        ContentLedger.Audit afterField = ContentLedger.audit(level);
        if (Math.abs(afterField.totalMoles() - before.totalMoles() - 3.0) > 1.0e-6
                || afterField.fieldCells() < before.fieldCells() + 1) {
            helper.fail("audit did not see the field cell: before=" + before
                    + " after=" + afterField);
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            return;
        }
        ContentLedger.Audit beforeEnv = ContentLedger.audit(level);
        ContentLedger.addEnvironment(level, 1.5, 0.25);
        ContentLedger.Audit afterEnv = ContentLedger.audit(level);
        if (Math.abs(afterEnv.totalMoles() - beforeEnv.totalMoles() - 1.5) > 1.0e-6
                || Math.abs(afterEnv.environmentMoles() - beforeEnv.environmentMoles() - 1.5)
                > 1.0e-6) {
            helper.fail("audit did not see the environment sink: before=" + beforeEnv
                    + " after=" + afterEnv);
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            return;
        }
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        ContentLedger.Audit beforeGas = ContentLedger.audit(level);
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                formula, 2.0, 300.0);
        ContentLedger.Audit afterGas = ContentLedger.audit(level);
        double gasDelta = afterGas.gasMoles() - beforeGas.gasMoles();
        if (gasDelta < 2.0 - 1.0e-6
                || Math.abs(afterGas.totalMoles() - beforeGas.totalMoles() - gasDelta) > 1.0e-6) {
            helper.fail("audit did not see the injected gas: before=" + beforeGas
                    + " after=" + afterGas);
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            return;
        }
        ContentField.get(level).put(pos, ContentCell.EMPTY);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void anchorReactionVaporizesOnlyTheVolatileSide(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> water = CompositionStore.get(
                ResourceLocation.parse("minecraft:water_bucket"));
        List<ElementCount> lava = CompositionStore.get(
                ResourceLocation.parse("minecraft:lava_bucket"));
        if (water.isEmpty() || lava.isEmpty()) {
            helper.fail("water/lava anchor compositions missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        CompositionData waterData = species(table, water);
        CompositionData lavaData = species(table, lava);
        ContentCell cell = ContentCell.of(waterData, 2.0, 0.4)
                .add(lavaData, 2.0, 0.4, 1.0).cell();
        ContentCell after = LiquidReaction.react(level, pos, cell, table);
        double waterAfter = after.moles().getOrDefault(waterData, 0.0);
        double lavaAfter = after.moles().getOrDefault(lavaData, 0.0);
        if (waterAfter >= 2.0 - 1.0e-9) {
            helper.fail("volatile side was not vaporised: water=" + waterAfter);
            return;
        }
        if (Math.abs(lavaAfter - 2.0) > 1.0e-9) {
            helper.fail("contact side was consumed: lava=" + lavaAfter);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bucketInteractionHandlesAnyFluidContainer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        List<ElementCount> lava = CompositionStore.get(
                ResourceLocation.parse("minecraft:lava_bucket"));
        if (lava.isEmpty()) {
            helper.fail("lava bucket anchor composition missing");
            return;
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
        LiquidBucketInteraction.use(level, pos, player, InteractionHand.MAIN_HAND);
        ContentCell filled = LiquidFieldManager.cell(level, pos);
        boolean poured = filled.moles().keySet().stream()
                .anyMatch(species -> species.counts().equals(lava));
        if (!poured || !player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BUCKET)) {
            helper.fail("lava bucket did not pour its own composition");
            return;
        }
        LiquidBucketInteraction.use(level, pos, player, InteractionHand.MAIN_HAND);
        if (!LiquidFieldManager.cell(level, pos).empty()
                || !player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.LAVA_BUCKET)) {
            helper.fail("empty bucket did not refill into the matching fluid bucket");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, required = false, batch = "serial_liquid_diagnosticCellInWaterloggedSpaceLifetime")
    public static void diagnosticCellInWaterloggedSpaceLifetime(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        ContentCell probe = new ContentCell(0.25, Map.of(
                species(table, new ElementCount(0, 2)), 2.0), 300.0);
        ContentField.get(level).put(pos, probe);
        double t0 = LiquidFieldManager.cell(level, pos).totalMoles();
        boolean free0 = ContentCapacity.free(level, pos);
        long time0 = level.getGameTime();
        int size0 = ContentField.get(level).size();
        helper.runAfterDelay(1, () -> {
            double t1 = LiquidFieldManager.cell(level, pos).totalMoles();
            double gas1 = gasMoles(level, pos);
            int size1 = ContentField.get(level).size();
            helper.runAfterDelay(2, () -> {
                double t3 = LiquidFieldManager.cell(level, pos).totalMoles();
                double gas3 = gasMoles(level, pos);
                Elesora.LOGGER.info(
                        "lifetime probe: t0={} t1={} t3={} gas1={} gas3={} cap={} free={} "
                                + "time0={} size0={} size1={} size3={} state={}",
                        t0, t1, t3, gas1, gas3, LiquidFieldManager.capacity(level, pos), free0,
                        time0, size0, size1, ContentField.get(level).size(),
                        level.getBlockState(pos));
                helper.succeed();
            });
        });
    }

    private static double localMoles(ServerLevel level, BlockPos center, int radius) {
        double total = 0.0;
        for (Map.Entry<BlockPos, ContentCell> entry : ContentField.get(level).snapshot()
                .entrySet()) {
            if (within(entry.getKey(), center, radius)) {
                total += entry.getValue().totalMoles();
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {
            if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                total += holder.cell().totalMoles();
            }
        }
        return total;
    }

    private static boolean within(BlockPos pos, BlockPos center, int radius) {
        return Math.abs(pos.getX() - center.getX()) <= radius
                && Math.abs(pos.getY() - center.getY()) <= radius
                && Math.abs(pos.getZ() - center.getZ()) <= radius;
    }

    private static double speciesMoles(ServerLevel level, CompositionData species) {
        double total = 0.0;
        for (ContentCell cell : ContentField.get(level).snapshot().values()) {
            total += cell.moles().getOrDefault(species, 0.0);
        }
        for (ContentCell cell : LiquidCellIndex.loadedCells(level)) {
            total += cell.moles().getOrDefault(species, 0.0);
        }
        return total;
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        double total = 0.0;
        for (double value : com.agsl.elesora.container.FieldManager
                .gasSpeciesAt(level, pos, 4.0).values()) {
            total += value;
        }
        return total;
    }

    private static CompositionData species(ElementTable table, ElementCount count) {
        return species(table, List.of(count));
    }

    private static CompositionData species(ElementTable table, List<ElementCount> counts) {
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static double density(ElementTable table, ElementCount count) {
        return LiquidProperties.of(table, List.of(count)).density();
    }
}

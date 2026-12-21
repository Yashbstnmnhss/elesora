package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidGameTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    private LiquidGameTests() {
    }

    @GameTest(template = "empty")
    public static void exactInsertionRejectsWithoutConsumingSource(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var field = ContentField.get(level);
        var original = ContentCell.of(new CompositionData("a", List.of(new ElementCount(0, 1))), 1, 0.75, 300);
        var offered = ContentCell.of(new CompositionData("b", List.of(new ElementCount(1, 1))), 1, 0.5, 300);
        var calls = new int[1];
        field.put(pos, original);
        if (LiquidFieldManager.insertExact(level, pos, offered, () -> { calls[0]++; return true; })
                || calls[0] != 0 || !field.cell(pos).equals(original)) {
            helper.fail("full target consumed source or changed inventory");
            return;
        }
        var accepted = ContentCell.of(offered.moles().keySet().iterator().next(), 0.25, 0.125, 300);
        if (LiquidFieldManager.insertExact(level, pos, accepted, () -> false)
                || !field.cell(pos).equals(original)) {
            helper.fail("rejected source changed target");
            return;
        }
        if (!LiquidFieldManager.insertExact(level, pos, accepted, () -> { calls[0]++; return true; })
                || calls[0] != 1 || Math.abs(field.cell(pos).totalMoles() - 1.25) > 1.0e-9) {
            helper.fail("accepted source did not arrive exactly once");
            return;
        }
        field.put(pos, ContentCell.EMPTY);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_placesCarrierWithComposition")
    public static void placesCarrierWithComposition(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        LiquidProperties properties = LiquidProperties.of(table, counts);
        ServerLevel level = helper.getLevel();
        place(level, helper.absolutePos(CENTER), counts, properties);
        helper.succeedWhen(() -> {
            if (!(level.getBlockEntity(helper.absolutePos(CENTER))
                    instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("missing block entity");
                return;
            }
            if (holder.composition().empty()) {
                helper.fail("empty composition");
                return;
            }
            if (holder.properties().tint() != properties.tint()) {
                helper.fail("tint not persisted");
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_liquid_sourceSpreadsToNeighbour")
    public static void sourceSpreadsToNeighbour(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(CENTER);
        level.setBlock(center.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(center.north().below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(center.south().below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(center.east().below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(center.west().below(), Blocks.STONE.defaultBlockState(), 3);
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        place(level, center, counts, LiquidProperties.of(table, counts));
        helper.succeedWhen(() -> {
            boolean spread = level.getBlockState(center.east())
                    .getBlock() instanceof SubstanceLiquidBlock
                    || level.getBlockState(center.west())
                    .getBlock() instanceof SubstanceLiquidBlock
                    || level.getBlockState(center.south())
                    .getBlock() instanceof SubstanceLiquidBlock
                    || level.getBlockState(center.north())
                    .getBlock() instanceof SubstanceLiquidBlock;
            if (!spread) {
                helper.fail("liquid did not spread");
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void phaseChangeRecomputesProperties(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        LiquidProperties before = LiquidProperties.of(table, counts);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        place(level, pos, counts, before);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        FieldManager.pushSystemHeat(level, pos, 5000.0, 300.0, 1.0);
        if (!holder.canEvaporate(level, table)) {
            helper.fail("hot liquid cannot evaporate");
            return;
        }
        double beforeMoles = holder.cell().totalMoles();
        if (!holder.evolve(level, table)) {
            helper.fail("phase change did nothing");
            return;
        }
        double afterMoles = holder.cell().totalMoles();
        if (afterMoles >= beforeMoles || !holder.composition().counts().equals(counts)) {
            helper.fail("evaporation must reduce moles without rewriting the molecule");
            return;
        }
        LiquidProperties recomputed = LiquidProperties.of(table,
                holder.composition().counts(),
                holder.cell().temperature());
        if (!recomputed.equals(holder.properties())) {
            helper.fail("properties were not recomputed");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void condensationAbsorbsGas(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts));
        String vapor = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                vapor, 3.0, 300.0);
        double gasBefore = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        double beforeMoles = holder.cell().totalMoles();
        boolean changed = holder.condense(level, table);
        double afterMoles = holder.cell().totalMoles();
        double gasAfter = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
        if (!changed || gasAfter >= gasBefore || afterMoles <= beforeMoles
                || Math.abs((afterMoles - beforeMoles) - (gasBefore - gasAfter)) > 1.0e-8) {
            helper.fail("condensation did not transfer mass");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void phaseChangeNeedsHeatAndLowPressure(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        BlockPos cold = helper.absolutePos(CENTER);
        place(level, cold, counts, LiquidProperties.of(table, counts));
        if (!(level.getBlockEntity(cold) instanceof SubstanceLiquidBlockEntity coldHolder)) {
            helper.fail("missing cold block entity");
            return;
        }
        if (coldHolder.canEvaporate(level, table)) {
            helper.fail("cold liquid evaporated");
            return;
        }
        FieldManager.pushSystemHeat(level, cold, 5000.0, 300.0, 1.0);
        if (!coldHolder.canEvaporate(level, table)) {
            helper.fail("hot liquid did not evaporate");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void condensationPrefersHigherPartialPressure(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        String rich = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        String lean = GasSubstance.of(table, List.of(new ElementCount(1, 1))).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                rich, 6.0, 300.0);
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                lean, 1.0, 300.0);
        Map<String, Double> before = FieldManager.gasSpeciesAt(level, pos, 2.0);
        boolean changed = holder.condense(level, table);
        Map<String, Double> after = FieldManager.gasSpeciesAt(level, pos, 2.0);
        if (!changed || after.getOrDefault(rich, 0.0) >= before.getOrDefault(rich, 0.0)
                || Math.abs(after.getOrDefault(lean, 0.0)
                - before.getOrDefault(lean, 0.0)) > 1.0e-6) {
            helper.fail("partial pressure competition failed");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void phaseCycleConservesAtomsAndMoles(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        place(level, pos, counts, LiquidProperties.of(table, counts));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        double beforeMoles = holder.cell().totalMoles();
        if (!holder.evaporateUnchecked(table)) {
            helper.fail("evaporation failed");
            return;
        }
        String formula = GasSubstance.of(table, counts).formula();
        double vapor = FieldManager.gasSpeciesAt(level, pos, 2.0).getOrDefault(formula, 0.0);
        if (vapor <= 0.0 || Math.abs(beforeMoles - holder.cell().totalMoles() - vapor) > 1.0e-8
                || !counts.equals(holder.composition().counts())) {
            helper.fail("evaporation changed formula or lost moles");
            return;
        }
        if (!holder.condense(level, table)) {
            helper.fail("condensation failed");
            return;
        }
        double gasAfter = FieldManager.gasSpeciesAt(level, pos, 2.0).getOrDefault(formula, 0.0);
        if (gasAfter >= vapor || Math.abs(beforeMoles - holder.cell().totalMoles() - gasAfter) > 1.0e-8
                || !counts.equals(holder.composition().counts()) || holder.cell().moles().size() != 1) {
            helper.fail("cycle did not conserve the original species");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void condensationConservesAcrossCalls(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        String vapor = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                vapor, 3.0, 300.0);
        double beforeMoles = holder.cell().totalMoles();
        double absorbedTotal = 0.0;
        for (int call = 0; call < 4; call++) {
            double gasBefore = FieldManager.state(level)
                    .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
            holder.condense(level, table);
            double gasAfter = FieldManager.state(level)
                    .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
            absorbedTotal += gasBefore - gasAfter;
        }
        double afterMoles = holder.cell().totalMoles();
        double condensed = holder.cell().moles().entrySet().stream()
                .filter(entry -> entry.getKey().formula().equals(vapor))
                .mapToDouble(Map.Entry::getValue).sum();
        if (absorbedTotal <= 0.0 || Math.abs(absorbedTotal - condensed) > 1.0e-8
                || Math.abs(afterMoles - beforeMoles - condensed) > 1.0e-8) {
            helper.fail("absorbed amount differs from liquid species gain");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void waterloggedCellHoldsLiquid(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 3);
        double cap = ContentCapacity.of(level, pos);
        if (cap <= 0.0 || cap >= 1.0) {
            helper.fail("waterlogged stairs must only hold the void fraction, got " + cap);
            return;
        }
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        LiquidFieldManager.add(level, pos, new CompositionData(formula,
                List.of(new ElementCount(0, 2))), 2.0, cap);
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        if (cell.empty() || Math.abs(cell.volume() - cap) > 1.0e-6
                || cell.moles().size() != 1) {
            helper.fail("ledger cell not filled");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void waterloggedStairsDoNotSpill(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos neighbor = pos.east();
        level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 3);
        level.setBlock(neighbor, Blocks.AIR.defaultBlockState(), 3);
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        double rejected = LiquidFieldManager.add(level, pos,
                new CompositionData(formula, List.of(new ElementCount(0, 2))), 8.0, 1.0);
        if (rejected <= 0.0) {
            helper.fail("stairs void cannot take a full block without rejecting");
            return;
        }
        if (!LiquidFieldManager.cell(level, neighbor).empty()) {
            helper.fail("contained waterlogged liquid leaked to a neighbor");
            return;
        }
        LiquidFieldManager.remove(level, pos, LiquidVolume.FULL);
        if (LiquidFieldManager.cell(level, pos).empty()
                && level.getBlockState(pos).getValue(BlockStateProperties.WATERLOGGED)) {
            helper.fail("emptied waterlogged block still claims to be waterlogged");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void liquidCellsMixInPlace(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos first = helper.absolutePos(CENTER);
        BlockPos second = first.east();
        String left = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        String right = GasSubstance.of(table, List.of(new ElementCount(1, 1))).formula();
        LiquidFieldManager.add(level, first, new CompositionData(left,
                List.of(new ElementCount(0, 2))), 2.0, 0.5);
        LiquidFieldManager.add(level, second, new CompositionData(right,
                List.of(new ElementCount(1, 1))), 1.0, 0.5);
        LiquidFieldManager.mix(level, first, second, 0.5);
        ContentCell a = LiquidFieldManager.cell(level, first);
        ContentCell b = LiquidFieldManager.cell(level, second);
        if (b.moles().size() < 2 || a.moles().isEmpty()
                || Math.abs(a.volume() + b.volume() - 1.0) > 1.0e-6) {
            helper.fail("mixing failed");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ledgerRemoveConserves(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        LiquidFieldManager.add(level, pos, new CompositionData(formula, counts), 2.0, 1.0);
        ContentCell removed = LiquidFieldManager.remove(level, pos, 0.5);
        ContentCell remaining = LiquidFieldManager.cell(level, pos);
        if (Math.abs(removed.volume() - 0.5) > 1.0e-6
                || Math.abs(remaining.volume() - 0.5) > 1.0e-6) {
            helper.fail("volume not split");
            return;
        }
        double total = 0.0;
        for (double moles : removed.moles().values()) {
            total += moles;
        }
        for (double moles : remaining.moles().values()) {
            total += moles;
        }
        if (Math.abs(total - 2.0) > 1.0e-6) {
            helper.fail("moles not conserved");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reactionAnchorTurnsWaterAndLavaIntoVapour(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> water = CompositionStore
                .get(ResourceLocation.parse("minecraft:water_bucket"));
        List<ElementCount> lava = CompositionStore
                .get(ResourceLocation.parse("minecraft:lava_bucket"));
        if (water.isEmpty() || lava.isEmpty()) {
            helper.fail("anchor compositions missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        CompositionData waterData = new CompositionData("water", water);
        CompositionData lavaData = new CompositionData("lava", lava);
        ContentCell cell = ContentCell.of(waterData, 2.0, 0.5)
                .add(lavaData, 2.0, 0.5, 1.0).cell();
        ContentField.get(level).put(pos, cell);
        double gasBefore = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2.0);
        ContentCell after = LiquidReaction.react(level, pos, cell, table);
        double gasAfter = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2.0);
        if (gasAfter <= gasBefore || after.totalMoles() >= cell.totalMoles()) {
            helper.fail("anchor did not react");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ledgerLiquidDrainsAir(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        LiquidFieldManager.add(level, pos, new CompositionData(formula, counts), 2.0, 1.0);
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(
                GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY() - 1.0, pos.getZ() + 0.5);
        player.setAirSupply(300);
        int before = player.getAirSupply();
        for (int step = 0; step < 5; step++) {
            player.baseTick();
        }
        if (player.getAirSupply() >= before) {
            helper.fail("air supply did not drop");
            return;
        }
        if (player.getEyeInFluidType() != ModFluids.SUBSTANCE_TYPE.get()) {
            helper.fail("eye did not detect the field liquid: "
                    + player.getEyeInFluidType());
            return;
        }
        player.setDeltaMovement(0.0, -0.5, 0.0);
        player.setSprinting(true);
        player.updateFluidHeightAndDoFluidPushing();
        player.updateSwimming();
        if (!player.isSwimming()) {
            helper.fail("field liquid did not start swimming: "
                    + player.isInFluidType(ModFluids.SUBSTANCE_TYPE.get()));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void addAboveAirBooksTheRemainder(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos above = pos.above();
        for (Direction direction : Direction.values()) {
            if (direction != Direction.UP) {
                level.setBlockAndUpdate(pos.relative(direction), Blocks.BARRIER.defaultBlockState());
            }
            if (direction != Direction.DOWN) {
                level.setBlockAndUpdate(above.relative(direction),
                        Blocks.BARRIER.defaultBlockState());
            }
        }
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        CompositionData species = new CompositionData(
                GasSubstance.of(table, counts).formula(), counts);
        LiquidFieldManager.add(level, pos, species, 2.0, 1.0);
        LiquidFieldManager.add(level, above, species, 2.0, 1.0);
        double beforeVolume = ContentLedger.environmentVolume(level);
        double beforeMoles = ContentLedger.environmentMoles(level);
        LiquidFieldManager.add(level, pos, species, 2.0, 0.5);
        double lostVolume = ContentLedger.environmentVolume(level) - beforeVolume;
        double lostMoles = ContentLedger.environmentMoles(level) - beforeMoles;
        if (lostVolume < 0.5 - 1.0e-6 || lostMoles < 2.0 - 1.0e-6) {
            helper.fail("remainder above air was dropped: volume=" + lostVolume
                    + " moles=" + lostMoles);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_liquid_openLiquidsReactAfterMixing")
    public static void openLiquidsReactAfterMixing(GameTestHelper helper) {
        openLiquidsReactAfterMixing(helper, 0);
    }

    private static void openLiquidsReactAfterMixing(GameTestHelper helper, int attempt) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        List<ElementCount> water = CompositionStore
                .get(ResourceLocation.parse("minecraft:water_bucket"));
        List<ElementCount> lava = CompositionStore
                .get(ResourceLocation.parse("minecraft:lava_bucket"));
        if (water.isEmpty() || lava.isEmpty()) {
            if (attempt < 80) {
                helper.runAfterDelay(1, () -> openLiquidsReactAfterMixing(helper, attempt + 1));
                return;
            }
            helper.fail("anchor compositions missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos first = helper.absolutePos(CENTER);
        BlockPos second = first.east();
        placePartial(level, first, water, LiquidProperties.of(table, water));
        placePartial(level, second, lava, LiquidProperties.of(table, lava));
        if (!(level.getBlockEntity(first) instanceof SubstanceLiquidBlockEntity a)
                || !(level.getBlockEntity(second) instanceof SubstanceLiquidBlockEntity b)) {
            helper.fail("missing liquid block entities");
            return;
        }
        double gasBefore = FieldManager.state(level)
                .gasAmountAt(first.getX() + 0.5, first.getY() + 1.0, first.getZ() + 0.5, 4.0);
        double molesBefore = a.cell().totalMoles() + b.cell().totalMoles();
        for (int step = 0; step < 80; step++) {
            a.diffuse(level);
            b.diffuse(level);
        }
        double gasAfter = FieldManager.state(level)
                .gasAmountAt(first.getX() + 0.5, first.getY() + 1.0, first.getZ() + 0.5, 4.0);
        double molesAfter = a.cell().totalMoles() + b.cell().totalMoles();
        if (gasAfter <= gasBefore) {
            helper.fail("mixing did not trigger the reaction anchor");
            return;
        }
        if (molesAfter >= molesBefore) {
            helper.fail("anchor did not consume liquid");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bucketInteractionFillsAndDrainsLedger(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState(), 3);
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        ContentCell filled = LiquidFieldManager.cell(level, pos);
        ContentCell left = player.getMainHandItem().get(ElesoraComponents.CONTENT_CELL.get());
        if (filled.empty() || left == null || Math.abs(left.volume() + filled.volume() - 1.0) > 1.0e-9
                || !player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)) {
            helper.fail("water bucket did not retain the part that did not fit");
            return;
        }
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BUCKET));
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        ContentCell drained = LiquidFieldManager.cell(level, pos);
        if (!drained.empty()
                || !player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND)
                .is(net.minecraft.world.item.Items.WATER_BUCKET)) {
            helper.fail("bucket did not drain the ledger");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bucketFillDebitsOnlyTheMatchingSpecies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        List<ElementCount> water = CompositionStore.get(
                ResourceLocation.parse("minecraft:water_bucket"));
        List<ElementCount> lava = CompositionStore.get(
                ResourceLocation.parse("minecraft:lava_bucket"));
        if (water.isEmpty() || lava.isEmpty()) {
            helper.fail("bucket anchor compositions missing");
            return;
        }
        CompositionData waterSpecies = new CompositionData("X", water);
        CompositionData lavaSpecies = new CompositionData("Y", lava);
        ContentCell before = new ContentCell(1.0,
                Map.of(waterSpecies, 0.5, lavaSpecies, 0.5), 300.0);
        ContentField.get(level).put(pos, before);

        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BUCKET));
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        net.minecraft.world.item.ItemStack held = player.getItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND);
        if (!held.is(net.minecraft.world.item.Items.WATER_BUCKET)) {
            helper.fail("fill did not produce the matching fluid bucket");
            return;
        }
        ContentCell after = LiquidFieldManager.cell(level, pos);
        if (after.moles().containsKey(waterSpecies)) {
            helper.fail("matching species was not fully debited");
            return;
        }
        if (!after.moles().containsKey(lavaSpecies)
                || Math.abs(after.moles().get(lavaSpecies) - 0.5) > 1.0e-9) {
            helper.fail("unrelated species was debited");
            return;
        }
        ContentCell recorded = held.get(ElesoraComponents.CONTENT_CELL.get());
        if (recorded == null || recorded.empty()
                || !recorded.moles().containsKey(waterSpecies)) {
            helper.fail("bucket did not record exactly the debited species");
            return;
        }
        if (Math.abs(before.totalMoles() - after.totalMoles() - recorded.totalMoles())
                > 1.0e-9) {
            helper.fail("fill did not conserve moles");
            return;
        }
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        ContentCell restored = LiquidFieldManager.cell(level, pos);
        if (!restored.moles().containsKey(waterSpecies)
                || !restored.moles().containsKey(lavaSpecies)
                || Math.abs(restored.totalMoles() - before.totalMoles()) > 1.0e-9) {
            helper.fail("pouring the recorded bucket did not close the ledger");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bucketFillFromPartialCellRecordsPartialVolume(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState(), 3);
        List<ElementCount> water = CompositionStore.get(
                ResourceLocation.parse("minecraft:water_bucket"));
        if (water.isEmpty()) {
            helper.fail("water bucket anchor composition missing");
            return;
        }
        CompositionData waterSpecies = new CompositionData("X", water);
        ContentCell before = new ContentCell(0.25, Map.of(waterSpecies, 0.25), 300.0);
        ContentField.get(level).put(pos, before);

        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BUCKET));
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        net.minecraft.world.item.ItemStack held = player.getItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND);
        if (!held.is(net.minecraft.world.item.Items.WATER_BUCKET)) {
            helper.fail("partial fill did not produce the fluid bucket");
            return;
        }
        ContentCell recorded = held.get(ElesoraComponents.CONTENT_CELL.get());
        if (recorded == null || recorded.empty()) {
            helper.fail("partial fill did not record its content");
            return;
        }
        if (Math.abs(recorded.volume() - 0.25) > 1.0e-9
                || Math.abs(recorded.totalMoles() - 0.25) > 1.0e-9) {
            helper.fail("partial fill conjured a full bucket");
            return;
        }
        if (!LiquidFieldManager.cell(level, pos).empty()) {
            helper.fail("partial fill left a residual cell");
            return;
        }
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        ContentCell restored = LiquidFieldManager.cell(level, pos);
        if (Math.abs(restored.volume() - before.volume()) > 1.0e-9
                || Math.abs(restored.totalMoles() - before.totalMoles()) > 1.0e-9) {
            helper.fail("partial fill did not close the ledger");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_ledgerSpreadsToNeighbour")
    public static void ledgerSpreadsToNeighbour(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ContentField.get(level).clear();
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        LiquidFieldManager.add(level, pos, new CompositionData(formula, counts), 2.0, 1.0);
        double before = LiquidFieldManager.cell(level, pos).volume();
        for (int step = 0; step < 4; step++) {
            LiquidFieldTicker.tick(level);
        }
        ContentCell source = LiquidFieldManager.cell(level, pos);
        if (source.volume() >= before) {
            helper.fail("source did not spread: " + before + " -> " + source.volume());
            return;
        }
        boolean flowed = false;
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            if (level.getBlockState(pos.relative(direction)).getBlock()
                    instanceof SubstanceLiquidBlock) {
                flowed = true;
                break;
            }
        }
        if (!flowed) {
            helper.fail("no fluid block appeared next to the ledger cell");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_immiscibleLiquidsFormLayers")
    public static void immiscibleLiquidsFormLayers(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        CompositionData firstSpecies = species(table, 0);
        CompositionData secondSpecies = mixed(table, 0, 1);
        double best = -1.0;
        double gapLimit = FluidRules.get().mixing().polarityGap();
        for (int left = 0; left < table.elements().size(); left++) {
            for (int right = left + 1; right < table.elements().size(); right++) {
                CompositionData pure = species(table, left);
                CompositionData mixed = mixed(table, left, right);
                double gap = Math.abs(Solubility.polarityOf(table, pure)
                        - Solubility.polarityOf(table, mixed));
                double densityGap = Math.abs(LiquidProperties.of(table, pure.counts())
                        .density() - LiquidProperties.of(table, mixed.counts()).density());
                if (gap <= gapLimit || densityGap < 1.0) {
                    continue;
                }
                double score = gap * 1000.0 + densityGap;
                if (score > best) {
                    best = score;
                    firstSpecies = pure;
                    secondSpecies = mixed;
                }
            }
        }
        if (best < 0.0) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(CENTER);
        BlockPos b = a.east();
        ContentField.get(level).clear();
        LiquidFieldManager.add(level, a, firstSpecies, 2.0, 0.5);
        LiquidFieldManager.add(level, b, secondSpecies, 2.0, 0.5);
        double before = LiquidFieldManager.cell(level, a).totalMoles()
                + LiquidFieldManager.cell(level, b).totalMoles();
        LiquidFieldManager.mix(level, a, b, 0.5);
        ContentCell target = LiquidFieldManager.cell(level, b);
        ContentCell source = LiquidFieldManager.cell(level, a);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, target);
        if (layers.size() != 2) {
            helper.fail("immiscible liquids did not form two layers: " + layers.size());
            return;
        }
        LiquidLayers.Layer heavy = layers.get(0);
        LiquidLayers.Layer light = layers.get(1);
        if (heavy.density() < light.density()) {
            helper.fail("layers are not ordered by density");
            return;
        }
        if (Math.abs(heavy.density() - light.density()) < 1.0e-6) {
            helper.fail("selected species have equal density");
            return;
        }
        double volume = heavy.volume() + light.volume();
        if (Math.abs(volume - target.volume()) > 1.0e-6) {
            helper.fail("layer volume does not sum to cell volume");
            return;
        }
        double moles = heavy.moles() + light.moles();
        if (Math.abs(moles - target.totalMoles()) > 1.0e-6) {
            helper.fail("layer moles do not sum to cell moles");
            return;
        }
        double after = target.totalMoles() + source.totalMoles();
        if (Math.abs(before - after) > 1.0e-6) {
            helper.fail("layering did not conserve moles: " + before + " -> " + after);
            return;
        }
        helper.succeed();
    }

    private static CompositionData species(ElementTable table, int element) {
        List<ElementCount> counts = List.of(new ElementCount(element, 2));
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    @GameTest(template = "empty")
    public static void resumeRepairsStaleViewsWithoutReplayingFlow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        var table = ElementTableHolder.get();
        var counts = List.of(new ElementCount(0, 2));
        place(level, pos, counts, LiquidProperties.of(table, counts));
        var holder = (SubstanceLiquidBlockEntity) level.getBlockEntity(pos);
        var inventory = ContentCell.of(holder.composition(), 0.5, 0.25, 310);
        holder.setCell(inventory);
        level.setBlock(pos, level.getBlockState(pos).setValue(LiquidBlock.LEVEL, 0), 2);
        LiquidCellArchive.update(level, pos, Double.NaN);
        for (int attempt = 0; attempt < 2; attempt++) {
            LiquidCellIndex.loaded(level, pos);
            LiquidCellIndex.resume(level);
            double expected = HeatCapacity.of(table, inventory) * inventory.temperature();
            if (level.getBlockState(pos).getValue(LiquidBlock.LEVEL) != LiquidVolume.toLevel(0.25)
                    || !inventory.equals(holder.cell()) || LiquidCellArchive.heatAt(level, pos) != expected) {
                helper.fail("Resume failed to reconcile liquid state");
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void reservoirGravityConservesHeatAndMoles(GameTestHelper helper) {
        var table = ElementTableHolder.get();
        var level = helper.getLevel();
        var pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        var rule = Reservoir.entryAt(level, pos);
        var species = ReservoirHeat.compositionOf(rule);
        var field = ContentField.get(level);
        var saved = ReservoirHeat.state(level, rule, pos);
        var initial = new ReservoirHeat.State(300000, 100, 100, 300, 1000, 0, Map.of(species, 1.0));
        var top = ContentCell.fromVolume(table, species, 0.25, 300);
        var bottom = ContentCell.fromVolume(table, species, 0.125, 300);
        try {
            ReservoirHeat.set(level, rule, pos, initial);
            field.put(pos.above(), top);
            field.put(pos.below(), bottom);
            if (!Reservoir.gravity(level, field, pos.above(), top, true)
                    || !field.cell(pos.above()).empty()
                    || !Reservoir.gravity(level, field, pos.below(), bottom, false)) {
                helper.fail("Gravity exchange failed top=" + field.cell(pos.above()) + " bottom="
                        + field.cell(pos.below()) + " reservoir=" + ReservoirHeat.state(level, rule, pos));
                return;
            }
            var after = ReservoirHeat.state(level, rule, pos);
            var delivered = field.cell(pos.below());
            double initialHeat = initial.heat() + (HeatCapacity.of(table, top) + HeatCapacity.of(table, bottom)) * 300;
            double finalHeat = after.heat() + HeatCapacity.of(table, delivered) * delivered.temperature();
            if (after.volume() != initial.volume()
                    || Math.abs(initialHeat - finalHeat) > 1.0e-6
                    || Math.abs(delivered.totalMoles() - top.totalMoles() - bottom.totalMoles()) > 1.0e-9
                    || Reservoir.gravity(level, field, pos.below(), delivered, false)) {
                helper.fail("Reservoir boundary created or lost material or heat");
                return;
            }
            helper.succeed();
        } finally {
            field.put(pos.above(), ContentCell.EMPTY);
            field.put(pos.below(), ContentCell.EMPTY);
            ReservoirHeat.set(level, rule, pos, saved);
        }
    }

    @GameTest(template = "empty")
    public static void jointReservoirSettlement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(CENTER);
        var counts = List.of(new ElementCount(0, 2));
        var material = LiquidProperties.of(ElementTableHolder.get(), counts);
        var holders = new ArrayList<SubstanceLiquidBlockEntity>();
        for (var pos : List.of(center.west(), center, center.east())) {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
            place(level, pos, counts, material);
            var holder = (SubstanceLiquidBlockEntity) level.getBlockEntity(pos);
            double volume = pos.equals(center) ? 0.25 : 1.0;
            holder.setCell(new ContentCell(volume, Map.of(holder.composition(), volume), 300));
            holders.add(holder);
        }
        if (!holders.get(1).levelNetwork(level) || holders.getFirst().levelNetwork(level)) {
            helper.fail("Expected one settlement, including both donors");
            return;
        }
        for (var holder : holders) {
            if (Math.abs(holder.cell().volume() - 0.75) > 1.0e-9
                    || Math.abs(holder.cell().moles().values().stream().mapToDouble(Double::doubleValue).sum()
                    - 0.75) > 1.0e-9) {
                helper.fail("Unbalanced joint settlement");
                return;
            }
        }
        helper.succeed();
    }

    private static double density(ElementTable table, int element) {
        return LiquidProperties.of(table, List.of(new ElementCount(element, 2))).density();
    }

    private static CompositionData mixed(ElementTable table, int first, int second) {
        List<ElementCount> counts = List.of(new ElementCount(first, 1), new ElementCount(second, 1));
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static void placePartial(ServerLevel level, BlockPos pos, List<ElementCount> counts,
                                     LiquidProperties properties) {
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                .setValue(LiquidBlock.LEVEL, 4), 11);
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            holder.setContent(new CompositionData("test", counts), properties);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void compoundSampleFillsAndPoursBack(GameTestHelper helper) {
        carrierFillsAndPoursBack(helper,
                com.agsl.elesora.content.ModItems.COMPOUND_SAMPLE.get(),
                "compound_sample");
    }

    private static void carrierFillsAndPoursBack(GameTestHelper helper,
                                                 net.minecraft.world.item.Item item,
                                                 String name) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 3);
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, new CompositionData(formula, counts), 2.0, cap);
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        net.minecraft.world.item.ItemStack stack =
                new net.minecraft.world.item.ItemStack(item);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        net.minecraft.world.item.context.UseOnContext fillContext =
                new net.minecraft.world.item.context.UseOnContext(player,
                        net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        stack.getItem().useOn(fillContext);
        stack = player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (stack.get(com.agsl.elesora.content.ElesoraComponents.COMPOSITION.get()) == null) {
            helper.fail(name + " did not fill");
            return;
        }
        ContentCell afterFill = LiquidFieldManager.cell(level, pos);
        if (afterFill.volume() > 1.0e-6) {
            helper.fail("ledger not drained: " + afterFill.volume());
            return;
        }
        net.minecraft.world.item.context.UseOnContext pourContext =
                new net.minecraft.world.item.context.UseOnContext(player,
                        net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        stack.getItem().useOn(pourContext);
        ContentCell afterPour = LiquidFieldManager.cell(level, pos);
        if (Math.abs(afterPour.volume() - cap) > 1.0e-6
                || stack.get(com.agsl.elesora.content.ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail(name + " did not pour back");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reservoirSamplesNaturalWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3);
        Reservoir.Sample sample = Reservoir.at(level, pos);
        if (sample == null) {
            helper.fail("natural water did not resolve to a reservoir sample");
            return;
        }
        List<ElementCount> water = CompositionStore
                .get(ResourceLocation.parse("minecraft:water_bucket"));
        if (water.isEmpty() || !sample.composition().counts().equals(water)) {
            helper.fail("reservoir composition does not match the water anchor");
            return;
        }
        if (sample.temperature() <= 0.0) {
            helper.fail("reservoir temperature missing");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void spongeAbsorbsAndSqueezesContent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        AbsorbentSpec spec = AbsorbentSpec.Holder.match(Blocks.SPONGE);
        if (spec == null) {
            helper.fail("sponge absorbent rule missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos water = sponge.east();
        level.setBlock(sponge, Blocks.SPONGE.defaultBlockState(), 3);
        LiquidFieldManager.add(level, water, species(table, 0), 2.0, 1.0);
        SpongeContent.absorb(level, sponge, spec);
        ContentCell absorbed = LiquidFieldManager.cell(level, sponge);
        if (absorbed.empty()) {
            helper.fail("sponge did not absorb adjacent content");
            return;
        }
        double total = absorbed.totalMoles()
                + LiquidFieldManager.cell(level, water).totalMoles();
        if (Math.abs(total - 2.0) > 1.0e-6) {
            helper.fail("sponge absorption did not conserve moles: " + total);
            return;
        }
        net.minecraft.world.entity.player.Player player =
                helper.makeMockPlayer(GameType.SURVIVAL);
        net.minecraft.world.item.ItemStack stack =
                new net.minecraft.world.item.ItemStack(
                        com.agsl.elesora.content.ModItems.COMPOUND_SAMPLE.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        net.minecraft.world.InteractionResult result = SpongeContent.squeeze(level, sponge,
                player, net.minecraft.world.InteractionHand.MAIN_HAND, spec);
        if (!result.consumesAction() || !LiquidFieldManager.cell(level, sponge).empty()
                || stack.get(com.agsl.elesora.content.ElesoraComponents.COMPOSITION.get()) == null) {
            helper.fail("sponge did not squeeze content into the compound sample");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_layerTakeUsesClickedHeight")
    public static void layerTakeUsesClickedHeight(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        CompositionData firstSpecies = species(table, 0);
        CompositionData secondSpecies = mixed(table, 0, 1);
        double best = -1.0;
        double gapLimit = FluidRules.get().mixing().polarityGap();
        for (int left = 0; left < table.elements().size(); left++) {
            for (int right = left + 1; right < table.elements().size(); right++) {
                CompositionData pure = species(table, left);
                CompositionData mixed = mixed(table, left, right);
                double gap = Math.abs(Solubility.polarityOf(table, pure)
                        - Solubility.polarityOf(table, mixed));
                if (gap <= gapLimit) {
                    continue;
                }
                double densityGap = Math.abs(LiquidProperties.of(table, pure.counts())
                        .density() - LiquidProperties.of(table, mixed.counts()).density());
                double score = gap * 1000.0 + densityGap;
                if (score > best) {
                    best = score;
                    firstSpecies = pure;
                    secondSpecies = mixed;
                }
            }
        }
        if (best < 0.0) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ContentField.get(level).clear();
        LiquidFieldManager.add(level, pos, firstSpecies, 2.0, 0.5);
        LiquidFieldManager.add(level, pos, secondSpecies, 2.0, 0.5);
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        if (layers.size() != 2) {
            helper.fail("expected two derived layers, got " + layers.size());
            return;
        }
        boolean bottomHeavy = LiquidProperties.of(table, firstSpecies.counts()).density()
                >= LiquidProperties.of(table, secondSpecies.counts()).density();
        ContentCell taken = LiquidFieldManager.takeLayer(level, pos, 0.1, 0.1);
        if (taken.empty()) {
            helper.fail("layer take returned nothing");
            return;
        }
        CompositionData surface = bottomHeavy ? secondSpecies : firstSpecies;
        if (!taken.moles().containsKey(surface)) {
            helper.fail("layer take did not take the reachable surface layer");
            return;
        }
        if (Math.abs(taken.volume() - 0.1) > 1.0e-6) {
            helper.fail("layer take volume mismatch: " + taken.volume());
            return;
        }
        ContentField.get(level).put(pos, cell);
        ContentCell sample = LiquidFieldManager.takeLayer(level, pos, 0.0, LiquidVolume.FULL);
        if (!sample.moles().equals(layers.getLast().amounts())
                || !ContentField.get(level).cell(pos).moles().equals(layers.getFirst().amounts())) {
            helper.fail("full-size sample crossed the reachable-layer boundary");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void evaporationConservesEnthalpyLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts, 5000.0));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing liquid block entity");
            return;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        if (!holder.evolve(level, table)) {
            helper.fail("hot liquid did not evaporate");
            return;
        }
        HeatLedger.Report after = HeatLedger.report(level);
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("evaporation broke enthalpy ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void condensationConservesEnthalpyLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts));
        String vapor = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                vapor, 3.0, 300.0);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing liquid block entity");
            return;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        if (!holder.condense(level, table)) {
            helper.fail("vapor did not condense");
            return;
        }
        HeatLedger.Report after = HeatLedger.report(level);
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("condensation broke enthalpy ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_reservoirSelectionFollowsSolubility")
    public static void reservoirSelectionFollowsSolubility(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 3) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        CompositionData solvent = new CompositionData("S", List.of(
                new ElementCount(1, 1), new ElementCount(2, 1)));
        CompositionData first = new CompositionData("X", List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        CompositionData second = new CompositionData("Y", List.of(
                new ElementCount(0, 1), new ElementCount(2, 1)));
        double temperature = 320.0;
        ReservoirRules.Solubility rules = ReservoirRules.Holder.get().solubility();
        double[] targets = {rules.polarMedium(), rules.nonpolarMedium()};
        ReservoirHeat.Selector[] selectors = {
                ReservoirHeat.Selector.POLAR, ReservoirHeat.Selector.NONPOLAR};
        for (int index = 0; index < targets.length; index++) {
            ReservoirHeat.State state = new ReservoirHeat.State(
                    temperature * 1000.0, 1000.0, 1000.0, 300.0, 1000.0, 0.0,
                    Map.of(solvent, 0.6, first, 0.2, second, 0.2));
            ReservoirHeat.set(level, entry, pos, state);
            Reservoir.Extraction extraction = Reservoir.extract(level, pos, 10.0,
                    selectors[index]);
            if (extraction == null) {
                helper.fail("selection " + selectors[index] + " extracted nothing");
                return;
            }
            CompositionData selected = extraction.sample().composition();
            if (selected.equals(solvent)) {
                helper.fail("selection " + selectors[index] + " extracted the solvent");
                return;
            }
            CompositionData other = selected.equals(first) ? second : first;
            double medium = Solubility.mediumPolarity(table, state.species(), targets[index]);
            double selectedScore = Solubility.score(table, state.species(), selected,
                    temperature, medium);
            double otherScore = Solubility.score(table, state.species(), other, temperature,
                    medium);
            if (selectedScore + 1.0e-12 < otherScore) {
                helper.fail("selection " + selectors[index]
                        + " ignored solubility: selected=" + selectedScore
                        + " other=" + otherScore + " medium=" + medium);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = "serial_liquid_bodyIndexIsReusedWithinStaleTicks")
    public static void bodyIndexIsReusedWithinStaleTicks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(CENTER).offset(0, 220, 0);
        BlockPos base = new BlockPos(anchor.getX() & ~15, anchor.getY() & ~15,
                anchor.getZ() & ~15).offset(2, 2, 2);
        for (int x = 0; x <= 16; x++) {
            for (int z = 0; z <= 16; z++) {
                for (int y = 0; y <= 7; y++) {
                    level.setBlock(base.offset(x, y, z),
                            Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, base);
        if (entry == null) {
            helper.fail("water body did not resolve");
            return;
        }
        ReservoirBody.resetFloodCount();
        ReservoirBody.Body first = ReservoirBody.body(level, base, entry);
        int afterFirst = ReservoirBody.floodCount();
        if (afterFirst <= 0) {
            helper.fail("first lookup did not flood");
            return;
        }
        ReservoirBody.Body second = ReservoirBody.body(level, base.east(8).offset(0, 4, 8),
                entry);
        if (ReservoirBody.floodCount() != afterFirst) {
            helper.fail("second lookup re-flooded: " + afterFirst + " -> "
                    + ReservoirBody.floodCount());
            return;
        }
        if (!first.key().equals(second.key())) {
            helper.fail("cached lookups disagree on the body key");
            return;
        }
        ReservoirBody.clear();
        ReservoirBody.body(level, base, entry);
        if (ReservoirBody.floodCount() <= afterFirst) {
            helper.fail("clear() did not force a re-flood");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_reservoirMediumFollowsDominantSolvent")
    public static void reservoirMediumFollowsDominantSolvent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 4) {
            helper.fail("element table too small");
            return;
        }
        CompositionData firstSolvent = new CompositionData("S1", List.of(
                new ElementCount(0, 1)));
        CompositionData secondSolvent = new CompositionData("S2", List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        if (Solubility.polarityOf(table, firstSolvent)
                + 1.0e-6 >= Solubility.polarityOf(table, secondSolvent)) {
            helper.fail("solvent pair does not bracket polarity");
            return;
        }
        double temperature = 320.0;
        ReservoirRules.Solubility rules = ReservoirRules.Holder.get().solubility();
        double target = rules.polarMedium();
        CompositionData firstSolute = new CompositionData("X", List.of(
                new ElementCount(1, 1), new ElementCount(2, 1)));
        CompositionData secondSolute = new CompositionData("Y", List.of(
                new ElementCount(2, 1), new ElementCount(3, 1)));
        Map<CompositionData, Double> firstBody = Map.of(firstSolvent, 0.6,
                firstSolute, 0.2, secondSolute, 0.2);
        Map<CompositionData, Double> secondBody = Map.of(secondSolvent, 0.6,
                firstSolute, 0.2, secondSolute, 0.2);
        double firstMedium = Solubility.mediumPolarity(table, firstBody, target);
        double secondMedium = Solubility.mediumPolarity(table, secondBody, target);
        if (Math.abs(firstMedium - secondMedium) <= 1.0e-6) {
            helper.fail("weighted medium ignored the dominant solvent: "
                    + firstMedium + " / " + secondMedium);
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        CompositionData[] solvents = {firstSolvent, secondSolvent};
        double[] media = {firstMedium, secondMedium};
        for (int index = 0; index < solvents.length; index++) {
            ReservoirHeat.State state = new ReservoirHeat.State(
                    temperature * 1000.0, 1000.0, 1000.0, 300.0, 1000.0, 0.0,
                    Map.of(solvents[index], 0.6, firstSolute, 0.2, secondSolute, 0.2));
            ReservoirHeat.set(level, entry, pos, state);
            Reservoir.Extraction extraction = Reservoir.extract(level, pos, 10.0,
                    ReservoirHeat.Selector.POLAR);
            if (extraction == null) {
                helper.fail("body " + index + " extracted nothing");
                return;
            }
            CompositionData selected = extraction.sample().composition();
            if (!selected.equals(firstSolute) && !selected.equals(secondSolute)) {
                helper.fail("body " + index + " extracted the solvent " + selected);
                return;
            }
            CompositionData other = selected.equals(firstSolute) ? secondSolute
                    : firstSolute;
            double selectedScore = Solubility.score(table, state.species(), selected,
                    temperature, media[index]);
            double otherScore = Solubility.score(table, state.species(), other, temperature,
                    media[index]);
            if (selectedScore + 1.0e-12 < otherScore) {
                helper.fail("body " + index + " medium " + media[index]
                        + " selected " + selectedScore + " but " + otherScore
                        + " scored higher");
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_spreadHandoffConservesLedger")
    public static void spreadHandoffConservesLedger(GameTestHelper helper) {
        if (helper.getLevel().getGameTime() % 20L == 0L) {
            helper.runAfterDelay(1, () -> spreadHandoffConservesLedger(helper));
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER).offset(0, 40, 0);
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField field = ContentField.get(level);
        field.clear();
        LiquidCellIndex.clear();
        field.put(pos, ContentCell.of(species(table, 0), 4.0, 0.5, 620.0));
        double molesBefore = field.cell(pos).totalMoles();
        HeatLedger.Report before = HeatLedger.report(level);
        LiquidFieldTicker.tick(level);
        HeatLedger.Report after = HeatLedger.report(level);
        double molesAfter = 0.0;
        for (ContentCell cell : field.snapshot().values()) {
            molesAfter += cell.totalMoles();
        }
        boolean transferred = false;
        for (ContentCell cell : LiquidCellIndex.loadedCells(level)) {
            molesAfter += cell.totalMoles();
            transferred = true;
        }
        if (!transferred) {
            helper.fail("spread did not create a liquid block entity");
            return;
        }
        if (Math.abs(molesBefore - molesAfter) > 1.0e-6) {
            StringBuilder detail = new StringBuilder();
            for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
                detail.append(" field@").append(entry.getKey().toShortString())
                        .append('[').append(entry.getValue().totalMoles())
                        .append("v").append(entry.getValue().volume()).append(']');
            }
            for (ContentCell cell : LiquidCellIndex.loadedCells(level)) {
                detail.append(" be[").append(cell.totalMoles())
                        .append("v").append(cell.volume()).append(']');
            }
            helper.fail("spread lost moles: " + molesBefore + " -> " + molesAfter + detail);
            return;
        }
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("spread broke ledger: " + before + " -> " + after);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 900, batch = "serial_liquid_bodyIndexHasNoPartitionCap")
    public static void bodyIndexHasNoPartitionCap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(CENTER).offset(0, 140, 0);
        int sections = 260;
        for (int x = 0; x < sections * 16; x++) {
            level.setBlock(base.offset(x, 0, 0), Blocks.WATER.defaultBlockState(), 2);
        }
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, base);
        if (entry == null) {
            helper.fail("long water bar did not resolve to a reservoir");
            return;
        }
        ReservoirBody.Body near = ReservoirBody.body(level, base, entry);
        BlockPos far = base.offset(sections * 16 - 1, 0, 0);
        ReservoirBody.Body farBody = ReservoirBody.body(level, far, entry);
        if (!near.large() || !near.key().equals(farBody.key())) {
            helper.fail("body over " + sections + " sections split: " + near.key()
                    + " / " + farBody.key());
            return;
        }
        double before = ReservoirHeat.state(level, entry, far).volume();
        if (Reservoir.extract(level, base, 1.0) == null) {
            helper.fail("extraction from the near end failed");
            return;
        }
        double after = ReservoirHeat.state(level, entry, far).volume();
        if (after >= before) {
            helper.fail("far section state did not follow the body: " + before + " -> "
                    + after);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "serial_liquid_oversizedBodySpansManyPartitions")
    public static void oversizedBodySpansManyPartitions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(CENTER).offset(0, 120, 0);
        int partitions = 80;
        for (int x = 0; x < partitions * 16; x++) {
            for (int y = 0; y < 2; y++) {
                for (int z = 0; z < 2; z++) {
                    level.setBlock(base.offset(x, y, z),
                            Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, base);
        if (entry == null) {
            helper.fail("long water bar did not resolve to a reservoir");
            return;
        }
        ReservoirBody.Body near = ReservoirBody.body(level, base, entry);
        BlockPos far = base.offset(partitions * 16 - 2, 0, 1);
        ReservoirBody.Body farBody = ReservoirBody.body(level, far, entry);
        if (!near.large() || !near.key().equals(farBody.key())) {
            helper.fail("body over " + partitions + " partitions split: " + near.key()
                    + " / " + farBody.key() + " large=" + near.large());
            return;
        }
        double before = ReservoirHeat.state(level, entry, far).volume();
        if (Reservoir.extract(level, base, 1.0) == null) {
            helper.fail("extraction from the near end failed");
            return;
        }
        double after = ReservoirHeat.state(level, entry, far).volume();
        if (after >= before) {
            helper.fail("far partition state did not follow the body: " + before + " -> "
                    + after);
            return;
        }
        helper.succeed();
    }

    private static boolean ledgerConserved(double before, double after) {
        double scale = Math.max(1.0, Math.max(Math.abs(before), Math.abs(after)));
        return Math.abs(before - after) <= scale * 1.0e-9;
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_staleArchiveEntryIsReconciled")
    public static void staleArchiveEntryIsReconciled(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER).offset(0, 60, 0);
        BlockPos phantom = pos.east();
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        level.setBlock(phantom, Blocks.AIR.defaultBlockState(), 3);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts, 900.0));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing liquid block entity");
            return;
        }
        double expected = HeatCapacity.of(table, holder.cell()) * holder.cell().temperature();
        LiquidCellArchive.update(level, pos, expected * 2.0);
        LiquidCellArchive.update(level, phantom, 1234.0);
        HeatLedger.Report before = HeatLedger.report(level);
        int repaired = LiquidCellArchive.reconcile(level);
        double after = LiquidCellArchive.heatAt(level, pos);
        if (Math.abs(after - expected) > 1.0e-6) {
            helper.fail("stale entry was not rewritten: " + after + " != " + expected);
            return;
        }
        if (LiquidCellArchive.heatAt(level, phantom) != 0.0) {
            helper.fail("phantom entry survived reconciliation");
            return;
        }
        if (repaired < 2) {
            helper.fail("reconciliation did not report both repairs: " + repaired);
            return;
        }
        HeatLedger.Report afterReport = HeatLedger.report(level);
        if (!ledgerConserved(afterReport.total(), before.total())) {
            helper.fail("reconciliation changed the ledger total");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_unloadedChunkSummaryKeepsLedger")
    public static void unloadedChunkSummaryKeepsLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts, 900.0));
        double archived = LiquidCellArchive.heatAt(level, pos);
        if (archived <= 0.0) {
            helper.fail("liquid cell was not archived");
            return;
        }
        double before = HeatLedger.report(level).cells();
        if (Math.abs(HeatLedger.report(level).cells() - before) > 1.0e-9) {
            helper.fail("loaded chunk was counted twice");
            return;
        }
        BlockPos remote = pos.offset(2000000, 0, 2000000);
        LiquidCellArchive.update(level, remote, 4242.0);
        double withRemote = HeatLedger.report(level).cells();
        double tolerance = Math.max(1.0e-3, Math.abs(before) * 1.0e-9);
        if (Math.abs(withRemote - before - 4242.0) > tolerance) {
            helper.fail("unloaded archive entry was not counted: " + before + " -> "
                    + withRemote);
            return;
        }
        LiquidCellArchive.remove(level, remote);
        if (Math.abs(HeatLedger.report(level).cells() - before) > tolerance) {
            helper.fail("archive removal did not restore the ledger");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_legacySaveIsPrunedWithoutAccess")
    public static void legacySaveIsPrunedWithoutAccess(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.state(level, entry, pos);
        CompoundTag saved = ReservoirHeat.get(level)
                .save(new CompoundTag(), level.registryAccess());
        ListTag states = saved.getList("states", Tag.TAG_COMPOUND);
        for (int index = 0; index < states.size(); index++) {
            states.getCompound(index).remove("representative");
        }
        ReservoirHeat legacy = ReservoirHeat.load(saved, level.registryAccess());
        if (legacy.representativeCount() != 1 || legacy.stateCount() != 1) {
            helper.fail("legacy save was not backfilled: reps="
                    + legacy.representativeCount() + " states=" + legacy.stateCount());
            return;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        ReservoirBody.clear();
        int pruned = legacy.pruneOn(level);
        if (pruned != 1 || legacy.stateCount() != 0) {
            helper.fail("legacy state was not pruned: pruned=" + pruned
                    + " left=" + legacy.stateCount());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_representativesSurviveReload")
    public static void representativesSurviveReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.state(level, entry, pos);
        CompoundTag saved = ReservoirHeat.get(level)
                .save(new CompoundTag(), level.registryAccess());
        ReservoirHeat reloaded = ReservoirHeat.load(saved, level.registryAccess());
        if (reloaded.representativeCount() != 1 || reloaded.stateCount() != 1) {
            helper.fail("representative did not persist: reps="
                    + reloaded.representativeCount() + " states=" + reloaded.stateCount());
            return;
        }
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        ReservoirBody.clear();
        int pruned = reloaded.pruneOn(level);
        if (pruned != 1 || reloaded.stateCount() != 0) {
            helper.fail("reloaded state was not pruned: pruned=" + pruned
                    + " left=" + reloaded.stateCount());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_vanishedReservoirStateIsReclaimed")
    public static void vanishedReservoirStateIsReclaimed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null || ReservoirHeat.snapshot(level).isEmpty()) {
            helper.fail("reservoir state was not created");
            return;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        if (before.reservoirs() <= 0.0) {
            helper.fail("reservoir heat missing from ledger");
            return;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        ReservoirBody.clear();
        int pruned = ReservoirHeat.prune(level);
        HeatLedger.Report after = HeatLedger.report(level);
        if (pruned <= 0 || !ReservoirHeat.snapshot(level).isEmpty()) {
            helper.fail("vanished reservoir state was not reclaimed: pruned=" + pruned
                    + " left=" + ReservoirHeat.snapshot(level).size());
            return;
        }
        if (after.reservoirs() != 0.0) {
            helper.fail("reservoir heat still in ledger: " + after.reservoirs());
            return;
        }
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("reclamation broke ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_blockEntityRelaxConservesLedger")
    public static void blockEntityRelaxConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts, 4800.0));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing liquid block entity");
            return;
        }
        HeatLedger.Report before = HeatLedger.report(level);
        if (before.cells() <= 0.0) {
            helper.fail("block entity cell missing from ledger");
            return;
        }
        double beforeTemperature = holder.cell().temperature();
        holder.diffuse(level);
        HeatLedger.Report after = HeatLedger.report(level);
        if (holder.cell().temperature() >= beforeTemperature) {
            helper.fail("block entity cell did not relax");
            return;
        }
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("block entity relax broke ledger: " + before + " -> " + after
                    + " cell " + beforeTemperature + " -> " + holder.cell().temperature());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_ambientRelaxConservesLedger")
    public static void ambientRelaxConservesLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        for (Direction direction : Direction.values()) {
            level.setBlock(pos.relative(direction), Blocks.STONE.defaultBlockState(), 3);
        }
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField field = ContentField.get(level);
        field.clear();
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        field.put(pos, ContentCell.of(species(table, 0), 2.0, LiquidVolume.FULL, 1200.0));
        HeatLedger.clear(level);
        HeatLedger.Report before = HeatLedger.report(level);
        LiquidFieldTicker.tick(level);
        HeatLedger.Report after = HeatLedger.report(level);
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("ambient relax broke ledger: " + before.total() + " -> "
                    + after.total());
            return;
        }
        if (after.cells() >= before.cells()) {
            helper.fail("hot cell did not cool: " + before.cells() + " -> " + after.cells());
            return;
        }
        if (Math.abs(after.environment() - before.environment()) < 1.0e-9) {
            helper.fail("environment did not take the exchanged heat: " + before.environment()
                    + " -> " + after.environment() + " cells " + before.cells() + " -> "
                    + after.cells() + " latent " + before.latent() + " -> " + after.latent());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_heatLedgerConservesCellAndReservoir")
    public static void heatLedgerConservesCellAndReservoir(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos lava = pos.east();
        level.setBlock(lava, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        ContentField field = ContentField.get(level);
        field.clear();
        ReservoirRules.Entry lavaEntry = Reservoir.entryAt(level, lava);
        if (lavaEntry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.set(level, lavaEntry, lava, new ReservoirHeat.State(
                1300.0 * 1000.0, 1000.0, 1000.0, 300.0, 1000.0, 0.0,
                Map.of(species(table, 0), 1.0)));
        field.put(pos, ContentCell.of(species(table, 0), 2.0, 0.5, 300.0));
        HeatLedger.Report before = HeatLedger.report(level);
        LiquidFieldTicker.conduct(level);
        HeatLedger.Report after = HeatLedger.report(level);
        double beforeSensible = before.cells() + before.reservoirs();
        double afterSensible = after.cells() + after.reservoirs();
        if (!ledgerConserved(before.total(), after.total())) {
            helper.fail("enthalpy ledger not conserved: " + beforeSensible + " -> "
                    + afterSensible);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void heatLedgerTracksLatentHeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        double before = HeatLedger.report(level).latent();
        HeatLedger.addLatent(level, 123.0);
        double after = HeatLedger.report(level).latent();
        HeatLedger.addLatent(level, -123.0);
        if (Math.abs(after - before - 123.0) > 1.0e-6) {
            helper.fail("latent ledger did not record heat");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = "serial_liquid_oversizedBodyUsesStablePartitionKey")
    public static void oversizedBodyUsesStablePartitionKey(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(CENTER).offset(0, 200, 0);
        for (int x = 0; x <= 16; x++) {
            for (int z = 0; z <= 16; z++) {
                for (int y = 0; y <= 7; y++) {
                    level.setBlock(base.offset(x, y, z),
                            net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
                }
            }
        }
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        BlockPos first = base;
        BlockPos second = base.east();
        BlockPos far = base.east(16);
        ReservoirRules.Entry entry = Reservoir.entryAt(level, first);
        if (entry == null || Reservoir.entryAt(level, far) == null) {
            helper.fail("oversized water body did not resolve");
            return;
        }
        ReservoirBody.Body firstBody = ReservoirBody.body(level, first, entry);
        ReservoirBody.Body secondBody = ReservoirBody.body(level, second, entry);
        ReservoirBody.Body farBody = ReservoirBody.body(level, far, entry);
        if (!firstBody.large() || !firstBody.key().equals(secondBody.key())
                || !firstBody.key().equals(farBody.key())) {
            helper.fail("partition body keys not merged: " + firstBody.key() + " / "
                    + secondBody.key() + " / " + farBody.key());
            return;
        }
        ReservoirHeat.State farBefore = ReservoirHeat.state(level, entry, far);
        double farVolume = farBefore.volume();
        ReservoirHeat.State firstBefore = ReservoirHeat.state(level, entry, first);
        double firstVolume = firstBefore.volume();
        if (Reservoir.extract(level, first, 1.0) == null) {
            helper.fail("partition extraction failed");
            return;
        }
        double firstAfter = ReservoirHeat.state(level, entry, first).volume();
        double secondAfter = ReservoirHeat.state(level, entry, second).volume();
        double farAfter = ReservoirHeat.state(level, entry, far).volume();
        if (firstAfter >= firstVolume || Math.abs(secondAfter - firstAfter) > 1.0e-9
                || Math.abs(farAfter - firstAfter) > 1.0e-9) {
            helper.fail("merged body extraction did not share state");
            return;
        }
        double beforeHeat = ReservoirHeat.state(level, entry, far).heat();
        ContentField field = ContentField.get(level);
        field.clear();
        field.put(base.offset(0, 8, 0), ContentCell.of(species(table, 0), 2.0, 0.5,
                1000.0));
        LiquidFieldTicker.conduct(level);
        double firstHeat = ReservoirHeat.state(level, entry, first).heat();
        double afterHeat = ReservoirHeat.state(level, entry, far).heat();
        if (firstHeat <= beforeHeat || Math.abs(afterHeat - firstHeat) > 1.0e-6) {
            helper.fail("merged body conduction split: first=" + beforeHeat + "->"
                    + firstHeat + " far=" + beforeHeat + "->" + afterHeat);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_sameBodyUsesAveragePressure")
    public static void sameBodyUsesAveragePressure(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos first = helper.absolutePos(CENTER);
        BlockPos second = first.east();
        level.setBlock(first, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(second, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(),
                3);
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, first);
        if (entry == null || Reservoir.entryAt(level, second) == null) {
            helper.fail("water body did not resolve");
            return;
        }
        ReservoirBody.Body firstBody = ReservoirBody.body(level, first, entry);
        ReservoirBody.Body secondBody = ReservoirBody.body(level, second, entry);
        if (!firstBody.key().equals(secondBody.key())
                || Math.abs(ReservoirBody.averagePressure(level, entry, firstBody)
                - ReservoirBody.averagePressure(level, entry, secondBody)) > 1.0e-9) {
            helper.fail("same body did not share average pressure");
            return;
        }
        double pressure = ReservoirBody.averagePressure(level, entry, firstBody);
        CompositionData species = species(table, 0);
        double temperature = 600.0;
        String phase = ReservoirHeat.phaseOf(table, species, temperature, pressure);
        if (!comparablePhase(phase)) {
            helper.fail("no filterable phase at body pressure");
            return;
        }
        ReservoirHeat.State state = new ReservoirHeat.State(
                temperature * 1000.0, 1000.0, 1000.0, 300.0, 1000.0, 0.0,
                Map.of(species, 1.0));
        ReservoirHeat.set(level, entry, first, state);
        boolean atFirst = extractForPhase(level, first, phase) != null;
        ReservoirHeat.set(level, entry, first, state);
        boolean atSecond = extractForPhase(level, second, phase) != null;
        if (atFirst != atSecond) {
            helper.fail("same body phase filter differed by point");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_localPressureChangesPhaseFilter")
    public static void localPressureChangesPhaseFilter(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData selected = null;
        double selectedTemperature = 0.0;
        String lowPhase = "";
        String highPhase = "";
        for (double temperature : new double[]{300.0, 600.0, 1200.0, 2400.0, 4800.0}) {
            for (int element = 0; element < table.elements().size(); element++) {
                CompositionData species = species(table, element);
                String low = ReservoirHeat.phaseOf(table, species, temperature, 0.0);
                String high = ReservoirHeat.phaseOf(table, species, temperature, 10000.0);
                if (comparablePhase(low) && comparablePhase(high) && !low.equals(high)) {
                    selected = species;
                    selectedTemperature = temperature;
                    lowPhase = low;
                    highPhase = high;
                    break;
                }
            }
            if (selected != null) {
                break;
            }
        }
        if (selected == null) {
            helper.fail("no pressure-sensitive phase species");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.State state = new ReservoirHeat.State(
                selectedTemperature * 1000.0, 1000.0, 1000.0, 300.0, 1000.0, 0.0,
                Map.of(selected, 1.0));
        ReservoirHeat.set(level, entry, pos, state);
        FieldManager.clearGas(level);
        if (extractForPhase(level, pos, lowPhase) == null
                || extractForPhase(level, pos, highPhase) != null) {
            helper.fail("low pressure phase filter failed: low=" + lowPhase
                    + " high=" + highPhase);
            return;
        }
        ReservoirHeat.set(level, entry, pos, state);
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, GasSubstance.of(table, List.of(new ElementCount(0, 2)))
                        .formula(), 10000.0, 300.0);
        double pressure = FieldManager.state(level).gasPressureAt(pos.getX() + 0.5,
                pos.getY() + 0.5, pos.getZ() + 0.5);
        String actualHigh = ReservoirHeat.phaseOf(table, selected, selectedTemperature,
                pressure);
        if (actualHigh.equals(lowPhase) || extractForPhase(level, pos, actualHigh) == null) {
            helper.fail("local pressure did not change phase filter: P=" + pressure
                    + " low=" + lowPhase + " high=" + actualHigh);
            return;
        }
        helper.succeed();
    }

    private static Reservoir.Extraction extractForPhase(ServerLevel level, BlockPos pos,
                                                        String phase) {
        return switch (phase) {
            case "LIQUID" -> Reservoir.extractLiquid(level, pos, 10.0);
            case "GAS" -> Reservoir.extractGas(level, pos, 10.0);
            case "SOLID" -> Reservoir.extractSolid(level, pos, 10.0);
            default -> null;
        };
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_phaseFilteredExtractionOnlyTouchesPhase")
    public static void phaseFilteredExtractionOnlyTouchesPhase(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        double[] temperatures = {300.0, 600.0, 1200.0, 2400.0};
        int first = -1;
        int second = -1;
        double chosenTemperature = 0.0;
        String firstPhase = "";
        String secondPhase = "";
        for (double temperature : temperatures) {
            for (int left = 0; left < table.elements().size() && first < 0; left++) {
                String leftPhase = phaseOf(table, left, temperature);
                if (!comparablePhase(leftPhase)) {
                    continue;
                }
                for (int right = left + 1; right < table.elements().size(); right++) {
                    String rightPhase = phaseOf(table, right, temperature);
                    if (!comparablePhase(rightPhase) || leftPhase.equals(rightPhase)) {
                        continue;
                    }
                    first = left;
                    second = right;
                    chosenTemperature = temperature;
                    firstPhase = leftPhase;
                    secondPhase = rightPhase;
                    break;
                }
            }
            if (first >= 0) {
                break;
            }
        }
        if (first < 0) {
            helper.fail("no phase-different species pair");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirBody.clear();
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        CompositionData firstSpecies = species(table, first);
        CompositionData secondSpecies = species(table, second);
        ReservoirHeat.State initial = new ReservoirHeat.State(
                chosenTemperature * 1000.0, 1000.0, 1000.0, 300.0, 1000.0, 0.0,
                Map.of(firstSpecies, 0.5, secondSpecies, 0.5));
        ReservoirHeat.set(level, entry, pos, initial);
        double firstBefore = initial.species().getOrDefault(firstSpecies, 0.0)
                * initial.volume();
        double secondBefore = initial.species().getOrDefault(secondSpecies, 0.0)
                * initial.volume();
        ReservoirHeat.PhaseFilter filter = ReservoirHeat.PhaseFilter.valueOf(firstPhase);
        Reservoir.Extraction extraction = Reservoir.extract(level, pos, 400.0,
                ReservoirHeat.Selector.DOMINANT, filter);
        ReservoirHeat.State after = ReservoirHeat.state(level, entry, pos);
        double firstAfter = after.species().getOrDefault(firstSpecies, 0.0) * after.volume();
        double secondAfter = after.species().getOrDefault(secondSpecies, 0.0) * after.volume();
        if (extraction == null || firstAfter >= firstBefore
                || Math.abs(secondAfter - secondBefore) > 1.0e-6) {
            helper.fail("phase extraction touched wrong species: phase=" + firstPhase
                    + " first=" + firstBefore + "->" + firstAfter
                    + " second=" + secondBefore + "->" + secondAfter);
            return;
        }
        helper.succeed();
    }

    private static boolean comparablePhase(String phase) {
        return "SOLID".equals(phase) || "LIQUID".equals(phase) || "GAS".equals(phase);
    }

    private static String phaseOf(ElementTable table, int element, double temperature) {
        List<ElementCount> counts = List.of(new ElementCount(element, 2));
        com.agsl.elesora.substance.compound.Compound compound =
                com.agsl.elesora.substance.compound.CompoundGenerator.create(table, counts);
        if (compound == null) {
            return "";
        }
        return com.agsl.elesora.thermo.PhaseResolver.resolve(compound, temperature,
                com.agsl.elesora.thermo.ThermoHolder.get().standardPressure(),
                com.agsl.elesora.thermo.ThermoHolder.get()).name();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_reservoirCompositionIsBodyLocal")
    public static void reservoirCompositionIsBodyLocal(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos first = helper.absolutePos(CENTER);
        BlockPos second = first.east(8);
        level.setBlock(first, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(second, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(),
                3);
        ReservoirBody.clear();
        ReservoirRules.Entry firstEntry = Reservoir.entryAt(level, first);
        ReservoirRules.Entry secondEntry = Reservoir.entryAt(level, second);
        if (firstEntry == null || secondEntry == null) {
            helper.fail("water bodies did not resolve");
            return;
        }
        Map<CompositionData, Double> secondBefore = ReservoirHeat
                .state(level, secondEntry, second).species();
        CompositionData injected = new CompositionData("X",
                List.of(new ElementCount(0, 2)));
        Reservoir.inject(level, first, injected, 500000.0, 500.0);
        Map<CompositionData, Double> firstMixed = ReservoirHeat
                .state(level, firstEntry, first).species();
        Reservoir.Extraction extraction = Reservoir.extract(level, first, 900000.0,
                ReservoirHeat.Selector.POLAR);
        Map<CompositionData, Double> firstExtracted = ReservoirHeat
                .state(level, firstEntry, first).species();
        Map<CompositionData, Double> secondAfter = ReservoirHeat
                .state(level, secondEntry, second).species();
        if (extraction == null || firstExtracted.equals(firstMixed)
                || !secondAfter.equals(secondBefore)) {
            helper.fail("selective extraction did not change composition locally");
            return;
        }
        Reservoir.inject(level, first, injected, 900000.0, 500.0);
        Map<CompositionData, Double> firstInjected = ReservoirHeat
                .state(level, firstEntry, first).species();
        Map<CompositionData, Double> secondFinal = ReservoirHeat
                .state(level, secondEntry, second).species();
        if (firstInjected.equals(firstExtracted) || !secondFinal.equals(secondBefore)) {
            helper.fail("injection did not change composition locally");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_reservoirBodiesAreIsolated")
    public static void reservoirBodiesAreIsolated(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos first = helper.absolutePos(CENTER);
        BlockPos second = first.east(8);
        level.setBlock(first, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(second, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(),
                3);
        ReservoirBody.clear();
        ReservoirRules.Entry firstEntry = Reservoir.entryAt(level, first);
        ReservoirRules.Entry secondEntry = Reservoir.entryAt(level, second);
        if (firstEntry == null || secondEntry == null) {
            helper.fail("water bodies did not resolve");
            return;
        }
        ReservoirHeat.State firstBefore = ReservoirHeat.state(level, firstEntry, first);
        ReservoirHeat.State secondBefore = ReservoirHeat.state(level, secondEntry, second);
        Reservoir.Extraction extraction = Reservoir.extract(level, first, 1.0);
        ReservoirHeat.State firstAfter = ReservoirHeat.state(level, firstEntry, first);
        ReservoirHeat.State secondAfter = ReservoirHeat.state(level, secondEntry, second);
        if (extraction == null || firstAfter.volume() >= firstBefore.volume()) {
            helper.fail("first reservoir was not debited");
            return;
        }
        if (Math.abs(secondAfter.volume() - secondBefore.volume()) > 1.0e-9
                || Math.abs(secondAfter.heat() - secondBefore.heat()) > 1.0e-9) {
            helper.fail("second reservoir was affected");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reservoirExtractionDebitsHeatBudget(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("water did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.State before = ReservoirHeat.state(level, entry, pos);
        double beforeVolume = before.volume();
        double beforeHeat = before.heat();
        Reservoir.Extraction extraction = Reservoir.extract(level, pos, 1.0);
        if (extraction == null || extraction.volume() <= 0.0) {
            helper.fail("reservoir extraction failed");
            return;
        }
        ReservoirHeat.State after = ReservoirHeat.state(level, entry, pos);
        if (after.volume() >= beforeVolume || after.heat() >= beforeHeat) {
            helper.fail("reservoir extraction did not debit budget");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_liquidReservoirConductionMovesHeat")
    public static void liquidReservoirConductionMovesHeat(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos lava = pos.east();
        level.setBlock(lava, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 3);
        ReservoirRules.Entry entry = Reservoir.entryAt(level, lava);
        if (entry == null) {
            helper.fail("lava did not resolve to a reservoir");
            return;
        }
        ReservoirHeat.State before = ReservoirHeat.state(level, entry, lava);
        ContentField field = ContentField.get(level);
        field.clear();
        field.put(pos, ContentCell.of(species(table, 0), 2.0, 0.5, 300.0));
        LiquidFieldTicker.conduct(level);
        ContentCell cell = field.cell(pos);
        ReservoirHeat.State after = ReservoirHeat.state(level, entry, lava);
        if (cell.temperature() <= 300.0 || after.temperature() >= before.temperature()) {
            helper.fail("reservoir did not exchange heat with cell");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_liquidConductionConservesHeat")
    public static void liquidConductionConservesHeat(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos firstPos = helper.absolutePos(CENTER);
        BlockPos secondPos = firstPos.east();
        ContentField field = ContentField.get(level);
        field.clear();
        field.put(firstPos, ContentCell.of(species(table, 0), 1.0, 0.5, 300.0));
        field.put(secondPos, ContentCell.of(species(table, 1), 2.0, 0.5, 500.0));
        double before = heat(table, field.cell(firstPos)) + heat(table, field.cell(secondPos));
        LiquidFieldTicker.conduct(level);
        ContentCell first = field.cell(firstPos);
        ContentCell second = field.cell(secondPos);
        double after = heat(table, first) + heat(table, second);
        if (Math.abs(before - after) > 1.0e-6) {
            helper.fail("conduction changed total heat: " + before + " -> " + after);
            return;
        }
        if (first.temperature() <= 300.0 || second.temperature() >= 500.0) {
            helper.fail("conduction did not move toward equilibrium");
            return;
        }
        helper.succeed();
    }

    private static double heat(ElementTable table, ContentCell cell) {
        return HeatCapacity.of(table, cell) * cell.temperature();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void evaporationDeductsLatentHeat(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        placePartial(level, pos, counts, LiquidProperties.of(table, counts, 5000.0));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing liquid block entity");
            return;
        }
        double before = holder.cell().temperature();
        if (!holder.canEvaporate(level, table) || !holder.evolve(level, table)) {
            helper.fail("hot liquid did not evaporate");
            return;
        }
        if (holder.cell().temperature() >= before) {
            helper.fail("evaporation did not deduct latent heat: " + before + " -> "
                    + holder.cell().temperature());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_liquid_mixtureTemperatureUsesHeatCapacity")
    public static void mixtureTemperatureUsesHeatCapacity(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        ContentField.get(level).clear();
        LiquidFieldManager.add(level, pos, species(table, 0), 2.0, 0.5, 300.0);
        LiquidFieldManager.add(level, pos, species(table, 1), 2.0, 0.5, 500.0);
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        if (cell.temperature() <= 300.0 || cell.temperature() >= 500.0) {
            helper.fail("mixture temperature not between inputs: " + cell.temperature());
            return;
        }
        if (Math.abs(cell.volume() - 1.0) > 1.0e-6) {
            helper.fail("mixture volume mismatch: " + cell.volume());
            return;
        }
        helper.succeed();
    }

    private static void place(ServerLevel level, BlockPos pos, List<ElementCount> counts,
                              LiquidProperties properties) {
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock(), 11);
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            holder.setContent(new CompositionData("test", counts), properties);
        }
    }
}

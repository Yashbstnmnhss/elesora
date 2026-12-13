package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.registration.ModFluids;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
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

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidGameTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    private LiquidGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120)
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

    @GameTest(template = "empty", timeoutTicks = 200)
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
        int atomsBefore = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        if (!holder.evolve(level, table)) {
            helper.fail("phase change did nothing");
            return;
        }
        int atomsAfter = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        if (atomsAfter >= atomsBefore) {
            helper.fail("phase change kept every atom");
            return;
        }
        LiquidProperties recomputed = LiquidProperties.of(table, holder.composition().counts());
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
        place(level, pos, counts, LiquidProperties.of(table, counts));
        String vapor = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                vapor, 3.0, 300.0);
        double gasBefore = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        int atomsBefore = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        boolean changed = holder.condense(level, table);
        int atomsAfter = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        double gasAfter = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
        if (!changed || gasAfter >= gasBefore || atomsAfter <= atomsBefore) {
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
        place(level, pos, counts, LiquidProperties.of(table, counts));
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
        java.util.Map<String, Double> before = FieldManager.gasSpeciesAt(level, pos, 2.0);
        boolean changed = holder.condense(level, table);
        java.util.Map<String, Double> after = FieldManager.gasSpeciesAt(level, pos, 2.0);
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
        int atomsBefore = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        if (!holder.evaporateUnchecked(table)) {
            helper.fail("evaporation failed");
            return;
        }
        int atomsAfterEvaporation = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        double evaporated = atomsBefore - atomsAfterEvaporation;
        int perMolecule = LiquidPhaseChange.atoms(
                LiquidPhaseChange.difference(counts, holder.composition().counts()));
        double gasMoles = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2.0);
        if (Math.abs(evaporated - gasMoles * Math.max(1, perMolecule)) > 1.0e-6) {
            helper.fail("evaporated atoms != gas moles");
            return;
        }
        if (!holder.condense(level, table)) {
            helper.fail("condensation failed");
            return;
        }
        int atomsAfterCondensation = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        double gasAfter = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2.0);
        if (atomsAfterCondensation != atomsBefore || gasAfter > 1.0e-6) {
            helper.fail("cycle not conserved");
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
        place(level, pos, counts, LiquidProperties.of(table, counts));
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            helper.fail("missing block entity");
            return;
        }
        String vapor = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        int perMolecule = 2;
        FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                vapor, 3.0, 300.0);
        int atomsBefore = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        double absorbedTotal = 0.0;
        for (int call = 0; call < 4; call++) {
            double gasBefore = FieldManager.state(level)
                    .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
            holder.condense(level, table);
            double gasAfter = FieldManager.state(level)
                    .gasAmountAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0);
            absorbedTotal += gasBefore - gasAfter;
        }
        int atomsAfter = holder.composition().counts().stream()
                .mapToInt(ElementCount::count).sum();
        double pending = holder.pendingMoles(vapor);
        double accounted = (atomsAfter - atomsBefore) + pending * perMolecule;
        if (Math.abs(absorbedTotal * perMolecule - accounted) > 1.0e-6) {
            helper.fail("absorbed moles != atoms + pending");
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
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 2))).formula();
        LiquidFieldManager.add(level, pos, new CompositionData(formula,
                List.of(new ElementCount(0, 2))), 2.0, 1.0);
        LiquidCell cell = LiquidFieldManager.cell(level, pos);
        if (cell.empty() || Math.abs(cell.volume() - 1.0) > 1.0e-6
                || cell.moles().size() != 1) {
            helper.fail("ledger cell not filled");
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
        LiquidCell a = LiquidFieldManager.cell(level, first);
        LiquidCell b = LiquidFieldManager.cell(level, second);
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
        LiquidCell removed = LiquidFieldManager.remove(level, pos, 0.5);
        LiquidCell remaining = LiquidFieldManager.cell(level, pos);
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
        LiquidCell cell = LiquidCell.of(waterData, 2.0, 0.5)
                .add(lavaData, 2.0, 0.5, 1.0).cell();
        LiquidField.get(level).put(pos, cell);
        double gasBefore = FieldManager.state(level)
                .gasAmountAt(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2.0);
        LiquidCell after = LiquidReaction.react(level, pos, cell, table);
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
            LiquidImmersion.tick(player);
        }
        if (player.getAirSupply() >= before) {
            helper.fail("air supply did not drop");
            return;
        }
        player.setDeltaMovement(0.0, -0.5, 0.0);
        player.setSwimming(true);
        LiquidImmersion.tick(player);
        if (player.getDeltaMovement().y <= 0.0) {
            helper.fail("buoyancy did not lift the swimmer");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void openLiquidsReactAfterMixing(GameTestHelper helper) {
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
        LiquidCell filled = LiquidFieldManager.cell(level, pos);
        if (filled.empty()
                || !player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND)
                .is(net.minecraft.world.item.Items.BUCKET)) {
            helper.fail("water bucket did not fill the ledger");
            return;
        }
        LiquidBucketInteraction.use(level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND);
        LiquidCell drained = LiquidFieldManager.cell(level, pos);
        if (!drained.empty()
                || !player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND)
                .is(net.minecraft.world.item.Items.WATER_BUCKET)) {
            helper.fail("bucket did not drain the ledger");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ledgerSpreadsToNeighbour(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        LiquidField.get(level).clear();
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        String formula = GasSubstance.of(table, counts).formula();
        LiquidFieldManager.add(level, pos, new CompositionData(formula, counts), 2.0, 1.0);
        double before = LiquidFieldManager.cell(level, pos).volume();
        for (int step = 0; step < 4; step++) {
            LiquidFieldTicker.tick(level);
        }
        LiquidCell source = LiquidFieldManager.cell(level, pos);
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

    private static void placePartial(ServerLevel level, BlockPos pos, List<ElementCount> counts,
                                     LiquidProperties properties) {
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                .setValue(LiquidBlock.LEVEL, 4), 11);
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            holder.setContent(new CompositionData("test", counts), properties);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void vialFillsAndPoursBack(GameTestHelper helper) {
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
        LiquidFieldManager.add(level, pos, new CompositionData(formula, counts), 2.0, 1.0);
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        net.minecraft.world.item.ItemStack stack =
                new net.minecraft.world.item.ItemStack(
                        com.agsl.elesora.registration.ModItems.VIAL.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        net.minecraft.world.item.context.UseOnContext fillContext =
                new net.minecraft.world.item.context.UseOnContext(player,
                        net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        stack.getItem().useOn(fillContext);
        stack = player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (stack.get(com.agsl.elesora.ElesoraComponents.COMPOSITION.get()) == null) {
            helper.fail("vial did not fill");
            return;
        }
        LiquidCell afterFill = LiquidFieldManager.cell(level, pos);
        if (afterFill.volume() > 1.0e-6) {
            helper.fail("ledger not drained: " + afterFill.volume());
            return;
        }
        net.minecraft.world.item.context.UseOnContext pourContext =
                new net.minecraft.world.item.context.UseOnContext(player,
                        net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        stack.getItem().useOn(pourContext);
        LiquidCell afterPour = LiquidFieldManager.cell(level, pos);
        if (Math.abs(afterPour.volume() - 1.0) > 1.0e-6
                || stack.get(com.agsl.elesora.ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("vial did not pour back");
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

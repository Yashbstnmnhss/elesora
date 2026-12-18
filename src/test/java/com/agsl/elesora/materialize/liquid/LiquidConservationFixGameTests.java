package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidConservationFixGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 2, 3);
    private static final ResourceLocation WET = ResourceLocation.parse("minecraft:wet_sponge");
    private static final ResourceLocation DRY = ResourceLocation.parse("minecraft:sponge");

    private LiquidConservationFixGameTests() {
    }

    private static void reset(ServerLevel level) {
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField.get(level).clear();
    }

    private static void seal(ServerLevel level, BlockPos pos, Direction except) {
        for (Direction direction : Direction.values()) {
            if (direction != except) {
                level.setBlockAndUpdate(pos.relative(direction),
                        Blocks.BARRIER.defaultBlockState());
            }
        }
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("S" + element, List.of(new ElementCount(element, count)));
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void repeatedPourIntoFullContainerKeepsOneRemainder(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        reset(level);
        BlockPos target = helper.absolutePos(CENTER);
        seal(level, target, null);
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 2);
        ContentField.get(level).put(target, new ContentCell(1.0, Map.of(first, 2.0), 350.0));

        ContentCell carried = new ContentCell(0.5, Map.of(first, 1.0, second, 1.0), 400.0);
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(carried));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), carried);

        ContentLedger.Audit before = ContentLedger.audit(level);
        for (int attempt = 0; attempt < 3; attempt++) {
            LiquidCarrier.pour(level, target, stack);
            ContentCell left = stack.get(ElesoraComponents.CONTENT_CELL.get());
            if (left == null || Math.abs(left.volume() - 0.5) > 1.0e-9
                    || Math.abs(left.totalMoles() - 2.0) > 1.0e-9
                    || left.moles().size() != 2) {
                helper.fail("pour " + attempt + " lost or duplicated the remainder: " + left);
                return;
            }
            ContentLedger.Audit after = ContentLedger.audit(level);
            if (!after.balanced(before.totalMoles(), 1.0e-6)
                    || Math.abs(after.environmentMoles() - before.environmentMoles()) > 1.0e-9
                    || Math.abs(after.environmentVolume() - before.environmentVolume()) > 1.0e-9) {
                helper.fail("repeated pour broke the ledger: before=" + before + " after=" + after);
                return;
            }
        }
        ContentCell targetCell = ContentField.get(level).cell(target);
        if (Math.abs(targetCell.volume() - 1.0) > 1.0e-9
                || Math.abs(targetCell.totalMoles() - 2.0) > 1.0e-9) {
            helper.fail("pour changed a full target: " + targetCell);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void pourResidualAboveAirReturnsToBottle(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        reset(level);
        BlockPos target = helper.absolutePos(CENTER);
        seal(level, target, Direction.UP);
        BlockPos above = target.above();
        level.setBlockAndUpdate(above, Blocks.AIR.defaultBlockState());
        CompositionData species = species(0, 2);
        ContentField.get(level).put(target, new ContentCell(1.0, Map.of(species, 2.0), 350.0));
        ContentField.get(level).put(above, new ContentCell(1.0, Map.of(species, 2.0), 350.0));

        ContentCell carried = new ContentCell(0.5, Map.of(species, 2.0), 400.0);
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(carried));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), carried);

        ContentLedger.Audit before = ContentLedger.audit(level);
        LiquidCarrier.pour(level, target, stack);
        ContentCell left = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (left == null || Math.abs(left.volume() - 0.5) > 1.0e-9
                || Math.abs(left.totalMoles() - 2.0) > 1.0e-9) {
            helper.fail("remainder above air was dropped: " + left);
            return;
        }
        ContentLedger.Audit after = ContentLedger.audit(level);
        if (!after.balanced(before.totalMoles(), 1.0e-6)
                || Math.abs(after.environmentMoles() - before.environmentMoles()) > 1.0e-9) {
            helper.fail("above-air residual broke the ledger: before=" + before + " after=" + after);
            return;
        }
        if (Math.abs(ContentField.get(level).cell(above).volume() - 1.0) > 1.0e-9) {
            helper.fail("pour changed a full air cell");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mixIntoFullTargetRefundsOnceWithoutBookingEnvironment(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        reset(level);
        BlockPos from = helper.absolutePos(CENTER);
        BlockPos to = from.east();
        seal(level, to, null);
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 2);
        ContentField.get(level).put(from, new ContentCell(1.0,
                Map.of(first, 2.0, second, 2.0), 350.0));
        ContentField.get(level).put(to, new ContentCell(1.0, Map.of(first, 2.0), 350.0));

        ContentLedger.Audit before = ContentLedger.audit(level);
        LiquidFieldManager.mix(level, from, to, 0.5);
        ContentLedger.Audit after = ContentLedger.audit(level);
        if (!after.balanced(before.totalMoles(), 1.0e-6)) {
            helper.fail("mix changed the total mole ledger: before=" + before + " after=" + after);
            return;
        }
        if (Math.abs(after.environmentMoles() - before.environmentMoles()) > 1.0e-9
                || Math.abs(after.environmentVolume() - before.environmentVolume()) > 1.0e-9) {
            helper.fail("mix booked the refunded portion to the environment as well");
            return;
        }
        ContentCell source = ContentField.get(level).cell(from);
        ContentCell target = ContentField.get(level).cell(to);
        if (Math.abs(source.volume() - 1.0) > 1.0e-9
                || Math.abs(source.totalMoles() - 4.0) > 1.0e-9
                || source.moles().size() != 2) {
            helper.fail("mix did not return the rejected portion to the source: " + source);
            return;
        }
        if (Math.abs(target.volume() - 1.0) > 1.0e-9
                || Math.abs(target.totalMoles() - 2.0) > 1.0e-9) {
            helper.fail("mix changed a full target: " + target);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void spongeAbsorptionFollowsTheMassShareOwner(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        reset(level);
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east();
        level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
        level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
        int light = 0;
        int heavy = 0;
        for (int index = 1; index < table.elements().size(); index++) {
            if (table.at(index).cohesion() < table.at(light).cohesion()) {
                light = index;
            }
            if (table.at(index).cohesion() > table.at(heavy).cohesion()) {
                heavy = index;
            }
        }
        CompositionData first = species(light, 2);
        CompositionData second = species(heavy, 2);
        ContentCell before = new ContentCell(1.0, Map.of(first, 4.0, second, 6.0), 320.0);
        double firstMassShare = LiquidLayers.volumeShare(table, before, first);
        double firstMoleShare = before.moles().get(first) / before.totalMoles();
        if (Math.abs(firstMassShare - firstMoleShare) < 1.0e-6) {
            helper.fail("fixture does not distinguish mass and mole share");
            return;
        }
        ContentField.get(level).put(source, before);
        ContentField.get(level).put(sponge, ContentCell.EMPTY);

        ContentLedger.Audit auditBefore = ContentLedger.audit(level);
        SpongeContent.absorb(level, sponge, new AbsorbentSpec(
                ResourceLocation.parse("elesora:test"),
                List.of(ResourceLocation.parse("minecraft:sponge")), 0.5, 2, WET, DRY));
        ContentLedger.Audit auditAfter = ContentLedger.audit(level);
        if (!auditAfter.balanced(auditBefore.totalMoles(), 1.0e-6)) {
            helper.fail("absorption broke the ledger: before=" + auditBefore
                    + " after=" + auditAfter);
            return;
        }
        ContentCell held = ContentField.get(level).cell(sponge);
        if (Math.abs(held.volume() - 0.5) > 1.0e-9 || held.moles().size() != 2) {
            helper.fail("sponge did not take capacity within one owner: " + held);
            return;
        }
        if (Math.abs(LiquidLayers.volumeShare(table, held, first) - firstMassShare) > 1.0e-6) {
            helper.fail("sponge split did not follow the mass-share owner: "
                    + LiquidLayers.volumeShare(table, held, first) + " vs " + firstMassShare);
            return;
        }
        helper.succeed();
    }

    private static final CompositionData MAIN = new CompositionData("A2",
            List.of(new ElementCount(0, 0, 2)));
    private static final CompositionData VARIANT = new CompositionData("B2",
            List.of(new ElementCount(1, 7, 2)));
    private static final List<ElementCount> ISOMER_COUNTS = List.of(
            new ElementCount(0, 0, 1), new ElementCount(1, 0, 2));
    private static final CompositionData ISOMER_A = new CompositionData("XY2",
            new SpeciesIdentity(ISOMER_COUNTS, Optional.of(101L)));
    private static final CompositionData ISOMER_B = new CompositionData("XY2",
            new SpeciesIdentity(ISOMER_COUNTS, Optional.of(202L)));
    private static final CompositionData TARGET_SPECIES = new CompositionData("B1",
            List.of(new ElementCount(1, 1)));
    private static final CompositionData THIRD_SPECIES = new CompositionData("T1",
            List.of(new ElementCount(0, 1, 1)));

    private enum Route {
        FIELD_FIELD,
        FIELD_BLOCK,
        BLOCK_BLOCK
    }

    private record PosState(ContentCell field, ContentCell block, boolean blockEntity,
                            boolean air, double archiveHeat) {
    }

    private record Snapshot(Map<BlockPos, PosState> states, ContentLedger.Audit content,
                            HeatLedger.Report heat) {
    }

    private static ContentCell sourceFixture() {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(MAIN, 2.0);
        moles.put(VARIANT, 1.5);
        moles.put(ISOMER_A, 0.8);
        moles.put(ISOMER_B, 0.4);
        return new ContentCell(0.5, moles, 350.0);
    }

    private static ContentCell targetFixture(double freeVolume) {
        double volume = LiquidVolume.clamp(LiquidVolume.FULL - freeVolume);
        if (volume <= 0.0) {
            return new ContentCell(0.0, Map.of(), 400.0);
        }
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(TARGET_SPECIES, 1.0);
        moles.put(ISOMER_A, 0.6);
        return new ContentCell(volume, moles, 400.0);
    }

    private static ContentCell thirdFixture() {
        return new ContentCell(0.375, Map.of(THIRD_SPECIES, 0.9), 280.0);
    }

    private static boolean near(double left, double right) {
        if (!Double.isFinite(left) || !Double.isFinite(right)) {
            return false;
        }
        double scale = Math.max(1.0, Math.max(Math.abs(left), Math.abs(right)));
        return Math.abs(left - right) <= 1.0e-9 * scale;
    }

    private static boolean sameAmounts(Map<CompositionData, Double> actual,
                                       Map<CompositionData, Double> expected) {
        if (actual.size() != expected.size()) {
            return false;
        }
        for (Map.Entry<CompositionData, Double> entry : expected.entrySet()) {
            Double value = actual.get(entry.getKey());
            if (value == null || !near(value, entry.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameState(PosState first, PosState second) {
        return first.field().equals(second.field())
                && first.block().equals(second.block())
                && first.blockEntity() == second.blockEntity()
                && first.air() == second.air()
                && Math.abs(first.archiveHeat() - second.archiveHeat()) <= 1.0e-9;
    }

    private static String describeCell(ContentCell cell) {
        StringBuilder text = new StringBuilder();
        text.append("V=").append(cell.volume()).append("/T=").append(cell.temperature())
                .append("/mol={");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!first) {
                text.append(';');
            }
            first = false;
            text.append(entry.getKey().formula()).append('[')
                    .append(entry.getKey().canonicalKey()).append("]=").append(entry.getValue());
        }
        return text.append('}').toString();
    }

    private static String describeState(PosState state) {
        return "field=" + describeCell(state.field()) + " block=" + describeCell(state.block())
                + " be=" + state.blockEntity() + " air=" + state.air();
    }

    private static Set<BlockPos> observedPositions(BlockPos source, BlockPos target, BlockPos third) {
        TreeSet<BlockPos> positions = new TreeSet<>();
        for (BlockPos center : List.of(source, target, third)) {
            positions.add(center);
            for (Direction direction : Direction.values()) {
                positions.add(center.relative(direction));
            }
        }
        return positions;
    }

    private static Snapshot observe(ServerLevel level, Collection<BlockPos> positions) {
        Map<BlockPos, PosState> states = new TreeMap<>();
        ContentField field = ContentField.get(level);
        for (BlockPos pos : new TreeSet<>(positions)) {
            ContentCell fieldCell = field.cell(pos);
            ContentCell blockCell = ContentCell.EMPTY;
            boolean blockEntity = false;
            if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                blockEntity = true;
                blockCell = holder.cell();
            }
            states.put(pos, new PosState(fieldCell, blockCell, blockEntity,
                    level.getBlockState(pos).isAir(), LiquidCellArchive.heatAt(level, pos)));
        }
        return new Snapshot(states, ContentLedger.audit(level), HeatLedger.report(level));
    }

    private static Map<CompositionData, Double> localSpecies(Snapshot snapshot) {
        Map<CompositionData, Double> totals = new LinkedHashMap<>();
        for (PosState state : snapshot.states().values()) {
            state.field().moles().forEach((species, amount) ->
                    totals.merge(species, amount, Double::sum));
            state.block().moles().forEach((species, amount) ->
                    totals.merge(species, amount, Double::sum));
        }
        return totals;
    }

    private static double localVolume(Snapshot snapshot) {
        double total = 0.0;
        for (PosState state : snapshot.states().values()) {
            total += state.field().volume() + state.block().volume();
        }
        return total;
    }

    private static double localHeat(ElementTable table, Snapshot snapshot) {
        double total = 0.0;
        for (PosState state : snapshot.states().values()) {
            total += HeatCapacity.of(table, state.field()) * state.field().temperature();
            total += HeatCapacity.of(table, state.block()) * state.block().temperature();
        }
        return total;
    }

    private static void cleanup(ServerLevel level, Collection<BlockPos> positions) {
        ContentField field = ContentField.get(level);
        TreeSet<BlockPos> ordered = new TreeSet<>(positions);
        for (BlockPos pos : ordered) {
            field.put(pos, ContentCell.EMPTY);
            if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                holder.setCell(ContentCell.EMPTY);
            }
        }
        for (BlockPos pos : ordered) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            LiquidCellIndex.remove(level, pos);
        }
    }

    private static SubstanceLiquidBlockEntity placeBlock(ServerLevel level, BlockPos pos,
                                                         ContentCell cell) {
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock(), 11);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            return null;
        }
        holder.setCell(cell);
        return holder;
    }

    private static void runCase(GameTestHelper helper, Route route, double freeVolume, int slot) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        if (!ISOMER_A.counts().equals(ISOMER_B.counts()) || ISOMER_A.equals(ISOMER_B)
                || VARIANT.counts().stream().allMatch(ElementCount::mainVariant)) {
            helper.fail("identity fixture collapsed");
            return;
        }
        ServerLevel level = helper.getLevel();
        reset(level);
        BlockPos base = helper.absolutePos(CENTER).above(40 + slot * 8);
        BlockPos source = route == Route.FIELD_BLOCK ? base.above() : base;
        BlockPos target = route == Route.BLOCK_BLOCK || route == Route.FIELD_FIELD
                ? base.east() : base;
        BlockPos third = base.south();
        Set<BlockPos> observed = observedPositions(source, target, third);
        Set<BlockPos> keep = Set.of(source, target, third);
        try {
            for (BlockPos pos : observed) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            for (BlockPos center : keep) {
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = center.relative(direction);
                    if (!keep.contains(neighbor)) {
                        level.setBlock(neighbor, Blocks.BARRIER.defaultBlockState(), 3);
                    }
                }
            }
            ContentCell sourceBefore = sourceFixture();
            ContentCell targetBefore = targetFixture(freeVolume);
            ContentCell thirdBefore = thirdFixture();
            ContentField field = ContentField.get(level);
            SubstanceLiquidBlockEntity sourceHolder = null;
            SubstanceLiquidBlockEntity targetHolder = null;
            if (route == Route.FIELD_FIELD) {
                field.put(source, sourceBefore);
                field.put(target, targetBefore);
                field.put(third, thirdBefore);
            } else if (route == Route.FIELD_BLOCK) {
                field.put(source, sourceBefore);
                targetHolder = placeBlock(level, target, targetBefore);
                field.put(third, thirdBefore);
                if (targetHolder == null) {
                    helper.fail("matrix target block entity missing: route=" + route
                            + " free=" + freeVolume);
                    return;
                }
            } else {
                sourceHolder = placeBlock(level, source, sourceBefore);
                targetHolder = placeBlock(level, target, targetBefore);
                field.put(third, thirdBefore);
                if (sourceHolder == null || targetHolder == null) {
                    helper.fail("matrix block entity missing: route=" + route
                            + " free=" + freeVolume);
                    return;
                }
            }
            Snapshot before = observe(level, observed);
            boolean accepted = false;
            if (route == Route.FIELD_FIELD) {
                accepted = LiquidFieldManager.mix(level, source, target, 1.0);
            } else if (route == Route.FIELD_BLOCK) {
                LiquidFieldTicker.spread(level, field, source, field.cell(source), new TreeSet<>());
            } else {
                accepted = sourceHolder.transferTo(targetHolder, sourceBefore.volume());
            }
            Snapshot after = observe(level, observed);

            double movedVolume = freeVolume <= 0.0 ? 0.0
                    : Math.min(sourceBefore.volume(), freeVolume);
            double sourceRatio = movedVolume / sourceBefore.volume();
            Map<CompositionData, Double> movedMoles = new LinkedHashMap<>();
            Map<CompositionData, Double> expectedSourceMoles = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : sourceBefore.moles().entrySet()) {
                double moved = entry.getValue() * sourceRatio;
                if (moved > 0.0) {
                    movedMoles.put(entry.getKey(), moved);
                }
                expectedSourceMoles.put(entry.getKey(), entry.getValue() * (1.0 - sourceRatio));
            }
            Map<CompositionData, Double> expectedTargetMoles = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : targetBefore.moles().entrySet()) {
                if (!targetBefore.empty()) {
                    expectedTargetMoles.put(entry.getKey(), entry.getValue());
                }
            }
            movedMoles.forEach((species, amount) ->
                    expectedTargetMoles.merge(species, amount, Double::sum));
            ContentCell movedCell = new ContentCell(movedVolume, movedMoles,
                    sourceBefore.temperature());
            double expectedTargetTemperature = movedVolume <= 0.0
                    ? targetBefore.temperature()
                    : targetBefore.empty() ? sourceBefore.temperature()
                    : HeatCapacity.mix(targetBefore.temperature(),
                    HeatCapacity.of(table, targetBefore), sourceBefore.temperature(),
                    HeatCapacity.of(table, movedCell));
            double expectedSourceVolume = sourceBefore.volume() - movedVolume;
            double expectedTargetVolume = targetBefore.volume() + movedVolume;

            PosState sourceBeforeState = before.states().get(source);
            PosState targetBeforeState = before.states().get(target);
            PosState thirdBeforeState = before.states().get(third);
            PosState sourceAfterState = after.states().get(source);
            PosState targetAfterState = after.states().get(target);
            PosState thirdAfterState = after.states().get(third);
            ContentCell actualSource = route == Route.BLOCK_BLOCK
                    ? sourceAfterState.block() : sourceAfterState.field();
            ContentCell actualTarget = route == Route.BLOCK_BLOCK || route == Route.FIELD_BLOCK
                    ? targetAfterState.block() : targetAfterState.field();

            Elesora.LOGGER.info(
                    "LIQUID_CONSERVATION_MATRIX route={} free={} accepted={} moved={} "
                            + "srcBefore={} srcAfter={} tgtBefore={} tgtAfter={} "
                            + "thirdBefore={} thirdAfter={} neighbors={} env={}->{} envVol={}->{} "
                            + "gas={}->{} heat={}->{} fieldCells={}->{} blockCells={}->{}",
                    route, freeVolume, accepted, movedVolume,
                    describeState(sourceBeforeState), describeState(sourceAfterState),
                    describeState(targetBeforeState), describeState(targetAfterState),
                    describeState(thirdBeforeState), describeState(thirdAfterState),
                    observed.size() - 3,
                    before.content().environmentMoles(), after.content().environmentMoles(),
                    before.content().environmentVolume(), after.content().environmentVolume(),
                    before.content().gasMoles(), after.content().gasMoles(),
                    before.heat().total(), after.heat().total(),
                    before.content().fieldCells(), after.content().fieldCells(),
                    before.content().blockCells(), after.content().blockCells());

            if ((route == Route.FIELD_FIELD || route == Route.BLOCK_BLOCK)
                    && accepted != (movedVolume > 0.0)) {
                helper.fail("matrix acceptance mismatch: route=" + route + " free=" + freeVolume
                        + " accepted=" + accepted + " moved=" + movedVolume);
                return;
            }
            if (!sameState(thirdBeforeState, thirdAfterState)) {
                helper.fail("matrix third cell changed: route=" + route + " free=" + freeVolume
                        + " before=" + describeState(thirdBeforeState)
                        + " after=" + describeState(thirdAfterState));
                return;
            }
            for (BlockPos pos : observed) {
                if (keep.contains(pos)) {
                    continue;
                }
                if (!sameState(before.states().get(pos), after.states().get(pos))) {
                    helper.fail("matrix neighbor changed: route=" + route + " free=" + freeVolume
                            + " pos=" + pos + " before=" + describeState(before.states().get(pos))
                            + " after=" + describeState(after.states().get(pos)));
                    return;
                }
            }
            if (route == Route.FIELD_FIELD) {
                if (sourceAfterState.blockEntity() || !sourceAfterState.block().empty()
                        || targetAfterState.blockEntity() || !targetAfterState.block().empty()) {
                    helper.fail("matrix field route has block inventory: route=" + route
                            + " free=" + freeVolume);
                    return;
                }
            } else if (route == Route.FIELD_BLOCK) {
                if (sourceAfterState.blockEntity() || !sourceAfterState.block().empty()
                        || !targetAfterState.field().empty()
                        || !targetAfterState.blockEntity() || targetAfterState.air()) {
                    helper.fail("matrix field to block route has wrong storage: route=" + route
                            + " free=" + freeVolume + " src=" + describeState(sourceAfterState)
                            + " tgt=" + describeState(targetAfterState));
                    return;
                }
            } else if (!sourceAfterState.field().empty() || !targetAfterState.field().empty()
                    || !targetAfterState.blockEntity() || targetAfterState.air()) {
                helper.fail("matrix block route has wrong storage: route=" + route
                        + " free=" + freeVolume + " src=" + describeState(sourceAfterState)
                        + " tgt=" + describeState(targetAfterState));
                return;
            }
            double expectedSourceTemperature = sourceBefore.temperature();
            if (movedVolume <= 0.0) {
                if (!sameAmounts(actualSource.moles(), sourceBefore.moles())
                        || !near(actualSource.volume(), sourceBefore.volume())
                        || !near(actualSource.temperature(), expectedSourceTemperature)) {
                    helper.fail("matrix full target modified source: route=" + route
                            + " free=" + freeVolume + " source=" + describeCell(actualSource));
                    return;
                }
            } else if (near(movedVolume, sourceBefore.volume())) {
                if (!actualSource.empty()) {
                    helper.fail("matrix empty source remains: route=" + route + " free=" + freeVolume
                            + " source=" + describeCell(actualSource));
                    return;
                }
                if (route == Route.BLOCK_BLOCK) {
                    if (!sourceAfterState.air() || sourceAfterState.blockEntity()
                            || !near(sourceAfterState.archiveHeat(), 0.0)
                            || ContentField.get(level).snapshot().containsKey(source)) {
                        helper.fail("matrix empty block source still visible: route=" + route
                                + " free=" + freeVolume + " state="
                                + describeState(sourceAfterState));
                        return;
                    }
                } else if (ContentField.get(level).snapshot().containsKey(source)
                        || !LiquidFieldManager.cell(level, source).empty()) {
                    helper.fail("matrix empty field source still visible: route=" + route
                            + " free=" + freeVolume + " state="
                            + describeState(sourceAfterState));
                    return;
                }
            } else {
                if (!near(actualSource.volume(), expectedSourceVolume)
                        || !near(actualSource.temperature(), expectedSourceTemperature)
                        || !sameAmounts(actualSource.moles(), expectedSourceMoles)) {
                    helper.fail("matrix partial source mismatch: route=" + route
                            + " free=" + freeVolume + " expectedV=" + expectedSourceVolume
                            + " expectedMol=" + expectedSourceMoles + " actual="
                            + describeCell(actualSource));
                    return;
                }
                if (route == Route.BLOCK_BLOCK) {
                    if (!sourceAfterState.blockEntity() || sourceAfterState.air()) {
                        helper.fail("matrix partial block source lost inventory: route=" + route
                                + " free=" + freeVolume + " state="
                                + describeState(sourceAfterState));
                        return;
                    }
                } else if (!ContentField.get(level).snapshot().containsKey(source)) {
                    helper.fail("matrix partial field source missing: route=" + route
                            + " free=" + freeVolume);
                    return;
                }
            }
            if (!near(actualTarget.volume(), expectedTargetVolume)
                    || actualTarget.volume() > LiquidVolume.FULL + 1.0e-9
                    || !near(actualTarget.temperature(), expectedTargetTemperature)
                    || !sameAmounts(actualTarget.moles(), expectedTargetMoles)) {
                helper.fail("matrix target mismatch: route=" + route + " free=" + freeVolume
                        + " expectedV=" + expectedTargetVolume + " expectedT="
                        + expectedTargetTemperature + " expectedMol=" + expectedTargetMoles
                        + " actual=" + describeCell(actualTarget));
                return;
            }
            if (route == Route.BLOCK_BLOCK && !sourceAfterState.air()
                    && (!sourceAfterState.blockEntity() || sourceAfterState.field().moles().size() != 0)) {
                helper.fail("matrix block source view mismatch: route=" + route + " free="
                        + freeVolume);
                return;
            }
            if (route == Route.FIELD_BLOCK && (sourceBeforeState.air() == false
                    || !sourceAfterState.air())) {
                helper.fail("matrix field source block state changed: free=" + freeVolume);
                return;
            }
            double environmentMoles = after.content().environmentMoles()
                    - before.content().environmentMoles();
            double environmentVolume = after.content().environmentVolume()
                    - before.content().environmentVolume();
            double gasMoles = after.content().gasMoles() - before.content().gasMoles();
            double heatEnvironment = after.heat().environment() - before.heat().environment();
            double heatLatent = after.heat().latent() - before.heat().latent();
            if (Math.abs(environmentMoles) > 1.0e-9 || Math.abs(environmentVolume) > 1.0e-9
                    || Math.abs(gasMoles) > 1.0e-9 || Math.abs(heatEnvironment) > 1.0e-9
                    || Math.abs(heatLatent) > 1.0e-9) {
                helper.fail("matrix environment changed: route=" + route + " free=" + freeVolume
                        + " envMolDelta=" + environmentMoles + " envVolDelta=" + environmentVolume
                        + " gasDelta=" + gasMoles + " heatEnvDelta=" + heatEnvironment
                        + " latentDelta=" + heatLatent);
                return;
            }
            double totalTolerance = 1.0e-9 * Math.max(1.0,
                    Math.abs(before.content().totalMoles()));
            if (!after.content().balanced(before.content().totalMoles(), totalTolerance)) {
                helper.fail("matrix content ledger unbalanced: route=" + route + " free="
                        + freeVolume + " before=" + before.content() + " after="
                        + after.content());
                return;
            }
            if (!sameAmounts(localSpecies(after), localSpecies(before))
                    || !near(localVolume(after), localVolume(before))
                    || !near(localHeat(table, after), localHeat(table, before))
                    || !near(after.heat().total(), before.heat().total())) {
                helper.fail("matrix local conservation failed: route=" + route + " free="
                        + freeVolume + " speciesBefore=" + localSpecies(before)
                        + " speciesAfter=" + localSpecies(after) + " volume="
                        + localVolume(before) + "->" + localVolume(after) + " heat="
                        + localHeat(table, before) + "->" + localHeat(table, after)
                        + " ledgerHeat=" + before.heat().total() + "->"
                        + after.heat().total());
                return;
            }
            for (PosState state : after.states().values()) {
                if (!Double.isFinite(state.field().temperature())
                        || !Double.isFinite(state.block().temperature())
                        || state.field().volume() < 0.0
                        || state.field().volume() > LiquidVolume.FULL + 1.0e-9
                        || state.block().volume() < 0.0
                        || state.block().volume() > LiquidVolume.FULL + 1.0e-9) {
                    helper.fail("matrix non-finite or out-of-range cell: route=" + route
                            + " free=" + freeVolume + " state=" + describeState(state));
                    return;
                }
            }
        } finally {
            cleanup(level, observed);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_field_field_free_0")
    public static void fieldToFieldFullTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.FIELD_FIELD, 0.0, 0);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_field_field_free_eighth")
    public static void fieldToFieldEighthTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.FIELD_FIELD, 0.125, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_field_field_free_full")
    public static void fieldToFieldEmptyTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.FIELD_FIELD, 1.0, 2);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_field_block_free_0")
    public static void fieldToBlockFullTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.FIELD_BLOCK, 0.0, 3);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_field_block_free_eighth")
    public static void fieldToBlockEighthTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.FIELD_BLOCK, 0.125, 4);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_field_block_free_full")
    public static void fieldToBlockEmptyTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.FIELD_BLOCK, 1.0, 5);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_block_block_free_0")
    public static void blockToBlockFullTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.BLOCK_BLOCK, 0.0, 6);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_block_block_free_eighth")
    public static void blockToBlockEighthTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.BLOCK_BLOCK, 0.125, 7);
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_liquid_conservation_matrix_block_block_free_full")
    public static void blockToBlockEmptyTargetMatrix(GameTestHelper helper) {
        runCase(helper, Route.BLOCK_BLOCK, 1.0, 8);
    }
}

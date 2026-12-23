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

    private static final CompositionData MAIN = new CompositionData("A2",
            List.of(new ElementCount(0, 0, 2)));
    private static final CompositionData VARIANT = new CompositionData("B2",
            List.of(new ElementCount(1, 1, 2)));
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

}

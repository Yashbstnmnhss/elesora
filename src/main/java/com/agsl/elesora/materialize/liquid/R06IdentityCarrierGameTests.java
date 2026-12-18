package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class R06IdentityCarrierGameTests {
    private static final List<ElementCount> XY2 = List.of(
            new ElementCount(0, 0, 1), new ElementCount(1, 0, 2));
    private static final CompositionData ISOMER_A = new CompositionData("XY2",
            new SpeciesIdentity(XY2, Optional.of(101L)));
    private static final CompositionData ISOMER_B = new CompositionData("XY2",
            new SpeciesIdentity(XY2, Optional.of(202L)));
    private static final CompositionData RENAMED = new CompositionData("RENAMED",
            new SpeciesIdentity(XY2, Optional.of(101L)));
    private static final CompositionData UNKNOWN = new CompositionData("X2",
            List.of(new ElementCount(0, 0, 2)));
    private static final CompositionData KNOWN_ZERO = new CompositionData("X2Z",
            new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.of(0L)));

    private R06IdentityCarrierGameTests() {
    }

    private static ContentCell fixture() {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.merge(ISOMER_A, 1.25, Double::sum);
        moles.merge(RENAMED, 0.75, Double::sum);
        moles.merge(ISOMER_B, 0.5, Double::sum);
        moles.merge(UNKNOWN, 1.0, Double::sum);
        moles.merge(KNOWN_ZERO, 0.001, Double::sum);
        return new ContentCell(0.5, moles, 300.0);
    }

    private static void prepare(ServerLevel level) {
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField.get(level).clear();
    }

    private static boolean tableReady(ElementTable table) {
        return table != null && table.elements().size() >= 2;
    }

    private static boolean sameMoles(Map<CompositionData, Double> left,
                                     Map<CompositionData, Double> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<CompositionData, Double> entry : left.entrySet()) {
            double actual = right.getOrDefault(entry.getKey(), Double.NaN);
            if (!(Math.abs(actual - entry.getValue())
                    <= 1.0e-9 * Math.max(1.0, Math.abs(entry.getValue())))) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameAtoms(Map<ElementVariantKey, Double> left,
                                     Map<ElementVariantKey, Double> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<ElementVariantKey, Double> entry : left.entrySet()) {
            double actual = right.getOrDefault(entry.getKey(), Double.NaN);
            if (!(Math.abs(actual - entry.getValue())
                    <= 1.0e-9 * Math.max(1.0, Math.abs(entry.getValue())))) {
                return false;
            }
        }
        return true;
    }

    private static Map<CompositionData, Double> joinedMoles(ContentCell first,
                                                             ContentCell second) {
        Map<CompositionData, Double> joined = new LinkedHashMap<>(first.moles());
        second.moles().forEach((key, value) -> joined.merge(key, value, Double::sum));
        return joined;
    }

    private static Map<ElementVariantKey, Double> joinedAtoms(ContentCell first,
                                                              ContentCell second) {
        Map<ElementVariantKey, Double> joined = new TreeMap<>(first.atomMoles());
        second.atomMoles().forEach((key, value) -> joined.merge(key, value, Double::sum));
        return joined;
    }

    private static Map<ElementVariantKey, Double> vaporAtoms(Map<CompositionData, Double> vapor) {
        Map<ElementVariantKey, Double> atoms = new TreeMap<>();
        vapor.forEach((species, amount) -> species.counts().forEach(count ->
                atoms.merge(ElementVariantKey.of(count), count.count() * amount, Double::sum)));
        return atoms;
    }

    private static Map<CompositionData, Double> stateMoles(ElementTable table,
                                                            ReservoirHeat.State state) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : state.species().entrySet()) {
            moles.put(entry.getKey(), entry.getValue() * state.volume()
                    * ContentCell.molesPerVolume(table, entry.getKey()));
        }
        return moles;
    }

    private static String molText(Map<CompositionData, Double> moles) {
        Map<String, Double> text = new TreeMap<>();
        moles.forEach((key, value) -> text.put(key.canonicalKey(), value));
        return text.toString();
    }

    private static String atomText(Map<ElementVariantKey, Double> atoms) {
        return new TreeMap<>(atoms).toString();
    }

    private static void record(String path, Map<CompositionData, Double> beforeMol,
                               Map<ElementVariantKey, Double> beforeAtoms,
                               Map<CompositionData, Double> afterMol,
                               Map<ElementVariantKey, Double> afterAtoms) {
        Elesora.LOGGER.info("R06|{}|speciesMol before={} after={}|variantAtomMol before={} after={}",
                path, molText(beforeMol), molText(afterMol),
                atomText(beforeAtoms), atomText(afterAtoms));
    }

    private static void isolated(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(pos.relative(direction), Blocks.BARRIER.defaultBlockState());
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_r06_sampling")
    public static void samplingKeepsEverySpeciesAndVariant(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!tableReady(table)) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        prepare(level);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ContentCell before = fixture();
        ContentField.get(level).put(pos, before);
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        LiquidCarrier.fill(level, pos, stack);
        ContentCell carried = stack.get(ElesoraComponents.CONTENT_CELL.get());
        ContentCell after = ContentField.get(level).cell(pos);
        if (carried == null || carried.empty()) {
            helper.fail("sampling carried no cell");
            return;
        }
        record("sampling", before.moles(), before.atomMoles(),
                joinedMoles(after, carried), joinedAtoms(after, carried));
        if (!sameMoles(joinedMoles(after, carried), before.moles())) {
            helper.fail("sampling species mol before=" + molText(before.moles())
                    + " source=" + molText(after.moles())
                    + " carried=" + molText(carried.moles()));
            return;
        }
        if (!sameAtoms(joinedAtoms(after, carried), before.atomMoles())) {
            helper.fail("sampling variant atoms before=" + atomText(before.atomMoles())
                    + " after=" + atomText(joinedAtoms(after, carried)));
            return;
        }
        CompositionData view = stack.get(ElesoraComponents.COMPOSITION.get());
        boolean rounded = view != null && view.counts().stream().anyMatch(count ->
                count.elementIndex() == 0 && count.variantId() == 1 && count.count() >= 1);
        double trace = before.atomMoles().getOrDefault(new ElementVariantKey(0, 1), 0.0);
        if (!rounded || Math.abs(trace - 0.002) > 1.0e-12) {
            helper.fail("composition view is not an integer mixture view: " + view
                    + " trace=" + trace);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_r06_placement")
    public static void placingCarriedCellKeepsEverySpeciesAndVariant(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!tableReady(table)) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        prepare(level);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ContentCell before = fixture();
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        stack.set(ElesoraComponents.CONTENT_CELL.get(), before);
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(before));
        LiquidCarrier.pour(level, pos, stack);
        ContentCell after = ContentField.get(level).cell(pos);
        record("placement", before.moles(), before.atomMoles(), after.moles(), after.atomMoles());
        if (!sameMoles(before.moles(), after.moles())) {
            helper.fail("placement species mol before=" + molText(before.moles())
                    + " after=" + molText(after.moles()));
            return;
        }
        if (!sameAtoms(before.atomMoles(), after.atomMoles())) {
            helper.fail("placement variant atoms before=" + atomText(before.atomMoles())
                    + " after=" + atomText(after.atomMoles()));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_r06_breaking")
    public static void breakingWetCellKeepsEverySpeciesAndVariant(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!tableReady(table)) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        prepare(level);
        isolated(level, pos);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        double capacity = ContentCapacity.of(level, pos);
        ContentCell expected = fixture();
        for (Map.Entry<CompositionData, Double> entry : expected.moles().entrySet()) {
            LiquidFieldManager.add(level, pos, entry.getKey(), entry.getValue(), capacity * 0.1);
        }
        ContentCell before = LiquidFieldManager.cell(level, pos);
        if (before.moles().size() < 4) {
            helper.fail("break fixture lost species: " + molText(before.moles()));
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(2, () -> {
            if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("broken cell has no substance block entity: " + level.getBlockState(pos));
                return;
            }
            ContentCell after = holder.cell();
            record("breaking", before.moles(), before.atomMoles(), after.moles(), after.atomMoles());
            if (!sameMoles(before.moles(), after.moles())) {
                helper.fail("break species mol before=" + molText(before.moles())
                        + " after=" + molText(after.moles()));
                return;
            }
            if (!sameAtoms(before.atomMoles(), after.atomMoles())) {
                helper.fail("break variant atoms before=" + atomText(before.atomMoles())
                        + " after=" + atomText(after.atomMoles()));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_r06_reconnecting")
    public static void reconnectingSavedFieldKeepsEverySpeciesAndVariant(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!tableReady(table)) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
        prepare(level);
        ContentCell before = fixture();
        ContentField.get(level).put(pos, before);
        CompoundTag tag = ContentField.get(level).save(new CompoundTag(), null);
        ContentField restored = ContentField.load(tag, null);
        ContentCell after = restored.cell(pos);
        record("reconnecting", before.moles(), before.atomMoles(), after.moles(), after.atomMoles());
        if (!sameMoles(before.moles(), after.moles())) {
            helper.fail("reconnect species mol before=" + molText(before.moles())
                    + " after=" + molText(after.moles()));
            return;
        }
        if (!sameAtoms(before.atomMoles(), after.atomMoles())) {
            helper.fail("reconnect variant atoms before=" + atomText(before.atomMoles())
                    + " after=" + atomText(after.atomMoles()));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_r06_reservoir")
    public static void reservoirStorageKeepsEverySpeciesAndVariant(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!tableReady(table)) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 1, 5));
        prepare(level);
        isolated(level, pos);
        level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
        ReservoirRules.Entry entry = Reservoir.entryAt(level, pos);
        if (entry == null) {
            helper.fail("no reservoir entry at the fixture");
            return;
        }
        ReservoirHeat.State before = ReservoirHeat.state(level, entry, pos);
        ContentCell stored = fixture();
        if (!Reservoir.inject(level, pos, stored)) {
            helper.fail("reservoir rejected the fixture");
            return;
        }
        ReservoirHeat.State after = ReservoirHeat.state(level, entry, pos);
        ContentCell beforeCell = new ContentCell(before.volume(),
                stateMoles(table, before), before.temperature());
        ContentCell afterCell = new ContentCell(after.volume(),
                stateMoles(table, after), after.temperature());
        Map<CompositionData, Double> expectedMoles = new LinkedHashMap<>(beforeCell.moles());
        stored.moles().forEach((key, value) -> expectedMoles.merge(key, value, Double::sum));
        Map<ElementVariantKey, Double> expectedAtoms = new TreeMap<>(beforeCell.atomMoles());
        stored.atomMoles().forEach((key, value) -> expectedAtoms.merge(key, value, Double::sum));
        record("reservoir", expectedMoles, expectedAtoms, afterCell.moles(), afterCell.atomMoles());
        if (!sameMoles(expectedMoles, afterCell.moles())) {
            helper.fail("reservoir species mol before=" + molText(beforeCell.moles())
                    + " stored=" + molText(stored.moles())
                    + " after=" + molText(afterCell.moles()));
            return;
        }
        if (!sameAtoms(expectedAtoms, afterCell.atomMoles())) {
            helper.fail("reservoir variant atoms before=" + atomText(beforeCell.atomMoles())
                    + " stored=" + atomText(stored.atomMoles())
                    + " after=" + atomText(afterCell.atomMoles()));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_r06_phase")
    public static void phaseChangeKeepsEverySpeciesAndVariant(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!tableReady(table)) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        prepare(level);
        ContentCell before = fixture();
        LiquidPhaseChange.Transfer split = LiquidPhaseChange.split(table, before, ignored -> 0.4);
        ContentCell remaining = split.remaining();
        Map<CompositionData, Double> vapor = split.vapor();
        Map<CompositionData, Double> afterMoles = joinedMoles(remaining,
                new ContentCell(0.0, vapor, before.temperature()));
        Map<ElementVariantKey, Double> afterAtoms = new TreeMap<>(remaining.atomMoles());
        vaporAtoms(vapor).forEach((key, value) -> afterAtoms.merge(key, value, Double::sum));
        record("phase", before.moles(), before.atomMoles(), afterMoles, afterAtoms);
        if (!sameMoles(before.moles(), afterMoles)) {
            helper.fail("phase species mol before=" + molText(before.moles())
                    + " remaining=" + molText(remaining.moles())
                    + " vapor=" + molText(vapor));
            return;
        }
        if (!sameAtoms(before.atomMoles(), afterAtoms)) {
            helper.fail("phase variant atoms before=" + atomText(before.atomMoles())
                    + " after=" + atomText(afterAtoms));
            return;
        }
        helper.succeed();
    }
}

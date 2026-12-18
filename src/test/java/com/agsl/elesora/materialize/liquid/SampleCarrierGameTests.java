package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class SampleCarrierGameTests {
    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_sample_sampleComponentCarriesLayersAndPoursBack")
    public static void sampleComponentCarriesLayersAndPoursBack(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos target = source.east();
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField field = ContentField.get(level);
        field.clear();
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);

        CompositionData first = new CompositionData("A2",
                List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B2",
                List.of(new ElementCount(1, 2)));
        field.put(source, new ContentCell(1.0,
                Map.of(first, 1.0, second, 1.0), 450.0));

        ContentCell taken = LiquidFieldManager.remove(level, source, LiquidVolume.FULL);
        if (taken.empty() || taken.moles().size() != 2) {
            helper.fail("sample did not take the full cell: " + taken.moles());
            return;
        }
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(taken));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), taken);
        LiquidCarrier.pour(level, target, stack);

        ContentCell poured = field.cell(target);
        Set<Integer> elements = new TreeSet<>();
        for (ElementCount count : poured.mixture()) {
            elements.add(count.elementIndex());
        }
        if (!elements.equals(Set.of(0, 1))) {
            helper.fail("pour lost a species: " + elements);
            return;
        }
        if (Math.abs(poured.temperature() - 450.0) > 1.0e-3) {
            helper.fail("pour lost temperature: " + poured.temperature());
            return;
        }
        if (stack.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("pour left components on the stack");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_sample_pourIntoSealedFullTargetKeepsTheRemainderOnce")
    public static void pourIntoSealedFullTargetKeepsTheRemainderOnce(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(2, 1, 2));
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField field = ContentField.get(level);
        field.clear();
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(target.relative(direction), Blocks.BARRIER.defaultBlockState());
        }
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B2", List.of(new ElementCount(1, 2)));
        LiquidFieldManager.add(level, target, first, 2.0, 1.0);
        ContentCell before = field.cell(target);
        double beforeEnvironment = ContentLedger.environmentVolume(level);
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        ContentCell carried = new ContentCell(0.5, Map.of(first, 1.0, second, 1.0), 400.0);
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(carried));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), carried);
        LiquidCarrier.pour(level, target, stack);
        ContentCell left = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (left == null || Math.abs(left.volume() - 0.5) > 1.0e-6
                || Math.abs(left.totalMoles() - 2.0) > 1.0e-6) {
            helper.fail("pour did not return the whole remainder to the bottle: " + left);
            return;
        }
        if (ContentLedger.environmentVolume(level) - beforeEnvironment > 1.0e-9) {
            helper.fail("pour booked the remainder to the environment as well");
            return;
        }
        ContentCell after = field.cell(target);
        if (Math.abs(after.volume() - before.volume()) > 1.0e-9
                || Math.abs(after.totalMoles() - before.totalMoles()) > 1.0e-9) {
            helper.fail("pour changed a full target");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_sample_pourIntoFullTargetSpillsWithoutKeepingASecondCopy")
    public static void pourIntoFullTargetSpillsWithoutKeepingASecondCopy(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(2, 1, 2));
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField field = ContentField.get(level);
        field.clear();
        for (Direction direction : Direction.values()) {
            if (direction != Direction.UP) {
                level.setBlockAndUpdate(target.relative(direction),
                        Blocks.BARRIER.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(target.above(), Blocks.AIR.defaultBlockState());
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        LiquidFieldManager.add(level, target, first, 2.0, 1.0);
        ItemStack stack = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        ContentCell carried = new ContentCell(0.5, Map.of(first, 2.0), 400.0);
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(carried));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), carried);
        LiquidCarrier.pour(level, target, stack);
        if (stack.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("bottle kept liquid that the neighbour already accepted");
            return;
        }
        ContentCell above = field.cell(target.above());
        if (Math.abs(above.volume() - 0.5) > 1.0e-6
                || Math.abs(above.totalMoles() - 2.0) > 1.0e-6) {
            helper.fail("spill to the neighbour is missing: " + above);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_sample_legacyCompositionStackMigratesOnPour")
    public static void legacyCompositionStackMigratesOnPour(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(2, 1, 2));
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField.get(level).clear();
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);

        CompositionData stored = new CompositionData("A2",
                List.of(new ElementCount(0, 2)));
        ItemStack stack = new ItemStack(Items.GLASS_BOTTLE);
        stack.set(ElesoraComponents.COMPOSITION.get(), stored);
        LiquidCarrier.pour(level, target, stack);

        ContentCell poured = ContentField.get(level).cell(target);
        if (poured.empty() || !poured.moles().containsKey(stored)) {
            helper.fail("legacy composition did not migrate: " + poured.moles());
            return;
        }
        if (stack.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("legacy pour left components on the bottle");
            return;
        }
        helper.succeed();
    }
}

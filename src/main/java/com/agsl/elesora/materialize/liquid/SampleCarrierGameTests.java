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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class SampleCarrierGameTests {
    @GameTest(template = "empty", timeoutTicks = 100)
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

    @GameTest(template = "empty", timeoutTicks = 100)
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
        ItemStack stack = new ItemStack(ModItems.VIAL.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), stored);
        LiquidCarrier.pour(level, target, stack);

        ContentCell poured = ContentField.get(level).cell(target);
        if (poured.empty() || !poured.moles().containsKey(stored)) {
            helper.fail("legacy composition did not migrate: " + poured.moles());
            return;
        }
        if (stack.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("legacy pour left components on the vial");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void legacyVialUseOnMigratesAndPours(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(new BlockPos(3, 1, 3));
        ReservoirBody.clear();
        ReservoirHeat.clear(level);
        FieldManager.clearGas(level);
        LiquidCellIndex.clear();
        LiquidCellArchive.clear(level);
        ContentField.get(level).clear();
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);

        CompositionData stored = new CompositionData("A2",
                List.of(new ElementCount(0, 2)));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(ModItems.VIAL.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), stored);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target),
                Direction.UP, target, false);
        UseOnContext context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        stack.getItem().useOn(context);

        ContentCell poured = ContentField.get(level).cell(target);
        if (poured.empty() || !poured.moles().containsKey(stored)) {
            helper.fail("vial useOn did not migrate: " + poured.moles());
            return;
        }
        ItemStack after = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (after.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || after.get(ElesoraComponents.COMPOSITION.get()) != null) {
            helper.fail("vial useOn left components on the stack");
            return;
        }
        helper.succeed();
    }
}

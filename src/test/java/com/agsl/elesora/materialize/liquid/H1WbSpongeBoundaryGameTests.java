package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1WbSpongeBoundaryGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final ResourceLocation WET = ResourceLocation.parse("minecraft:wet_sponge");
    private static final ResourceLocation DRY = ResourceLocation.parse("minecraft:sponge");

    private H1WbSpongeBoundaryGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_h1wb_spongeAbsorbOwners")
    public static void absorbSuccessRecordsSourceAndTargetSeparately(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east();
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell before = new ContentCell(0.8, Map.of(first, 4.0, second, 6.0), 320.0);
        try {
            level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
            level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
            field.put(source, before);
            field.put(sponge, ContentCell.EMPTY);
            SpongeContent.absorb(level, sponge, spec(0.5, 2));
            ContentCell sourceAfter = field.cell(source);
            ContentCell targetAfter = field.cell(sponge);
            double ratio = 0.5 / 0.8;
            double movedFirst = 4.0 * ratio;
            double movedSecond = 6.0 * ratio;
            if (!close(sourceAfter.volume(), 0.3) || !close(targetAfter.volume(), 0.5)) {
                helper.fail("wrong volumes source=" + sourceAfter + " target=" + targetAfter);
                return;
            }
            if (!close(sourceAfter.moles().getOrDefault(first, 0.0), 4.0 - movedFirst)
                    || !close(targetAfter.moles().getOrDefault(first, 0.0), movedFirst)
                    || !close(sourceAfter.moles().getOrDefault(second, 0.0), 6.0 - movedSecond)
                    || !close(targetAfter.moles().getOrDefault(second, 0.0), movedSecond)) {
                helper.fail("per-species owner amounts differ source=" + sourceAfter
                        + " target=" + targetAfter);
                return;
            }
            if (!close(sourceAfter.totalMoles() + targetAfter.totalMoles(), before.totalMoles())) {
                helper.fail("total moles changed source=" + sourceAfter + " target=" + targetAfter);
                return;
            }
            if (!close(sourceAfter.temperature(), before.temperature())
                    || !close(targetAfter.temperature(), before.temperature())) {
                helper.fail("temperature changed source=" + sourceAfter + " target=" + targetAfter);
                return;
            }
            if (!level.getBlockState(sponge).is(Blocks.WET_SPONGE)) {
                helper.fail("successful absorption did not wet the sponge: "
                        + level.getBlockState(sponge));
                return;
            }
            Elesora.LOGGER.info("H1Wb sponge absorb success source={} target={}",
                    sourceAfter, targetAfter);
        } finally {
            clear(level, field, sponge, source);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_h1wb_spongeCapacityFull")
    public static void spongeAtCapacityRejectsWithoutTakingSource(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east();
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell held = new ContentCell(0.5, Map.of(first, 1.5, second, 2.5), 300.0);
        ContentCell before = new ContentCell(1.0, Map.of(first, 4.0, second, 6.0), 330.0);
        try {
            level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
            level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
            field.put(sponge, held);
            field.put(source, before);
            SpongeContent.absorb(level, sponge, spec(0.5, 2));
            ContentCell targetAfter = field.cell(sponge);
            ContentCell sourceAfter = field.cell(source);
            if (!close(targetAfter.volume(), held.volume())
                    || !close(targetAfter.moles().getOrDefault(first, 0.0),
                    held.moles().getOrDefault(first, 0.0))
                    || !close(targetAfter.moles().getOrDefault(second, 0.0),
                    held.moles().getOrDefault(second, 0.0))) {
                helper.fail("full sponge changed target amount: " + targetAfter);
                return;
            }
            if (!close(sourceAfter.volume(), before.volume())
                    || !close(sourceAfter.moles().getOrDefault(first, 0.0), 4.0)
                    || !close(sourceAfter.moles().getOrDefault(second, 0.0), 6.0)) {
                helper.fail("full sponge took material from source: " + sourceAfter);
                return;
            }
            if (!close(targetAfter.totalMoles() + sourceAfter.totalMoles(),
                    held.totalMoles() + before.totalMoles())) {
                helper.fail("capacity rejection lost material target=" + targetAfter
                        + " source=" + sourceAfter);
                return;
            }
            if (!level.getBlockState(sponge).is(Blocks.WET_SPONGE)) {
                helper.fail("capacity-full sponge did not become wet sponge: "
                        + level.getBlockState(sponge));
                return;
            }
            Elesora.LOGGER.info("H1Wb sponge capacity full source={} target={}",
                    sourceAfter, targetAfter);
        } finally {
            clear(level, field, sponge, source);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_h1wb_spongeRepeatedAbsorb")
    public static void repeatedAbsorbStopsAtCapacityWithoutDoubleDeduct(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east();
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell before = new ContentCell(1.0, Map.of(first, 8.0, second, 4.0), 300.0);
        try {
            level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
            level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
            field.put(sponge, ContentCell.EMPTY);
            field.put(source, before);
            SpongeContent.absorb(level, sponge, spec(0.5, 2));
            ContentCell targetFirst = field.cell(sponge);
            ContentCell sourceFirst = field.cell(source);
            if (!close(targetFirst.volume(), 0.5) || !close(sourceFirst.volume(), 0.5)
                    || !close(targetFirst.moles().getOrDefault(first, 0.0), 4.0)
                    || !close(targetFirst.moles().getOrDefault(second, 0.0), 2.0)
                    || !close(sourceFirst.moles().getOrDefault(first, 0.0), 4.0)
                    || !close(sourceFirst.moles().getOrDefault(second, 0.0), 2.0)) {
                helper.fail("first absorption split wrong target=" + targetFirst
                        + " source=" + sourceFirst);
                return;
            }
            SpongeContent.absorb(level, sponge, spec(0.5, 2));
            ContentCell targetSecond = field.cell(sponge);
            ContentCell sourceSecond = field.cell(source);
            if (!close(targetSecond.volume(), targetFirst.volume())
                    || !close(sourceSecond.volume(), sourceFirst.volume())
                    || !close(targetSecond.moles().getOrDefault(first, 0.0), 4.0)
                    || !close(targetSecond.moles().getOrDefault(second, 0.0), 2.0)
                    || !close(sourceSecond.moles().getOrDefault(first, 0.0), 4.0)
                    || !close(sourceSecond.moles().getOrDefault(second, 0.0), 2.0)) {
                helper.fail("repeated absorption deducted again target=" + targetSecond
                        + " source=" + sourceSecond);
                return;
            }
            SpongeContent.absorb(level, sponge, spec(0.5, 2));
            ContentCell targetThird = field.cell(sponge);
            ContentCell sourceThird = field.cell(source);
            if (!close(targetThird.totalMoles(), targetFirst.totalMoles())
                    || !close(sourceThird.totalMoles(), sourceFirst.totalMoles())
                    || !close(targetThird.totalMoles() + sourceThird.totalMoles(),
                    before.totalMoles())) {
                helper.fail("third absorption changed total target=" + targetThird
                        + " source=" + sourceThird);
                return;
            }
            Elesora.LOGGER.info("H1Wb sponge repeated absorb source={} target={}",
                    sourceThird, targetThird);
        } finally {
            clear(level, field, sponge, source);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_h1wb_spongeSqueezeOwners")
    public static void squeezeTransfersExactCellAndRejectsWithoutLoss(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        BlockPos pos = helper.absolutePos(CENTER);
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell before = new ContentCell(0.75, Map.of(first, 3.0, second, 1.5), 305.0);
        try {
            level.setBlockAndUpdate(pos, Blocks.WET_SPONGE.defaultBlockState());
            field.put(pos, before);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ModItems.COMPOUND_SAMPLE.get()));
            InteractionResult result = SpongeContent.squeeze(level, pos, player,
                    InteractionHand.MAIN_HAND, spec(1.0, 2));
            ItemStack hand = player.getMainHandItem();
            ContentCell carried = hand.get(ElesoraComponents.CONTENT_CELL.get());
            if (!result.consumesAction() || !field.cell(pos).empty() || carried == null
                    || !close(carried.volume(), before.volume())
                    || !close(carried.moles().getOrDefault(first, 0.0), 3.0)
                    || !close(carried.moles().getOrDefault(second, 0.0), 1.5)
                    || !close(carried.temperature(), before.temperature())
                    || hand.get(ElesoraComponents.COMPOSITION.get()) == null
                    || !level.getBlockState(pos).is(Blocks.SPONGE)) {
                helper.fail("squeeze did not move the exact cell to the carrier: field="
                        + field.cell(pos) + " carried=" + carried + " result=" + result);
                return;
            }
            InteractionResult repeat = SpongeContent.squeeze(level, pos, player,
                    InteractionHand.MAIN_HAND, spec(1.0, 2));
            if (repeat.consumesAction() || !field.cell(pos).empty()
                    || !level.getBlockState(pos).is(Blocks.SPONGE)
                    || hand.get(ElesoraComponents.CONTENT_CELL.get()) != carried) {
                helper.fail("repeated squeeze on empty sponge changed state: " + repeat);
                return;
            }
            ContentCell retained = new ContentCell(0.4, Map.of(first, 2.0), 310.0);
            level.setBlockAndUpdate(pos, Blocks.WET_SPONGE.defaultBlockState());
            field.put(pos, retained);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            InteractionResult rejected = SpongeContent.squeeze(level, pos, player,
                    InteractionHand.MAIN_HAND, spec(1.0, 2));
            ItemStack stick = player.getMainHandItem();
            if (rejected.consumesAction() || !sameCell(field.cell(pos), retained)
                    || !level.getBlockState(pos).is(Blocks.WET_SPONGE)
                    || stick.get(ElesoraComponents.CONTENT_CELL.get()) != null
                    || stick.get(ElesoraComponents.COMPOSITION.get()) != null) {
                helper.fail("squeeze rejection changed owners: field=" + field.cell(pos)
                        + " state=" + level.getBlockState(pos) + " result=" + rejected);
                return;
            }
            ContentCell other = new ContentCell(0.1, Map.of(first, 0.5), 300.0);
            ItemStack occupied = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
            occupied.set(ElesoraComponents.CONTENT_CELL.get(), other);
            occupied.set(ElesoraComponents.COMPOSITION.get(), first);
            player.setItemInHand(InteractionHand.MAIN_HAND, occupied);
            InteractionResult occupiedRejected = SpongeContent.squeeze(level, pos, player,
                    InteractionHand.MAIN_HAND, spec(1.0, 2));
            if (occupiedRejected.consumesAction() || !sameCell(field.cell(pos), retained)
                    || !level.getBlockState(pos).is(Blocks.WET_SPONGE)
                    || occupied.get(ElesoraComponents.CONTENT_CELL.get()) != other
                    || occupied.get(ElesoraComponents.COMPOSITION.get()) != first) {
                helper.fail("occupied carrier squeeze changed owners: field=" + field.cell(pos)
                        + " result=" + occupiedRejected);
                return;
            }
            Elesora.LOGGER.info("H1Wb sponge squeeze source={} carried={} rejected={} occupiedRejected={}",
                    before, carried, rejected, occupiedRejected);
        } finally {
            clear(level, field, pos);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_h1wb_spongeWaterlogged")
    public static void spongeAbsorbsWaterloggedStairsWithoutLosingCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos stairs = sponge.east();
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell before = new ContentCell(0.5, Map.of(first, 3.0, second, 1.0), 310.0);
        try {
            level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
            level.setBlockAndUpdate(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true));
            field.put(sponge, ContentCell.EMPTY);
            field.put(stairs, before);
            SpongeContent.absorb(level, sponge, spec(1.0, 2));
            ContentCell sourceAfter = field.cell(stairs);
            ContentCell targetAfter = field.cell(sponge);
            BlockState stairsAfter = level.getBlockState(stairs);
            if (!sourceAfter.empty()
                    || !stairsAfter.is(Blocks.OAK_STAIRS)
                    || stairsAfter.getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("absorbed waterlogged stairs kept source state: cell=" + sourceAfter
                        + " state=" + stairsAfter);
                return;
            }
            if (!close(targetAfter.volume(), before.volume())
                    || !close(targetAfter.moles().getOrDefault(first, 0.0), 3.0)
                    || !close(targetAfter.moles().getOrDefault(second, 0.0), 1.0)
                    || !close(targetAfter.temperature(), before.temperature())
                    || !level.getBlockState(sponge).is(Blocks.WET_SPONGE)) {
                helper.fail("sponge did not receive the waterlogged cell: " + targetAfter);
                return;
            }
            Elesora.LOGGER.info("H1Wb sponge waterlogged owner source={} target={}",
                    sourceAfter, targetAfter);
        } finally {
            clear(level, field, sponge, stairs);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_h1wb_spongeBreakOwner")
    public static void breakingWetSpongeTransfersCellToLiquidBlock(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        ContentField field = ContentField.get(level);
        BlockPos pos = helper.absolutePos(CENTER);
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell before = new ContentCell(0.75, Map.of(first, 2.25, second, 1.5), 315.0);
        try {
            level.setBlockAndUpdate(pos, Blocks.WET_SPONGE.defaultBlockState());
            field.put(pos, before);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            BlockState afterState = level.getBlockState(pos);
            BlockEntity entity = level.getBlockEntity(pos);
            if (!(afterState.getBlock() instanceof SubstanceLiquidBlock)
                    || !(entity instanceof SubstanceLiquidBlockEntity holder)) {
                helper.fail("breaking wet sponge did not create a liquid owner: state="
                        + afterState + " entity=" + entity);
                return;
            }
            ContentCell after = holder.cell();
            if (!field.cell(pos).empty()
                    || !close(after.volume(), before.volume())
                    || !close(after.moles().getOrDefault(first, 0.0), 2.25)
                    || !close(after.moles().getOrDefault(second, 0.0), 1.5)
                    || !close(after.temperature(), before.temperature())
                    || afterState.getValue(LiquidBlock.LEVEL)
                    != LiquidVolume.toLevel(before.volume())) {
                helper.fail("broken sponge liquid owner mismatch field=" + field.cell(pos)
                        + " holder=" + after + " state=" + afterState);
                return;
            }
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pos.relative(direction);
                if (!field.cell(neighbor).empty()) {
                    helper.fail("broken sponge duplicated content to " + neighbor + ": "
                            + field.cell(neighbor));
                    return;
                }
            }
            Elesora.LOGGER.info("H1Wb sponge break owner holder={} state={}", after, afterState);
        } finally {
            clear(level, field, pos);
        }
        helper.succeed();
    }

    private static AbsorbentSpec spec(double capacity, int radius) {
        return new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                List.of(DRY), capacity, radius, WET, DRY);
    }

    private static boolean close(double first, double second) {
        return Double.isFinite(first) && Double.isFinite(second)
                && Math.abs(first - second) <= 1.0e-9;
    }

    private static boolean sameCell(ContentCell first, ContentCell second) {
        if (!close(first.volume(), second.volume())
                || !close(first.temperature(), second.temperature())
                || first.moles().size() != second.moles().size()) {
            return false;
        }
        for (Map.Entry<CompositionData, Double> entry : first.moles().entrySet()) {
            if (!close(entry.getValue(), second.moles().getOrDefault(entry.getKey(), 0.0))) {
                return false;
            }
        }
        return true;
    }

    private static void clear(ServerLevel level, ContentField field, BlockPos... positions) {
        for (BlockPos pos : positions) {
            field.put(pos, ContentCell.EMPTY);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }
}

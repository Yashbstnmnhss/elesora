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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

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
}

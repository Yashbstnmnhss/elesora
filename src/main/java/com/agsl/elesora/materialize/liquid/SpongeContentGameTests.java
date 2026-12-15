package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class SpongeContentGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final ResourceLocation WET = ResourceLocation.parse("minecraft:wet_sponge");
    private static final ResourceLocation DRY = ResourceLocation.parse("minecraft:sponge");

    private SpongeContentGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void absorptionRoundTripConservesMoles(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east();
        level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
        level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        ContentCell before = new ContentCell(1.0, Map.of(species, 10.0), 300.0);
        ContentField.get(level).put(source, before);
        ContentField.get(level).put(sponge, ContentCell.EMPTY);
        SpongeContent.absorb(level, sponge, new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                List.of(ResourceLocation.parse("minecraft:sponge")), 1.0, 2, WET, DRY));
        double spongeMoles = ContentField.get(level).cell(sponge).totalMoles();
        double sourceMoles = ContentField.get(level).cell(source).totalMoles();
        double total = spongeMoles + sourceMoles;
        if (Math.abs(total - before.totalMoles()) > 1.0e-9) {
            helper.fail("absorption lost moles: " + total + " vs " + before.totalMoles());
            return;
        }
        if (spongeMoles <= 0.0) {
            helper.fail("sponge absorbed nothing");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void multiSpeciesAbsorptionConservesMoles(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east();
        level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
        level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
        CompositionData first = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B3", List.of(new ElementCount(1, 3)));
        ContentCell before = new ContentCell(1.0, Map.of(first, 4.0, second, 6.0), 320.0);
        ContentField.get(level).put(source, before);
        ContentField.get(level).put(sponge, ContentCell.EMPTY);
        SpongeContent.absorb(level, sponge, new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                List.of(ResourceLocation.parse("minecraft:sponge")), 0.5, 2, WET, DRY));
        ContentCell held = ContentField.get(level).cell(sponge);
        double total = held.totalMoles()
                + ContentField.get(level).cell(source).totalMoles();
        if (Math.abs(total - before.totalMoles()) > 1.0e-9) {
            helper.fail("multi-species absorption lost moles: " + total
                    + " vs " + before.totalMoles());
            return;
        }
        if (held.volume() > 0.5 + 1.0e-9 || held.moles().size() != 2) {
            helper.fail("sponge did not take both species within capacity: " + held);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void squeezeAcceptsAnyContentCarrier(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.WET_SPONGE.defaultBlockState());
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        ContentCell cell = new ContentCell(0.5, Map.of(species, 3.0), 300.0);
        ContentField.get(level).put(pos, cell);
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ModItems.COMPOUND_SAMPLE.get()));
        var result = SpongeContent.squeeze(level, pos, player, InteractionHand.MAIN_HAND,
                new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                        List.of(ResourceLocation.parse("minecraft:wet_sponge")), 1.0, 2, WET, DRY));
        if (!result.consumesAction()) {
            helper.fail("squeeze rejected a sample carrier");
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.get(com.agsl.elesora.content.ElesoraComponents.CONTENT_CELL.get()) == null
                && stack.get(com.agsl.elesora.content.ElesoraComponents.COMPOSITION.get()) == null) {
            helper.fail("squeeze did not store content on the carrier");
            return;
        }
        if (!ContentField.get(level).cell(pos).empty()) {
            helper.fail("squeeze left liquid in the sponge");
            return;
        }
        helper.succeed();
    }
}

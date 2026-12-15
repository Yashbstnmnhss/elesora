package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FormMaterializationGameTests {
    private static final List<String> ITEM_FORMS = List.of(
            "raw", "nugget", "dust", "gem", "ingot", "plate", "rod", "brick", "shard");
    private static final List<String> BLOCK_FORMS = List.of(
            "block", "slab", "stairs", "wall", "fence", "fence_gate", "door",
            "trapdoor", "pane", "bars", "pillar", "carpet", "cluster");

    private FormMaterializationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void itemFormsCarryMaterialThroughRoundTrip(GameTestHelper helper) {
        CompositionData material = new CompositionData("X2", List.of(new ElementCount(0, 2)));
        for (String form : ITEM_FORMS) {
            ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form);
            ItemStack stack = FormMaterializer.item(formId, material).orElse(null);
            if (stack == null) {
                helper.fail("item form not materialized: " + form);
                return;
            }
            if (!(stack.getItem() instanceof FormItem item) || !item.formId().equals(formId)) {
                helper.fail("item form identity mismatch: " + form);
                return;
            }
            if (!material.equals(stack.get(ElesoraComponents.COMPOSITION.get()))) {
                helper.fail("item form lost composition: " + form);
                return;
            }
            FormMaterializer.Materialized extracted = FormMaterializer.extract(stack).orElse(null);
            if (extracted == null || !extracted.form().equals(formId) || !extracted.material().equals(material)) {
                helper.fail("item form extract failed: " + form);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void blockFormsSyncCompositionAndDropBack(GameTestHelper helper) {
        CompositionData material = new CompositionData("Y2", List.of(new ElementCount(1, 2)));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos support = pos.below();
        for (String form : BLOCK_FORMS) {
            levelCleanup(helper, pos);
            helper.getLevel().setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
            ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, form);
            ItemStack stack = FormMaterializer.blockItem(formId, material).orElse(null);
            if (stack == null) {
                helper.fail("block form not materialized: " + form);
                return;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
            UseOnContext context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
            stack.getItem().useOn(context);
            Block expected = ModBlocks.formBlock(formId);
            BlockState state = helper.getLevel().getBlockState(pos);
            if (state.getBlock() != expected) {
                helper.fail("block form not placed: " + form + " got " + state.getBlock());
                return;
            }
            if (!(helper.getLevel().getBlockEntity(pos) instanceof FormBlockEntity entity)
                    || !material.equals(entity.composition())) {
                helper.fail("block form composition not synced: " + form);
                return;
            }
            if (form.equals("door")) {
                if (!(helper.getLevel().getBlockEntity(pos.above()) instanceof FormBlockEntity upper)
                        || !material.equals(upper.composition())) {
                    helper.fail("door upper half lost composition");
                    return;
                }
            }
            state.getBlock().playerDestroy(helper.getLevel(), player, pos, state,
                    helper.getLevel().getBlockEntity(pos), ItemStack.EMPTY);
            boolean recovered = false;
            for (ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(pos).inflate(1.5))) {
                FormMaterializer.Materialized extracted = FormMaterializer.extract(drop.getItem()).orElse(null);
                if (extracted != null && extracted.form().equals(formId)
                        && extracted.material().equals(material)) {
                    recovered = true;
                    drop.discard();
                    break;
                }
            }
            if (!recovered) {
                helper.fail("block form drop did not round-trip: " + form);
                return;
            }
            levelCleanup(helper, pos);
        }
        helper.succeed();
    }

    private static void levelCleanup(GameTestHelper helper, BlockPos pos) {
        helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        for (ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(2.0))) {
            drop.discard();
        }
    }
}

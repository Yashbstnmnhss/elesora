package com.agsl.elesora.binding.growth;

import com.agsl.elesora.Elesora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class VanillaFarmingGameTests {
    private VanillaFarmingGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_vanilla_farming_comparison")
    public static void wheatPlantingGrowthAndHarvestMatchVanillaWithoutBreeding(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.GLOWSTONE.defaultBlockState());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        ItemStack seeds = new ItemStack(Items.WHEAT_SEEDS, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, seeds);
        if (!expect(helper, seeds.useOn(context(player, pos)).consumesAction(),
                "vanilla seed placement did not consume")) {
            return;
        }
        if (!expect(helper, level.getBlockState(pos.above()).is(Blocks.WHEAT)
                        && seeds.getCount() == 1,
                "vanilla seed placement did not create wheat or consumed too much")) {
            return;
        }

        ItemStack boneMeal = new ItemStack(Items.BONE_MEAL, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, boneMeal);
        boneMeal.useOn(context(player, pos.above()));
        int age = age(level, pos.above());
        if (!expect(helper, age >= 2 && age <= 7 && boneMeal.getCount() == 2,
                "bone meal did not advance by 2..5 or did not consume exactly one: age=" + age
                        + " left=" + boneMeal.getCount())) {
            return;
        }

        for (int step = 0; step < 8 && age(level, pos.above()) < CropBlock.MAX_AGE; step++) {
            boneMeal.useOn(context(player, pos.above()));
        }
        if (!expect(helper, age(level, pos.above()) == CropBlock.MAX_AGE,
                "bone meal did not reach max age")) {
            return;
        }
        int before = boneMeal.getCount();
        boneMeal.useOn(context(player, pos.above()));
        if (!expect(helper, boneMeal.getCount() == before,
                "bone meal was consumed on a max-age crop")) {
            return;
        }

        int wheatBefore = count(level, pos.above(), Items.WHEAT);
        int seedsBefore = count(level, pos.above(), Items.WHEAT_SEEDS);
        Set<UUID> existing = entities(level, pos.above());
        level.destroyBlock(pos.above(), true, player);
        int wheat = countNew(level, pos.above(), Items.WHEAT, existing);
        int harvestSeeds = countNew(level, pos.above(), Items.WHEAT_SEEDS, existing);
        if (!expect(helper, wheat == 1 && harvestSeeds >= 0 && harvestSeeds <= 3,
                "vanilla wheat harvest drops differ: wheat=" + wheat + " seeds=" + harvestSeeds
                        + " preExistingWheat=" + wheatBefore + " preExistingSeeds=" + seedsBefore)) {
            return;
        }
        helper.succeed();
    }

    private static UseOnContext context(Player player, BlockPos pos) {
        return new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static int age(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof CropBlock crop
                ? crop.getAge(level.getBlockState(pos)) : -1;
    }

    private static int count(ServerLevel level, BlockPos pos, Item item) {
        int total = 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3.0))) {
            if (entity.getItem().is(item)) {
                total += entity.getItem().getCount();
            }
        }
        return total;
    }

    private static Set<UUID> entities(ServerLevel level, BlockPos pos) {
        Set<UUID> result = new HashSet<>();
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3.0))) {
            result.add(entity.getUUID());
        }
        return result;
    }

    private static int countNew(ServerLevel level, BlockPos pos, Item item, Set<UUID> existing) {
        int total = 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3.0))) {
            if (!existing.contains(entity.getUUID()) && entity.getItem().is(item)) {
                total += entity.getItem().getCount();
            }
        }
        return total;
    }

    private static boolean expect(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }
}

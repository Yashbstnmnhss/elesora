package com.agsl.elesora.platform;

import com.agsl.elesora.Elesora;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class VanillaConsumptionGameTests {
    private VanillaConsumptionGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_vanilla_consumption_honey")
    public static void honeyBottleInterruptionKeepsStackAndCompletionReturnsOneShell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        Player interrupted = player(helper);
        ItemStack honey = new ItemStack(Items.HONEY_BOTTLE);
        interrupted.setItemInHand(InteractionHand.MAIN_HAND, honey);
        var use = honey.use(level, interrupted, InteractionHand.MAIN_HAND);
        if (!check(helper, use.getResult().consumesAction() && interrupted.isUsingItem()
                        && interrupted.getUseItem().is(Items.HONEY_BOTTLE),
                "honey bottle did not start the vanilla use")) {
            return;
        }
        interrupted.releaseUsingItem();
        if (!check(helper, !interrupted.isUsingItem()
                        && interrupted.getMainHandItem().is(Items.HONEY_BOTTLE)
                        && interrupted.getMainHandItem().getCount() == 1
                        && count(interrupted, Items.GLASS_BOTTLE) == 0,
                "interruption consumed the stack or returned a shell")) {
            return;
        }

        Player single = player(helper);
        ItemStack singleHoney = new ItemStack(Items.HONEY_BOTTLE);
        single.setItemInHand(InteractionHand.MAIN_HAND, singleHoney);
        singleHoney.use(level, single, InteractionHand.MAIN_HAND);
        completeUsingItem(single);
        if (!check(helper, !single.isUsingItem()
                        && count(single, Items.HONEY_BOTTLE) == 0
                        && count(single, Items.GLASS_BOTTLE) == 1,
                "single honey bottle did not return exactly one shell")) {
            return;
        }

        Player stacked = player(helper);
        ItemStack twoHoney = new ItemStack(Items.HONEY_BOTTLE, 2);
        stacked.setItemInHand(InteractionHand.MAIN_HAND, twoHoney);
        twoHoney.use(level, stacked, InteractionHand.MAIN_HAND);
        completeUsingItem(stacked);
        if (!check(helper, !stacked.isUsingItem()
                        && count(stacked, Items.HONEY_BOTTLE) == 1
                        && count(stacked, Items.GLASS_BOTTLE) == 1,
                "stacked honey use must keep the remaining bottle and add exactly one shell")) {
            return;
        }
        helper.succeed();
    }

    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(10);
        return player;
    }

    private static int count(Player player, Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void completeUsingItem(Player player) {
        try {
            Method method = LivingEntity.class.getDeclaredMethod("completeUsingItem");
            method.setAccessible(true);
            method.invoke(player);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to complete vanilla item use", error);
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }
}

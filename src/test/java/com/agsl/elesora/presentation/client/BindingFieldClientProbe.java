package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=Elesora.MODID,value=Dist.CLIENT)
public final class BindingFieldClientProbe {
    private static int ticks;
    private static int nextAction;
    private static int inputSlot=1;
    private static int sourceSlot=-1;
    private static int stage;
    private static final BlockPos CORAL=new BlockPos(6,150,3);
    private static final BlockPos TABLE=new BlockPos(9,150,3);
    private BindingFieldClientProbe() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var minecraft=Minecraft.getInstance();
        if(!"1".equals(System.getenv("ELESORA_FIELD_CLIENT_SCENE")) || !minecraft.gameDirectory.toPath().toAbsolutePath().normalize().getFileName().toString().startsWith("binding-field-client-")) return;
        if(minecraft.level==null || minecraft.player==null || minecraft.getSingleplayerServer()==null) return;
        ticks++;
        if(ticks>650) { Elesora.LOGGER.error("CLIENT_FIELD_TIMEOUT stage={}",stage);minecraft.stop();return; }
        if(ticks<nextAction) return;
        try {
            if(stage==0) {
                position(minecraft,CORAL,false);stage=1;nextAction=ticks+45;return;
            }
            if(stage==1) {
                minecraft.player.connection.sendCommand("elesora binding look");stage=2;nextAction=ticks+30;return;
            }
            if(stage==2) {
                Screenshot.grab(minecraft.gameDirectory,"field_coral_look.png",minecraft.getMainRenderTarget(),message->{});
                Elesora.LOGGER.info("CLIENT_FIELD_LOOK_SCREENSHOT");position(minecraft,TABLE,true);stage=3;nextAction=ticks+40;return;
            }
            if(stage==3) {
                var hit=new BlockHitResult(Vec3.atCenterOf(TABLE).add(0,0,-0.5),Direction.NORTH,TABLE,false);
                minecraft.gameMode.useItemOn(minecraft.player,InteractionHand.MAIN_HAND,hit);stage=4;nextAction=ticks+15;return;
            }
            if(stage==4) {
                if(!(minecraft.player.containerMenu instanceof CraftingMenu menu)) return;
                sourceSlot=-1;
                for(int i=0;i<menu.slots.size();i++) {
                    var slot=menu.getSlot(i);
                    if(slot.container==minecraft.player.getInventory() && slot.getContainerSlot()==0) sourceSlot=i;
                }
                if(sourceSlot<0 || !menu.getSlot(sourceSlot).getItem().is(Items.GOLD_INGOT)) throw new IllegalStateException("missing plain stack in actual player inventory");
                minecraft.gameMode.handleInventoryMouseClick(menu.containerId,sourceSlot,0,ClickType.PICKUP,minecraft.player);
                stage=5;nextAction=ticks+5;return;
            }
            if(stage==5) {
                if(!(minecraft.player.containerMenu instanceof CraftingMenu menu)) return;
                if(inputSlot<=9) {
                    minecraft.gameMode.handleInventoryMouseClick(menu.containerId,inputSlot++,1,ClickType.PICKUP,minecraft.player);
                    nextAction=ticks+4;return;
                }
                stage=6;nextAction=ticks+15;return;
            }
            if(stage==6) {
                if(!(minecraft.player.containerMenu instanceof CraftingMenu menu)) return;
                var result=menu.getSlot(0).getItem();
                if(!result.is(Items.GOLD_BLOCK) || !result.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) throw new IllegalStateException("native client result has no conserved ledger: "+result);
                Elesora.LOGGER.info("CLIENT_FIELD_CRAFT_RESULT {} ledger={}",result.getItem(),result.get(ElesoraComponents.INGREDIENT_INVENTORY.get()));
                Screenshot.grab(minecraft.gameDirectory,"field_crafting_result.png",minecraft.getMainRenderTarget(),message->{});
                minecraft.gameMode.handleInventoryMouseClick(menu.containerId,0,0,ClickType.PICKUP,minecraft.player);
                stage=7;nextAction=ticks+6;return;
            }
            if(stage==7) {
                if(!(minecraft.player.containerMenu instanceof CraftingMenu menu)) return;
                minecraft.gameMode.handleInventoryMouseClick(menu.containerId,sourceSlot,0,ClickType.PICKUP,minecraft.player);
                stage=8;nextAction=ticks+6;return;
            }
            if(stage==8) {
                minecraft.player.closeContainer();stage=9;nextAction=ticks+20;return;
            }
            if(stage==9) {
                var held=minecraft.player.getMainHandItem();
                if(!held.is(Items.GOLD_BLOCK) || !held.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) throw new IllegalStateException("actual player did not receive ledger-bearing block");
                minecraft.player.connection.sendCommand("elesora binding measure");stage=10;nextAction=ticks+30;return;
            }
            if(stage==10) {
                Screenshot.grab(minecraft.gameDirectory,"field_measurement.png",minecraft.getMainRenderTarget(),message->{});
                Elesora.LOGGER.info("CLIENT_FIELD_MEASUREMENT_SCREENSHOT_SUCCESS");stage=11;nextAction=ticks+20;return;
            }
            if(stage==11)minecraft.stop();
        } catch(RuntimeException error) {
            Elesora.LOGGER.error("CLIENT_FIELD_FAILED stage="+stage,error);minecraft.stop();
        }
    }

    private static void position(Minecraft minecraft,BlockPos target,boolean table) {
        var server=minecraft.getSingleplayerServer();
        var uuid=minecraft.player.getUUID();
        server.execute(()-> {
            var player=server.getPlayerList().getPlayer(uuid);
            if(player==null)return;
            var level=player.serverLevel();
            double x=target.getX()+0.5,z=target.getZ()-1.5;
            level.setBlockAndUpdate(BlockPos.containing(x,148,z),Blocks.STONE.defaultBlockState());
            if(table) {
                level.setBlockAndUpdate(TABLE.below(),Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(TABLE,Blocks.CRAFTING_TABLE.defaultBlockState());
                player.getInventory().clearContent();
                player.getInventory().setItem(0,new ItemStack(Items.GOLD_INGOT,9));
                player.getInventory().selected=0;
                player.inventoryMenu.broadcastChanges();
            }
            player.setGameMode(GameType.SURVIVAL);
            player.teleportTo(level,x,149.0,z,0.0f,0.0f);
            player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(target));
        });
    }
}

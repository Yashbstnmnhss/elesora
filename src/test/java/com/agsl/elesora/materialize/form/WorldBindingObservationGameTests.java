package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.WorldBindingObservation;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class WorldBindingObservationGameTests {
    private WorldBindingObservationGameTests() {}
    private static ResourceLocation id(String name) { return ResourceLocation.parse("elesora:"+name); }

    @GameTest(template="empty",timeoutTicks=180)
    public static void brainCoralWetControlAndDryPrediction(GameTestHelper helper) {
        coralTrial(helper,Blocks.BRAIN_CORAL_BLOCK,Blocks.DEAD_BRAIN_CORAL_BLOCK,"brain");
    }

    @GameTest(template="empty",timeoutTicks=180)
    public static void heldOutTubeCoralWetControlAndDryPrediction(GameTestHelper helper) {
        coralTrial(helper,Blocks.TUBE_CORAL_BLOCK,Blocks.DEAD_TUBE_CORAL_BLOCK,"tube");
    }

    @GameTest(template="empty",timeoutTicks=120)
    public static void nativeSoilPathFarmlandAndCoverRespectSubstrateBoundary(GameTestHelper helper) {
        var level=helper.getLevel();var pos=helper.absolutePos(new BlockPos(2,2,2));var player=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());level.setBlockAndUpdate(pos,Blocks.DIRT.defaultBlockState());
        var dirt=WorldBindingObservation.observe(level,pos).orElseThrow();
        var shovel=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SHOVEL);player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,shovel);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.UP,pos,false);
        shovel.useOn(new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,hit));
        var path=WorldBindingObservation.observe(level,pos).orElseThrow();
        helper.assertTrue(level.getBlockState(pos).is(Blocks.DIRT_PATH) && dirt.identity().orElseThrow().species().equals(path.identity().orElseThrow().species()) && dirt.referenceMass().equals(path.referenceMass()),"native dirt path changed substrate");
        level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(5,()-> {
            helper.assertTrue(level.getBlockState(pos).is(Blocks.DIRT),"path under cover did not revert");level.removeBlock(pos.above(),false);
            var hoe=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HOE);player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,hoe);
            hoe.useOn(new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,hit));
            var farm=WorldBindingObservation.observe(level,pos).orElseThrow();
            helper.assertTrue(level.getBlockState(pos).is(Blocks.FARMLAND) && dirt.identity().orElseThrow().species().equals(farm.identity().orElseThrow().species()) && dirt.referenceMass().equals(farm.referenceMass()),"native farmland changed substrate");
            helper.assertTrue(dirt.ownedInventory().isEmpty() && path.ownedInventory().isEmpty() && farm.ownedInventory().isEmpty(),"native unmeasured terrain invented ownership");
            Elesora.LOGGER.info("cross_system_soil_path_farmland seed={} reference={} mass=UNMEASURED",level.getSeed(),dirt.formula());helper.succeed();
        });
    }

    @GameTest(template="empty",timeoutTicks=120)
    public static void infestedMossyStoneRetainsHostAndActualSilverfishRelease(GameTestHelper helper) {
        var level=helper.getLevel();var pos=helper.absolutePos(new BlockPos(2,2,2));var player=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        level.setBlockAndUpdate(pos,Blocks.INFESTED_MOSSY_STONE_BRICKS.defaultBlockState());
        var before=WorldBindingObservation.observe(level,pos).orElseThrow();
        var host=CompositionStore.identityOf(ResourceLocation.parse("minecraft:mossy_stone_bricks")).orElseThrow();
        helper.assertTrue(before.identity().orElseThrow().species().equals(host.species()) && before.identity().orElseThrow().traits().values().containsKey(id("carried_entity")),"infested host lost substrate or living carrier trait");
        var parts=com.agsl.elesora.binding.PartLedger.slotsOf(ResourceLocation.parse("minecraft:infested_mossy_stone_bricks"));
        helper.assertTrue(parts.contains(ResourceLocation.parse("minecraft:stone_bricks")) && parts.contains(ResourceLocation.parse("minecraft:moss_block")),"infested mossy host lost either base or cover");
        var bounds=new net.minecraft.world.phys.AABB(pos).inflate(1);var old=level.getEntitiesOfClass(net.minecraft.world.entity.monster.Silverfish.class,bounds);
        var state=level.getBlockState(pos);level.removeBlock(pos,false);state.getBlock().playerDestroy(level,player,pos,state,null,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
        var released=level.getEntitiesOfClass(net.minecraft.world.entity.monster.Silverfish.class,bounds).stream().filter(e->!old.contains(e)).toList();
        helper.assertTrue(released.size()==1 && before.ownedInventory().isEmpty(),"native silverfish release missing or fabricated owner");
        Elesora.LOGGER.info("cross_system_infested_moss_host seed={} native_silverfish=1 host_reference={} mass=UNMEASURED",level.getSeed(),before.formula());helper.succeed();
    }

    private static void coralTrial(GameTestHelper helper,Block live,Block dead,String label) {
        var level=helper.getLevel();
        var dry=new BlockPos(1,2,1);
        var wet=new BlockPos(3,2,1);
        var water=new BlockPos(3,2,2);
        helper.setBlock(new BlockPos(2,2,2),Blocks.STONE);
        helper.setBlock(new BlockPos(4,2,2),Blocks.STONE);
        helper.setBlock(new BlockPos(3,2,3),Blocks.STONE);
        helper.setBlock(new BlockPos(3,1,2),Blocks.STONE);
        helper.setBlock(new BlockPos(3,3,2),Blocks.STONE);
        helper.setBlock(wet,live);
        helper.setBlock(water,Blocks.WATER);
        helper.setBlock(dry,live);
        helper.setBlock(dry.below(),Blocks.STONE);
        helper.setBlock(wet.below(),Blocks.STONE);
        helper.assertTrue(level.getBlockTicks().hasScheduledTick(helper.absolutePos(dry),live),"native neighbor update did not schedule dry coral");
        var a=WorldBindingObservation.observe(level,helper.absolutePos(dry)).orElseThrow();
        var b=WorldBindingObservation.observe(level,helper.absolutePos(wet)).orElseThrow();
        helper.assertTrue(a.adjacentWaterFaces()==0 && b.adjacentWaterFaces()>0,"control water exposure incorrect");
        helper.assertTrue(a.bindingFingerprint()!=0L,"witness version cannot be the legacy zero placeholder");
        helper.assertTrue(a.identity().isPresent() && a.identity().equals(b.identity()),"control specimen identity differs");
        var deadId=BuiltInRegistries.ITEM.getKey(dead.asItem());
        BindingIdentity predicted=CompositionStore.identityOf(deadId).orElseThrow();
        var species=id("biological_species");var state=id("processing_state");
        helper.assertTrue(a.identity().orElseThrow().traits().values().get(species).equals(predicted.traits().values().get(species)),
                "dry prediction did not retain biological species");
        Elesora.LOGGER.info("coral_field_trial {} BEFORE_DRY {}",label,WorldBindingObservation.lines(a,true));
        Elesora.LOGGER.info("coral_field_trial {} BEFORE_WET {}",label,WorldBindingObservation.lines(b,true));
        Elesora.LOGGER.info("coral_field_trial {} PREDICTED_DEAD_REFERENCE {}",label,predicted.key());
        helper.runAfterDelay(125,()-> {
            var afterDry=WorldBindingObservation.observe(level,helper.absolutePos(dry)).orElseThrow();
            var afterWet=WorldBindingObservation.observe(level,helper.absolutePos(wet)).orElseThrow();
            helper.assertTrue(helper.getBlockState(dry).is(dead),"native dry coral did not transition");
            helper.assertTrue(helper.getBlockState(wet).is(live) && afterWet.adjacentWaterFaces()>0,"wet control died or lost water");
            helper.assertTrue(afterDry.identity().filter(predicted::equals).isPresent(),"held-out reference prediction contradicted actual block");
            helper.assertTrue(afterWet.identity().equals(b.identity()),"wet specimen identity changed");
            helper.assertTrue(!a.identity().orElseThrow().traits().values().get(state).equals(afterDry.identity().orElseThrow().traits().values().get(state)),
                    "processing state did not change");
            var delta=WorldBindingObservation.referenceDelta(a,afterDry);
            helper.assertTrue(!delta.isEmpty() && delta.values().stream().allMatch(n->n>0),"reference delta acquired atoms or lost no material");
            var basis=WorldMassBasisSavedData.get(level.getServer().overworld()).compatible(ElementTableHolder.get()).orElseThrow().basis();
            Amount predictedLoss=Amount.of(0,1);
            for(var e:delta.entrySet()) predictedLoss=predictedLoss.add(basis.atomMasses().get(e.getKey()).multiply(e.getValue()));
            helper.assertTrue(a.formulaUnitMolarMass().orElseThrow().subtract(afterDry.formulaUnitMolarMass().orElseThrow()).equals(predictedLoss),
                    "formula-unit molar mass difference disagrees with retained atom counts");
            Elesora.LOGGER.info("coral_field_trial {} AFTER_DRY {} reference_atom_delta={} model_molar_delta={}/{}",label,
                    WorldBindingObservation.lines(afterDry,true),delta,predictedLoss.numerator(),predictedLoss.denominator());
            Elesora.LOGGER.info("coral_field_trial {} AFTER_WET {}",label,WorldBindingObservation.lines(afterWet,true));
            helper.succeed();
        });
    }
}

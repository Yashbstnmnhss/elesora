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

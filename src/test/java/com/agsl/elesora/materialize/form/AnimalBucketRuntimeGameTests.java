package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class AnimalBucketRuntimeGameTests {
    private AnimalBucketRuntimeGameTests() {}

    @GameTest(template="empty",timeoutTicks=120) public static void codRoundTrip(GameTestHelper h) { roundTrip(h,EntityType.COD); }
    @GameTest(template="empty",timeoutTicks=120) public static void salmonRoundTrip(GameTestHelper h) { roundTrip(h,EntityType.SALMON); }
    @GameTest(template="empty",timeoutTicks=120) public static void pufferfishRoundTrip(GameTestHelper h) { roundTrip(h,EntityType.PUFFERFISH); }
    @GameTest(template="empty",timeoutTicks=120) public static void tropicalFishRoundTrip(GameTestHelper h) { roundTrip(h,EntityType.TROPICAL_FISH); }
    @GameTest(template="empty",timeoutTicks=120) public static void axolotlRoundTrip(GameTestHelper h) { roundTrip(h,EntityType.AXOLOTL); }
    @GameTest(template="empty",timeoutTicks=120) public static void tadpoleRoundTrip(GameTestHelper h) { roundTrip(h,EntityType.TADPOLE); }

    private static <T extends LivingEntity & Bucketable> void roundTrip(GameTestHelper helper,EntityType<T> type) {
        var level=helper.getLevel();
        var target=new BlockPos(2,1,2);
        helper.setBlock(target,Blocks.STONE);
        var abs=helper.absolutePos(target);
        var capturePos=helper.absolutePos(new BlockPos(1,2,1));
        var mob=type.create(level);
        if(mob==null) { helper.fail("native entity could not be created");return; }
        mob.setPos(capturePos.getX()+0.5,capturePos.getY(),capturePos.getZ()+0.5);
        var name=Component.literal("elesora_field_specimen");
        mob.setCustomName(name);
        mob.setHealth(mob.getMaxHealth()/2.0f);
        float initialHealth=mob.getHealth();
        var expected=mob.getBucketItemStack().getItem();
        level.addFreshEntity(mob);
        var player=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"binding_test"));
        player.getAbilities().instabuild=false;
        try {
        player.setPos(abs.getX()+0.5,abs.getY()+0.5,abs.getZ()-1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WATER_BUCKET));
        var caught=Bucketable.bucketMobPickup(player,InteractionHand.MAIN_HAND,mob);
        var bucket=player.getMainHandItem();
        helper.assertTrue(caught.isPresent() && mob.isRemoved() && bucket.is(expected),"native capture failed or duplicated body");
        if(!bucket.is(expected))return;
        var id=BuiltInRegistries.ITEM.getKey(bucket.getItem());
        var parts=BindingView.capture().partIdentities(id,ContainerView.of(id),false);
        var body=parts.stream().filter(part->part.role().equals("content")).findFirst().orElseThrow().identity().orElseThrow();
        var species=BuiltInRegistries.ENTITY_TYPE.getKey(type);
        helper.assertTrue(new TraitValue.Symbol(species).equals(body.traits().values().get(ResourceLocation.parse("elesora:biological_species")))
                && new TraitValue.Symbol(ResourceLocation.parse("elesora:living")).equals(body.traits().values().get(ResourceLocation.parse("elesora:processing_state"))),
                "actual capture species disagrees with modeled biological body");
        helper.assertTrue(parts.stream().anyMatch(part->part.role().equals("shell") && part.source().equals("minecraft:bucket"))
                && parts.stream().anyMatch(part->part.role().equals("additive_content") && part.phase().orElse("").equals("LIQUID")),"body, water and bucket partitions missing");
        helper.assertTrue(!bucket.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),"individual animal quantity was fabricated");
        player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(abs));
        var released=bucket.getItem().use(level,player,InteractionHand.MAIN_HAND);
        helper.assertTrue(released.getResult().consumesAction() && released.getObject().is(Items.BUCKET),"native release did not return empty shell");
        var candidates=level.getEntities(type,new AABB(abs).inflate(4.0),entity->entity.isAlive());
        helper.assertTrue(candidates.size()==1,"release lost or duplicated native body: "+candidates.size());
        if(candidates.size()!=1)return;
        var animal=candidates.getFirst();
        helper.assertTrue(animal.fromBucket() && name.equals(animal.getCustomName()) && Math.abs(initialHealth-animal.getHealth())<0.01f,
                "release did not preserve actual individual data");
        helper.assertTrue(level.getFluidState(animal.blockPosition()).is(FluidTags.WATER),"released body has no actual water medium");
        Elesora.LOGGER.info("binding animal roundtrip species={} bucket={} health={} water=true quantity=UNMEASURED",species,id,initialHealth);
        helper.succeed();
        } finally {
            player.discard();
        }
    }
}

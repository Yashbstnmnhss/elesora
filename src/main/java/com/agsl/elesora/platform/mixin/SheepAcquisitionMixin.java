package com.agsl.elesora.platform.mixin;
import com.agsl.elesora.materialize.BiologicalAcquisition;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
@Mixin(Sheep.class)
public abstract class SheepAcquisitionMixin {
    @Redirect(method="shear",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/animal/Sheep;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;I)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity elesora$observeShear(Sheep sheep,ItemLike item,int count) {
        var result=sheep.spawnAtLocation(item,count);
        if(result!=null){var copy=result.getItem().copy();BiologicalAcquisition.sheep(sheep,copy);result.setItem(copy);}
        return result;
    }
}

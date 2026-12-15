package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

public class FormBlockEntity extends BlockEntity {
    private static final String COMPOSITION_KEY = "composition";
    private CompositionData composition = CompositionData.EMPTY;

    public FormBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORM.get(), pos, state);
    }

    public CompositionData composition() {
        return composition;
    }

    public void setComposition(CompositionData value) {
        CompositionData next = value == null ? CompositionData.EMPTY : value;
        if (Objects.equals(composition, next)) {
            return;
        }
        composition = next;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        CompositionData incoming = input.get(ElesoraComponents.COMPOSITION.get());
        if (incoming != null && !incoming.empty()) {
            composition = incoming;
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!composition.empty()) {
            CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, composition)
                    .result()
                    .ifPresent(value -> tag.put(COMPOSITION_KEY, value));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        Tag stored = tag.get(COMPOSITION_KEY);
        composition = stored == null ? CompositionData.EMPTY
                : CompositionData.CODEC.parse(NbtOps.INSTANCE, stored)
                .result()
                .orElse(CompositionData.EMPTY);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

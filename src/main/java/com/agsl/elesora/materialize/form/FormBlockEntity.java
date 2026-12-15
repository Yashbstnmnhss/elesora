package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlockEntities;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

public class FormBlockEntity extends BlockEntity {
    private static final String COMPOSITION_KEY = "composition";
    private static final String TEMPERATURE_KEY = "temperature";
    private static final String STRUCTURE_KEY = "structure";
    private CompositionData composition = CompositionData.EMPTY;
    private double temperature = HeatRules.Holder.get().standard();
    private StructureKind structure;
    private double reactionProgress;
    private CompositionData reverseComposition = CompositionData.EMPTY;
    private int reactionDirection;
    private double catalystOccupancy;
    private double catalystIntegrity = 1.0;
    private double diffusionGradientUsed;
    private double phaseChangeProgress;
    private double phaseChangeTarget;

    public FormBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORM.get(), pos, state);
    }

    public CompositionData composition() {
        return composition;
    }

    public double temperature() {
        return temperature;
    }

    public void setComposition(CompositionData value) {
        CompositionData next = value == null ? CompositionData.EMPTY : value;
        if (Objects.equals(composition, next)) {
            return;
        }
        composition = next;
        structure = null;
        reactionProgress = 0.0;
        reverseComposition = CompositionData.EMPTY;
        reactionDirection = 0;
        diffusionGradientUsed = 0.0;
        phaseChangeProgress = 0.0;
        phaseChangeTarget = 0.0;
        setChanged();
        sync();
    }

    public double phaseChangeProgress() {
        return phaseChangeProgress;
    }

    public double phaseChangeTarget() {
        return phaseChangeTarget;
    }

    public void setPhaseChangeState(double progress, double target) {
        double nextProgress = Math.max(0.0, Math.min(1.0, progress));
        double nextTarget = Math.max(0.0, target);
        if (Math.abs(nextProgress - phaseChangeProgress) <= 1.0e-9
                && Math.abs(nextTarget - phaseChangeTarget) <= 1.0e-9) {
            return;
        }
        phaseChangeProgress = nextProgress;
        phaseChangeTarget = nextTarget;
        setChanged();
        sync();
    }

    public StructureKind structure() {
        return structure;
    }

    public double reactionProgress() {
        return reactionProgress;
    }

    public void setReactionProgress(double value) {
        double next = Math.max(0.0, Math.min(1.0, value));
        if (Math.abs(next - reactionProgress) <= 1.0e-9) {
            return;
        }
        reactionProgress = next;
        setChanged();
        sync();
    }

    public CompositionData reverseComposition() {
        return reverseComposition;
    }

    public int reactionDirection() {
        return reactionDirection;
    }

    public double catalystOccupancy() {
        return catalystOccupancy;
    }

    public double catalystIntegrity() {
        return catalystIntegrity;
    }

    public double diffusionGradientUsed() {
        return diffusionGradientUsed;
    }

    public void setCatalystState(double occupancy, double integrity) {
        catalystOccupancy = Math.max(0.0, Math.min(1.0, occupancy));
        catalystIntegrity = Math.max(0.0, Math.min(1.0, integrity));
        setChanged();
        sync();
    }

    public void setDiffusionGradientUsed(double value) {
        double next = Math.max(0.0, value);
        if (Math.abs(next - diffusionGradientUsed) <= 1.0e-9) {
            return;
        }
        diffusionGradientUsed = next;
        setChanged();
        sync();
    }

    public void applyReaction(CompositionData product, CompositionData previous, int direction) {
        composition = product == null ? CompositionData.EMPTY : product;
        reverseComposition = previous == null ? CompositionData.EMPTY : previous;
        reactionDirection = direction;
        reactionProgress = 0.0;
        diffusionGradientUsed = 0.0;
        setChanged();
        sync();
    }

    public void setStructure(StructureKind value) {
        if (structure == value) {
            return;
        }
        structure = value;
        setChanged();
        sync();
    }

    public void setTemperature(double value) {
        double next = HeatRules.Holder.get().clamp(value);
        if (Math.abs(temperature - next) <= 1.0e-9) {
            return;
        }
        temperature = next;
        setChanged();
        sync();
    }

    private void sync() {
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
        }
        HeatData heat = input.get(ElesoraComponents.HEAT.get());
        if (heat != null) {
            temperature = HeatRules.Holder.get().clamp(heat.temperature());
        }
        FormStructure processed = input.get(ElesoraComponents.STRUCTURE.get());
        if (processed != null) {
            structure = processed.kind();
        }
        if ((incoming != null && !incoming.empty()) || heat != null || processed != null) {
            setChanged();
            sync();
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            FormBlockIndex.add(server, worldPosition);
            reconcileArchive(server);
        }
    }

    private void reconcileArchive(ServerLevel server) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double expected = FormHeat.capacity(table, this) * temperature;
        if (Math.abs(FormBlockArchive.heatAt(server, worldPosition) - expected) > 1.0e-6) {
            FormBlockArchive.update(server, worldPosition, expected);
        }
    }

    private void archiveHeat(ServerLevel server) {
        FormBlockIndex.add(server, worldPosition);
        ElementTable table = ElementTableHolder.get();
        double heat = table == null ? 0.0 : FormHeat.capacity(table, this) * temperature;
        FormBlockArchive.update(server, worldPosition, heat);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel server) {
            archiveHeat(server);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) {
            FormBlockIndex.remove(server, worldPosition);
        }
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!composition.empty()) {
            CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, composition)
                    .result()
                    .ifPresent(value -> tag.put(COMPOSITION_KEY, value));
        }
        if (Math.abs(temperature - HeatRules.Holder.get().standard()) > 1.0e-6) {
            tag.putDouble(TEMPERATURE_KEY, temperature);
        }
        if (structure != null) {
            tag.putString(STRUCTURE_KEY, structure.name());
        }
        if (reactionProgress > 1.0e-9) {
            tag.putDouble("reaction_progress", reactionProgress);
        }
        if (!reverseComposition.empty()) {
            CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, reverseComposition)
                    .result()
                    .ifPresent(value -> tag.put("reverse_composition", value));
        }
        if (reactionDirection != 0) {
            tag.putInt("reaction_direction", reactionDirection);
        }
        if (catalystOccupancy > 1.0e-9) {
            tag.putDouble("catalyst_occupancy", catalystOccupancy);
        }
        if (Math.abs(catalystIntegrity - 1.0) > 1.0e-9) {
            tag.putDouble("catalyst_integrity", catalystIntegrity);
        }
        if (diffusionGradientUsed > 1.0e-9) {
            tag.putDouble("diffusion_gradient_used", diffusionGradientUsed);
        }
        if (phaseChangeProgress > 1.0e-9) {
            tag.putDouble("phase_change_progress", phaseChangeProgress);
            tag.putDouble("phase_change_target", phaseChangeTarget);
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
        temperature = tag.contains(TEMPERATURE_KEY)
                ? HeatRules.Holder.get().clamp(tag.getDouble(TEMPERATURE_KEY))
                : HeatRules.Holder.get().standard();
        structure = parseStructure(tag.getString(STRUCTURE_KEY));
        reactionProgress = Math.max(0.0, Math.min(1.0, tag.getDouble("reaction_progress")));
        Tag reverse = tag.get("reverse_composition");
        reverseComposition = reverse == null ? CompositionData.EMPTY
                : CompositionData.CODEC.parse(NbtOps.INSTANCE, reverse).result()
                .orElse(CompositionData.EMPTY);
        reactionDirection = tag.getInt("reaction_direction");
        catalystOccupancy = Math.max(0.0, Math.min(1.0, tag.getDouble("catalyst_occupancy")));
        catalystIntegrity = tag.contains("catalyst_integrity")
                ? Math.max(0.0, Math.min(1.0, tag.getDouble("catalyst_integrity")))
                : 1.0;
        diffusionGradientUsed = Math.max(0.0, tag.getDouble("diffusion_gradient_used"));
        phaseChangeProgress = Math.max(0.0, Math.min(1.0, tag.getDouble("phase_change_progress")));
        phaseChangeTarget = Math.max(0.0, tag.getDouble("phase_change_target"));
    }

    private static StructureKind parseStructure(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return StructureKind.valueOf(value);
        } catch (IllegalArgumentException error) {
            return null;
        }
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

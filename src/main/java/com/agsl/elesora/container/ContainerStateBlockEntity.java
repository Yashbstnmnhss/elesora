package com.agsl.elesora.container;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModBlockEntities;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class ContainerStateBlockEntity extends BlockEntity {
    private static final String SPACE_KEY = "space";
    private static final String CELL_KEY = "cell";

    private String spaceId = "";
    private ContentCell cell = ContentCell.EMPTY;
    private final CarrierTransferPhases.Guard carrierGuard = new CarrierTransferPhases.Guard();

    CarrierTransferPhases.Guard carrierGuard() {
        return carrierGuard;
    }

    void publishCarrierChange(ServerLevel server) {
        sync(server);
    }

    public ContainerStateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTAINER_STATE.get(), pos, state);
    }

    public String spaceId() {
        return ensureSpace();
    }

    public ContentCell cell() {
        ensureSpace();
        restoreIfEmpty();
        return cell;
    }

    public double capacity() {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock());
        return ContainerRulesHolder.get().capacityOf(id);
    }

    private String ensureSpace() {
        if ((spaceId == null || spaceId.isEmpty()) && level instanceof ServerLevel) {
            spaceId = ContainerSpace.of(worldPosition);
        }
        return spaceId;
    }

    private void restoreIfEmpty() {
        if (cell.empty() && level instanceof ServerLevel server) {
            ContentCell restored = ContainerStateSavedData.get(server).state(ensureSpace());
            if (!restored.empty()) {
                cell = restored;
                ContentField.get(server).put(worldPosition, restored);
                LiquidFieldManager.sync(server, worldPosition);
            }
        }
    }

    public void setCell(ContentCell next) {
        if (level == null || level.isClientSide) {
            return;
        }
        String id = ensureSpace();
        restoreIfEmpty();
        cell = next == null ? ContentCell.EMPTY : next;
        if (level instanceof ServerLevel server) {
            ContainerStateSavedData.get(server).put(id, cell);
            if (!carrierGuard.active()) {
                sync(server);
            }
        }
    }

    public ContentCell.Transfer add(CompositionData species, double moles, double volume) {
        ContentCell.Transfer transfer = cell.add(species, moles, volume, capacity());
        if (transfer.cell() != cell) {
            setCell(transfer.cell());
        }
        return transfer;
    }

    public ThermoSystem thermoSystem(Ambient ambient) {
        ContainerKind kind = ContainerResolver.resolve(getBlockState()).orElse(ContainerKind.BARREL);
        ThermoSystem system = ContainerResolver.systemFor(kind, ambient);
        system.setTemperature(cell().temperature());
        return system;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        ContainerStateSavedData data = ContainerStateSavedData.get(server);
        String current = ContainerSpace.of(worldPosition);
        ContainerSpace.Scan scan = ContainerSpace.scan(server, worldPosition, spaceId);
        if (scan == ContainerSpace.Scan.FAILED) {
            if (!spaceId.isEmpty()) {
                data.remove(spaceId);
                ContainerSpace.warn("container state discarded after failed re-scan: " + spaceId);
            }
            spaceId = current;
            cell = ContentCell.EMPTY;
            data.publish();
            ContentField.get(server).put(worldPosition, ContentCell.EMPTY);
            LiquidFieldManager.sync(server, worldPosition);
            return;
        }
        spaceId = current;
        cell = data.state(current);
        data.publish();
        ContentField.get(server).put(worldPosition, cell);
        LiquidFieldManager.sync(server, worldPosition);
        sync(server);
    }

    private void sync(ServerLevel server) {
        setChanged();
        server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        Packet<ClientGamePacketListener> update = ClientboundBlockEntityDataPacket.create(this);
        for (var player : server.getServer().getPlayerList().getPlayers()) {
            if (player.level() == server
                    && player.blockPosition().distSqr(worldPosition) < 128.0 * 128.0) {
                player.connection.send(update);
            }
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

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        String id = ensureSpace();
        if (!id.isEmpty()) {
            tag.putString(SPACE_KEY, id);
        }
        if (!cell.empty()) {
            tag.put(CELL_KEY, ContentField.writeCell(cell));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        spaceId = tag.getString(SPACE_KEY);
        cell = tag.contains(CELL_KEY)
                ? ContentField.readCell(tag.getCompound(CELL_KEY))
                : ContentCell.EMPTY;
    }
}

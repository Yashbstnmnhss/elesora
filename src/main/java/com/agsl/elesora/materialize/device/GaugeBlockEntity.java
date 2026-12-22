package com.agsl.elesora.materialize.device;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.util.Locale;
import java.util.List;

/**
 * Measures one field value and exposes it as an 8-step (or 5-step) {@code tier}. The tier lives
 * in the block state, so the multipart blockstate swaps the dial texture frame with no custom
 * rendering code.
 */
public abstract class GaugeBlockEntity extends BlockEntity {
    public static final int TIERS = 5;
    private static final int UPDATE_INTERVAL = 20;
    private static final Logger LOGGER = LogUtils.getLogger();

    protected double reading;
    private int timer;

    protected GaugeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GaugeBlockEntity gauge) {
        if (level.isClientSide) {
            return;
        }
        gauge.timer--;
        if (gauge.timer > 0) {
            return;
        }
        gauge.timer = UPDATE_INTERVAL;
        gauge.reading = gauge.read(level, pos);
        int next = Math.max(0, Math.min(TIERS - 1, (int) Math.floor(gauge.fraction() * TIERS)));
        if (state.getValue(GaugeBlock.TIER) != next) {
            level.setBlock(pos, state.setValue(GaugeBlock.TIER, next), Block.UPDATE_ALL);
            LOGGER.info("gauge {} tier {} -> {} ({})", pos, state.getValue(GaugeBlock.TIER), next,
                    gauge.describe().getString());
        }
        gauge.setChanged();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("reading", reading);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener>
    getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public double fraction() {
        double span = max() - min();
        if (span <= 0.0) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (reading - min()) / span));
    }

    public int tier() {
        return Math.max(0, Math.min(TIERS - 1, (int) Math.floor(fraction() * TIERS)));
    }

    public double reading() {
        return reading;
    }

    protected abstract double read(Level level, BlockPos pos);

    protected abstract double min();

    protected abstract double max();

    public abstract Component describe();

    public abstract Component label();

    public abstract Component value();

    public List<Component> details() {
        return List.of();
    }

    public abstract String icon();

    protected String tierText() {
        return String.format(Locale.ROOT, "%d/%d", tier() + 1, TIERS);
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("reading", reading);
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        reading = tag.getDouble("reading");
    }
}

package com.agsl.elesora.materialize.form;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Explosion;
import net.neoforged.neoforge.event.EventHooks;

import java.util.HashSet;
import java.util.Set;

public final class FormBlockBehavior {
    private static final ThreadLocal<Set<Long>> VISITING = ThreadLocal.withInitial(HashSet::new);
    private FormBlockBehavior() {
    }

    public static FormProperties properties(BlockState state, BlockGetter level, BlockPos pos) {
        if (level == null || pos == null || !(state.getBlock() instanceof FormBlock form)) {
            return null;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof FormBlockEntity entity) || entity.composition().empty()) {
            return null;
        }
        return FormProperties.of(form.formId(), entity.composition(), entity.structure());
    }

    public static float destroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        FormProperties properties = properties(state, level, pos);
        float hardness = properties == null ? state.getDestroySpeed(level, pos) : (float) properties.hardness();
        if (hardness == -1.0F) {
            return 0.0F;
        }
        int harvest = EventHooks.doPlayerHarvestCheck(player, state, level, pos) ? 30 : 100;
        return player.getDigSpeed(state, pos) / hardness / (float) harvest;
    }

    public static float explosionResistance(BlockState state, BlockGetter level, BlockPos pos, float fallback) {
        FormProperties properties = properties(state, level, pos);
        return properties == null ? fallback : (float) properties.blastResistance();
    }

    public static float friction(BlockState state, LevelReader level, BlockPos pos, float fallback) {
        FormProperties properties = properties(state, level, pos);
        return properties == null ? fallback : (float) properties.friction();
    }

    public static SoundType sound(BlockState state, LevelReader level, BlockPos pos, SoundType fallback) {
        FormProperties properties = properties(state, level, pos);
        if (properties == null) {
            return fallback;
        }
        return new SoundType((float) properties.soundVolume(), (float) properties.soundPitch(),
                fallback.getBreakSound(), fallback.getStepSound(), fallback.getPlaceSound(),
                fallback.getHitSound(), fallback.getFallSound());
    }

    public static int light(BlockState state, int fallback, BlockGetter level, BlockPos pos) {
        FormProperties properties = properties(state, level, pos);
        return properties == null ? fallback : properties.light();
    }

    public static boolean hasMaterial(BlockGetter level, BlockPos pos) {
        return level != null && pos != null && level.getBlockEntity(pos) instanceof FormBlockEntity entity
                && !entity.composition().empty();
    }

    public static MutableComponent name(ResourceLocation formId) {
        return name(formId, FormLabel.DEFAULT);
    }

    public static MutableComponent name(ResourceLocation formId, FormLabel.Resolver naming) {
        return naming.form(formId);
    }

    public static boolean isSignalSource(BlockState state) {
        return true;
    }

    public static int signal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (level == null || pos == null) {
            return 0;
        }
        Set<Long> visiting = VISITING.get();
        long key = pos.asLong();
        if (!visiting.add(key)) {
            return 0;
        }
        try {
            FormProperties properties = properties(state, level, pos);
            if (properties == null || !FormElectrical.conductive(properties)) {
                return 0;
            }
            int input = 0;
            for (Direction neighborDirection : Direction.values()) {
                BlockPos other = pos.relative(neighborDirection);
                BlockState otherState = level.getBlockState(other);
                int neighborSignal;
                if (otherState.getBlock() instanceof FormBlock) {
                    neighborSignal = signal(otherState, level, other,
                            neighborDirection.getOpposite());
                } else {
                    neighborSignal = otherState.getSignal(level, other,
                            neighborDirection.getOpposite());
                }
                input = Math.max(input, neighborSignal);
            }
            return FormElectrical.transmit(properties, input);
        } finally {
            visiting.remove(key);
            if (visiting.isEmpty()) {
                VISITING.remove();
            }
        }
    }

    public static void neighborChanged(BlockState state, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        FormProperties properties = properties(state, level, pos);
        if (properties == null || !FormExplosive.explosive(properties)) {
            return;
        }
        if (server.hasNeighborSignal(pos)) {
            FormExplosive.detonate(server, pos);
        }
    }
}

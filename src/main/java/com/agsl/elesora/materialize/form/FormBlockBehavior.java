package com.agsl.elesora.materialize.form;

import com.agsl.elesora.presentation.text.FormNames;
import net.minecraft.core.BlockPos;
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

public final class FormBlockBehavior {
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
        return FormNames.form(formId);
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

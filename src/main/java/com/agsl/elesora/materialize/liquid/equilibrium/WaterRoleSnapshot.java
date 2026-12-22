package com.agsl.elesora.materialize.liquid.equilibrium;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record WaterRoleSnapshot(WaterRoleResolver.Candidate primary,
                                List<WaterRoleResolver.Candidate> additional) {
    public static final Codec<WaterRoleSnapshot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            WaterRoleResolver.Candidate.CODEC.fieldOf("primary")
                    .forGetter(WaterRoleSnapshot::primary),
            WaterRoleResolver.Candidate.CODEC.listOf().optionalFieldOf("additional", List.of())
                    .forGetter(WaterRoleSnapshot::additional)
    ).apply(instance, WaterRoleSnapshot::new));

    public WaterRoleSnapshot {
        if (primary == null) {
            throw new IllegalArgumentException("Water role snapshot requires primary");
        }
        additional = List.copyOf(additional == null ? List.of() : additional);
    }

    public static WaterRoleSnapshot of(WaterRoleResolver.Resolution resolution) {
        return new WaterRoleSnapshot(resolution.primary(), resolution.additional());
    }

    public WaterRoleResolver.Resolution resolution() {
        return new WaterRoleResolver.Resolution(primary, additional);
    }
}

package com.agsl.elesora.binding;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ContributionFile(List<ContributionSpec> contributions) {
    public static final Codec<ContributionFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ContributionSpec.CODEC.listOf().fieldOf("contributions")
                    .forGetter(ContributionFile::contributions)
    ).apply(instance, ContributionFile::new));
}

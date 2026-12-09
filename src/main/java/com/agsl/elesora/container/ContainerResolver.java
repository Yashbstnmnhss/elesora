package com.agsl.elesora.container;

import java.util.Map;
import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class ContainerResolver {
    private static final Map<String, ContainerKind> BY_NAME = Map.ofEntries(
            Map.entry("furnace", ContainerKind.FURNACE),
            Map.entry("blast_furnace", ContainerKind.BLAST_FURNACE),
            Map.entry("smoker", ContainerKind.SMOKER),
            Map.entry("cauldron", ContainerKind.CAULDRON),
            Map.entry("brewing_stand", ContainerKind.BREWING_STAND),
            Map.entry("anvil", ContainerKind.ANVIL),
            Map.entry("chipped_anvil", ContainerKind.ANVIL),
            Map.entry("damaged_anvil", ContainerKind.ANVIL),
            Map.entry("barrel", ContainerKind.BARREL),
            Map.entry("composter", ContainerKind.COMPOSTER),
            Map.entry("campfire", ContainerKind.CAMPFIRE),
            Map.entry("soul_campfire", ContainerKind.CAMPFIRE)
    );

    private ContainerResolver() {
    }

    public static Optional<ContainerKind> resolve(String blockName) {
        return Optional.ofNullable(BY_NAME.get(blockName));
    }

    public static Optional<ContainerKind> resolve(BlockState state) {
        return resolve(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
    }

    public static Optional<ContainerKind> resolve(Block block) {
        return resolve(BuiltInRegistries.BLOCK.getKey(block).getPath());
    }

    public static ThermoSystem systemFor(ContainerKind kind, Ambient ambient) {
        return new ThermoSystem(kind.massBoundary(), kind.thermalBoundary(),
                ambient.temperature() * kind.temperatureFactor(), ambient.pressure(), 8);
    }

    public static ThermoSystem reactorSystem(Enclosure enclosure, Ambient ambient, ThermalBoundary thermal) {
        Boundary boundary = enclosure.sealed() ? Boundary.SEALED : Boundary.SEMI;
        return new ThermoSystem(boundary, thermal, ambient.temperature(), ambient.pressure(), enclosure.volume());
    }
}

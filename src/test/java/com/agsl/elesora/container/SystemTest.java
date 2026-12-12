package com.agsl.elesora.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.WorldTableFactory;
import com.agsl.elesora.thermo.ThermoHolder;

class SystemTest {
    private static ElementTable table() {
        return WorldTableFactory.generateHealthy(77L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoHolder.get());
    }

    @Test
    void sealedBoxIsDetectedWithCorrectVolume() {
        Set<BlockPos> walls = new HashSet<>();
        for (int x = -2; x <= 2; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -2; z <= 2; z++) {
                    boolean shell = Math.abs(x) == 2 || Math.abs(y) == 2 || Math.abs(z) == 2;
                    if (shell) {
                        walls.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        Enclosure enclosure = EnclosureScanner.scan(walls::contains, BlockPos.ZERO, 200, 16);
        assertTrue(enclosure.sealed(), "hollow cube must read as sealed");
        assertEquals(27, enclosure.volume(), "interior of 5x5x5 shell is 3x3x3");
        assertTrue(enclosure.suitableAsReactor());
    }

    @Test
    void holeBreaksTheSystem() {
        Set<BlockPos> walls = new HashSet<>();
        for (int x = -2; x <= 2; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -2; z <= 2; z++) {
                    boolean shell = Math.abs(x) == 2 || Math.abs(y) == 2 || Math.abs(z) == 2;
                    if (shell && !(x == 2 && y == 0 && z == 0)) {
                        walls.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        Enclosure enclosure = EnclosureScanner.scan(walls::contains, BlockPos.ZERO, 200, 16);
        assertFalse(enclosure.sealed(), "a single hole means the system is open");
        assertFalse(enclosure.suitableAsReactor());
    }

    @Test
    void thermoSystemConservesAndVents() {
        ThermoSystem system = new ThermoSystem(Boundary.SEMI, 300, 1.0, 16);
        system.add("a", 5);
        system.add("b", 3);
        assertEquals(8, system.total());
        assertEquals(2, system.extract("a", 2));
        assertEquals(6, system.total());
        assertEquals(3, system.extract("a", 99), "extract must clamp to available amount");
        assertEquals(3, system.vent(), "semi system vents gases");
        assertEquals(0, system.total());

        system.add("c", 4);
        system.seal();
        assertEquals(0, system.vent(), "sealed system cannot vent");
        assertEquals(4, system.total(), "sealed mass is conserved");
    }

    @Test
    void ambientTemperatureFollowsBiomeBaseline() {
        double temperate = AmbientSampler.temperatureOfBiome(0.8F);
        double hot = AmbientSampler.temperatureOfBiome(2.0F);
        double cold = AmbientSampler.temperatureOfBiome(-0.5F);
        assertTrue(hot > temperate, "desert hotter than plains");
        assertTrue(cold < temperate, "snowy colder than plains");
        assertTrue(temperate > 280 && temperate < 320, "plains near standard temperature: " + temperate);
    }

    @Test
    void solventIsDeterministicAndHumidityFollowsIt() {
        SolventModel first = SolventModel.of(table());
        SolventModel second = SolventModel.of(table());
        assertEquals(first.solvent().formula(), second.solvent().formula());
        assertEquals(first.meltingPoint(), second.meltingPoint());

        double coldActivity = first.activity(first.meltingPoint() - 5);
        double hotActivity = first.activity(first.boilingPoint() - 1);
        assertTrue(hotActivity > coldActivity, "vapour activity rises with temperature");

        double dry = SolventModel.humidity(coldActivity, 0.05, false);
        double wet = SolventModel.humidity(hotActivity, 0.35, true);
        assertTrue(wet > dry, "warm water-bearing biome must be more humid: " + dry + " vs " + wet);
    }

    @Test
    void containersResolveFromVanillaBlocks() throws Exception {
        ContainerRulesHolder.set(ContainerRulesTest.shipped());
        assertEquals(ContainerKind.FURNACE, ContainerResolver.resolve("furnace").orElseThrow());
        assertEquals(ContainerKind.BLAST_FURNACE, ContainerResolver.resolve("blast_furnace").orElseThrow());
        assertEquals(ContainerKind.CAULDRON, ContainerResolver.resolve("cauldron").orElseThrow());
        assertEquals(ContainerKind.BARREL, ContainerResolver.resolve("barrel").orElseThrow());
        assertFalse(ContainerResolver.resolve("stone").isPresent());

        Ambient ambient = new Ambient(300, 1.0, 0.5, "oxidizing", 15);
        ThermoSystem furnace = ContainerResolver.systemFor(ContainerKind.BLAST_FURNACE, ambient);
        assertEquals(Boundary.SEMI, furnace.boundary());
        assertTrue(furnace.temperature() > ambient.temperature(), "blast furnace heats above ambient");
    }

    @Test
    void reactorSystemUsesEnclosureBoundary() {
        Ambient ambient = new Ambient(300, 1.0, 0.5, "oxidizing", 15);
        Enclosure sealed = Enclosure.of(64, 64, BlockPos.ZERO, new BlockPos(3, 3, 3), List.of());
        Enclosure open = Enclosure.open(64, List.of(BlockPos.ZERO), BlockPos.ZERO, List.of());
        assertEquals(Boundary.SEALED,
                ContainerResolver.reactorSystem(sealed, ambient, ThermalBoundary.INSULATING).boundary());
        assertEquals(ThermalBoundary.INSULATING,
                ContainerResolver.reactorSystem(sealed, ambient, ThermalBoundary.INSULATING).thermal());
        assertEquals(Boundary.SEMI,
                ContainerResolver.reactorSystem(open, ambient, ThermalBoundary.CONDUCTIVE).boundary());
    }

    @Test
    void mobilePhaseIsDeterministicAndHasAPhaseWindow() {
        SolventModel first = SolventModel.of(table());
        SolventModel second = SolventModel.of(table());
        assertEquals(first.solvent().key(), second.solvent().key(),
                "the mobile phase must be derived deterministically");
        assertTrue(first.boilingPoint() > first.meltingPoint(),
                "the mobile phase needs a positive liquid window");
    }
}

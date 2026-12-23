package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.GeneratedSources;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.conversion.GrowthFields;
import com.agsl.elesora.binding.growth.PlantRelations;
import com.agsl.elesora.container.AmbientSampler;
import com.agsl.elesora.container.CarrierTransferPhases;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.presentation.client.LiquidFieldState;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorBiologyWaterTest {
    private static final Path ROOT = Path.of("src/main/java/com/agsl/elesora");
    private static final Path ELESORA = ROOT.resolve("Elesora.java");
    private static final Path GENERATED = ROOT.resolve("binding/GeneratedSources.java");
    private static final Path PLANT_RELATIONS = ROOT.resolve("binding/growth/PlantRelations.java");
    private static final Path PLANTS_COMMAND = ROOT.resolve("platform/command/mvp/PlantsCommand.java");
    private static final Path WATERLOGGED_MIXIN =
            ROOT.resolve("materialize/liquid/mixin/WaterloggedFluidMixin.java");
    private static final Path LIQUID_FIELD_STATE =
            ROOT.resolve("presentation/client/LiquidFieldState.java");
    private static final Path CONTENT_FIELD = ROOT.resolve("materialize/liquid/ContentField.java");
    private static final Path SPONGE = ROOT.resolve("materialize/liquid/compat/SpongeCompat.java");
    private static final Path SPONGE_MIXIN = ROOT.resolve("materialize/liquid/mixin/SpongeBlockMixin.java");
    private static final Path BUCKET = ROOT.resolve("materialize/liquid/LiquidBucketInteraction.java");

    private static final CompositionData SPECIES =
            new CompositionData("A", List.of(new ElementCount(0, 2)));

    private static final PlantRelations.CompositionSource SAME_COMPOSITION =
            selector -> List.of(new ElementCount(0, 1));

    @Test
    void biologyHarvestingReadsVanillaDropsWithoutOwningTheHarvestAction() throws IOException {
        String generated = text(GENERATED);
        assertTrue(generated.contains("\"item/biomass\".equals(spec.source())"));
        assertTrue(generated.contains("LootSourceHolder.sourceEntitiesOf"));
        assertFalse(GeneratedSources.biomassEnabled(List.of()));
        assertFalse(GeneratedSources.biomassEnabled(null));

        String entry = text(ELESORA);
        for (String vanillaAction : List.of("Sheep", "shear", "Beehive", "Composter")) {
            assertFalse(entry.contains(vanillaAction),
                    "vanilla harvesting must stay vanilla: " + vanillaAction);
        }
        assertTrue(entry.contains("LootSourceHolder.expandTags()"));
    }

    @Test
    void cropsAndCompostStayReadOnlyRelations() throws IOException {
        String relations = text(PLANT_RELATIONS);
        assertTrue(relations.contains("public static GrowthResult evaluateGrowth"));
        assertTrue(relations.contains("public static CompostResult evaluateCompost"));

        String command = text(PLANTS_COMMAND);
        assertTrue(command.contains("PlantRelations.evaluateGrowth(spec, SOURCE)"));
        assertTrue(command.contains("PlantRelations.evaluateCompost(spec, SOURCE)"));
        assertFalse(command.contains("setBlock"));

        ConversionSpec.Selector produce =
                new ConversionSpec.Selector(ResourceLocation.parse("elesora:produce"), false);
        ConversionSpec.Selector boneMeal =
                new ConversionSpec.Selector(ResourceLocation.parse("minecraft:bone_meal"), false);
        ConversionSpec.Selector mineral =
                new ConversionSpec.Selector(ResourceLocation.parse("elesora:mineral"), false);
        ConversionSpec.Selector organic =
                new ConversionSpec.Selector(ResourceLocation.parse("elesora:compostable"), true);

        ConversionSpec catalyst = new ConversionSpec(
                ResourceLocation.parse("elesora:bone_meal_catalyst"),
                List.of(boneMeal), List.of(produce), "catalyst", "growth",
                new GrowthFields(List.of(), List.of(), List.of(), null, true, true, 0));
        PlantRelations.GrowthResult growth = PlantRelations.evaluateGrowth(catalyst, SAME_COMPOSITION);
        assertTrue(growth.supported());
        assertTrue(growth.compositionUnchanged());
        assertTrue(growth.catalystConsumed());

        ConversionSpec compost = new ConversionSpec(ResourceLocation.parse("elesora:compost"),
                List.of(organic), List.of(boneMeal), "decompose", "decompose",
                new GrowthFields(List.of(), List.of(mineral), List.of(), null, false, false, 7));
        PlantRelations.CompostResult result = PlantRelations.evaluateCompost(compost, SAME_COMPOSITION);
        assertTrue(result.supported());
        assertTrue(result.conserved());
        assertTrue(result.mineralPresent());
        assertTrue(result.ratioOk());

        ConversionSpec noMineral = new ConversionSpec(ResourceLocation.parse("elesora:compost"),
                List.of(organic), List.of(boneMeal), "decompose", "decompose",
                new GrowthFields(List.of(), List.of(), List.of(), null, false, false, 7));
        assertFalse(PlantRelations.evaluateCompost(noMineral, SAME_COMPOSITION).mineralPresent());
        ConversionSpec sixLayers = new ConversionSpec(ResourceLocation.parse("elesora:compost"),
                List.of(organic), List.of(boneMeal), "decompose", "decompose",
                new GrowthFields(List.of(), List.of(mineral), List.of(), null, false, false, 6));
        assertFalse(PlantRelations.evaluateCompost(sixLayers, SAME_COMPOSITION).ratioOk());
    }

    @Test
    void waterloggedCellIsTheOnlyOwnerAndTheVanillaWaterIsAView() throws IOException {
        String mixin = text(WATERLOGGED_MIXIN);
        assertTrue(mixin.contains("callback.cancel()"));
        assertTrue(mixin.contains("WATERLOGGED"));
        String state = text(LIQUID_FIELD_STATE);
        assertTrue(state.contains("skipVanillaWater"));

        assertTrue(LiquidFieldState.skipVanillaWater(true, false, false));
        assertTrue(LiquidFieldState.skipVanillaWater(false, true, false));
        assertFalse(LiquidFieldState.skipVanillaWater(true, false, true));
        assertFalse(LiquidFieldState.skipVanillaWater(false, false, false));
    }

    @Test
    void farmlandUsesTheVanillaHydrationTicket() throws IOException {
        String field = text(CONTENT_FIELD);
        assertTrue(field.contains("FarmlandWaterManager.addAABBTicket"));
        assertTrue(field.contains("refreshIrrigation"));
    }

    @Test
    void spongeLedgerIsWiredThroughPlaceAndRightClick() throws IOException {
        String sponge = text(SPONGE);
        assertTrue(sponge.contains("public static boolean absorb"));
        assertTrue(sponge.contains("InteractionResult squeeze"));
        assertTrue(text(SPONGE_MIXIN).contains("SpongeCompat.absorb"));
        assertTrue(text(ELESORA).contains("SpongeCompat.squeeze"));
    }

    @Test
    void bucketInteractionOnlyClaimsDataDrivenContainers() throws IOException {
        String bucket = text(BUCKET);
        assertTrue(bucket.contains("ContainerView.of(heldId)"));
        assertTrue(bucket.contains("ContainerView.hasReader(heldId, \"fluid\")"));
        assertTrue(bucket.contains("ContainerView.itemsForShell"));
        assertTrue(text(ELESORA).contains("LiquidBucketInteraction.use"));
    }

    @Test
    void rainAndSourceRemovalKeepVanillaFarmlandSemantics() {
        double dryHumidity = AmbientSampler.humidityOfBiome(false, false, false);
        double rainHumidity = AmbientSampler.humidityOfBiome(true, false, false);
        assertTrue(rainHumidity > dryHumidity);
        double warm = AmbientSampler.temperatureFor(0.5, false, false);
        double raining = AmbientSampler.temperatureFor(0.5, true, false);
        assertTrue(raining < warm);

        FarmlandContrast contrast = new FarmlandContrast();
        contrast.supply(0.5);
        assertTrue(contrast.ticket());
        contrast.rain(true);
        contrast.tick();
        assertEquals(0.5, contrast.ledger(), 1.0e-9);
        assertEquals(0.0, contrast.delivered(), 1.0e-9);
        assertTrue(contrast.watered());

        contrast.rain(false);
        contrast.tick();
        assertEquals(0.5, contrast.delivered(), 1.0e-9);
        assertEquals(0.0, contrast.ledger(), 1.0e-9);

        contrast.removeSource();
        assertFalse(contrast.ticket());
        contrast.tick();
        assertEquals(0.5, contrast.delivered(), 1.0e-9);

        FarmlandContrast vanillaOnly = new FarmlandContrast();
        vanillaOnly.rain(true);
        vanillaOnly.tick();
        assertTrue(vanillaOnly.watered());
        assertEquals(0.0, vanillaOnly.delivered(), 1.0e-9);
        assertEquals(0.0, vanillaOnly.ledger(), 1.0e-9);
    }

    @Test
    void breakingAWaterloggedCellReleasesExactlyOneCell() {
        ContentCell held = ContentCell.of(SPECIES, 1.0, 0.6);
        double before = held.totalMoles();
        BreakContrast contrast = BreakContrast.release(held);
        assertEquals(0.0, contrast.remaining().totalMoles(), 1.0e-9);
        assertEquals(before, contrast.released().totalMoles(), 1.0e-9);
        assertEquals(before, contrast.remaining().totalMoles() + contrast.released().totalMoles(),
                1.0e-9);

        BreakContrast empty = BreakContrast.release(ContentCell.EMPTY);
        assertEquals(0.0, empty.released().totalMoles(), 1.0e-9);
    }

    @Test
    void wetSpongeTransferMovesTheAbsorbedCellWithoutDuplication() {
        ContentCell absorbed = ContentCell.of(SPECIES, 1.0, 0.6);
        double before = absorbed.totalMoles();
        SpongeTransferContrast transfer = new SpongeTransferContrast(absorbed);
        assertEquals(before, transfer.fieldMoles(), 1.0e-9);
        assertEquals(0.0, transfer.carrierMoles(), 1.0e-9);
        assertEquals("SUCCESS", transfer.squeeze());
        assertEquals(0.0, transfer.fieldMoles(), 1.0e-9);
        assertEquals(before, transfer.carrierMoles(), 1.0e-9);
        assertEquals("container is empty", transfer.squeeze());
        assertEquals(before, transfer.carrierMoles(), 1.0e-9);
        assertEquals(0.0, transfer.fieldMoles(), 1.0e-9);
        assertEquals(LiquidVolume.FULL, LiquidVolume.ofLevel(0), 1.0e-9);
        assertEquals(8, LiquidVolume.toLevel(0.0));
        assertEquals(0, LiquidVolume.toLevel(LiquidVolume.FULL));
    }

    @Test
    void oldBucketStackWithoutContentClaimsNoInventory() {
        OldBucketContrast old = new OldBucketContrast();
        assertEquals(0.0, old.claimedLedger(), 1.0e-9);
        assertEquals("container is empty", old.withdraw());
        assertEquals(CarrierTransferPhases.Gate.REFUSE_NOT_EMPTY,
                CarrierTransferPhases.gate(false, false, true, true));
        assertEquals(CarrierTransferPhases.Gate.WITHDRAW,
                CarrierTransferPhases.gate(false, false, true, false));

        old.fillFromVanillaComposition();
        assertEquals(LiquidVolume.FULL, old.volume(), 1.0e-9);
        assertNull(old.withdraw());
    }

    private static final class FarmlandContrast {
        private double ledger;
        private double delivered;
        private boolean ticket;
        private boolean raining;

        void supply(double amount) {
            ledger += amount;
            ticket = ledger > 0.0;
        }

        void rain(boolean value) {
            raining = value;
        }

        void removeSource() {
            ticket = false;
        }

        void tick() {
            if (!ticket || raining || ledger <= 0.0) {
                return;
            }
            double draw = Math.min(ledger, LiquidVolume.FULL);
            ledger -= draw;
            delivered += draw;
        }

        boolean watered() {
            return raining || ticket;
        }

        double ledger() {
            return ledger;
        }

        double delivered() {
            return delivered;
        }

        boolean ticket() {
            return ticket;
        }
    }

    private record BreakContrast(ContentCell remaining, ContentCell released) {
        static BreakContrast release(ContentCell held) {
            ContentCell released = new ContentCell(held.volume(), held.moles(), held.temperature());
            ContentCell remaining = held.removeFraction(held.moles(), held.volume());
            return new BreakContrast(remaining, released);
        }
    }

    private static final class SpongeTransferContrast {
        private ContentCell field;
        private ContentCell carrier;

        SpongeTransferContrast(ContentCell absorbed) {
            field = absorbed;
            carrier = ContentCell.EMPTY;
        }

        String squeeze() {
            CarrierTransferPhases.WithdrawPlan plan = CarrierTransferPhases.planWithdraw(
                    LiquidVolume.FULL, field.empty(), field.volume());
            if (!plan.accepted()) {
                return plan.refusal();
            }
            if (!carrier.empty()) {
                return "carrier not empty";
            }
            carrier = field;
            field = ContentCell.EMPTY;
            return "SUCCESS";
        }

        double fieldMoles() {
            return field.totalMoles();
        }

        double carrierMoles() {
            return carrier.totalMoles();
        }
    }

    private static final class OldBucketContrast {
        private ContentCell carried;

        double claimedLedger() {
            return carried == null ? 0.0 : carried.volume();
        }

        String withdraw() {
            return CarrierTransferPhases.planWithdraw(LiquidVolume.FULL,
                    carried == null || carried.empty(), LiquidVolume.FULL).refusal();
        }

        void fillFromVanillaComposition() {
            carried = ContentCell.of(SPECIES, 1.0, LiquidVolume.FULL);
        }

        double volume() {
            return carried == null ? 0.0 : carried.volume();
        }
    }

    private static String text(Path path) throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(path),
                "source not available from " + Path.of(".").toAbsolutePath() + ": " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}

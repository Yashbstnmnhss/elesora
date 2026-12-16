package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ModItems;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.registration.StoryBoardEntry;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class PonderScenes {
    private static final ResourceLocation CONTENT_DISPLAY =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "content_display");
    private static final ResourceLocation COMPOUND_SAMPLE =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "compound_sample");
    private static final ResourceLocation CONTAINER =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "container");
    private static final ResourceLocation FLUIDS_TAG =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "fluids");

    private PonderScenes() {
    }

    public static void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(FLUIDS_TAG)
                .title("Fluid samples")
                .description("How cells store species, volume and temperature.")
                .addToIndex()
                .item(ModItems.ELEBOOK.get(), true, false)
                .register();
        helper.addTagToComponent(CONTENT_DISPLAY, FLUIDS_TAG);
        helper.addTagToComponent(COMPOUND_SAMPLE, FLUIDS_TAG);
        helper.addTagToComponent(CONTAINER, FLUIDS_TAG);
    }

    public static void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        StoryBoardEntry layered = helper.addStoryBoard(CONTENT_DISPLAY, "layered_liquids",
                PonderScenes::layeredLiquids, FLUIDS_TAG);
        StoryBoardEntry contract = helper.addStoryBoard(CONTENT_DISPLAY, "layered_liquids",
                PonderScenes::contentCellContract, FLUIDS_TAG);
        contract.orderAfter(Elesora.MODID, "layered_liquids");
        helper.addStoryBoard(COMPOUND_SAMPLE, "layered_liquids", PonderScenes::sampleCarrier,
                FLUIDS_TAG);
        StoryBoardEntry roundTrip = helper.addStoryBoard(COMPOUND_SAMPLE, "layered_liquids",
                PonderScenes::sampleRoundTrip, FLUIDS_TAG);
        roundTrip.orderAfter(Elesora.MODID, "sample_carrier");
        helper.addStoryBoard(CONTAINER, "layered_liquids", PonderScenes::containerState, FLUIDS_TAG);
    }

    private static void layeredLiquids(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("layered_liquids", "Layered Liquids");
        scene.getScene().setPointOfInterest(new Vec3(4.5, 2.0, 4.5));
        scene.addInstruction(ponderScene -> ponderScene.setPointOfInterest(new Vec3(4.5, 2.0, 4.5)));
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 4, 6), Direction.UP);
        scene.scaleSceneView(0.8F);
        scene.idle(20);

        scene.overlay().showText(70)
                .text("A content cell stores only volume, species moles and temperature.")
                .independent(0);
        scene.idle(80);

        scene.overlay().showText(80)
                .text("Species are grouped by density: a gap larger than density_gap forms a new layer.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("Heavier layers settle down; the layer view is derived every time, never stored.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(70)
                .text("Hold Shift over a layered cell to read the same order in the tooltip.")
                .independent(0);
        scene.idle(80);
        scene.markAsFinished();
    }

    private static void sampleCarrier(SceneBuilder scene, SceneBuildingUtil util) {        scene.title("sample_carrier", "Sampling a Cell");
        scene.getScene().setPointOfInterest(new Vec3(4.5, 2.0, 4.5));
        scene.addInstruction(ponderScene -> ponderScene.setPointOfInterest(new Vec3(4.5, 2.0, 4.5)));
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 4, 6), Direction.UP);
        scene.world().createItemEntity(new Vec3(4.5, 3.5, 4.5), Vec3.ZERO,
                new ItemStack(ModItems.COMPOUND_SAMPLE.get()));
        scene.scaleSceneView(0.8F);
        scene.idle(20);

        scene.overlay().showText(80)
                .text("A sample stores the cell's volume, species moles and temperature.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("The tooltip reads the same values and draws one layer bar plus the element bar.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("Pouring the sample restores every species, not one averaged formula.")
                .independent(0);
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void contentCellContract(SceneBuilder scene, SceneBuildingUtil util) {        scene.title("content_cell_contract", "Cell Contract");
        scene.getScene().setPointOfInterest(new Vec3(4.5, 2.0, 4.5));
        scene.addInstruction(ponderScene -> ponderScene.setPointOfInterest(new Vec3(4.5, 2.0, 4.5)));
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 4, 6), Direction.UP);
        scene.scaleSceneView(0.8F);
        scene.idle(20);

        scene.overlay().showText(80)
                .text("A cell is volume + species moles + temperature; pressure is derived.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("Bars are views: element fractions, layer fractions and part fractions.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("None of the view is stored; import and reload recompute it from the cell.")
                .independent(0);
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void sampleRoundTrip(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("sample_round_trip", "Sample Round-Trip");
        scene.getScene().setPointOfInterest(new Vec3(4.5, 2.0, 4.5));
        scene.addInstruction(ponderScene -> ponderScene.setPointOfInterest(new Vec3(4.5, 2.0, 4.5)));
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 4, 6), Direction.UP);
        scene.world().createItemEntity(new Vec3(4.5, 3.5, 4.5), Vec3.ZERO,
                new ItemStack(ModItems.COMPOUND_SAMPLE.get()));
        scene.scaleSceneView(0.8F);
        scene.idle(20);

        scene.overlay().showText(80)
                .text("A sample is a portable ContentCell: volume, species moles, temperature.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("Pouring writes every species back; nothing is averaged away.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("Density grouping then reconstructs the same layer order.")
                .independent(0);
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void containerState(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("container_state", "Container State");
        scene.getScene().setPointOfInterest(new Vec3(4.5, 2.0, 4.5));
        scene.addInstruction(ponderScene -> ponderScene.setPointOfInterest(new Vec3(4.5, 2.0, 4.5)));
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 4, 6), Direction.UP);
        scene.scaleSceneView(0.8F);
        scene.idle(20);

        scene.overlay().showText(80)
                .text("One block is the workstation; its internal space is identified by cell:<pos>.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("That space holds one ContentCell: volume, species moles and temperature.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(80)
                .text("Replace the block at the same position: the id is unchanged, so state reconnects.")
                .independent(0);
        scene.idle(90);

        scene.overlay().showText(70)
                .text("Layers and pressure are derived views; this scene only explains, never writes back.")
                .independent(0);
        scene.idle(80);
        scene.markAsFinished();
    }
}

package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.compat.FluidBucketCompat;
import com.agsl.elesora.materialize.liquid.LiquidDemoSamples;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FluidPlaytestSceneProbe {
    private static final int SETUP_TICK = 60;
    private static final int EXIT_TICK = 220;
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static int ticks;
    private static boolean setupStarted;
    private static volatile boolean setupDone;
    private static volatile boolean exited;
    private static volatile BlockPos center;
    private static volatile BlockPos layersPos;
    private static volatile BlockPos stairsPos;
    private static volatile BlockPos holePos;
    private static volatile BlockPos holeSource;
    private static volatile BlockPos fencePos;
    private static volatile BlockPos fenceWaterPos;
    private static volatile BlockPos slabPos;
    private static int lastLogged = -100;
    private static int readyAt = -1;
    private static boolean bucketPoured;
    private static boolean bucketPicked;
    private static final List<MatrixFixture> MATRIX = new ArrayList<>();

    private record MatrixFixture(String name, BlockPos blockPos, BlockPos cellPos) {
    }

    private FluidPlaytestSceneProbe() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_PLAYTEST_SCENE") == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        ticks++;
        if (!setupStarted && ticks >= SETUP_TICK) {
            setupStarted = true;
            BlockPos base = minecraft.player.blockPosition();
            int y = Math.max(base.getY() + 30, 80);
            center = new BlockPos(base.getX(), y, base.getZ());
            layersPos = center.offset(-10, 0, 0);
            stairsPos = center.offset(-6, 0, 0);
            holePos = center.offset(-2, 0, 0);
            holeSource = center.offset(0, 0, 0);
            fencePos = center.offset(4, 0, 0);
            fenceWaterPos = fencePos.east();
            slabPos = center.offset(8, 0, 0);
            server.execute(() -> setup(server.overworld(), minecraft));
        }
        if (!setupDone) {
            return;
        }
        if (readyAt < 0) {
            readyAt = ticks;
        }
        minecraft.options.hideGui = true;
        minecraft.setScreen(null);
        minecraft.gui.getChat().clearMessages(true);
        minecraft.player.noPhysics = true;
        int stage = ticks - readyAt;
        if (stage < 20) {
            setCamera(minecraft, layersPos.getX() + 0.5, layersPos.getY() + 0.55,
                    layersPos.getZ() - 3.5, 10.0F, 0.0F);
        } else if (stage < 40) {
            setCamera(minecraft, layersPos.getX() + 0.5, layersPos.getY() + 4.5,
                    layersPos.getZ() + 0.5, 75.0F, 0.0F);
        } else if (stage < 60) {
            setCamera(minecraft, stairsPos.getX() + 0.5, stairsPos.getY() + 2.2,
                    stairsPos.getZ() - 3.5, 25.0F, 0.0F);
        } else if (stage < 80) {
            setCamera(minecraft, holeSource.getX() + 0.5, center.getY() + 5.0,
                    holeSource.getZ() + 0.5, 65.0F, 0.0F);
        } else if (stage < 100) {
            setCamera(minecraft, fencePos.getX() + 0.5, fencePos.getY() + 2.2,
                    fencePos.getZ() - 3.5, 25.0F, 0.0F);
        } else if (stage < 120) {
            setCamera(minecraft, slabPos.getX() + 0.5, slabPos.getY() + 2.2,
                    slabPos.getZ() - 3.5, 25.0F, 0.0F);
        } else if (stage < 140) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 8.0,
                    center.getZ() + 4.5, 80.0F, 0.0F);
        } else if (stage < 160) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 2.5,
                    center.getZ() + 8.5, 20.0F, 180.0F);
        } else if (stage < 180) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 8.0,
                    center.getZ() + 7.5, 80.0F, 0.0F);
        } else if (stage < 200) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 2.5,
                    center.getZ() + 11.5, 20.0F, 180.0F);
        }
        if (stage >= 0 && stage <= 80) {
            int at = stage;
            server.execute(() -> logFlow(server.overworld(), at));
        }
        if (stage == 5 && !bucketPoured) {
            bucketPoured = true;
            server.execute(() -> pourSlabBucket(server.overworld(), server));
        }
        if (stage == 85 && !bucketPicked) {
            bucketPicked = true;
            server.execute(() -> pickSlabBucket(server.overworld(), server));
        }
        if (stage >= 5 && stage - lastLogged >= 10) {
            lastLogged = stage;
            int at = stage;
            boolean clientLog = stage == 15;
            server.execute(() -> logAll(server.overworld(), "stage" + at));
            if (clientLog) {
                logClient(minecraft, "stage" + at);
            }
        }
        if (stage == 14) {
            capture(minecraft, "fluid_playtest_layers_front.png");
        } else if (stage == 34) {
            capture(minecraft, "fluid_playtest_layers_top.png");
        } else if (stage == 43) {
            capture(minecraft, "fluid_playtest_stairs_early.png");
        } else if (stage == 56) {
            capture(minecraft, "fluid_playtest_stairs.png");
        } else if (stage == 74) {
            capture(minecraft, "fluid_playtest_hole.png");
        } else if (stage == 88) {
            capture(minecraft, "fluid_playtest_fence_early.png");
        } else if (stage == 98) {
            capture(minecraft, "fluid_playtest_fence.png");
        } else if (stage == 114) {
            capture(minecraft, "fluid_playtest_slab.png");
        } else if (stage == 134) {
            capture(minecraft, "fluid_playtest_matrix_row1_top.png");
        } else if (stage == 154) {
            capture(minecraft, "fluid_playtest_matrix_row1_low.png");
        } else if (stage == 174) {
            capture(minecraft, "fluid_playtest_matrix_row2_top.png");
        } else if (stage == 194) {
            capture(minecraft, "fluid_playtest_matrix_row2_low.png");
        }
        if (stage >= 210 && System.getenv("ELESORA_SCENE_EXIT") != null
                && PENDING.get() == 0 && !exited) {
            exited = true;
            Elesora.LOGGER.info("fluid playtest scene: exit requested stage={}", stage);
            minecraft.stop();
        }
    }

    private static void setCamera(Minecraft minecraft, double x, double y, double z,
                                  float pitch, float yaw) {
        minecraft.player.setPos(x, y, z);
        minecraft.player.setXRot(pitch);
        minecraft.player.setYRot(yaw);
    }

    private static void setup(ServerLevel level, Minecraft minecraft) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            Elesora.LOGGER.error("fluid playtest scene: missing element table or water species");
            setupDone = true;
            return;
        }
        if (!FluidServerRuntime.active(level)) {
            FluidServerRuntime.enable(level, water, Set.of(water));
        }
        FluidServerRuntime.clear(level);
        level.setDayTime(6000L);
        level.setWeatherParameters(20000000, 0, false, false);
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -5; dz <= 8; dz++) {
                level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlock(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dx = -14; dx <= 14; dx++) {
            level.setBlock(center.offset(dx, 0, -5), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(center.offset(dx, 0, 8), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dz = -5; dz <= 8; dz++) {
            level.setBlock(center.offset(-14, 0, dz), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(center.offset(14, 0, dz), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(layersPos.offset(dx, 0, dz), Blocks.GLASS.defaultBlockState(), 2);
                }
            }
        }
        level.setBlock(layersPos, Blocks.AIR.defaultBlockState(), 2);
        var pair = LiquidDemoSamples.immisciblePair(table);
        if (pair.isPresent()) {
            double capacity = LiquidAccess.capacity(level, layersPos);
            double ambient = LiquidAccess.ambient(level, layersPos);
            for (int index = 0; index < 2; index++) {
                List<ElementCount> counts = pair.get().get(index);
                CompositionData species = new CompositionData(
                        GasSubstance.of(table, counts).formula(), counts);
                LiquidAccess.add(level, layersPos, species, 2.0, capacity * 0.051, ambient);
            }
        }
        level.setBlock(stairsPos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        double stairCapacity = LiquidGeometry.capacity(level.getBlockState(stairsPos), level, stairsPos);
        FluidServerRuntime.commit(level, Map.of(stairsPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, stairCapacity)));
        level.setBlock(holePos.below(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(holePos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(holeSource, Blocks.AIR.defaultBlockState(), 2);
        FluidServerRuntime.commit(level, Map.of(holeSource,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        level.setBlock(fencePos, Blocks.OAK_FENCE.defaultBlockState(), 2);
        level.setBlock(fenceWaterPos, Blocks.AIR.defaultBlockState(), 2);
        FluidServerRuntime.commit(level, Map.of(fenceWaterPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        level.setBlock(slabPos, Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
        level.setBlock(slabPos.below(), Blocks.STONE.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(slabPos.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        MATRIX.clear();
        int row1 = 4;
        placeMatrix(level, table, water, "slab_top", center.offset(-13, 0, row1),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        placeMatrix(level, table, water, "slab_double", center.offset(-10, 0, row1),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        placeMatrix(level, table, water, "stairs_east", center.offset(-7, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        placeMatrix(level, table, water, "stairs_south", center.offset(-4, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        placeMatrix(level, table, water, "stairs_west", center.offset(-1, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        placeMatrix(level, table, water, "stairs_north", center.offset(2, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        placeMatrix(level, table, water, "fence", center.offset(5, 0, row1),
                Blocks.OAK_FENCE.defaultBlockState());
        placeMatrix(level, table, water, "wall", center.offset(8, 0, row1),
                Blocks.COBBLESTONE_WALL.defaultBlockState());
        placeMatrix(level, table, water, "chain", center.offset(11, 0, row1),
                Blocks.CHAIN.defaultBlockState());
        int row2 = 7;
        placeMatrix(level, table, water, "trapdoor_closed", center.offset(-13, 0, row2),
                Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, false));
        placeMatrix(level, table, water, "trapdoor_open", center.offset(-10, 0, row2),
                Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true));
        placeMatrix(level, table, water, "fence_gate", center.offset(-7, 0, row2),
                Blocks.OAK_FENCE_GATE.defaultBlockState());
        BlockPos panePos = center.offset(-4, 0, row2);
        level.setBlock(panePos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(panePos, Blocks.GLASS_PANE.defaultBlockState(), 2);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(panePos.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
        }
        BlockPos paneWater = panePos.east();
        level.setBlock(paneWater.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(paneWater, Blocks.AIR.defaultBlockState(), 2);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (direction != Direction.WEST) {
                level.setBlock(paneWater.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        FluidServerRuntime.commit(level, Map.of(paneWater,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        MATRIX.add(new MatrixFixture("glass_pane_water", panePos, paneWater));
        setupDone = true;
        Elesora.LOGGER.info("fluid playtest scene: setup center={} layers={} stairs={} hole={} source={} "
                        + "fence={} fenceWater={} slab={}",
                center, layersPos, stairsPos, holePos, holeSource, fencePos, fenceWaterPos, slabPos);
        logAll(level, "setup");
    }

    private static void placeMatrix(ServerLevel level, ElementTable table, CompositionData water,
                                    String name, BlockPos pos, BlockState state) {
        BlockState actual = state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(pos, actual, 2);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(pos.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
        }
        double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
        if (capacity > 0.0) {
            FluidServerRuntime.commit(level, Map.of(pos,
                    WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity)));
        }
        MATRIX.add(new MatrixFixture(name, pos, pos));
    }

    private static void logFlow(ServerLevel level, int stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double stairs = VolumeModel.volume(table, FluidServerRuntime.cell(level, stairsPos));
        double stairsSpread = 0.0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            stairsSpread += VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, stairsPos.relative(direction)));
        }
        double hole = VolumeModel.volume(table, FluidServerRuntime.cell(level, holePos));
        double holeBelow = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, holePos.below()));
        double source = VolumeModel.volume(table, FluidServerRuntime.cell(level, holeSource));
        double fence = VolumeModel.volume(table, FluidServerRuntime.cell(level, fenceWaterPos));
        double slab = VolumeModel.volume(table, FluidServerRuntime.cell(level, slabPos));
        Elesora.LOGGER.info("fluid playtest scene: flow stage={} stairs={} spread={} waterlogged={} "
                        + "hole={} holeBelow={} source={} fence={} fenceSpread={} slab={} slabWaterlogged={}",
                stage, stairs, stairsSpread,
                level.getBlockState(stairsPos).getValue(BlockStateProperties.WATERLOGGED),
                hole, holeBelow, source, fence,
                VolumeModel.volume(table, FluidServerRuntime.cell(level, fenceWaterPos.north()))
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level,
                        fenceWaterPos.south()))
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level,
                        fenceWaterPos.east()))
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level,
                        fenceWaterPos.west())),
                slab, level.getBlockState(slabPos).getValue(BlockStateProperties.WATERLOGGED));
    }

    private static void pourSlabBucket(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        double beforeRegion = slabRegionVolume(level);
        double beforeBucket = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        var result = FluidBucketCompat.use(level, slabPos, player, InteractionHand.MAIN_HAND,
                Direction.UP);
        double carried = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        Elesora.LOGGER.info("fluid playtest scene: bucket pour result={} hand={} carried={} "
                        + "beforeTotal={} afterTotal={} regionBefore={} regionAfter={} slabState={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem(), carried,
                beforeRegion + beforeBucket, slabRegionVolume(level) + carried,
                beforeRegion, slabRegionVolume(level), level.getBlockState(slabPos));
    }

    private static void pickSlabBucket(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        double beforeRegion = slabRegionVolume(level);
        double beforeCarried = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        ItemStack previous = player.getItemInHand(InteractionHand.MAIN_HAND).copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        player.setItemInHand(InteractionHand.OFF_HAND, previous);
        var result = FluidBucketCompat.use(level, slabPos, player, InteractionHand.MAIN_HAND,
                Direction.UP);
        double carried = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        double stored = bucketVolume(level, player.getItemInHand(InteractionHand.OFF_HAND));
        Elesora.LOGGER.info("fluid playtest scene: bucket pickup result={} hand={} carried={} stored={} "
                        + "beforeTotal={} afterTotal={} regionAfter={} slabEmpty={} slabState={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem(), carried, stored,
                beforeRegion + beforeCarried, slabRegionVolume(level) + carried + stored,
                slabRegionVolume(level), FluidServerRuntime.cell(level, slabPos).empty(),
                level.getBlockState(slabPos));
    }

    private static double slabRegionVolume(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return 0.0;
        }
        double total = 0.0;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    total += VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, slabPos.offset(dx, dy, dz)));
                }
            }
        }
        return total;
    }

    private static double bucketVolume(ServerLevel level, ItemStack stack) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return 0.0;
        }
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (cell == null || cell.empty()) {
            return stack.getItem() == Items.WATER_BUCKET ? LiquidGeometry.fullVolume() : 0.0;
        }
        return VolumeModel.volume(table, new FluidContent(cell.moles(), cell.temperature()));
    }

    private static void logAll(ServerLevel level, String stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        FluidContent layers = FluidServerRuntime.cell(level, layersPos);
        FluidContent stairs = FluidServerRuntime.cell(level, stairsPos);
        BlockPos holeBelowPos = holePos.below();
        FluidContent hole = FluidServerRuntime.cell(level, holePos);
        FluidContent holeBelow = FluidServerRuntime.cell(level, holeBelowPos);
        FluidContent source = FluidServerRuntime.cell(level, holeSource);
        FluidContent fenceWater = FluidServerRuntime.cell(level, fenceWaterPos);
        FluidContent slab = FluidServerRuntime.cell(level, slabPos);
        Map<BlockPos, FluidContent> mesh = Map.of(layersPos, layers, stairsPos, stairs,
                holePos, hole, holeBelowPos, holeBelow, holeSource, source,
                fenceWaterPos, fenceWater, slabPos, slab);
        LiquidView view = LiquidViewBuilder.build(table, mesh, Set.of(WaterSpecies.fromRules()),
                WaterSpecies.fromRules(), LiquidGeometry.forLevel(level));
        int viewLayers = 0;
        for (LiquidView.Cell cell : view.cells()) {
            if (cell.packedPos() == layersPos.asLong()) {
                viewLayers = cell.layers().size();
            }
        }
        double total = 0.0;
        for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
            total += VolumeModel.volume(table, content);
        }
        double stairSpread = 0.0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            stairSpread += VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, stairsPos.relative(direction)));
        }
        double fenceSpread = 0.0;
        for (Direction direction : Direction.values()) {
            fenceSpread += VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, fenceWaterPos.relative(direction)));
        }
        StringBuilder matrix = new StringBuilder();
        for (MatrixFixture fixture : MATRIX) {
            BlockState state = level.getBlockState(fixture.blockPos());
            boolean waterlogged = state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED);
            matrix.append(fixture.name()).append('=')
                    .append(VolumeModel.volume(table, FluidServerRuntime.cell(level, fixture.cellPos())))
                    .append('/').append(waterlogged).append(' ');
        }
        Elesora.LOGGER.info("fluid playtest scene: {} totalVol={} layersVol={} layersSpecies={} "
                        + "layerCount={} layersCell={} stairsVol={} stairsWaterlogged={} stairsSpread={} "
                        + "holeVol={} holeBelowVol={} sourceVol={} fenceWaterVol={} fenceSpread={} "
                        + "slabVol={} slabWaterlogged={} matrix=[{}]",
                stage, total, VolumeModel.volume(table, layers), layers.amounts().size(),
                viewLayers, layers, VolumeModel.volume(table, stairs),
                level.getBlockState(stairsPos).getValue(BlockStateProperties.WATERLOGGED),
                stairSpread, VolumeModel.volume(table, hole), VolumeModel.volume(table, holeBelow),
                VolumeModel.volume(table, source), VolumeModel.volume(table, fenceWater), fenceSpread,
                VolumeModel.volume(table, slab),
                level.getBlockState(slabPos).getValue(BlockStateProperties.WATERLOGGED), matrix);
    }

    private static void logClient(Minecraft minecraft, String stage) {
        LiquidFieldPayload.Cell layers = LiquidFieldState.cellAt(layersPos);
        LiquidFieldPayload.Cell stairs = LiquidFieldState.cellAt(stairsPos);
        LiquidFieldPayload.Cell hole = LiquidFieldState.cellAt(holePos.below());
        LiquidFieldPayload.Cell source = LiquidFieldState.cellAt(holeSource);
        LiquidFieldPayload.Cell fence = LiquidFieldState.cellAt(fenceWaterPos);
        LiquidFieldPayload.Cell slab = LiquidFieldState.cellAt(slabPos);
        Elesora.LOGGER.info("fluid playtest scene: client {} cells={} layers={} stairs={} holeBelow={} "
                        + "source={} fence={} slab={}",
                stage, LiquidFieldState.cells().size(), describe(layers), describe(stairs), describe(hole),
                describe(source), describe(fence), describe(slab));
    }

    private static String describe(LiquidFieldPayload.Cell cell) {
        if (cell == null) {
            return "missing";
        }
        return "vol=" + cell.volume() + ",layers=" + cell.layers().size()
                + ",water=" + cell.water() + ",hot=" + cell.hot() + ",tint=" + cell.tint();
    }

    private static void capture(Minecraft minecraft, String name) {
        if (minecraft.getMainRenderTarget().width <= 0
                || minecraft.getMainRenderTarget().height <= 0) {
            Elesora.LOGGER.warn("fluid playtest scene: framebuffer not ready for {}", name);
            return;
        }
        PENDING.incrementAndGet();
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> {
                    PENDING.decrementAndGet();
                    Elesora.LOGGER.info("fluid playtest scene: {} written: {}", name,
                            message.getString());
                });
        Elesora.LOGGER.info("fluid playtest scene: screenshot {} requested pos={} rot={}/{}",
                name, minecraft.player.blockPosition(), minecraft.player.getXRot(),
                minecraft.player.getYRot());
    }
}

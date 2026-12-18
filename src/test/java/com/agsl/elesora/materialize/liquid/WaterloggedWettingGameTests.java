package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class WaterloggedWettingGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final ResourceLocation WET = ResourceLocation.parse("minecraft:wet_sponge");
    private static final ResourceLocation DRY = ResourceLocation.parse("minecraft:sponge");

    private WaterloggedWettingGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void wettingFollowsState(GameTestHelper helper) {
        if (Wetting.of(Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 0.5, 0.5) < 0.99) {
            helper.fail("fully filled waterlogged stairs must read as fully wet");
            return;
        }
        if (Math.abs(Wetting.of(Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 0.5, 0.25) - 0.5) > 0.01) {
            helper.fail("half filled stairs must read as half wet");
            return;
        }
        if (Wetting.of(Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 0.5, 0.0) != 0.0) {
            helper.fail("empty waterlogged stairs must not read as wet");
            return;
        }
        if (Wetting.of(Blocks.OAK_STAIRS.defaultBlockState()) != 0.0) {
            helper.fail("dry stairs must not read as wet");
            return;
        }
        if (Wetting.of(Blocks.FARMLAND.defaultBlockState()
                .setValue(BlockStateProperties.MOISTURE, 7)) <= 0.0) {
            helper.fail("wet farmland must read as wet");
            return;
        }
        if (Wetting.of(Blocks.FARMLAND.defaultBlockState()
                .setValue(BlockStateProperties.MOISTURE, 0)) != 0.0) {
            helper.fail("dry farmland must not read as wet");
            return;
        }
        double previous = 0.0;
        for (int moisture = 1; moisture <= 7; moisture++) {
            double value = Wetting.of(Blocks.FARMLAND.defaultBlockState()
                    .setValue(BlockStateProperties.MOISTURE, moisture));
            if (value <= previous) {
                helper.fail("farmland wetting must grow with moisture at " + moisture);
                return;
            }
            previous = value;
        }
        if (Wetting.of(Blocks.WET_SPONGE.defaultBlockState()) <= 0.0
                || Wetting.of(Blocks.SPONGE.defaultBlockState()) != 0.0) {
            helper.fail("sponge wetness must follow the block state");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void spongeDoesNotReachThroughWalls(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos source = sponge.east(3);
        level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
        level.setBlockAndUpdate(sponge.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(sponge.east(2), Blocks.STONE.defaultBlockState());
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            level.setBlockAndUpdate(source.relative(direction), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(source, Blocks.BARRIER.defaultBlockState());
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        ContentCell before = new ContentCell(1.0, Map.of(species, 10.0), 300.0);
        ContentField.get(level).put(source, before);
        SpongeContent.absorb(level, sponge, new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                List.of(ResourceLocation.parse("minecraft:sponge")), 1.0, 3, WET, DRY));
        if (ContentField.get(level).cell(sponge).totalMoles() > 1.0e-9) {
            helper.fail("sponge absorbed liquid through a stone wall");
            return;
        }
        level.setBlockAndUpdate(sponge.east(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(sponge.east(2), Blocks.AIR.defaultBlockState());
        SpongeContent.absorb(level, sponge, new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                List.of(ResourceLocation.parse("minecraft:sponge")), 1.0, 3, WET, DRY));
        if (ContentField.get(level).cell(sponge).totalMoles() <= 0.0) {
            helper.fail("sponge did not absorb an open path");
            return;
        }
        helper.succeed();
    }

    private enum Kind {
        WATERLOGGED, SOLID, THIN, ABSORBENT, MOISTURE
    }

    private record Case(Block block, Kind kind) {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void partialBlockCategoriesBehaveByKind(GameTestHelper helper) {
        BlockGetter empty = EmptyBlockGetter.INSTANCE;
        BlockPos origin = BlockPos.ZERO;
        List<Case> cases = List.of(
                new Case(Blocks.OAK_STAIRS, Kind.WATERLOGGED),
                new Case(Blocks.OAK_SLAB, Kind.WATERLOGGED),
                new Case(Blocks.OAK_FENCE, Kind.WATERLOGGED),
                new Case(Blocks.OAK_TRAPDOOR, Kind.WATERLOGGED),
                new Case(Blocks.RAIL, Kind.WATERLOGGED),
                new Case(Blocks.COBBLESTONE_WALL, Kind.WATERLOGGED),
                new Case(Blocks.GLASS_PANE, Kind.WATERLOGGED),
                new Case(Blocks.CHEST, Kind.WATERLOGGED),
                new Case(Blocks.OAK_DOOR, Kind.SOLID),
                new Case(Blocks.WHITE_CARPET, Kind.SOLID),
                new Case(Blocks.CAULDRON, Kind.SOLID),
                new Case(Blocks.HOPPER, Kind.SOLID),
                new Case(Blocks.BREWING_STAND, Kind.SOLID),
                new Case(Blocks.SHORT_GRASS, Kind.THIN),
                new Case(Blocks.SNOW, Kind.THIN),
                new Case(Blocks.SPONGE, Kind.ABSORBENT),
                new Case(Blocks.WET_SPONGE, Kind.ABSORBENT),
                new Case(Blocks.FARMLAND, Kind.MOISTURE));
        for (Case entry : cases) {
            BlockState state = entry.block().defaultBlockState();
            double capacity = ContentCapacity.of(state, empty, origin);
            switch (entry.kind()) {
                case WATERLOGGED -> {
                    state = state.setValue(BlockStateProperties.WATERLOGGED, true);
                    capacity = ContentCapacity.of(state, empty, origin);
                    if (capacity <= 0.0 || capacity >= 1.0) {
                        helper.fail(entry.block() + " void capacity=" + capacity);
                        return;
                    }
                    if (Wetting.of(state, capacity, capacity) < 0.99) {
                        helper.fail(entry.block() + " waterlogged is not wet");
                        return;
                    }
                }
                case SOLID -> {
                    if (capacity != 0.0) {
                        helper.fail(entry.block() + " partial solid stores " + capacity);
                        return;
                    }
                }
                case THIN -> {
                    double expected = ContentCapacity.free(state) ? 1.0 : 0.0;
                    if (Math.abs(capacity - expected) > 1.0e-6) {
                        helper.fail(entry.block() + " thin block capacity=" + capacity
                                + " expected=" + expected);
                        return;
                    }
                }
                case ABSORBENT -> {
                    if (Math.abs(capacity - 1.0) > 1.0e-6) {
                        helper.fail(entry.block() + " absorbent capacity=" + capacity);
                        return;
                    }
                }
                case MOISTURE -> {
                    if (state.hasProperty(BlockStateProperties.MOISTURE)) {
                        BlockState wet = state.setValue(BlockStateProperties.MOISTURE, 7);
                        if (Wetting.of(wet) <= 0.0) {
                            helper.fail(entry.block() + " wet moisture does not read as wet");
                            return;
                        }
                    }
                }
            }
        }
        if (Wetting.of(Blocks.WET_SPONGE.defaultBlockState()) <= 0.0
                || Wetting.of(Blocks.SPONGE.defaultBlockState()) != 0.0) {
            helper.fail("absorbent wet/dry wetting mismatch");
            return;
        }
        Elesora.LOGGER.info("partial block categories checked: {}", cases.size());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void partialBlocksContainTheirVoid(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(CENTER);
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        List<Block> blocks = List.of(
                Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.OAK_TRAPDOOR);
        for (int index = 0; index < blocks.size(); index++) {
            BlockPos pos = base.east(index);
            BlockState state = blocks.get(index).defaultBlockState();
            if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                state = state.setValue(BlockStateProperties.WATERLOGGED, true);
            }
            level.setBlockAndUpdate(pos, state);
            level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
            double cap = ContentCapacity.of(level, pos);
            if (cap <= 0.0 || cap >= 1.0) {
                helper.fail("partial block " + blocks.get(index) + " void fraction=" + cap);
                return;
            }
            double rejected = LiquidFieldManager.add(level, pos, species, 4.0, 1.0);
            if (rejected <= 0.0) {
                helper.fail("full block should be rejected by " + blocks.get(index));
                return;
            }
            if (!LiquidFieldManager.cell(level, pos.east()).empty()) {
                helper.fail("liquid escaped " + blocks.get(index) + " into the void");
                return;
            }
            BlockState current = level.getBlockState(pos);
            if (current.hasProperty(BlockStateProperties.WATERLOGGED)
                    && !Wetting.wet(current, ContentCapacity.of(level, pos),
                    LiquidFieldManager.cell(level, pos).volume())) {
                helper.fail("waterlogged " + blocks.get(index) + " is not wet");
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void breakingWaterloggedBlockKeepsTheCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species, 2.0, cap);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        if (LiquidFieldManager.cell(level, pos).empty()
                && !(level.getBlockState(pos).getBlock() instanceof SubstanceLiquidBlock)) {
            helper.fail("breaking a waterlogged block silently deleted its liquid");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyWaterloggableBlockContainsOnlyItsVoid(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        BlockGetter empty = EmptyBlockGetter.INSTANCE;
        BlockPos origin = BlockPos.ZERO;
        List<Block> blocks = BuiltInRegistries.BLOCK.stream()
                .filter(block -> block.defaultBlockState()
                        .hasProperty(BlockStateProperties.WATERLOGGED))
                .sorted(Comparator.comparing(block -> BuiltInRegistries.BLOCK.getKey(block)
                        .toString()))
                .toList();
        if (blocks.size() < 10) {
            helper.fail("waterloggable enumeration is suspiciously small: " + blocks.size());
            return;
        }
        int checked = 0;
        for (Block block : blocks) {
            BlockState state = block.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            VoxelShape shape = state.getShape(empty, origin);
            double expected = ContentCapacity.voidFraction(empty, origin, state);
            double cap = ContentCapacity.of(state, empty, origin);
            if (Math.abs(cap - expected) > 1.0e-6) {
                helper.fail(block + " capacity " + cap + " != void " + expected);
                return;
            }
            if (shape.isEmpty() && cap < 1.0) {
                helper.fail(block + " empty shape must accept the full block");
                return;
            }
            if (Wetting.of(state, cap, cap) < 0.99) {
                helper.fail(block + " waterlogged state is not wet");
                return;
            }
            checked++;
        }
        if (checked != blocks.size()) {
            helper.fail("only checked " + checked + " of " + blocks.size());
            return;
        }
        Elesora.LOGGER.info("waterloggable blocks checked: {}", checked);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void breakingWaterloggedBlockFlowsNextTick(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species, 4.0, cap);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        LiquidFieldTicker.tick(level);
        boolean moved = LiquidFieldManager.cell(level, pos).volume() < cap * 0.99;
        if (!moved) {
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!LiquidFieldManager.cell(level, next).empty()
                        || level.getBlockState(next).getBlock()
                        instanceof SubstanceLiquidBlock) {
                    moved = true;
                    break;
                }
            }
        }
        if (!moved) {
            helper.fail("broken waterlogged liquid never flowed out");
            return;
        }
        Elesora.LOGGER.info("waterlogged break flow: stored {} -> {}", cap,
                LiquidFieldManager.cell(level, pos).volume());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void nonWaterloggablePartialSolidsDoNotStoreBulkLiquid(GameTestHelper helper) {
        BlockGetter empty = EmptyBlockGetter.INSTANCE;
        BlockPos origin = BlockPos.ZERO;
        List<Block> blocks = BuiltInRegistries.BLOCK.stream()
                .filter(block -> {
                    BlockState state = block.defaultBlockState();
                    return !state.isAir()
                            && !ContentCapacity.free(state)
                            && !state.hasProperty(BlockStateProperties.WATERLOGGED)
                            && !(block instanceof SubstanceLiquidBlock)
                            && !(block instanceof ContentDisplayBlock)
                            && AbsorbentSpec.Holder.match(block) == null;
                })
                .filter(block -> {
                    double voidFraction = ContentCapacity.voidFraction(empty, origin,
                            block.defaultBlockState());
                    return voidFraction > 1.0e-6 && voidFraction < 0.999;
                })
                .sorted(Comparator.comparing(block -> BuiltInRegistries.BLOCK.getKey(block)
                        .toString()))
                .toList();
        if (blocks.size() < 10) {
            helper.fail("partial solid enumeration is suspiciously small: " + blocks.size());
            return;
        }
        for (Block block : blocks) {
            double capacity = ContentCapacity.of(block.defaultBlockState(), empty, origin);
            if (capacity != 0.0) {
                helper.fail(block + " stores bulk liquid in a solid partial shape: " + capacity);
                return;
            }
        }
        Elesora.LOGGER.info("non-waterloggable partial solids checked: {}", blocks.size());
        BlockPos door = helper.absolutePos(CENTER);
        helper.getLevel().setBlockAndUpdate(door, Blocks.OAK_DOOR.defaultBlockState());
        if (LiquidFieldManager.canHold(helper.getLevel(), door)) {
            helper.fail("oak_door must not hold bulk liquid: void="
                    + ContentCapacity.voidFraction(helper.getLevel(), door,
                    helper.getLevel().getBlockState(door))
                    + " state=" + helper.getLevel().getBlockState(door));
            return;
        }
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        LiquidFieldManager.add(helper.getLevel(), door, species, 2.0, 1.0);
        if (!LiquidFieldManager.cell(helper.getLevel(), door).empty()) {
            helper.fail("door stored bulk liquid inside its solid shape");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void naturalWaterloggedUsesContainedVoidPolicy(GameTestHelper helper) {
        BlockGetter empty = EmptyBlockGetter.INSTANCE;
        BlockPos origin = BlockPos.ZERO;
        List<Block> partial = List.of(Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE,
                Blocks.CHEST, Blocks.COBBLESTONE_WALL);
        for (Block block : partial) {
            BlockState wet = block.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            if (!ContentCapacity.containedVoid(wet, empty, origin)) {
                helper.fail(block + " waterlogged state is not treated as contained void");
                return;
            }
            BlockState dry = block.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false);
            if (ContentCapacity.containedVoid(dry, empty, origin)) {
                helper.fail(block + " dry state is treated as contained water");
                return;
            }
        }
        if (ContentCapacity.containedVoid(Blocks.BARRIER.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), empty, origin)) {
            helper.fail("a full-cube waterlogged block has no void and must keep vanilla water");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_waterl_waterloggedChestDoesNotSpreadItsWater")
    public static void waterloggedChestDoesNotSpreadItsWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(40, () -> {
            if (!level.getFluidState(pos.east()).isEmpty()) {
                helper.fail("waterlogged chest spread vanilla water into the room");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_waterl_waterloggedSceneSequenceDoesNotFlood")
    public static void waterloggedSceneSequenceDoesNotFlood(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                level.setBlockAndUpdate(pos.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlockAndUpdate(pos.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.east(), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        helper.runAfterDelay(80, () -> {
            BlockPos probe = pos.north(4);
            if (!level.getFluidState(probe).isEmpty()) {
                helper.fail("scene sequence flooded: " + level.getBlockState(probe));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_waterl_waterloggedStairsAloneDoNotSpread")
    public static void waterloggedStairsAloneDoNotSpread(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.north(), Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(80, () -> {
            if (!level.getFluidState(pos.north()).isEmpty()) {
                helper.fail("waterlogged stairs alone spread: "
                        + level.getBlockState(pos.north()));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_waterl_waterloggedStairsWithCellDoNotSpread")
    public static void waterloggedStairsWithCellDoNotSpread(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.north(), Blocks.AIR.defaultBlockState());
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        helper.runAfterDelay(80, () -> {
            if (!level.getFluidState(pos.north()).isEmpty()) {
                helper.fail("waterlogged stairs with a cell spread: "
                        + level.getBlockState(pos.north()));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_waterl_waterloggedChestNextToStairsDoNotSpread")
    public static void waterloggedChestNextToStairsDoNotSpread(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.east(), Blocks.CHEST.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.north(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.east().north(), Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(80, () -> {
            if (!level.getFluidState(pos.north()).isEmpty()
                    || !level.getFluidState(pos.east().north()).isEmpty()) {
                helper.fail("waterlogged chest+stairs spread: "
                        + level.getBlockState(pos.north()) + " / "
                        + level.getBlockState(pos.east().north()));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void diagnoseWhichStepFloods(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.east(), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        LiquidFieldManager.add(level, pos, species, 2.0, cap * 0.5);
        if (flooded(level, pos)) {
            helper.fail("flood right after add");
            return;
        }
        LiquidFieldTicker.conduct(level);
        if (flooded(level, pos)) {
            helper.fail("flood after conduct");
            return;
        }
        LiquidFieldTicker.relax(level);
        if (flooded(level, pos)) {
            helper.fail("flood after relax");
            return;
        }
        LiquidFieldTicker.evaporate(level);
        if (flooded(level, pos)) {
            helper.fail("flood after evaporate");
            return;
        }
        ReservoirHeat.tick(level);
        if (flooded(level, pos)) {
            helper.fail("flood after reservoir heat");
            return;
        }
        Elesora.LOGGER.info("diagnose: free={} volume={} north={}",
                ContentCapacity.free(level, pos), LiquidFieldManager.cell(level, pos).volume(),
                level.getBlockState(pos.north()));
        LiquidFieldTicker.tick(level);
        if (flooded(level, pos)) {
            helper.fail("flood after full tick");
            return;
        }
        helper.succeed();
    }

    private static boolean flooded(ServerLevel level, BlockPos pos) {
        return !level.getFluidState(pos.north()).isEmpty()
                || !level.getFluidState(pos.east(2)).isEmpty()
                || !level.getFluidState(pos.south()).isEmpty();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_waterl_fieldCellAloneDoesNotFlood")
    public static void fieldCellAloneDoesNotFlood(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        level.setBlockAndUpdate(pos.east(), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        ContentField.get(level).put(pos,
                new ContentCell(0.25, Map.of(species, 1.0), 300.0));
        helper.runAfterDelay(80, () -> {
            if (flooded(level, pos)) {
                helper.fail("field cell alone flooded: " + level.getBlockState(pos.north()));
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void brokenWaterloggedBlockEventuallyCreatesLiquidBlock(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        double cap = ContentCapacity.of(level, pos);
        LiquidFieldManager.add(level, pos, species, 4.0, cap);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        boolean visible = false;
        for (int tick = 0; tick < 10 && !visible; tick++) {
            LiquidFieldTicker.tick(level);
            for (Direction direction : Direction.values()) {
                if (level.getBlockState(pos.relative(direction)).getBlock()
                        instanceof SubstanceLiquidBlock) {
                    visible = true;
                    break;
                }
            }
            visible = visible || level.getBlockState(pos).getBlock()
                    instanceof SubstanceLiquidBlock;
        }
        if (!visible) {
            helper.fail("broken waterlogged liquid never became a visible liquid block");
            return;
        }
        Elesora.LOGGER.info("waterlogged break flow: visible block after "
                + "{} ticks", 10);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void spongeClearsWaterloggedVoid(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos sponge = helper.absolutePos(CENTER);
        BlockPos stairs = sponge.east();
        level.setBlockAndUpdate(sponge, Blocks.SPONGE.defaultBlockState());
        level.setBlockAndUpdate(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        CompositionData species = new CompositionData("probe", List.of(new ElementCount(0, 2)));
        ContentField.get(level).put(stairs,
                new ContentCell(0.5, Map.of(species, 4.0), 300.0));
        SpongeContent.absorb(level, sponge, new AbsorbentSpec(ResourceLocation.parse("elesora:test"),
                List.of(ResourceLocation.parse("minecraft:sponge")), 1.0, 2, WET, DRY));
        if (!ContentField.get(level).cell(stairs).empty()) {
            helper.fail("sponge left liquid in the waterlogged block");
            return;
        }
        if (level.getBlockState(stairs).getValue(BlockStateProperties.WATERLOGGED)) {
            helper.fail("emptied waterlogged block still renders vanilla water");
            return;
        }
        helper.succeed();
    }
}

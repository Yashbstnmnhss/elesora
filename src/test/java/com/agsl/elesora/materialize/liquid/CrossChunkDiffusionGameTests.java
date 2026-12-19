package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class CrossChunkDiffusionGameTests {
    private static final BlockPos WEST = new BlockPos(15, 3, 0);
    private static final BlockPos EAST = new BlockPos(16, 3, 0);
    private static final double EPSILON = 1.0e-9;

    private CrossChunkDiffusionGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_cross_chunk_diffusion")
    public static void diffusionAcrossChunkBoundaryConservesEachSpecies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ChunkPos westChunk = new ChunkPos(WEST);
        ChunkPos eastChunk = new ChunkPos(EAST);
        level.getChunkAt(WEST);
        level.getChunkAt(EAST);
        if (!check(helper, (WEST.getX() & 15) == 15 && (EAST.getX() & 15) == 0
                        && westChunk.x + 1 == eastChunk.x && westChunk.z == eastChunk.z,
                "fixture is not on a chunk boundary")) {
            return;
        }
        if (!check(helper, level.getChunkSource().getChunkNow(westChunk.x, westChunk.z) != null
                        && level.getChunkSource().getChunkNow(eastChunk.x, eastChunk.z) != null,
                "fixture chunks are not loaded")) {
            return;
        }
        CompositionData first = species(table, 0, 0, 1);
        CompositionData second = species(table, 0, 0, 2);
        ContentCell westCell = new ContentCell(1.0, Map.of(first, 0.8, second, 0.2), 300.0);
        ContentCell eastCell = new ContentCell(0.5, Map.of(first, 0.1, second, 0.4), 350.0);
        SubstanceLiquidBlockEntity west = placeCell(level, WEST, westCell);
        SubstanceLiquidBlockEntity east = placeCell(level, EAST, eastCell);
        try {
            if (!check(helper, Miscibility.miscible(table, westCell, eastCell),
                    "fixture species are not miscible, no transfer would happen")) {
                return;
            }
            west.diffuse(level);
            ContentCell westAfter = west.cell();
            ContentCell eastAfter = east.cell();
            for (CompositionData species : List.of(first, second)) {
                double before = amount(westCell, species) + amount(eastCell, species);
                double after = amount(westAfter, species) + amount(eastAfter, species);
                if (!check(helper, Math.abs(before - after) <= EPSILON * Math.max(1.0, before),
                        "species not conserved: " + species + " " + before + " -> " + after)) {
                    return;
                }
            }
            double volumeBefore = westCell.volume() + eastCell.volume();
            double volumeAfter = westAfter.volume() + eastAfter.volume();
            if (!check(helper, Math.abs(volumeBefore - volumeAfter) <= EPSILON,
                    "volume not conserved: " + volumeBefore + " -> " + volumeAfter)) {
                return;
            }
            Elesora.LOGGER.info("CROSS_CHUNK_DIFFUSION west={} east={} "
                            + "note=target written before source, no crash recovery",
                    westAfter, eastAfter);
            helper.succeed();
        } finally {
            for (BlockPos pos : List.of(WEST, EAST, WEST.below(), EAST.below())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                ContentField.get(level).put(pos, ContentCell.EMPTY);
            }
        }
    }

    private static CompositionData species(ElementTable table, int element, int variant, int count) {
        String symbol = table.at(element).symbol();
        return new CompositionData(symbol + count, List.of(new ElementCount(element, variant, count)));
    }

    private static double amount(ContentCell cell, CompositionData species) {
        return cell.moles().getOrDefault(species, 0.0);
    }

    private static SubstanceLiquidBlockEntity placeCell(ServerLevel level, BlockPos pos, ContentCell cell) {
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock(), 3);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            throw new IllegalStateException("missing liquid block entity at " + pos);
        }
        holder.setCell(cell);
        return holder;
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }
}

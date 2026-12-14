package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.device.GaugeBlockItem;
import com.agsl.elesora.materialize.device.PressureGaugeBlock;
import com.agsl.elesora.materialize.device.ThermometerBlock;
import com.agsl.elesora.materialize.liquid.ContentDisplayBlock;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Function;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Elesora.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Elesora.MODID);

    private static final BlockBehaviour.Properties GAUGE_PROPERTIES = BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(0.4F)
            .sound(SoundType.STONE)
            .noOcclusion();
    public static final DeferredBlock<ThermometerBlock> THERMOMETER =
            register("thermometer", ThermometerBlock::new);
    public static final DeferredBlock<PressureGaugeBlock> PRESSURE_GAUGE =
            register("pressure_gauge", PressureGaugeBlock::new);
    private static final BlockBehaviour.Properties LIQUID_PROPERTIES = BlockBehaviour.Properties.of()
            .mapColor(MapColor.WATER)
            .replaceable()
            .noCollission()
            .strength(100.0F)
            .pushReaction(PushReaction.DESTROY)
            .noLootTable()
            .liquid()
            .sound(SoundType.EMPTY);
    public static final DeferredBlock<SubstanceLiquidBlock> SUBSTANCE = BLOCKS.register("substance",
            () -> new SubstanceLiquidBlock(ModFluids.SUBSTANCE.get(), LIQUID_PROPERTIES));
    public static final DeferredBlock<ContentDisplayBlock> CONTENT_DISPLAY =
            BLOCKS.register("content_display", () -> new ContentDisplayBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.NONE)
                            .strength(0.3F)
                            .sound(SoundType.GLASS)
                            .noOcclusion()
                            .isViewBlocking((state, level, pos) -> false)
                            .isSuffocating((state, level, pos) -> false)));
    public static final DeferredItem<BlockItem> CONTENT_DISPLAY_ITEM = ITEMS.register("content_display",
            () -> new BlockItem(CONTENT_DISPLAY.get(), new Item.Properties()));

    private ModBlocks() {
    }

    private static <T extends Block> DeferredBlock<T> register(String name,
                                                               Function<BlockBehaviour.Properties, T> factory) {
        DeferredBlock<T> block = BLOCKS.registerBlock(name, factory, GAUGE_PROPERTIES);
        ITEMS.register(name, () -> new GaugeBlockItem(block.get(),
                new Item.Properties(),
                "block." + Elesora.MODID + "." + name + ".desc"));
        return block;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}

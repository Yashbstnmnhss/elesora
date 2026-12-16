package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.container.ContainerBlock;
import com.agsl.elesora.materialize.device.GaugeBlockItem;
import com.agsl.elesora.materialize.device.PressureGaugeBlock;
import com.agsl.elesora.materialize.device.ThermometerBlock;
import com.agsl.elesora.materialize.form.FormBlock;
import com.agsl.elesora.materialize.form.FormBlockItem;
import com.agsl.elesora.materialize.form.FormBlocks;
import com.agsl.elesora.materialize.liquid.ContentDisplayBlock;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import net.minecraft.resources.ResourceLocation;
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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Elesora.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Elesora.MODID);
    private static final Map<ResourceLocation, DeferredBlock<? extends Block>> FORM_BLOCKS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, DeferredItem<FormBlockItem>> FORM_BLOCK_ITEMS = new LinkedHashMap<>();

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
    public static final DeferredBlock<ContainerBlock> CONTAINER = BLOCKS.register("container",
            () -> new ContainerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.0F)
                    .sound(SoundType.METAL)));
    public static final DeferredItem<BlockItem> CONTAINER_ITEM = ITEMS.register("container",
            () -> new BlockItem(CONTAINER.get(), new Item.Properties()));

    static {
        registerForm("block", FormBlocks.Cube::new, formProperties("block"));
        registerForm("slab", FormBlocks.Slab::new, formProperties("slab"));
        registerForm("stairs", FormBlocks.Stairs::new, formProperties("stairs"));
        registerForm("wall", FormBlocks.Wall::new, formProperties("wall"));
        registerForm("fence", FormBlocks.Fence::new, formProperties("fence"));
        registerForm("fence_gate", FormBlocks.FenceGate::new, formProperties("fence_gate"));
        registerForm("door", FormBlocks.Door::new, formProperties("door"));
        registerForm("trapdoor", FormBlocks.Trapdoor::new, formProperties("trapdoor"));
        registerForm("pane", FormBlocks.Pane::new, formProperties("pane"));
        registerForm("bars", FormBlocks.Pane::new, formProperties("bars"));
        registerForm("pillar", FormBlocks.Pillar::new, formProperties("pillar"));
        registerForm("carpet", FormBlocks.Carpet::new, formProperties("carpet"));
        registerForm("cluster", FormBlocks.Cluster::new, formProperties("cluster"));
    }

    private ModBlocks() {
    }

    private static BlockBehaviour.Properties formProperties(String form) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .mapColor(MapColor.NONE)
                .strength(2.0F)
                .sound(SoundType.STONE);
        return switch (form) {
            case "door", "trapdoor", "pane", "bars" -> properties.noOcclusion()
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false);
            case "cluster" -> properties.noOcclusion().noCollission()
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false);
            case "carpet" -> properties.noOcclusion();
            default -> properties;
        };
    }

    private static <T extends Block & FormBlock> void registerForm(String path,
                                                                   BiFunction<ResourceLocation, BlockBehaviour.Properties, T> factory,
                                                                   BlockBehaviour.Properties properties) {
        ResourceLocation formId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, path);
        DeferredBlock<T> block = BLOCKS.register("form_" + path, () -> factory.apply(formId, properties));
        DeferredItem<FormBlockItem> item = ITEMS.register("form_" + path,
                () -> new FormBlockItem(block.get(), formId, new Item.Properties()));
        FORM_BLOCKS.put(formId, block);
        FORM_BLOCK_ITEMS.put(formId, item);
    }

    private static <T extends Block> DeferredBlock<T> register(String name,
                                                               Function<BlockBehaviour.Properties, T> factory) {
        DeferredBlock<T> block = BLOCKS.registerBlock(name, factory, GAUGE_PROPERTIES);
        ITEMS.register(name, () -> new GaugeBlockItem(block.get(),
                new Item.Properties(),
                "block." + Elesora.MODID + "." + name + ".desc"));
        return block;
    }

    public static Block formBlock(ResourceLocation formId) {
        DeferredBlock<? extends Block> block = FORM_BLOCKS.get(formId);
        return block == null ? null : block.get();
    }

    public static Item formBlockItem(ResourceLocation formId) {
        DeferredItem<FormBlockItem> item = FORM_BLOCK_ITEMS.get(formId);
        return item == null ? null : item.get();
    }

    public static Block[] formBlocks() {
        return FORM_BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
    }

    public static Item[] formBlockItems() {
        return FORM_BLOCK_ITEMS.values().stream().map(DeferredItem::get).toArray(Item[]::new);
    }

    public static Map<ResourceLocation, DeferredBlock<? extends Block>> formBlockHolders() {
        return Collections.unmodifiableMap(FORM_BLOCKS);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}

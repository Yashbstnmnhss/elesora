package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropFormMolGameTests {
    private static final String BATCH = "serial_h1_drop_form_mol";
    private static final List<String> LINES = new ArrayList<>();
    private static final double EPS = 1.0e-9;

    private H1DropFormMolGameTests() {
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath(Elesora.MODID, path);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        Elesora.LOGGER.info("H1FORM_MOL {}", text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-form-mol-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
        } catch (IOException error) {
            Elesora.LOGGER.error("H1FORM_MOL save failed {}", error.toString());
        }
    }

    private static String identity(CompositionData value) {
        return "formula=" + value.formula() + " counts=" + value.counts()
                + " variants=" + value.counts().stream().map(ElementCount::variantId).toList()
                + " structureHash=" + value.identity().structureHash()
                + " canonicalKey=" + value.canonicalKey();
    }

    private static CompositionData validMarkedMaterial(ElementTable table) {
        if (table == null) {
            return null;
        }
        for (Element element : table.elements()) {
            for (int count = 1; count <= 3; count++) {
                CompositionData candidate = new CompositionData("M" + count,
                        new SpeciesIdentity(List.of(new ElementCount(element.index(), 3, count)),
                                Optional.of(4021L)));
                boolean valid = true;
                for (String path : List.of("ingot", "block", "plate")) {
                    if (!FormProperties.of(form(path), candidate).formValid()) {
                        valid = false;
                        break;
                    }
                }
                if (valid) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static ItemStack make(String path, CompositionData material) {
        ResourceLocation id = form(path);
        FormRules.Placement placement = FormRulesHolder.get().byId(id).placement();
        ItemStack stack = (placement == FormRules.Placement.BLOCK
                ? FormMaterializer.blockItem(id, material)
                : FormMaterializer.item(id, material)).orElse(null);
        if (stack == null) {
            throw new IllegalStateException("form not materialized: " + id);
        }
        return stack;
    }

    private static ResourceLocation formOfBlock(Block block) {
        for (FormRules.Rule rule : FormRulesHolder.get().rules()) {
            if (rule.placement() == FormRules.Placement.BLOCK
                    && ModBlocks.formBlock(rule.id()) == block) {
                return rule.id();
            }
        }
        return null;
    }

    private static CompositionData liquidMaterial(ContentCell cell, CompositionData expected) {
        for (CompositionData species : cell.moles().keySet()) {
            if (species.equals(expected)) {
                return species;
            }
        }
        return null;
    }

    private static ContentCell findCell(ServerLevel level, BlockPos pos, CompositionData material) {
        ContentCell direct = ContentField.get(level).cell(pos);
        if (liquidMaterial(direct, material) != null) {
            return direct;
        }
        for (ContentCell cell : ContentField.get(level).snapshot().values()) {
            if (liquidMaterial(cell, material) != null) {
                return cell;
            }
        }
        return direct;
    }

    private static double liquidTemperature(ElementTable table, CompositionData material,
                                            double ambient, double pressure) {
        FormThermal.State base = FormThermal.state(table, material, 300.0, pressure);
        if (!(base.boilingPoint() > base.meltingPoint() + 1.0)) {
            return Double.NaN;
        }
        double candidate = (base.meltingPoint() + base.boilingPoint()) * 0.5;
        if (candidate <= ambient) {
            candidate = Math.min(base.boilingPoint() - 0.5, ambient + 1.0);
        }
        FormThermal.State at = FormThermal.state(table, material, candidate, pressure);
        return at.phase() == Phase.LIQUID ? candidate : Double.NaN;
    }

    private static double solidTemperature(ElementTable table, CompositionData material,
                                           double ambient, double pressure) {
        double candidate = ambient;
        if (FormThermal.state(table, material, candidate, pressure).phase() != Phase.SOLID) {
            double melt = FormThermal.state(table, material, 300.0, pressure).meltingPoint();
            candidate = Math.max(1.0, melt - 1.0);
        }
        return FormThermal.state(table, material, candidate, pressure).phase() == Phase.SOLID
                ? candidate : Double.NaN;
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void identityUnitsAndTwoSemantics(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData material = validMarkedMaterial(table);
        if (material == null) {
            helper.fail("no composition valid for ingot, block and plate");
            return;
        }
        double fixed = FormKineticsRules.Holder.get().reactionMoles();
        for (String path : List.of("ingot", "block", "plate")) {
            ResourceLocation id = form(path);
            ItemStack stack = make(path, material);
            FormMaterializer.Materialized extracted = FormMaterializer.extract(stack).orElse(null);
            int units = FormConversion.units(id);
            double volume = FormPhysical.volume(id);
            double dissolveMoles = volume * fixed;
            if (extracted == null || !extracted.form().equals(id)
                    || !material.equals(extracted.material())) {
                helper.fail("form identity lost: " + id);
                return;
            }
            record("baseline", "form=" + id + " stackCount=" + stack.getCount()
                    + " " + identity(extracted.material())
                    + " component=" + identity(stack.get(ElesoraComponents.COMPOSITION.get()))
                    + " units=" + units + " totalUnits=" + FormConversion.totalUnits(stack)
                    + " volume=" + volume + " mass=" + FormPhysical.mass(table, material, id)
                    + " density=" + FormPhysical.density(table, material, id));
            record("semantics", "form=" + id + " fixedReactionMoles=" + fixed
                    + " volumeTimesReactionMoles=" + dissolveMoles
                    + " delta=" + (dissolveMoles - fixed)
                    + " ratio=" + (fixed <= 0.0 ? 0.0 : dissolveMoles / fixed)
                    + " dissolvePath=FormItem.useOn(volume*reactionMoles)"
                    + " overheatPath=FormThermal.overheatItem(fixed reactionMoles)");
            if (units <= 0 || volume <= 0.0) {
                helper.fail("non-positive units or volume: " + id);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void conversionIdentityAndUnits(GameTestHelper helper) {
        CompositionData material = validMarkedMaterial(ElementTableHolder.get());
        if (material == null) {
            helper.fail("no composition valid for ingot, block and plate");
            return;
        }
        assertConversion(helper, "ingot", "block", 9, 1);
        assertConversion(helper, "block", "ingot", 1, 9);
        assertConversion(helper, "ingot", "plate", 3, 9);
        FormConversion.Plan missing = FormConversion.plan(form("plate"), material,
                FormConversion.units(form("plate")), form("ingot"), "crafting").orElse(null);
        record("conversion", "plate->ingot station=crafting result=NO_REAL_ENTRY readOnlyComparison plan="
                + missing);
        if (missing != null) {
            helper.fail("unexpected plate_to_ingot conversion");
            return;
        }
        helper.succeed();
    }

    private static void assertConversion(GameTestHelper helper, String inputPath, String outputPath,
                                         int count, int expectedCount) {
        CompositionData material = validMarkedMaterial(ElementTableHolder.get());
        int inputUnits = FormConversion.units(form(inputPath)) * count;
        FormConversion.Plan plan = FormConversion.plan(form(inputPath), material, inputUnits,
                form(outputPath), "crafting").orElse(null);
        ItemStack output = count == 1
                ? FormConversion.convert(make(inputPath, material), form(outputPath)).orElse(null)
                : FormConversion.convertUnits(form(inputPath), material, inputUnits,
                        form(outputPath), "crafting", null).orElse(null);
        if (output == null || plan == null) {
            helper.fail("no conversion output " + inputPath + "->" + outputPath);
            return;
        }
        FormMaterializer.Materialized extracted = FormMaterializer.extract(output).orElse(null);
        int outputUnits = FormConversion.units(extracted == null ? null : extracted.form()) * output.getCount();
        record("conversion", inputPath + "->" + outputPath
                + " before=" + identity(material) + " beforeUnits=" + inputUnits
                + " outputForm=" + (extracted == null ? null : extracted.form())
                + " outputCount=" + output.getCount() + " afterUnits=" + outputUnits
                + " unitsConserved=" + (inputUnits == outputUnits)
                + " after=" + (extracted == null ? "null" : identity(extracted.material()))
                + " identityPreserved=" + (extracted != null && material.equals(extracted.material())));
        if (extracted == null || inputUnits != outputUnits
                || !material.equals(extracted.material())
                || plan.count() != expectedCount) {
            helper.fail("conversion changed identity or units " + inputPath + "->" + outputPath);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = BATCH)
    public static void meltingUsesFixedReactionMoles(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData material = validMarkedMaterial(table);
        if (material == null) {
            helper.fail("no composition valid for melting");
            return;
        }
        double fixed = FormKineticsRules.Holder.get().reactionMoles();
        double pressure = ThermoHolder.get().standardPressure();
        for (String path : List.of("ingot", "block", "plate")) {
            BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)).above(40);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            HeatLedger.clear(level);
            FieldManager.clearGas(level);
            double ambient = LiquidFieldManager.ambient(level, pos);
            double hot = liquidTemperature(table, material, ambient, pressure);
            if (!Double.isFinite(hot)) {
                record("melting", "form=" + form(path) + " result=NO_LIQUID_INTERVAL readOnlyComparison fixed="
                        + fixed);
                continue;
            }
            double molesBefore = fixed;
            boolean changed;
            if (path.equals("block")) {
                level.setBlockAndUpdate(pos, ModBlocks.formBlock(form("block")).defaultBlockState());
                var entity = level.getBlockEntity(pos);
                if (!(entity instanceof FormBlockEntity formBlock)) {
                    helper.fail("form block entity missing before melting");
                    return;
                }
                formBlock.setComposition(material);
                formBlock.setTemperature(hot);
                changed = FormThermal.tryTransition(level, pos, table);
            } else {
                ItemStack stack = make(path, material);
                FormHeat.apply(stack, hot, ambient);
                changed = FormThermal.overheatItem(level, table, stack, pos, ambient);
                record("melting", "form=" + form(path) + " entry=overheatItem stackAfter="
                        + stack.getCount() + " temperature=" + hot);
            }
            ContentCell cell = findCell(level, pos, material);
            double molesAfter = liquidMaterial(cell, material) == null
                    ? 0.0 : cell.moles().get(liquidMaterial(cell, material));
            record("melting", "form=" + form(path) + " entry="
                    + (path.equals("block") ? "tryTransition" : "overheatItem")
                    + " changed=" + changed + " beforeIdentity=" + identity(material)
                    + " beforeMoles=" + molesBefore + " volumeTimesReactionMoles="
                    + (FormPhysical.volume(form(path)) * fixed)
                    + " afterIdentity=" + (liquidMaterial(cell, material) == null
                            ? "none" : identity(liquidMaterial(cell, material)))
                    + " afterMoles=" + molesAfter + " afterVolume=" + cell.volume()
                    + " afterAtomMoles=" + cell.atomMoles()
                    + " fixedMoles=" + fixed);
            if (!changed || Math.abs(molesAfter - fixed) > 1.0e-6
                    || liquidMaterial(cell, material) == null
                    || !material.equals(liquidMaterial(cell, material))) {
                helper.fail("melting did not deliver fixed reactionMoles for " + path
                        + " changed=" + changed + " cell=" + cell);
                return;
            }
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            HeatLedger.clear(level);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = BATCH)
    public static void dissolutionUsesVolumeTimesReactionMoles(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData material = validMarkedMaterial(table);
        if (material == null || table.elements().size() < 2) {
            helper.fail("no composition valid for dissolution");
            return;
        }
        double fixed = FormKineticsRules.Holder.get().reactionMoles();
        int solventIndex = (material.counts().getFirst().elementIndex() + 1) % table.elements().size();
        CompositionData solvent = new CompositionData("S2", List.of(new ElementCount(solventIndex, 2)));
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)).above(60);
        level.setBlockAndUpdate(pos, ModBlocks.CONTENT_DISPLAY.get().defaultBlockState());
        ContentField field = ContentField.get(level);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        try {
            for (String path : List.of("ingot", "block", "plate")) {
                field.put(pos, ContentCell.of(solvent, 10.0, 0.4, 450.0));
                double dose = FormPhysical.volume(form(path)) * fixed;
                if (path.equals("block")) {
                    record("dissolution", "form=" + form(path)
                            + " result=NO_REAL_ENTRY readOnlyComparison blockItemPlacesInstead"
                            + " volumeTimesReactionMoles=" + dose + " fixed=" + fixed);
                    continue;
                }
                ItemStack stack = make(path, material);
                stack.setCount(2);
                player.setShiftKeyDown(true);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                stack.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(
                        player, InteractionHand.MAIN_HAND, hit));
                ContentCell after = field.cell(pos);
                double dissolved = after.moles().getOrDefault(material, 0.0);
                record("dissolution", "form=" + form(path) + " entry=FormItem.useOn"
                        + " beforeIdentity=" + identity(material) + " beforeMoles=0"
                        + " volume=" + FormPhysical.volume(form(path))
                        + " volumeTimesReactionMoles=" + dose
                        + " fixedReactionMoles=" + fixed
                        + " afterMoles=" + dissolved + " afterVolume=" + after.volume()
                        + " afterAtomMoles=" + after.atomMoles()
                        + " afterIdentity=" + (dissolved > 0.0 ? identity(material) : "none")
                        + " stackAfter=" + stack.getCount()
                        + " solventMoles=" + after.moles().getOrDefault(solvent, 0.0));
                if (Math.abs(dissolved - dose) > 1.0e-6 || stack.getCount() != 1) {
                    helper.fail("dissolution dose mismatch for " + path + " expected=" + dose
                            + " actual=" + dissolved + " stack=" + stack.getCount());
                    return;
                }
            }
        } finally {
            player.setShiftKeyDown(false);
            field.put(pos, ContentCell.EMPTY);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = BATCH)
    public static void solidificationUsesFixedReactionMoles(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData material = validMarkedMaterial(table);
        if (material == null) {
            helper.fail("no composition valid for solidification");
            return;
        }
        double fixed = FormKineticsRules.Holder.get().reactionMoles();
        double pressure = ThermoHolder.get().standardPressure();
        for (String path : List.of("ingot", "block", "plate")) {
            BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)).above(80);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            HeatLedger.clear(level);
            FieldManager.clearGas(level);
            double cold = solidTemperature(table, material, LiquidFieldManager.ambient(level, pos), pressure);
            if (!Double.isFinite(cold)) {
                record("solidification", "form=" + form(path)
                        + " result=NO_SOLID_INTERVAL readOnlyComparison fixed=" + fixed);
                continue;
            }
            ContentField.get(level).put(pos, ContentCell.of(material, fixed, 1.0, cold));
            ContentCell before = ContentField.get(level).cell(pos);
            boolean changed = FormThermal.solidifyLiquid(level, pos, table);
            var entity = level.getBlockEntity(pos);
            CompositionData after = entity instanceof FormBlockEntity formBlock
                    ? formBlock.composition() : null;
            ResourceLocation outputBlock = after == null ? null : net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .getKey(level.getBlockState(pos).getBlock());
            ResourceLocation outputForm = after == null ? null : formOfBlock(level.getBlockState(pos).getBlock());
            record("solidification", "form=" + form(path) + " entry=solidifyLiquid"
                    + " beforeIdentity=" + identity(material) + " beforeMoles="
                    + before.moles().getOrDefault(material, 0.0) + " beforeAtomMoles=" + before.atomMoles()
                    + " fixedMoles=" + fixed
                    + " changed=" + changed + " outputBlock=" + outputBlock + " outputForm=" + outputForm
                    + " afterIdentity=" + (after == null ? "none" : identity(after))
                    + " afterUnits=" + (outputForm == null ? 0 : FormConversion.units(outputForm))
                    + " afterCellMoles=" + ContentField.get(level).cell(pos).totalMoles()
                    + " note=outputIsHighestUnitBlockForm noIngotOrPlateSpecificEntry");
            if (!changed || after == null || !material.equals(after)
                    || ContentField.get(level).cell(pos).totalMoles() > EPS) {
                helper.fail("solidification did not keep identity for " + path + " changed=" + changed);
                return;
            }
            ContentField.get(level).put(pos, ContentCell.EMPTY);
            HeatLedger.clear(level);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }
}

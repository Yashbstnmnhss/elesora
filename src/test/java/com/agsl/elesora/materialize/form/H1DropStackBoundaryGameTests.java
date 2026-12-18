package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropStackBoundaryGameTests {
    private static final String BATCH = "serial_h1_drop_stack_boundary";
    private static final double EPS = 1.0e-9;
    private static final List<String> LINES = new ArrayList<>();

    private H1DropStackBoundaryGameTests() {
    }

    private record MaterialCase(CompositionData material, double temperature, double meltingPoint, double boilingPoint) {
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath(Elesora.MODID, path);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        Elesora.LOGGER.info("H1DROP_STACK {}", text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-stack-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
        } catch (IOException error) {
            Elesora.LOGGER.error("H1DROP_STACK save failed {}", error.toString());
        }
    }

    private static String compositionText(CompositionData value) {
        if (value == null) {
            return "null";
        }
        return value.formula() + "[counts=" + value.counts()
                + ",hash=" + value.identity().structureHash()
                + ",key=" + value.canonicalKey() + "]";
    }

    private static String finishText(FinishAssembly parts) {
        if (parts == null) {
            return "null";
        }
        return "parts[base=" + compositionText(parts.base())
                + ",finish=" + compositionText(parts.finish())
                + ",inputs=" + parts.inputs() + "]";
    }

    private static String cellText(ContentCell cell) {
        if (cell == null) {
            return "null";
        }
        if (cell.empty()) {
            return "EMPTY[volume=" + cell.volume() + ",temp=" + cell.temperature() + "]";
        }
        StringBuilder moles = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!first) {
                moles.append(",");
            }
            first = false;
            moles.append(compositionText(entry.getKey())).append("=").append(entry.getValue());
        }
        moles.append("}");
        return "cell[volume=" + cell.volume() + ",totalMoles=" + cell.totalMoles()
                + ",temp=" + cell.temperature() + ",moles=" + moles + "]";
    }

    private static String stackText(ItemStack stack) {
        if (stack == null) {
            return "null";
        }
        Double heat = FormHeat.temperatureOf(stack);
        return "stack[item=" + BuiltInRegistries.ITEM.getKey(stack.getItem())
                + ",count=" + stack.getCount()
                + ",composition=" + compositionText(stack.get(ElesoraComponents.COMPOSITION.get()))
                + ",content=" + cellText(stack.get(ElesoraComponents.CONTENT_CELL.get()))
                + ",parts=" + finishText(stack.get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                + ",heat=" + (heat == null ? "null" : heat)
                + ",structure=" + stack.get(ElesoraComponents.STRUCTURE.get())
                + ",components=" + stack.getComponents() + "]";
    }

    private static String ledgerText(HeatLedger.Report report) {
        return "ledger[total=" + report.total() + ",cells=" + report.cells()
                + ",gas=" + report.gas() + ",reservoirs=" + report.reservoirs()
                + ",solids=" + report.solids() + ",items=" + report.items()
                + ",latent=" + report.latent() + ",environment=" + report.environment() + "]";
    }

    private static String gasNodeText(GasGrid.Node node) {
        if (node == null) {
            return "null";
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
            parts.add(entry.getKey().formula() + "|" + entry.getKey().identity().key()
                    + "=" + entry.getValue().moles());
        }
        parts.sort(String::compareTo);
        return "node[x=" + node.x() + ",y=" + node.y() + ",z=" + node.z()
                + ",amount=" + node.amount() + ",temp=" + node.temperature()
                + ",parts=" + parts + "]";
    }

    private static boolean sameStack(ItemStack expected, ItemStack actual) {
        return expected.getCount() == actual.getCount() && ItemStack.matches(expected, actual);
    }

    private static boolean heatConserved(HeatLedger.Report before, HeatLedger.Report after) {
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        return Math.abs(after.total() - before.total()) <= tolerance;
    }

    private static boolean neighborsEmpty(ContentField field, BlockPos center) {
        for (Direction direction : Direction.values()) {
            if (!field.cell(center.relative(direction)).empty()) {
                return false;
            }
        }
        return true;
    }

    private static void reset(ServerLevel level) {
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        HeatLedger.clear(level);
    }

    private static double applyHeat(ItemStack stack, double temperature, double ambient) {
        FormHeat.apply(stack, temperature, ambient);
        Double stored = FormHeat.temperatureOf(stack);
        return stored == null ? Double.NaN : stored;
    }

    private static double quantize(double temperature) {
        return Math.round(HeatRules.Holder.get().clamp(temperature) * 10.0) / 10.0;
    }

    private static boolean survivesRelax(Compound compound, Phase target, double temperature,
                                         double ambient, int steps) {
        var thermo = ThermoHolder.get();
        double pressure = thermo.standardPressure();
        double relax = HeatRules.Holder.get().ambientRelax();
        double current = quantize(temperature);
        for (int step = 0; step <= steps; step++) {
            if (compound.phase(current, pressure, thermo) != target) {
                return false;
            }
            if (step == steps) {
                break;
            }
            double relaxed = current + (ambient - current) * Math.max(0.0, Math.min(1.0, relax));
            current = quantize(relaxed);
        }
        return true;
    }

    private static MaterialCase findPhaseMaterial(ElementTable table, double ambient, int steps, Phase target) {
        if (table == null || table.elements().isEmpty()) {
            return null;
        }
        var thermo = ThermoHolder.get();
        if (thermo == null) {
            return null;
        }
        double pressure = thermo.standardPressure();
        for (var element : table.elements()) {
            for (int count = 1; count <= 4; count++) {
                for (boolean hashed : new boolean[]{true, false}) {
                    CompositionData candidate = hashed
                            ? new CompositionData("M" + count,
                            new SpeciesIdentity(List.of(new ElementCount(element.index(), 3, count)), Optional.of(4021L)))
                            : new CompositionData("M" + count, List.of(new ElementCount(element.index(), 3, count)));
                    if (!FormProperties.of(form("ingot"), candidate).formValid()) {
                        continue;
                    }
                    Compound compound = CompoundGenerator.create(table, candidate.counts());
                    if (compound == null) {
                        continue;
                    }
                    double melting = compound.meltingPoint(thermo);
                    double boiling = compound.boilingPoint(thermo);
                    double low = target == Phase.LIQUID
                            ? Math.max(melting + 0.1, ambient + 0.5)
                            : Math.max(boiling + 0.1, ambient + 0.5);
                    double high = 4990.0;
                    if (target == Phase.LIQUID) {
                        high = Math.min(high, boiling - 0.1);
                    }
                    if (!(high > low + 0.2) || compound.phase(low, pressure, thermo) != target) {
                        continue;
                    }
                    double upper;
                    if (compound.phase(high, pressure, thermo) == target) {
                        upper = high;
                    } else {
                        double lo = low;
                        double hi = high;
                        for (int iteration = 0; iteration < 60; iteration++) {
                            double mid = (lo + hi) * 0.5;
                            if (compound.phase(mid, pressure, thermo) == target) {
                                lo = mid;
                            } else {
                                hi = mid;
                            }
                        }
                        upper = lo;
                    }
                    double temperature = Math.floor(upper * 10.0) / 10.0;
                    if (!(temperature > ambient + 0.1) || temperature > 5000.0
                            || compound.phase(temperature, pressure, thermo) != target
                            || !survivesRelax(compound, target, temperature, ambient, steps)) {
                        continue;
                    }
                    return new MaterialCase(candidate, temperature, melting, boiling);
                }
            }
        }
        return null;
    }

    private static ItemStack waxedStack() {
        CompositionData base = new CompositionData("B3",
                new SpeciesIdentity(List.of(new ElementCount(0, 1, 3)), Optional.of(11L)));
        CompositionData film = new CompositionData("F4",
                new SpeciesIdentity(List.of(new ElementCount(0, 1, 4)), Optional.of(22L)));
        ItemStack copper = new ItemStack(Items.COPPER_BLOCK);
        copper.set(ElesoraComponents.COMPOSITION.get(), base);
        ItemStack honey = new ItemStack(Items.HONEYCOMB);
        honey.set(ElesoraComponents.COMPOSITION.get(), film);
        ItemStack result = new ItemStack(Items.WAXED_COPPER_BLOCK);
        if (!CraftingComposition.attachFinish(new SimpleContainer(copper, honey), result)) {
            return ItemStack.EMPTY;
        }
        return result;
    }

    private static ItemStack contentStack(ServerLevel level, BlockPos fillPos, CompositionData material, int count) {
        ContentField field = ContentField.get(level);
        field.put(fillPos, ContentCell.of(material, 0.5, 0.25, 300.0));
        ItemStack stack = FormMaterializer.item(form("ingot"), material).orElse(null);
        if (stack == null) {
            field.put(fillPos, ContentCell.EMPTY);
            return null;
        }
        boolean filled = LiquidCarrier.fill(level, fillPos, stack).consumesAction();
        field.put(fillPos, ContentCell.EMPTY);
        if (!filled || !stack.has(ElesoraComponents.CONTENT_CELL.get())) {
            return null;
        }
        if (count > 1) {
            stack.setCount(count);
        }
        return stack;
    }

    private static ServerPlayer addTickedPlayer(ServerLevel level, BlockPos pos) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "h1-drop-stack-test");
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile,
                ClientInformation.createDefault());
        player.setGameMode(GameType.SURVIVAL);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.players().add(player);
        return player;
    }

    private static ItemEntity spawnItem(ServerLevel level, BlockPos pos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, stack);
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        entity.setPickUpDelay(32767);
        entity.setUnlimitedLifetime();
        level.addFreshEntity(entity);
        return entity;
    }

    private static double partMoles(GasGrid.Node node, GasSubstance substance) {
        if (node == null) {
            return 0.0;
        }
        var parcel = node.parts().get(substance);
        return parcel == null ? 0.0 : parcel.moles();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void protectedStacksRejectOverheatAndStillExchangeHeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos secondPos = pos.east(2);
        BlockPos fillPos = pos.offset(0, 0, 2);
        List<ItemEntity> entities = new ArrayList<>();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(secondPos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(fillPos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 2, Phase.LIQUID);
            if (material == null) {
                helper.fail("no liquid ingot material found");
                return;
            }
            ItemStack content = contentStack(level, fillPos, material.material(), 2);
            if (content == null) {
                helper.fail("content stack fixture missing");
                return;
            }
            ItemStack waxed = waxedStack().copyWithCount(2);
            if (waxed.isEmpty() || !waxed.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
                helper.fail("waxed assembly fixture missing");
                return;
            }
            List<ItemStack> stacks = List.of(content, waxed);
            List<String> labels = List.of("CONTENT_CELL", "FINISH_ASSEMBLY");
            for (int index = 0; index < stacks.size(); index++) {
                ItemStack stack = stacks.get(index);
                String label = labels.get(index);
                double stored = applyHeat(stack, material.temperature(), ambient);
                if (!(stored > ambient)) {
                    helper.fail("protected stack did not accept heat " + label);
                    return;
                }
                ItemStack before = stack.copy();
                HeatLedger.Report ledgerBefore = HeatLedger.report(level);
                ContentCell targetBefore = ContentField.get(level).cell(pos);
                boolean changed = FormThermal.overheatItem(level, table, stack, pos, ambient);
                HeatLedger.Report ledgerAfter = HeatLedger.report(level);
                ContentCell targetAfter = ContentField.get(level).cell(pos);
                record("protected_direct", "case=" + label
                        + " changed=" + changed
                        + " before=" + stackText(before)
                        + " after=" + stackText(stack)
                        + " targetBefore=" + cellText(targetBefore)
                        + " targetAfter=" + cellText(targetAfter)
                        + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                        + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
                if (changed || !sameStack(before, stack) || !targetAfter.empty() || !targetAfter.equals(targetBefore)
                        || !heatConserved(ledgerBefore, ledgerAfter)) {
                    helper.fail("protected stack converted or changed: " + label);
                    return;
                }
            }
            ContentField field = ContentField.get(level);
            field.put(pos, ContentCell.EMPTY);
            field.put(secondPos, ContentCell.EMPTY);
            ItemStack contentEntityStack = content.copy();
            ItemStack waxedEntityStack = waxed.copy();
            Double contentTempBefore = FormHeat.temperatureOf(contentEntityStack);
            Double waxedTempBefore = FormHeat.temperatureOf(waxedEntityStack);
            ItemEntity contentEntity = spawnItem(level, pos, contentEntityStack);
            entities.add(contentEntity);
            ItemEntity waxedEntity = spawnItem(level, secondPos, waxedEntityStack);
            entities.add(waxedEntity);
            HeatLedger.Report tickBefore = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report tickAfter = HeatLedger.report(level);
            ItemStack contentAfter = contentEntity.getItem();
            ItemStack waxedAfter = waxedEntity.getItem();
            Double contentTempAfter = FormHeat.temperatureOf(contentAfter);
            Double waxedTempAfter = FormHeat.temperatureOf(waxedAfter);
            record("protected_tick", "case=CONTENT_CELL"
                    + " entityAlive=" + contentEntity.isAlive()
                    + " countBefore=2 countAfter=" + contentAfter.getCount()
                    + " tempBefore=" + contentTempBefore + " tempAfter=" + contentTempAfter
                    + " compositionBefore=" + compositionText(content.get(ElesoraComponents.COMPOSITION.get()))
                    + " compositionAfter=" + compositionText(contentAfter.get(ElesoraComponents.COMPOSITION.get()))
                    + " contentBefore=" + cellText(content.get(ElesoraComponents.CONTENT_CELL.get()))
                    + " contentAfter=" + cellText(contentAfter.get(ElesoraComponents.CONTENT_CELL.get()))
                    + " targetCell=" + cellText(field.cell(pos))
                    + " " + ledgerText(tickBefore) + " -> " + ledgerText(tickAfter)
                    + " heatConserved=" + heatConserved(tickBefore, tickAfter));
            record("protected_tick", "case=FINISH_ASSEMBLY"
                    + " entityAlive=" + waxedEntity.isAlive()
                    + " countBefore=2 countAfter=" + waxedAfter.getCount()
                    + " tempBefore=" + waxedTempBefore + " tempAfter=" + waxedTempAfter
                    + " compositionBefore=" + compositionText(waxed.get(ElesoraComponents.COMPOSITION.get()))
                    + " compositionAfter=" + compositionText(waxedAfter.get(ElesoraComponents.COMPOSITION.get()))
                    + " partsBefore=" + finishText(waxed.get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                    + " partsAfter=" + finishText(waxedAfter.get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                    + " targetCell=" + cellText(field.cell(secondPos))
                    + " " + ledgerText(tickBefore) + " -> " + ledgerText(tickAfter)
                    + " heatConserved=" + heatConserved(tickBefore, tickAfter));
            if (!contentEntity.isAlive() || contentAfter.getCount() != 2
                    || contentTempAfter == null || contentTempBefore == null
                    || !(contentTempAfter < contentTempBefore) || !(contentTempAfter > ambient)
                    || !material.material().equals(contentAfter.get(ElesoraComponents.COMPOSITION.get()))
                    || contentAfter.get(ElesoraComponents.CONTENT_CELL.get()) == null
                    || !contentAfter.get(ElesoraComponents.CONTENT_CELL.get())
                    .equals(content.get(ElesoraComponents.CONTENT_CELL.get()))
                    || !field.cell(pos).empty() || !field.cell(secondPos).empty()
                    || !heatConserved(tickBefore, tickAfter)) {
                helper.fail("content-bearing stack changed or converted while hot");
                return;
            }
            if (!waxedEntity.isAlive() || waxedAfter.getCount() != 2
                    || waxedTempAfter == null || waxedTempBefore == null
                    || !(waxedTempAfter < waxedTempBefore) || !(waxedTempAfter > ambient)
                    || !waxedAfter.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                    || !waxedAfter.get(ElesoraComponents.FINISH_ASSEMBLY.get())
                    .equals(waxed.get(ElesoraComponents.FINISH_ASSEMBLY.get()))
                    || !waxedAfter.get(ElesoraComponents.COMPOSITION.get())
                    .equals(waxed.get(ElesoraComponents.COMPOSITION.get()))
                    || !heatConserved(tickBefore, tickAfter)) {
                helper.fail("waxed stack changed or converted while hot");
                return;
            }
        } finally {
            for (ItemEntity entity : entities) {
                entity.discard();
            }
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void multiStackAndFullTargetLiquidOverheat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 2));
        ContentField field = ContentField.get(level);
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 0, Phase.LIQUID);
            if (material == null) {
                helper.fail("no liquid ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("ingot form not materialized");
                return;
            }
            stack.setCount(3);
            double hot = applyHeat(stack, material.temperature(), ambient);
            if (!(hot > ambient)) {
                helper.fail("multi stack did not accept heat");
                return;
            }
            FormThermal.State phase = FormThermal.state(table, material.material(), hot,
                    ThermoHolder.get().standardPressure());
            CompositionData other = new CompositionData("OCC", List.of(new ElementCount(0, 9, 1)));
            ContentCell occupied = ContentCell.of(other, 2.5, 1.0, 320.0);
            field.put(pos, occupied);
            ItemStack fullBefore = stack.copy();
            HeatLedger.Report fullLedgerBefore = HeatLedger.report(level);
            boolean fullChanged = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report fullLedgerAfter = HeatLedger.report(level);
            ContentCell fullTargetAfter = field.cell(pos);
            record("multi_stack", "case=FULL_TARGET phase=" + phase.phase()
                    + " reactionMoles=" + FormKineticsRules.Holder.get().reactionMoles()
                    + " changed=" + fullChanged
                    + " before=" + stackText(fullBefore)
                    + " after=" + stackText(stack)
                    + " targetBefore=" + cellText(occupied)
                    + " targetAfter=" + cellText(fullTargetAfter)
                    + " neighborsEmpty=" + neighborsEmpty(field, pos)
                    + " " + ledgerText(fullLedgerBefore) + " -> " + ledgerText(fullLedgerAfter)
                    + " heatConserved=" + heatConserved(fullLedgerBefore, fullLedgerAfter));
            if (fullChanged || !sameStack(fullBefore, stack) || !fullTargetAfter.equals(occupied)
                    || !neighborsEmpty(field, pos) || !heatConserved(fullLedgerBefore, fullLedgerAfter)) {
                helper.fail("full target consumed or spilled multi stack");
                return;
            }
            ContentCell partial = ContentCell.of(other, 1.25, 0.5, 320.0);
            field.put(pos, partial);
            ItemStack partialBefore = stack.copy();
            HeatLedger.Report partialLedgerBefore = HeatLedger.report(level);
            boolean partialChanged = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report partialLedgerAfter = HeatLedger.report(level);
            record("multi_stack", "case=PARTIAL_TARGET changed=" + partialChanged
                    + " before=" + stackText(partialBefore)
                    + " after=" + stackText(stack)
                    + " targetBefore=" + cellText(partial)
                    + " targetAfter=" + cellText(field.cell(pos))
                    + " neighborsEmpty=" + neighborsEmpty(field, pos)
                    + " " + ledgerText(partialLedgerBefore) + " -> " + ledgerText(partialLedgerAfter)
                    + " heatConserved=" + heatConserved(partialLedgerBefore, partialLedgerAfter));
            if (partialChanged || !sameStack(partialBefore, stack)
                    || !field.cell(pos).equals(partial) || !neighborsEmpty(field, pos)
                    || !heatConserved(partialLedgerBefore, partialLedgerAfter)) {
                helper.fail("partial target consumed or spilled multi stack");
                return;
            }
            field.put(pos, ContentCell.EMPTY);
            HeatLedger.Report successLedgerBefore = HeatLedger.report(level);
            boolean success = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report successLedgerAfter = HeatLedger.report(level);
            ContentCell accepted = field.cell(pos);
            ItemStack expectedRemain = fullBefore.copy();
            expectedRemain.shrink(1);
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            record("multi_stack", "case=EMPTY_TARGET changed=" + success
                    + " before=" + stackText(fullBefore)
                    + " after=" + stackText(stack)
                    + " expectedAfterCount=" + expectedRemain.getCount()
                    + " targetBefore=" + cellText(ContentCell.EMPTY)
                    + " targetAfter=" + cellText(accepted)
                    + " reactionMoles=" + expectedMoles
                    + " neighborsEmpty=" + neighborsEmpty(field, pos)
                    + " " + ledgerText(successLedgerBefore) + " -> " + ledgerText(successLedgerAfter)
                    + " heatConserved=" + heatConserved(successLedgerBefore, successLedgerAfter));
            if (!success || !sameStack(expectedRemain, stack) || stack.getCount() != 2
                    || accepted.moles().size() != 1
                    || !accepted.moles().containsKey(material.material())
                    || Math.abs(accepted.moles().get(material.material()) - expectedMoles) > EPS
                    || Math.abs(accepted.volume() - 1.0) > EPS
                    || Math.abs(accepted.temperature() - hot) > EPS
                    || !neighborsEmpty(field, pos)
                    || !heatConserved(successLedgerBefore, successLedgerAfter)) {
                helper.fail("multi stack overheat did not consume one exact unit");
                return;
            }
            ItemStack afterAccept = stack.copy();
            HeatLedger.Report secondLedgerBefore = HeatLedger.report(level);
            boolean second = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report secondLedgerAfter = HeatLedger.report(level);
            record("multi_stack", "case=FULL_AFTER_ACCEPT changed=" + second
                    + " before=" + stackText(afterAccept)
                    + " after=" + stackText(stack)
                    + " targetBefore=" + cellText(accepted)
                    + " targetAfter=" + cellText(field.cell(pos))
                    + " " + ledgerText(secondLedgerBefore) + " -> " + ledgerText(secondLedgerAfter)
                    + " heatConserved=" + heatConserved(secondLedgerBefore, secondLedgerAfter));
            if (second || !sameStack(afterAccept, stack) || !field.cell(pos).equals(accepted)
                    || !neighborsEmpty(field, pos)
                    || !heatConserved(secondLedgerBefore, secondLedgerAfter)) {
                helper.fail("full target after acceptance changed source or target");
                return;
            }
        } finally {
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void actualItemEntityLiquidRejectThenRetry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 2, 2));
        ContentField field = ContentField.get(level);
        List<ItemEntity> entities = new ArrayList<>();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 2, Phase.LIQUID);
            if (material == null) {
                helper.fail("no liquid ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("ingot form not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            if (!(hot > ambient)) {
                helper.fail("item entity stack did not accept heat");
                return;
            }
            CompositionData other = new CompositionData("OCC", List.of(new ElementCount(0, 9, 1)));
            ContentCell occupied = ContentCell.of(other, 2.5, 1.0, 330.0);
            field.put(pos, occupied);
            ItemStack before = stack.copy();
            ItemEntity entity = spawnItem(level, pos, stack);
            entities.add(entity);
            HeatLedger.Report beforeLedger = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report afterLedger = HeatLedger.report(level);
            ItemStack rejected = entity.getItem();
            Double rejectedTemperature = FormHeat.temperatureOf(rejected);
            record("item_entity", "case=FULL_TARGET entityAlive=" + entity.isAlive()
                    + " before=" + stackText(before)
                    + " after=" + stackText(rejected)
                    + " tempBefore=" + hot + " tempAfter=" + rejectedTemperature
                    + " targetBefore=" + cellText(occupied)
                    + " targetAfter=" + cellText(field.cell(pos))
                    + " neighborsEmpty=" + neighborsEmpty(field, pos)
                    + " " + ledgerText(beforeLedger) + " -> " + ledgerText(afterLedger)
                    + " heatConserved=" + heatConserved(beforeLedger, afterLedger));
            if (!entity.isAlive() || rejected.isEmpty() || rejected.getCount() != 2
                    || !material.material().equals(rejected.get(ElesoraComponents.COMPOSITION.get()))
                    || rejectedTemperature == null || !(rejectedTemperature < hot)
                    || !(rejectedTemperature > ambient)
                    || !field.cell(pos).equals(occupied) || !neighborsEmpty(field, pos)
                    || !heatConserved(beforeLedger, afterLedger)) {
                helper.fail("full cell consumed or altered item entity");
                return;
            }
            field.put(pos, ContentCell.EMPTY);
            ItemStack retryBefore = rejected.copy();
            Double retryTempBefore = rejectedTemperature;
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            ItemStack remaining = entity.getItem();
            ContentCell accepted = field.cell(pos);
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            Double remainingTemp = FormHeat.temperatureOf(remaining);
            record("item_entity", "case=RETRY_AFTER_RELEASE entityAlive=" + entity.isAlive()
                    + " before=" + stackText(retryBefore)
                    + " after=" + stackText(remaining)
                    + " tempBefore=" + retryTempBefore + " tempAfter=" + remainingTemp
                    + " targetBefore=" + cellText(ContentCell.EMPTY)
                    + " targetAfter=" + cellText(accepted)
                    + " reactionMoles=" + expectedMoles
                    + " neighborsEmpty=" + neighborsEmpty(field, pos)
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!entity.isAlive() || remaining.getCount() != 1
                    || !material.material().equals(remaining.get(ElesoraComponents.COMPOSITION.get()))
                    || accepted.moles().size() != 1
                    || !accepted.moles().containsKey(material.material())
                    || Math.abs(accepted.moles().get(material.material()) - expectedMoles) > EPS
                    || Math.abs(accepted.volume() - 1.0) > EPS
                    || remainingTemp == null
                    || Math.abs(accepted.temperature() - remainingTemp) > EPS
                    || !neighborsEmpty(field, pos)
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("item entity retry did not settle exactly once");
                return;
            }
        } finally {
            for (ItemEntity entity : entities) {
                entity.discard();
            }
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void actualPlayerInventoryLiquidRejectThenRetry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(6, 2, 2));
        ContentField field = ContentField.get(level);
        ServerPlayer player = null;
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 2, Phase.LIQUID);
            if (material == null) {
                helper.fail("no liquid ingot material found");
                return;
            }
            player = addTickedPlayer(level, pos);
            if (!level.players().contains(player) || !player.blockPosition().equals(pos)) {
                helper.fail("player is not a real ticked player at target: " + player.blockPosition() + " expected " + pos);
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("ingot form not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            if (!(hot > ambient)) {
                helper.fail("player inventory stack did not accept heat");
                return;
            }
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, stack);
            CompositionData other = new CompositionData("OCC", List.of(new ElementCount(0, 9, 1)));
            ContentCell occupied = ContentCell.of(other, 2.0, 1.0, 325.0);
            field.put(pos, occupied);
            ItemStack before = player.getInventory().getItem(0).copy();
            HeatLedger.Report beforeLedger = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report afterLedger = HeatLedger.report(level);
            ItemStack rejected = player.getInventory().getItem(0);
            Double rejectedTemperature = FormHeat.temperatureOf(rejected);
            record("player_inventory", "case=FULL_TARGET player=" + player.getStringUUID()
                    + " pos=" + pos
                    + " before=" + stackText(before)
                    + " after=" + stackText(rejected)
                    + " tempBefore=" + hot + " tempAfter=" + rejectedTemperature
                    + " targetBefore=" + cellText(occupied)
                    + " targetAfter=" + cellText(field.cell(pos))
                    + " " + ledgerText(beforeLedger) + " -> " + ledgerText(afterLedger)
                    + " heatConserved=" + heatConserved(beforeLedger, afterLedger));
            if (rejected.isEmpty() || rejected.getCount() != 2
                    || !material.material().equals(rejected.get(ElesoraComponents.COMPOSITION.get()))
                    || rejectedTemperature == null || !(rejectedTemperature < hot)
                    || !(rejectedTemperature > ambient)
                    || !field.cell(pos).equals(occupied)
                    || !heatConserved(beforeLedger, afterLedger)) {
                helper.fail("full cell consumed or altered player inventory stack");
                return;
            }
            field.put(pos, ContentCell.EMPTY);
            ItemStack retryBefore = rejected.copy();
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            ItemStack remaining = player.getInventory().getItem(0);
            ContentCell accepted = field.cell(pos);
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            Double remainingTemp = FormHeat.temperatureOf(remaining);
            record("player_inventory", "case=RETRY_AFTER_RELEASE player=" + player.getStringUUID()
                    + " before=" + stackText(retryBefore)
                    + " after=" + stackText(remaining)
                    + " tempAfter=" + remainingTemp
                    + " targetBefore=" + cellText(ContentCell.EMPTY)
                    + " targetAfter=" + cellText(accepted)
                    + " reactionMoles=" + expectedMoles
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (remaining.isEmpty() || remaining.getCount() != 1
                    || !material.material().equals(remaining.get(ElesoraComponents.COMPOSITION.get()))
                    || accepted.moles().size() != 1
                    || !accepted.moles().containsKey(material.material())
                    || Math.abs(accepted.moles().get(material.material()) - expectedMoles) > EPS
                    || Math.abs(accepted.volume() - 1.0) > EPS
                    || remainingTemp == null
                    || Math.abs(accepted.temperature() - remainingTemp) > EPS
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("player inventory retry did not settle exactly once");
                return;
            }
        } finally {
            if (player != null) {
                level.players().remove(player);
                player.getInventory().clearContent();
            }
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void insertExactUnloadedChunkRejectsWithoutLoadingAndRetries(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos target = null;
        try {
            if (table == null || table.elements().isEmpty()) {
                helper.fail("element table unavailable");
                return;
            }
            CompositionData species = new CompositionData("T2",
                    new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.of(99L)));
            ContentCell offered = ContentCell.of(species, 0.75, 0.5, 315.0);
            for (int index = 1; index <= 32 && target == null; index++) {
                BlockPos candidate = origin.offset(512 * index, 0, 512 * index);
                if (level.getChunkSource().getChunkNow(candidate.getX() >> 4, candidate.getZ() >> 4) == null
                        && !level.hasChunkAt(candidate)) {
                    target = candidate;
                }
            }
            if (target == null) {
                helper.fail("no unloaded chunk candidate found");
                return;
            }
            int chunkX = target.getX() >> 4;
            int chunkZ = target.getZ() >> 4;
            int[] calls = {0};
            boolean rejected = LiquidFieldManager.insertExact(level, target, offered,
                    () -> {
                        calls[0]++;
                        return true;
                    });
            ContentCell afterReject = ContentField.get(level).cell(target);
            boolean loadedAfterReject = level.getChunkSource().getChunkNow(chunkX, chunkZ) != null;
            record("unloaded_chunk", "case=REJECT target=" + target
                    + " chunkLoadedBefore=false chunkLoadedAfter=" + loadedAfterReject
                    + " hasChunkAfter=" + level.hasChunkAt(target)
                    + " callbackCalls=" + calls[0] + " result=" + rejected
                    + " offered=" + cellText(offered)
                    + " targetAfter=" + cellText(afterReject));
            if (rejected || calls[0] != 0 || loadedAfterReject || level.hasChunkAt(target)
                    || !afterReject.empty()) {
                helper.fail("unloaded chunk accepted insert or was force loaded");
                return;
            }
            level.getChunkAt(target);
            level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
            ContentField.get(level).put(target, ContentCell.EMPTY);
            boolean accepted = LiquidFieldManager.insertExact(level, target, offered,
                    () -> {
                        calls[0]++;
                        return true;
                    });
            ContentCell afterAccept = ContentField.get(level).cell(target);
            record("unloaded_chunk", "case=RETRY_AFTER_LOAD target=" + target
                    + " chunkLoadedAfter=" + (level.getChunkSource().getChunkNow(chunkX, chunkZ) != null)
                    + " callbackCalls=" + calls[0] + " result=" + accepted
                    + " targetAfter=" + cellText(afterAccept));
            if (!accepted || calls[0] != 1
                    || afterAccept.moles().size() != 1
                    || !afterAccept.moles().containsKey(species)
                    || Math.abs(afterAccept.moles().get(species) - 0.75) > EPS
                    || Math.abs(afterAccept.volume() - 0.5) > EPS
                    || Math.abs(afterAccept.temperature() - 315.0) > EPS) {
                helper.fail("loaded chunk retry did not settle exactly once");
                return;
            }
            ContentCell secondOffered = ContentCell.of(species, 0.25, 0.25, 315.0);
            boolean rejectedBySource = LiquidFieldManager.insertExact(level, target, secondOffered, () -> false);
            ContentCell afterThirdCall = ContentField.get(level).cell(target);
            record("unloaded_chunk", "case=SOURCE_REJECT target=" + target
                    + " result=" + rejectedBySource
                    + " targetBefore=" + cellText(afterAccept)
                    + " targetAfter=" + cellText(afterThirdCall));
            if (rejectedBySource || !afterThirdCall.equals(afterAccept)) {
                helper.fail("source rejection changed target cell");
                return;
            }
        } finally {
            if (target != null && level.hasChunkAt(target)) {
                ContentField.get(level).put(target, ContentCell.EMPTY);
            }
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void gasBudgetFullRejectsOverheatWithoutConsumingSource(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(7, 2, 2));
        BlockPos carrierPos = pos.east(2);
        BlockPos fillPos = pos.south(2);
        ContentField field = ContentField.get(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(carrierPos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(fillPos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 0, Phase.GAS);
            if (material == null) {
                helper.fail("no gas ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("gas form not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            FormThermal.State phase = FormThermal.state(table, material.material(), hot,
                    ThermoHolder.get().standardPressure());
            if (!(hot > ambient) || phase.phase() != Phase.GAS) {
                helper.fail("gas fixture is not gas phase: " + phase.phase() + " temp=" + hot);
                return;
            }
            grid.clear();
            grid.setBudget(64);
            ItemStack content = contentStack(level, fillPos, material.material(), 2);
            ItemStack waxed = waxedStack().copyWithCount(2);
            if (content == null || waxed.isEmpty()) {
                helper.fail("protected gas fixtures missing");
                return;
            }
            List<ItemStack> protectedStacks = List.of(content, waxed);
            List<String> labels = List.of("CONTENT_CELL", "FINISH_ASSEMBLY");
            for (int index = 0; index < protectedStacks.size(); index++) {
                ItemStack protectedStack = protectedStacks.get(index);
                applyHeat(protectedStack, hot, ambient);
                ItemStack before = protectedStack.copy();
                boolean changed = FormThermal.overheatItem(level, table, protectedStack, pos, ambient);
                record("gas_budget", "case=PROTECTED_" + labels.get(index)
                        + " changed=" + changed
                        + " gridSize=" + grid.size()
                        + " before=" + stackText(before)
                        + " after=" + stackText(protectedStack));
                if (changed || !sameStack(before, protectedStack) || grid.size() != 0) {
                    helper.fail("protected stack entered gas field: " + labels.get(index));
                    return;
                }
            }
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x112233, 0.5);
            boolean carrierCreated = grid.tryDeposit(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ(),
                    Map.of(carrier, 1.0), 300.0);
            if (!carrierCreated) {
                helper.fail("carrier gas node was not created");
                return;
            }
            GasGrid.Node carrierBefore = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            field.put(pos, ContentCell.EMPTY);
            ItemStack before = stack.copy();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean rejected = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node carrierAfter = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            record("gas_budget", "case=FULL_DIRECT gridBudget=" + grid.budget()
                    + " gridSize=" + grid.size()
                    + " nodeAtPos=" + gasNodeText(grid.nodeAt(pos.getX(), pos.getY(), pos.getZ()))
                    + " carrierBefore=" + gasNodeText(carrierBefore)
                    + " carrierAfter=" + gasNodeText(carrierAfter)
                    + " changed=" + rejected
                    + " before=" + stackText(before)
                    + " after=" + stackText(stack)
                    + " fieldAtPos=" + cellText(field.cell(pos))
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (rejected || !sameStack(before, stack) || grid.size() != 1
                    || grid.nodeAt(pos.getX(), pos.getY(), pos.getZ()) != null
                    || carrierBefore == null || !carrierBefore.equals(carrierAfter)
                    || !field.cell(pos).empty() || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("full gas budget consumed source or evicted carrier");
                return;
            }
            grid.setBudget(2);
            ItemStack retryBefore = stack.copy();
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            boolean accepted = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            GasGrid.Node nodeAtPos = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            GasGrid.Node carrierAfterRetry = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasSubstance expectedGas = GasSubstance.of(table, material.material().identity());
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            ItemStack expectedRemain = retryBefore.copy();
            expectedRemain.shrink(1);
            record("gas_budget", "case=FULL_RETRY gridBudget=" + grid.budget()
                    + " gridSize=" + grid.size()
                    + " nodeAtPos=" + gasNodeText(nodeAtPos)
                    + " carrierAfter=" + gasNodeText(carrierAfterRetry)
                    + " changed=" + accepted
                    + " before=" + stackText(retryBefore)
                    + " after=" + stackText(stack)
                    + " expectedGas=" + expectedGas.formula() + "|" + expectedGas.identity().key()
                    + " expectedMoles=" + expectedMoles
                    + " fieldAtPos=" + cellText(field.cell(pos))
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!accepted || !sameStack(expectedRemain, stack) || grid.size() != 2
                    || nodeAtPos == null || carrierBefore == null
                    || !carrierBefore.equals(carrierAfterRetry)
                    || Math.abs(nodeAtPos.amount() - expectedMoles) > EPS
                    || Math.abs(partMoles(nodeAtPos, expectedGas) - expectedMoles) > EPS
                    || Math.abs(nodeAtPos.temperature() - hot) > EPS
                    || !field.cell(pos).empty()
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("gas retry did not settle exactly once");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void actualGasItemEntityRejectsAtFullBudgetThenRetries(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(8, 2, 2));
        BlockPos carrierPos = pos.east(2);
        ContentField field = ContentField.get(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        List<ItemEntity> entities = new ArrayList<>();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(carrierPos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 2, Phase.GAS);
            if (material == null) {
                helper.fail("no gas ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("gas form not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            FormThermal.State phase = FormThermal.state(table, material.material(), hot,
                    ThermoHolder.get().standardPressure());
            if (!(hot > ambient) || phase.phase() != Phase.GAS) {
                helper.fail("gas fixture is not gas phase: " + phase.phase() + " temp=" + hot);
                return;
            }
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x112233, 0.5);
            boolean carrierCreated = grid.tryDeposit(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ(),
                    Map.of(carrier, 1.0), 300.0);
            if (!carrierCreated) {
                helper.fail("carrier gas node was not created");
                return;
            }
            GasGrid.Node carrierBefore = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            field.put(pos, ContentCell.EMPTY);
            ItemStack before = stack.copy();
            ItemEntity entity = spawnItem(level, pos, stack);
            entities.add(entity);
            HeatLedger.Report beforeLedger = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report afterLedger = HeatLedger.report(level);
            ItemStack rejected = entity.getItem();
            Double rejectedTemperature = FormHeat.temperatureOf(rejected);
            GasGrid.Node carrierAfter = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            record("gas_entity", "case=FULL_TARGET entityAlive=" + entity.isAlive()
                    + " gridBudget=" + grid.budget() + " gridSize=" + grid.size()
                    + " nodeAtPos=" + gasNodeText(grid.nodeAt(pos.getX(), pos.getY(), pos.getZ()))
                    + " carrierBefore=" + gasNodeText(carrierBefore)
                    + " carrierAfter=" + gasNodeText(carrierAfter)
                    + " before=" + stackText(before)
                    + " after=" + stackText(rejected)
                    + " tempBefore=" + hot + " tempAfter=" + rejectedTemperature
                    + " " + ledgerText(beforeLedger) + " -> " + ledgerText(afterLedger)
                    + " heatConserved=" + heatConserved(beforeLedger, afterLedger));
            if (!entity.isAlive() || rejected.isEmpty() || rejected.getCount() != 2
                    || !material.material().equals(rejected.get(ElesoraComponents.COMPOSITION.get()))
                    || rejectedTemperature == null || !(rejectedTemperature < hot)
                    || !(rejectedTemperature > ambient)
                    || grid.size() != 1 || grid.nodeAt(pos.getX(), pos.getY(), pos.getZ()) != null
                    || carrierBefore == null || !carrierBefore.equals(carrierAfter)
                    || !heatConserved(beforeLedger, afterLedger)) {
                helper.fail("full gas budget consumed or altered item entity");
                return;
            }
            grid.setBudget(2);
            ItemStack retryBefore = rejected.copy();
            Double retryTempBefore = rejectedTemperature;
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            FormItemHeat.tickNow(level);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            ItemStack remaining = entity.getItem();
            GasGrid.Node nodeAtPos = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            GasGrid.Node carrierAfterRetry = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasSubstance expectedGas = GasSubstance.of(table, material.material().identity());
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            Double remainingTemp = FormHeat.temperatureOf(remaining);
            record("gas_entity", "case=RETRY_AFTER_RELEASE entityAlive=" + entity.isAlive()
                    + " gridBudget=" + grid.budget() + " gridSize=" + grid.size()
                    + " nodeAtPos=" + gasNodeText(nodeAtPos)
                    + " carrierAfter=" + gasNodeText(carrierAfterRetry)
                    + " before=" + stackText(retryBefore)
                    + " after=" + stackText(remaining)
                    + " tempBefore=" + retryTempBefore + " tempAfter=" + remainingTemp
                    + " expectedGas=" + expectedGas.formula() + "|" + expectedGas.identity().key()
                    + " expectedMoles=" + expectedMoles
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!entity.isAlive() || remaining.getCount() != 1
                    || !material.material().equals(remaining.get(ElesoraComponents.COMPOSITION.get()))
                    || grid.size() != 2 || nodeAtPos == null
                    || carrierBefore == null || !carrierBefore.equals(carrierAfterRetry)
                    || Math.abs(nodeAtPos.amount() - expectedMoles) > EPS
                    || Math.abs(partMoles(nodeAtPos, expectedGas) - expectedMoles) > EPS
                    || remainingTemp == null
                    || Math.abs(nodeAtPos.temperature() - remainingTemp) > EPS
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("gas item entity retry did not settle exactly once");
                return;
            }
        } finally {
            for (ItemEntity entity : entities) {
                entity.discard();
            }
            grid.setBudget(originalBudget);
            reset(level);
        }
        helper.succeed();
    }
}

package com.agsl.elesora.materialize.device;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1WbGaugeObservationGameTests {
    private static final String TAG = "H1WB_H01";
    private static final String BATCH = "serial_h1wb_h01_gauge_observation";
    private static final double EPS = 1.0e-9;

    private H1WbGaugeObservationGameTests() {
    }

    private static synchronized void record(String stage, String line) {
        String text = TAG + " | " + stage + " | " + line;
        Elesora.LOGGER.info("{} {}", TAG, text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-wb-h01-gauge-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("{} record failed {}", TAG, error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static boolean near(double left, double right) {
        return Double.isFinite(left) && Double.isFinite(right)
                && Math.abs(left - right) <= EPS;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.9f", value);
    }

    private static String contentKey(Component component) {
        return component.getContents() instanceof TranslatableContents contents
                ? contents.getKey() : "";
    }

    private static String firstArg(Component component) {
        if (component.getContents() instanceof TranslatableContents contents
                && contents.getArgs().length > 0) {
            return String.valueOf(contents.getArgs()[0]);
        }
        return "";
    }

    private static void clearFixture(ServerLevel level, BlockPos support) {
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    level.setBlockAndUpdate(support.offset(dx, dy, dz),
                            Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
    }

    private static boolean placeGauge(GameTestHelper helper, ServerLevel level, BlockPos support,
                                      Direction face, Block block, BlockPos expectedPos) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(block.asItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(support), face, support, false);
        InteractionResult result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        boolean placed = result.consumesAction()
                && level.getBlockState(expectedPos).is(block);
        if (!placed) {
            record("placement-failed", "block=" + block + "|face=" + face
                    + "|support=" + support.toShortString()
                    + "|expected=" + expectedPos.toShortString()
                    + "|result=" + result
                    + "|actual=" + level.getBlockState(expectedPos));
        }
        return placed;
    }

    private static JsonObject loadLang(String code) {
        String path = "/assets/elesora/lang/" + code + ".json";
        try (InputStream input = H1WbGaugeObservationGameTests.class.getResourceAsStream(path)) {
            if (input == null) {
                return null;
            }
            try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException | RuntimeException error) {
            Elesora.LOGGER.error("{} language load failed {} {}", TAG, code, error.toString());
            return null;
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void placedGaugesReadAimedServerFieldAndFormatValues(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos support = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos pressurePos = support.above();
        BlockPos pressureSample = pressurePos.above();
        BlockPos thermoPos = support.east();
        BlockPos thermoSample = thermoPos.east();
        clearFixture(level, support);
        if (!check(helper, placeGauge(helper, level, support, Direction.UP,
                        ModBlocks.PRESSURE_GAUGE.get(), pressurePos),
                "pressure gauge placement failed at " + pressurePos)) {
            return;
        }
        if (!check(helper, placeGauge(helper, level, support, Direction.EAST,
                        ModBlocks.THERMOMETER.get(), thermoPos),
                "thermometer placement failed at " + thermoPos)) {
            return;
        }
        BlockState pressureState = level.getBlockState(pressurePos);
        BlockState thermoState = level.getBlockState(thermoPos);
        if (!check(helper,
                pressureState.getBlock() instanceof PressureGaugeBlock
                        && pressureState.getValue(GaugeBlock.FACING) == Direction.UP
                        && pressureState.getValue(GaugeBlock.TIER) == 0
                        && level.getBlockEntity(pressurePos) instanceof PressureGaugeBlockEntity
                        && thermoState.getBlock() instanceof ThermometerBlock
                        && thermoState.getValue(GaugeBlock.FACING) == Direction.EAST
                        && thermoState.getValue(GaugeBlock.TIER) == 0
                        && level.getBlockEntity(thermoPos) instanceof ThermometerBlockEntity,
                "placed gauge block state/entity mismatch pressure=" + pressureState
                        + " thermo=" + thermoState)) {
            return;
        }
        PressureGaugeBlockEntity pressureGauge =
                (PressureGaugeBlockEntity) level.getBlockEntity(pressurePos);
        ThermometerBlockEntity thermometer =
                (ThermometerBlockEntity) level.getBlockEntity(thermoPos);
        ElementTable table = ElementTableHolder.get();
        if (!check(helper, table != null && !table.elements().isEmpty(),
                "element table missing for gas fixture")) {
            return;
        }
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 1))).formula();
        double amount = 0.01;
        double gasTemperature = 350.0;
        boolean injected = FieldManager.injectGas(level,
                pressureSample.getX() + 0.5, pressureSample.getY() + 0.5,
                pressureSample.getZ() + 0.5, formula, amount, gasTemperature);
        if (!check(helper, injected, "gas injection failed at " + pressureSample)) {
            return;
        }
        try {
            double expectedPressure = FieldManager.state(level).gasPressureAt(
                    pressureSample.getX() + 0.5, pressureSample.getY() + 0.5,
                    pressureSample.getZ() + 0.5);
            GaugeBlockEntity.tick(level, pressurePos, pressureState, pressureGauge);
            PressureGaugeBlockEntity updatedPressure =
                    level.getBlockEntity(pressurePos) instanceof PressureGaugeBlockEntity gauge
                            ? gauge : null;
            if (!check(helper, updatedPressure != null, "pressure gauge entity missing after tick")) {
                return;
            }
            BlockState updatedPressureState = level.getBlockState(pressurePos);
            Component pressureValue = updatedPressure.value();
            Component pressureLabel = updatedPressure.label();
            record("pressure", "pos=" + pressurePos.toShortString()
                    + "|sample=" + pressureSample.toShortString()
                    + "|facing=" + updatedPressureState.getValue(GaugeBlock.FACING)
                    + "|expectedPressure=" + fmt(expectedPressure)
                    + "|reading=" + fmt(updatedPressure.reading())
                    + "|fraction=" + fmt(updatedPressure.fraction())
                    + "|tier=" + updatedPressure.tier()
                    + "|stateTier=" + updatedPressureState.getValue(GaugeBlock.TIER)
                    + "|labelKey=" + contentKey(pressureLabel)
                    + "|valueKey=" + contentKey(pressureValue)
                    + "|valueArg=" + firstArg(pressureValue)
                    + "|describe=" + updatedPressure.describe().getString());
            if (!check(helper,
                    expectedPressure > 0.0
                            && expectedPressure < 0.1
                            && near(updatedPressure.reading(), expectedPressure)
                            && updatedPressureState.getValue(GaugeBlock.TIER) == updatedPressure.tier()
                            && "elesora.gauge.pressure".equals(contentKey(pressureLabel))
                            && "elesora.gauge.value".equals(contentKey(pressureValue))
                            && String.format(Locale.ROOT, "%.2f", updatedPressure.reading())
                            .equals(firstArg(pressureValue)),
                    "pressure gauge did not mirror server sample/format: expected="
                            + expectedPressure + " reading=" + updatedPressure.reading()
                            + " state=" + updatedPressureState
                            + " value=" + pressureValue + " describe=" + updatedPressure.describe())) {
                return;
            }
            double ambient = FieldManager.temperatureAt(level, thermoSample);
            FieldManager.pushSystemHeat(level, thermoSample, 500.0, ambient, 1.0);
            double expectedTemperature = FieldManager.temperatureAt(level, thermoSample);
            GaugeBlockEntity.tick(level, thermoPos, thermoState, thermometer);
            ThermometerBlockEntity updatedThermometer =
                    level.getBlockEntity(thermoPos) instanceof ThermometerBlockEntity gauge
                            ? gauge : null;
            if (!check(helper, updatedThermometer != null,
                    "thermometer entity missing after tick")) {
                return;
            }
            BlockState updatedThermoState = level.getBlockState(thermoPos);
            Component temperatureValue = updatedThermometer.value();
            Component temperatureLabel = updatedThermometer.label();
            record("temperature", "pos=" + thermoPos.toShortString()
                    + "|sample=" + thermoSample.toShortString()
                    + "|facing=" + updatedThermoState.getValue(GaugeBlock.FACING)
                    + "|ambient=" + fmt(ambient)
                    + "|expectedTemperature=" + fmt(expectedTemperature)
                    + "|reading=" + fmt(updatedThermometer.reading())
                    + "|fraction=" + fmt(updatedThermometer.fraction())
                    + "|tier=" + updatedThermometer.tier()
                    + "|stateTier=" + updatedThermoState.getValue(GaugeBlock.TIER)
                    + "|labelKey=" + contentKey(temperatureLabel)
                    + "|valueKey=" + contentKey(temperatureValue)
                    + "|valueArg=" + firstArg(temperatureValue)
                    + "|describe=" + updatedThermometer.describe().getString());
            if (!check(helper,
                    expectedTemperature > ambient + 100.0
                            && near(updatedThermometer.reading(), expectedTemperature)
                            && updatedThermoState.getValue(GaugeBlock.TIER) == updatedThermometer.tier()
                            && "elesora.gauge.temperature".equals(contentKey(temperatureLabel))
                            && "elesora.gauge.value.temperature".equals(contentKey(temperatureValue))
                            && String.format(Locale.ROOT, "%.1f", updatedThermometer.reading())
                            .equals(firstArg(temperatureValue))
                            && updatedThermometer.describe().getString().contains(" K"),
                    "thermometer did not mirror aimed server sample/format: expected="
                            + expectedTemperature + " ambient=" + ambient
                            + " reading=" + updatedThermometer.reading()
                            + " value=" + temperatureValue
                            + " describe=" + updatedThermometer.describe())) {
                return;
            }
        } finally {
            FieldManager.absorbGas(level, pressureSample, 1.0, formula, 1.0);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void noDataGaugesCurrentlyFormatZeroInsteadOfUnknown(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos support = helper.absolutePos(new BlockPos(2, 2, 6));
        BlockPos pressurePos = support.above();
        BlockPos pressureSample = pressurePos.above();
        BlockPos thermoPos = support.east();
        BlockPos thermoSample = thermoPos.east();
        clearFixture(level, support);
        if (!check(helper, placeGauge(helper, level, support, Direction.UP,
                        ModBlocks.PRESSURE_GAUGE.get(), pressurePos),
                "pressure gauge placement failed at " + pressurePos)) {
            return;
        }
        if (!check(helper, placeGauge(helper, level, support, Direction.EAST,
                        ModBlocks.THERMOMETER.get(), thermoPos),
                "thermometer placement failed at " + thermoPos)) {
            return;
        }
        PressureGaugeBlockEntity pressureGauge =
                (PressureGaugeBlockEntity) level.getBlockEntity(pressurePos);
        ThermometerBlockEntity thermometer =
                (ThermometerBlockEntity) level.getBlockEntity(thermoPos);
        double emptyPressure = FieldManager.state(level).gasPressureAt(
                pressureSample.getX() + 0.5, pressureSample.getY() + 0.5,
                pressureSample.getZ() + 0.5);
        String freshPressureDescribe = pressureGauge.describe().getString();
        String freshTemperatureDescribe = thermometer.describe().getString();
        String freshPressureArg = firstArg(pressureGauge.value());
        String freshTemperatureArg = firstArg(thermometer.value());
        record("no-data-fresh", "pressureReading=" + fmt(pressureGauge.reading())
                + "|pressureValueArg=" + freshPressureArg
                + "|pressureDescribe=" + freshPressureDescribe
                + "|temperatureReading=" + fmt(thermometer.reading())
                + "|temperatureValueArg=" + freshTemperatureArg
                + "|temperatureDescribe=" + freshTemperatureDescribe
                + "|emptySampleGasPressure=" + fmt(emptyPressure)
                + "|unknownMarker=false|gap=no_unknown_state_default_zero");
        if (!check(helper,
                near(emptyPressure, 0.0)
                        && pressureGauge.reading() == 0.0
                        && thermometer.reading() == 0.0
                        && "pressure 0.00  (tier 1/5)".equals(freshPressureDescribe)
                        && "temperature 0.0 K  (tier 1/5)".equals(freshTemperatureDescribe)
                        && "0.00".equals(freshPressureArg)
                        && "0.0".equals(freshTemperatureArg),
                "no-data baseline changed: emptyPressure=" + emptyPressure
                        + " pressure=" + pressureGauge.reading()
                        + " temperature=" + thermometer.reading()
                        + " pressureDescribe=" + freshPressureDescribe
                        + " temperatureDescribe=" + freshTemperatureDescribe)) {
            return;
        }
        GaugeBlockEntity.tick(level, pressurePos, level.getBlockState(pressurePos), pressureGauge);
        PressureGaugeBlockEntity tickedPressure =
                level.getBlockEntity(pressurePos) instanceof PressureGaugeBlockEntity gauge
                        ? gauge : null;
        double expectedTemperature = FieldManager.temperatureAt(level, thermoSample);
        GaugeBlockEntity.tick(level, thermoPos, level.getBlockState(thermoPos), thermometer);
        ThermometerBlockEntity tickedThermometer =
                level.getBlockEntity(thermoPos) instanceof ThermometerBlockEntity gauge
                        ? gauge : null;
        if (!check(helper, tickedPressure != null && tickedThermometer != null,
                "gauge entity missing after no-data tick")) {
            return;
        }
        record("no-data-ticked", "pressureReading=" + fmt(tickedPressure.reading())
                + "|pressureValueArg=" + firstArg(tickedPressure.value())
                + "|pressureDescribe=" + tickedPressure.describe().getString()
                + "|temperatureExpected=" + fmt(expectedTemperature)
                + "|temperatureReading=" + fmt(tickedThermometer.reading())
                + "|temperatureValueArg=" + firstArg(tickedThermometer.value())
                + "|temperatureDescribe=" + tickedThermometer.describe().getString()
                + "|unknownMarker=false|gap=empty_pressure_zero_and_no_unknown_state");
        if (!check(helper,
                near(tickedPressure.reading(), 0.0)
                        && "pressure 0.00  (tier 1/5)".equals(tickedPressure.describe().getString())
                        && near(tickedThermometer.reading(), expectedTemperature)
                        && !tickedPressure.describe().getString().toLowerCase(Locale.ROOT).contains("unknown")
                        && !tickedThermometer.describe().getString().toLowerCase(Locale.ROOT).contains("unknown"),
                "no-data measurement mismatch pressure=" + tickedPressure.reading()
                        + " temperature=" + tickedThermometer.reading()
                        + " expectedTemperature=" + expectedTemperature
                        + " pressureDescribe=" + tickedPressure.describe()
                        + " temperatureDescribe=" + tickedThermometer.describe())) {
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void pressureGaugeNbtCurrentlyPersistsDerivedReading(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos support = helper.absolutePos(new BlockPos(5, 2, 2));
        BlockPos pressurePos = support.above();
        BlockPos pressureSample = pressurePos.above();
        clearFixture(level, support);
        if (!check(helper, placeGauge(helper, level, support, Direction.UP,
                        ModBlocks.PRESSURE_GAUGE.get(), pressurePos),
                "pressure gauge placement failed at " + pressurePos)) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (!check(helper, table != null && !table.elements().isEmpty(),
                "element table missing for pressure NBT fixture")) {
            return;
        }
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 1))).formula();
        boolean injected = FieldManager.injectGas(level,
                pressureSample.getX() + 0.5, pressureSample.getY() + 0.5,
                pressureSample.getZ() + 0.5, formula, 0.01, 350.0);
        if (!check(helper, injected, "gas injection failed at " + pressureSample)) {
            return;
        }
        try {
            PressureGaugeBlockEntity gauge =
                    (PressureGaugeBlockEntity) level.getBlockEntity(pressurePos);
            GaugeBlockEntity.tick(level, pressurePos, level.getBlockState(pressurePos), gauge);
            PressureGaugeBlockEntity updated =
                    level.getBlockEntity(pressurePos) instanceof PressureGaugeBlockEntity value
                            ? value : null;
            if (!check(helper, updated != null && updated.reading() > 0.0,
                    "pressure gauge reading was not measured before NBT save")) {
                return;
            }
            CompoundTag tag = updated.saveWithFullMetadata(level.registryAccess());
            boolean containsReading = tag.contains("reading");
            double persisted = tag.getDouble("reading");
            record("pressure-nbt", "liveReading=" + fmt(updated.reading())
                    + "|nbtKeys=" + new TreeSet<>(tag.getAllKeys())
                    + "|containsReading=" + containsReading
                    + "|persistedReading=" + fmt(persisted)
                    + "|defect=R1_derived_pressure_persisted_in_block_entity_nbt");
            if (!check(helper, containsReading && near(persisted, updated.reading()),
                    "pressure NBT baseline changed: containsReading=" + containsReading
                            + " persisted=" + persisted + " live=" + updated.reading())) {
                return;
            }
        } finally {
            FieldManager.absorbGas(level, pressureSample, 1.0, formula, 1.0);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20, batch = BATCH)
    public static void gaugeLanguageResourcesDeclareTemperatureUnitButNoPressureUnit(
            GameTestHelper helper) {
        JsonObject en = loadLang("en_us");
        JsonObject zh = loadLang("zh_cn");
        if (!check(helper, en != null && zh != null, "missing gauge language resources")) {
            return;
        }
        List<String> keys = List.of(
                "elesora.gauge.pressure",
                "elesora.gauge.temperature",
                "elesora.gauge.value",
                "elesora.gauge.value.temperature",
                "block.elesora.pressure_gauge",
                "block.elesora.thermometer",
                "block.elesora.pressure_gauge.desc",
                "block.elesora.thermometer.desc",
                "elesora.gauge.hint");
        List<String> missing = new ArrayList<>();
        for (String key : keys) {
            if (!en.has(key) || !zh.has(key)) {
                missing.add(key);
            }
        }
        if (!check(helper, missing.isEmpty(), "missing gauge language keys: " + missing)) {
            return;
        }
        String pressureFormatEn = en.get("elesora.gauge.value").getAsString();
        String temperatureFormatEn = en.get("elesora.gauge.value.temperature").getAsString();
        String pressureFormatZh = zh.get("elesora.gauge.value").getAsString();
        String temperatureFormatZh = zh.get("elesora.gauge.value.temperature").getAsString();
        record("locale", "en|pressureLabel=" + en.get("elesora.gauge.pressure").getAsString()
                + "|temperatureLabel=" + en.get("elesora.gauge.temperature").getAsString()
                + "|pressureFormat=" + pressureFormatEn
                + "|temperatureFormat=" + temperatureFormatEn
                + "|zh|pressureLabel=" + zh.get("elesora.gauge.pressure").getAsString()
                + "|temperatureLabel=" + zh.get("elesora.gauge.temperature").getAsString()
                + "|pressureFormat=" + pressureFormatZh
                + "|temperatureFormat=" + temperatureFormatZh
                + "|pressureUnit=absent|temperatureUnit=K");
        if (!check(helper,
                "%s".equals(pressureFormatEn) && "%s K".equals(temperatureFormatEn)
                        && "%s".equals(pressureFormatZh) && "%s K".equals(temperatureFormatZh),
                "gauge display format mismatch enPressure=" + pressureFormatEn
                        + " enTemperature=" + temperatureFormatEn
                        + " zhPressure=" + pressureFormatZh
                        + " zhTemperature=" + temperatureFormatZh)) {
            return;
        }
        helper.succeed();
    }
}

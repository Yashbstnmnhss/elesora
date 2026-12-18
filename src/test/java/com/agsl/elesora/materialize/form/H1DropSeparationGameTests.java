package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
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
public final class H1DropSeparationGameTests {
    private static final String BATCH = "serial_h1_drop_separation";
    private static final List<String> EVIDENCE = new ArrayList<>();

    private H1DropSeparationGameTests() {
    }

    private record SeparationFixture(ItemStack assembled, ItemStack expectedBase, ItemStack expectedFinish,
                                     FinishAssembly parts, CompositionData basePart, CompositionData finishPart) {
    }

    private static SeparationFixture fixture() {
        CompositionData basePart = new CompositionData("K3", new SpeciesIdentity(
                List.of(new ElementCount(0, 1, 3)), Optional.of(11L)));
        CompositionData finishPart = new CompositionData("D4", new SpeciesIdentity(
                List.of(new ElementCount(1, 0, 4)), Optional.of(22L)));
        ItemStack candle = new ItemStack(Items.CANDLE);
        candle.set(ElesoraComponents.COMPOSITION.get(), basePart);
        ItemStack dye = new ItemStack(Items.CYAN_DYE);
        dye.set(ElesoraComponents.COMPOSITION.get(), finishPart);
        ItemStack assembled = new ItemStack(Items.CYAN_CANDLE);
        if (!CraftingComposition.attachFinish(new SimpleContainer(candle, dye), assembled)) {
            throw new IllegalStateException("finish fixture did not attach");
        }
        FinishAssembly parts = assembled.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        ItemStack expectedBase = new ItemStack(Items.CANDLE);
        expectedBase.set(ElesoraComponents.COMPOSITION.get(), parts.base());
        ItemStack expectedFinish = new ItemStack(Items.CYAN_DYE);
        expectedFinish.set(ElesoraComponents.COMPOSITION.get(), parts.finish());
        return new SeparationFixture(assembled, expectedBase, expectedFinish, parts, basePart, finishPart);
    }

    private static synchronized void record(String tag, String line) {
        String text = tag + " | " + line;
        EVIDENCE.add(text);
        Elesora.LOGGER.info("H1DROPSEP {}", text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-separation-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("H1DROPSEP save failed {}", error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static List<ItemStack> snapshot(Container container) {
        List<ItemStack> copy = new ArrayList<>(container.getContainerSize());
        for (int i = 0; i < container.getContainerSize(); i++) {
            copy.add(container.getItem(i).copy());
        }
        return copy;
    }

    private static List<ItemStack> copyInventory(List<ItemStack> source) {
        List<ItemStack> copy = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            copy.add(stack.copy());
        }
        return copy;
    }

    private static boolean sameStack(ItemStack expected, ItemStack actual) {
        if (expected.isEmpty() && actual.isEmpty()) {
            return true;
        }
        if (expected.isEmpty() != actual.isEmpty()) {
            return false;
        }
        return expected.getCount() == actual.getCount()
                && ItemStack.isSameItemSameComponents(expected, actual);
    }

    private static String describe(ItemStack stack) {
        if (stack.isEmpty()) {
            return "EMPTY";
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "x" + stack.getCount()
                + " components=" + stack.getComponentsPatch();
    }

    private static String inventoryDifference(List<ItemStack> expected, List<ItemStack> actual) {
        if (expected.size() != actual.size()) {
            return "size expected=" + expected.size() + " actual=" + actual.size();
        }
        for (int i = 0; i < expected.size(); i++) {
            if (!sameStack(expected.get(i), actual.get(i))) {
                return "slot=" + i + " expected=" + describe(expected.get(i))
                        + " actual=" + describe(actual.get(i));
            }
        }
        return null;
    }

    private static String candidateDifference(ItemStack actual, ItemStack expected, String label) {
        if (!sameStack(expected, actual)) {
            return label + " stack mismatch expected=" + describe(expected)
                    + " actual=" + describe(actual);
        }
        if (actual.getCount() != 1) {
            return label + " count=" + actual.getCount();
        }
        if (actual.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            return label + " kept FINISH_ASSEMBLY";
        }
        if (actual.has(ElesoraComponents.CONTENT_CELL.get())) {
            return label + " kept CONTENT_CELL";
        }
        CompositionData actualComposition = actual.get(ElesoraComponents.COMPOSITION.get());
        CompositionData expectedComposition = expected.get(ElesoraComponents.COMPOSITION.get());
        if (actualComposition == null || expectedComposition == null) {
            return label + " composition missing actual=" + actualComposition
                    + " expected=" + expectedComposition;
        }
        if (!actualComposition.formula().equals(expectedComposition.formula())
                || !actualComposition.identity().equals(expectedComposition.identity())
                || !actualComposition.identity().structureHash().equals(
                expectedComposition.identity().structureHash())
                || !actualComposition.canonicalKey().equals(expectedComposition.canonicalKey())) {
            return label + " composition mismatch expected=" + expectedComposition
                    + " identity=" + expectedComposition.identity()
                    + " actual=" + actualComposition + " identity=" + actualComposition.identity();
        }
        return null;
    }

    private static boolean containsStack(Container container, ItemStack expected) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (sameStack(expected, container.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean simulateMainBackpack(Inventory inventory, ItemStack... outputs) {
        SimpleContainer copy = new SimpleContainer(36);
        for (int i = 0; i < 36; i++) {
            copy.setItem(i, inventory.getItem(i).copy());
        }
        for (ItemStack output : outputs) {
            if (!HopperBlockEntity.addItem(null, copy, output.copy(), null).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static void tickHopper(ServerLevel level, BlockPos pos, HopperBlockEntity hopper, int ticks) {
        for (int i = 0; i < ticks; i++) {
            HopperBlockEntity.pushItemsTick(level, pos, level.getBlockState(pos), hopper);
        }
    }

    private static void cleanupBlock(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3.0))) {
            entity.discard();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void wholeStackQuantityAndSingleCommit(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        for (int count : List.of(1, 2, 64)) {
            ItemStack stock = fixture.assembled.copyWithCount(count);
            ItemStack original = stock.copy();
            var plan = FormMaterializer.planSeparation(stock).orElse(null);
            if (!check(helper, plan != null, "plan missing for count=" + count)) {
                return;
            }
            var preview = plan.preview();
            String previewBase = candidateDifference(preview.base(), fixture.expectedBase, "previewBase");
            String previewFinish = candidateDifference(preview.finish(), fixture.expectedFinish, "previewFinish");
            if (!check(helper, previewBase == null && previewFinish == null,
                    "preview identity mismatch count=" + count + " " + previewBase + " " + previewFinish)) {
                return;
            }
            if (!check(helper, sameStack(original, stock), "preview changed source count=" + count)) {
                return;
            }
            var separated = plan.commit(stock, true).orElse(null);
            if (!check(helper, separated != null, "commit missing count=" + count)) {
                return;
            }
            ItemStack expectedSource = count == 1 ? ItemStack.EMPTY : original.copyWithCount(count - 1);
            if (!check(helper, sameStack(expectedSource, stock),
                    "source after commit expected=" + describe(expectedSource)
                            + " actual=" + describe(stock))) {
                return;
            }
            String baseError = candidateDifference(separated.base(), fixture.expectedBase, "base");
            String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "finish");
            if (!check(helper, baseError == null && finishError == null,
                    "separated identity mismatch count=" + count + " " + baseError + " " + finishError)) {
                return;
            }
            ItemStack afterCommit = stock.copy();
            if (!check(helper, plan.commit(stock, true).isEmpty(), "plan committed twice count=" + count)) {
                return;
            }
            if (!check(helper, sameStack(afterCommit, stock), "second commit changed source count=" + count)) {
                return;
            }
            var laterPreview = plan.preview();
            if (!check(helper, candidateDifference(laterPreview.base(), fixture.expectedBase, "laterBase") == null
                            && candidateDifference(laterPreview.finish(), fixture.expectedFinish, "laterFinish") == null,
                    "preview changed after commit count=" + count)) {
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void previewMutationDoesNotAffectPlan(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        ItemStack stock = fixture.assembled.copyWithCount(2);
        ItemStack original = stock.copy();
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "plan missing")) {
            return;
        }
        var mutable = plan.preview();
        mutable.base().shrink(1);
        mutable.base().set(ElesoraComponents.COMPOSITION.get(),
                new CompositionData("bad", List.of(new ElementCount(0, 0, 1))));
        mutable.base().set(ElesoraComponents.FINISH_ASSEMBLY.get(), fixture.parts);
        mutable.finish().setCount(1);
        mutable.finish().set(ElesoraComponents.COMPOSITION.get(),
                new CompositionData("bad2", List.of(new ElementCount(1, 1, 1))));
        if (!check(helper, sameStack(original, stock), "mutating preview changed source")) {
            return;
        }
        var fresh = plan.preview();
        String freshBase = candidateDifference(fresh.base(), fixture.expectedBase, "freshBase");
        String freshFinish = candidateDifference(fresh.finish(), fixture.expectedFinish, "freshFinish");
        if (!check(helper, freshBase == null && freshFinish == null,
                "mutated preview leaked into new preview " + freshBase + " " + freshFinish)) {
            return;
        }
        if (!check(helper, plan.commit(stock, false).isEmpty(), "refused commit succeeded")) {
            return;
        }
        if (!check(helper, sameStack(original, stock), "refused commit changed source")) {
            return;
        }
        var separated = plan.commit(stock, true).orElse(null);
        if (!check(helper, separated != null, "commit failed after preview mutation")) {
            return;
        }
        String baseError = candidateDifference(separated.base(), fixture.expectedBase, "separatedBase");
        String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "separatedFinish");
        if (!check(helper, baseError == null && finishError == null,
                "mutated preview leaked into committed output " + baseError + " " + finishError)) {
            return;
        }
        separated.base().shrink(1);
        separated.finish().setCount(0);
        var afterExport = plan.preview();
        if (!check(helper, candidateDifference(afterExport.base(), fixture.expectedBase, "afterBase") == null
                        && candidateDifference(afterExport.finish(), fixture.expectedFinish, "afterFinish") == null,
                "mutating committed output changed plan")) {
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void refusedAndNullSourceCanRetrySamePlan(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        ItemStack stock = fixture.assembled.copyWithCount(3);
        ItemStack original = stock.copy();
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "plan missing")) {
            return;
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            if (!check(helper, plan.commit(stock, false).isEmpty(),
                    "refused commit succeeded attempt=" + attempt)) {
                return;
            }
            if (!check(helper, sameStack(original, stock),
                    "refused commit changed source attempt=" + attempt)) {
                return;
            }
            var preview = plan.preview();
            if (!check(helper, candidateDifference(preview.base(), fixture.expectedBase, "base") == null
                            && candidateDifference(preview.finish(), fixture.expectedFinish, "finish") == null,
                    "refused commit changed preview attempt=" + attempt)) {
                return;
            }
        }
        if (!check(helper, plan.commit(null, true).isEmpty(), "null source commit succeeded")) {
            return;
        }
        if (!check(helper, sameStack(original, stock), "null source commit changed stock")) {
            return;
        }
        var separated = plan.commit(stock, true).orElse(null);
        if (!check(helper, separated != null, "retry commit failed")) {
            return;
        }
        if (!check(helper, sameStack(original.copyWithCount(2), stock),
                "retry commit source mismatch " + describe(stock))) {
            return;
        }
        String baseError = candidateDifference(separated.base(), fixture.expectedBase, "base");
        String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "finish");
        if (!check(helper, baseError == null && finishError == null,
                "retry commit output mismatch " + baseError + " " + finishError)) {
            return;
        }
        ItemStack after = stock.copy();
        if (!check(helper, plan.commit(stock, true).isEmpty()
                        && plan.commit(stock, false).isEmpty(),
                "retry plan committed again")) {
            return;
        }
        if (!check(helper, sameStack(after, stock), "extra commit changed source")) {
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void sourceStackChangeInvalidatesPlan(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        ItemStack stock = fixture.assembled.copyWithCount(2);
        ItemStack original = stock.copy();
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "plan missing")) {
            return;
        }
        ItemStack countChanged = stock.copyWithCount(1);
        ItemStack countBefore = countChanged.copy();
        if (!check(helper, plan.commit(countChanged, true).isEmpty(), "count change accepted")) {
            return;
        }
        if (!check(helper, sameStack(countBefore, countChanged), "count change was mutated")) {
            return;
        }
        ItemStack compositionChanged = stock.copy();
        compositionChanged.set(ElesoraComponents.COMPOSITION.get(),
                new CompositionData("other", List.of(new ElementCount(0, 1, 1))));
        ItemStack compositionBefore = compositionChanged.copy();
        if (!check(helper, plan.commit(compositionChanged, true).isEmpty(),
                "composition change accepted")) {
            return;
        }
        if (!check(helper, sameStack(compositionBefore, compositionChanged),
                "composition change was mutated")) {
            return;
        }
        ItemStack assemblyRemoved = stock.copy();
        assemblyRemoved.remove(ElesoraComponents.FINISH_ASSEMBLY.get());
        ItemStack assemblyBefore = assemblyRemoved.copy();
        if (!check(helper, plan.commit(assemblyRemoved, true).isEmpty(),
                "assembly removal accepted")) {
            return;
        }
        if (!check(helper, sameStack(assemblyBefore, assemblyRemoved),
                "assembly removal was mutated")) {
            return;
        }
        if (!check(helper, FormMaterializer.planSeparation(assemblyRemoved).isEmpty(),
                "assembly-less stack planned")) {
            return;
        }
        if (!check(helper, sameStack(original, stock), "mutated copies changed original source")) {
            return;
        }
        ItemStack sameValue = stock.copy();
        var separated = plan.commit(sameValue, true).orElse(null);
        if (!check(helper, separated != null, "same value source copy was rejected")) {
            return;
        }
        if (!check(helper, sameStack(original.copyWithCount(1), sameValue),
                "commit did not consume passed source copy")) {
            return;
        }
        if (!check(helper, sameStack(original, stock),
                "commit consumed original instance instead of passed source")) {
            return;
        }
        String baseError = candidateDifference(separated.base(), fixture.expectedBase, "base");
        String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "finish");
        if (!check(helper, baseError == null && finishError == null,
                "source-change test output mismatch " + baseError + " " + finishError)) {
            return;
        }
        if (!check(helper, plan.commit(stock, true).isEmpty(), "plan committed again")) {
            return;
        }
        if (!check(helper, sameStack(original, stock), "second commit changed original source")) {
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void candidatePartsPreserveFullIdentity(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        FinishAssembly parts = fixture.parts;
        if (!check(helper, parts.base().equals(fixture.basePart)
                        && parts.finish().equals(fixture.finishPart)
                        && parts.base().formula().equals("K3")
                        && parts.finish().formula().equals("D4")
                        && parts.base().counts().equals(List.of(new ElementCount(0, 1, 3)))
                        && parts.finish().counts().equals(List.of(new ElementCount(1, 0, 4)))
                        && parts.base().identity().structureHash().equals(Optional.of(11L))
                        && parts.finish().identity().structureHash().equals(Optional.of(22L)),
                "fixture identity mismatch parts=" + parts)) {
            return;
        }
        ItemStack assembled = fixture.assembled;
        CompositionData total = assembled.get(ElesoraComponents.COMPOSITION.get());
        if (!check(helper, total != null && total.counts().equals(parts.counts())
                        && total.identity().structureHash().isEmpty(),
                "fixture total identity mismatch total=" + total)) {
            return;
        }
        ItemStack hashedTotal = assembled.copyWithCount(2);
        CompositionData brokenTotal = new CompositionData(total.formula(),
                new SpeciesIdentity(total.counts(), Optional.of(99L)));
        hashedTotal.set(ElesoraComponents.COMPOSITION.get(), brokenTotal);
        ItemStack hashedBefore = hashedTotal.copy();
        if (!check(helper, FormMaterializer.planSeparation(hashedTotal).isEmpty()
                        && sameStack(hashedBefore, hashedTotal),
                "total with structure hash was planned or mutated")) {
            return;
        }
        ItemStack stock = assembled.copyWithCount(2);
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "plan missing")) {
            return;
        }
        var preview = plan.preview();
        String previewBase = candidateDifference(preview.base(), fixture.expectedBase, "previewBase");
        String previewFinish = candidateDifference(preview.finish(), fixture.expectedFinish, "previewFinish");
        if (!check(helper, previewBase == null && previewFinish == null,
                "preview identity mismatch " + previewBase + " " + previewFinish)) {
            return;
        }
        var separated = plan.commit(stock, true).orElse(null);
        if (!check(helper, separated != null, "commit failed")) {
            return;
        }
        String baseError = candidateDifference(separated.base(), fixture.expectedBase, "base");
        String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "finish");
        if (!check(helper, baseError == null && finishError == null,
                "separated identity mismatch " + baseError + " " + finishError)) {
            return;
        }
        ItemStack again = new ItemStack(Items.CYAN_CANDLE);
        boolean attached = CraftingComposition.attachFinish(
                new SimpleContainer(separated.base(), separated.finish()), again);
        if (!check(helper, attached && ItemStack.isSameItemSameComponents(assembled, again),
                "reassembly mismatch again=" + describe(again))) {
            return;
        }
        if (!check(helper, sameStack(assembled, again),
                "reassembled count or components differ")) {
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void fullBackpackRefusesAndRetryDeliversBoth(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Inventory inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, new ItemStack(Items.STONE, 64));
        }
        ItemStack stock = fixture.assembled.copyWithCount(3);
        ItemStack sourceBefore = stock.copy();
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "plan missing")) {
            return;
        }
        List<ItemStack> fullBefore = snapshot(inventory);
        if (!check(helper, !simulateMainBackpack(inventory, fixture.expectedBase, fixture.expectedFinish),
                "full backpack simulated capacity")) {
            return;
        }
        if (!check(helper, plan.commit(stock, false).isEmpty(), "full backpack refused commit succeeded")) {
            return;
        }
        if (!check(helper, sameStack(sourceBefore, stock), "full backpack refusal changed source")) {
            return;
        }
        String fullDiff = inventoryDifference(fullBefore, snapshot(inventory));
        if (!check(helper, fullDiff == null, "full backpack inventory changed: " + fullDiff)) {
            return;
        }
        inventory.setItem(35, ItemStack.EMPTY);
        List<ItemStack> oneFreeBefore = snapshot(inventory);
        if (!check(helper, !simulateMainBackpack(inventory, fixture.expectedBase, fixture.expectedFinish),
                "one empty slot simulated both outputs")) {
            return;
        }
        if (!check(helper, plan.commit(stock, false).isEmpty(), "one-slot refusal committed")) {
            return;
        }
        if (!check(helper, sameStack(sourceBefore, stock), "one-slot refusal changed source")) {
            return;
        }
        String oneFreeDiff = inventoryDifference(oneFreeBefore, snapshot(inventory));
        if (!check(helper, oneFreeDiff == null, "one-slot refusal changed inventory: " + oneFreeDiff)) {
            return;
        }
        inventory.setItem(34, ItemStack.EMPTY);
        List<ItemStack> twoFreeBefore = snapshot(inventory);
        if (!check(helper, simulateMainBackpack(inventory, fixture.expectedBase, fixture.expectedFinish),
                "two empty slots simulated rejection")) {
            return;
        }
        var separated = plan.commit(stock, true).orElse(null);
        if (!check(helper, separated != null, "commit failed after space freed")) {
            return;
        }
        if (!check(helper, sameStack(sourceBefore.copyWithCount(2), stock),
                "backpack commit source mismatch " + describe(stock))) {
            return;
        }
        boolean addedBase = inventory.add(fixture.expectedBase.copy());
        boolean addedFinish = inventory.add(fixture.expectedFinish.copy());
        if (!check(helper, addedBase && addedFinish, "real inventory add failed")) {
            return;
        }
        List<ItemStack> expectedInventory = copyInventory(twoFreeBefore);
        expectedInventory.set(34, fixture.expectedBase.copy());
        expectedInventory.set(35, fixture.expectedFinish.copy());
        String diff = inventoryDifference(expectedInventory, snapshot(inventory));
        if (!check(helper, diff == null, "backpack after delivery mismatch: " + diff)) {
            return;
        }
        String baseError = candidateDifference(separated.base(), fixture.expectedBase, "base");
        String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "finish");
        if (!check(helper, baseError == null && finishError == null,
                "backpack separated output mismatch " + baseError + " " + finishError)) {
            return;
        }
        record("full_backpack", "slots=36 fullRefused=true oneFreeRefused=true twoFreeCommitted=true "
                + "sourceAfter=" + stock.getCount() + " slot34=" + describe(inventory.getItem(34))
                + " slot35=" + describe(inventory.getItem(35)));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void realHopperReceivesRejectsAndPreservesIdentity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SeparationFixture fixture = fixture();
        BlockPos hopperPos = helper.absolutePos(new BlockPos(2, 2, 2));
        cleanupBlock(level, hopperPos);
        level.setBlockAndUpdate(hopperPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(hopperPos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState());
        if (!(level.getBlockEntity(hopperPos) instanceof HopperBlockEntity hopper)) {
            helper.fail("hopper block entity missing");
            return;
        }
        for (int i = 0; i < 5; i++) {
            hopper.setItem(i, new ItemStack(Items.STONE, 64));
        }
        hopper.setChanged();
        ItemStack stock = fixture.assembled.copyWithCount(2);
        ItemStack stockBefore = stock.copy();
        ItemEntity entity = new ItemEntity(level, hopperPos.getX() + 0.5, hopperPos.getY() + 1.2,
                hopperPos.getZ() + 0.5, stock.copy());
        entity.setNoGravity(true);
        entity.setDeltaMovement(0.0, 0.0, 0.0);
        if (!check(helper, level.addFreshEntity(entity), "item entity was not added")) {
            cleanupBlock(level, hopperPos);
            return;
        }
        List<ItemStack> hopperFull = snapshot(hopper);
        HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
        String fullDiff = inventoryDifference(hopperFull, snapshot(hopper));
        if (!check(helper, fullDiff == null, "full hopper changed: " + fullDiff)) {
            cleanupBlock(level, hopperPos);
            return;
        }
        if (!check(helper, entity.isAlive() && sameStack(stockBefore, entity.getItem()),
                "full hopper did not refuse item entity: alive=" + entity.isAlive()
                        + " item=" + describe(entity.getItem()))) {
            cleanupBlock(level, hopperPos);
            return;
        }
        record("hopper_refuse", "fullSlots=5 itemEntityAlive=" + entity.isAlive()
                + " item=" + describe(entity.getItem()));
        for (int i = 0; i < 5; i++) {
            hopper.setItem(i, ItemStack.EMPTY);
        }
        hopper.setChanged();
        HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
        if (!check(helper, sameStack(stockBefore, hopper.getItem(0)),
                "hopper did not receive exact stack: " + describe(hopper.getItem(0)))) {
            cleanupBlock(level, hopperPos);
            return;
        }
        if (!check(helper, !entity.isAlive() || entity.getItem().isEmpty(),
                "hopper kept source entity after full receive")) {
            cleanupBlock(level, hopperPos);
            return;
        }
        record("hopper_receive", "hopperSlot0=" + describe(hopper.getItem(0))
                + " entityAlive=" + entity.isAlive());
        BlockPos chestPos = hopperPos.below();
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        if (!(level.getBlockEntity(chestPos) instanceof Container chest)) {
            cleanupBlock(level, hopperPos);
            helper.fail("chest block entity missing");
            return;
        }
        for (int i = 0; i < chest.getContainerSize(); i++) {
            chest.setItem(i, new ItemStack(Items.STONE, 64));
        }
        List<ItemStack> chestFull = snapshot(chest);
        List<ItemStack> hopperBeforePush = snapshot(hopper);
        tickHopper(level, hopperPos, hopper, 8);
        String hopperDiff = inventoryDifference(hopperBeforePush, snapshot(hopper));
        String chestDiff = inventoryDifference(chestFull, snapshot(chest));
        if (!check(helper, hopperDiff == null && chestDiff == null,
                "full chest refusal changed inventories hopper=" + hopperDiff + " chest=" + chestDiff)) {
            cleanupBlock(level, hopperPos);
            return;
        }
        record("hopper_output_refuse", "chestFull=true hopperKept=" + describe(hopper.getItem(0)));
        chest.setItem(0, ItemStack.EMPTY);
        List<ItemStack> chestBeforeAccept = snapshot(chest);
        tickHopper(level, hopperPos, hopper, 1);
        ItemStack expectedHopper = hopperBeforePush.get(0).copyWithCount(1);
        if (!check(helper, sameStack(expectedHopper, hopper.getItem(0)),
                "hopper partial push source mismatch " + describe(hopper.getItem(0)))) {
            cleanupBlock(level, hopperPos);
            return;
        }
        ItemStack expectedChestSlot = stockBefore.copyWithCount(1);
        List<ItemStack> expectedChest = copyInventory(chestBeforeAccept);
        expectedChest.set(0, expectedChestSlot);
        String acceptDiff = inventoryDifference(expectedChest, snapshot(chest));
        if (!check(helper, acceptDiff == null, "hopper push target mismatch: " + acceptDiff)) {
            cleanupBlock(level, hopperPos);
            return;
        }
        record("hopper_output_accept", "hopperAfter=" + describe(hopper.getItem(0))
                + " chestSlot0=" + describe(chest.getItem(0)));
        cleanupBlock(level, hopperPos);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "serial_h1_drop_separation_reload")
    public static void bindingReloadKeepsPlanSemantics(GameTestHelper helper) {
        SeparationFixture fixture = fixture();
        ItemStack stock = fixture.assembled.copyWithCount(3);
        ItemStack sourceBefore = stock.copy();
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "plan missing before reload")) {
            return;
        }
        if (!check(helper, plan.commit(stock, false).isEmpty()
                        && sameStack(sourceBefore, stock),
                "refused commit failed before reload")) {
            return;
        }
        long hashBefore = RulesReloadListener.contentHash();
        MinecraftServer server = helper.getLevel().getServer();
        var repository = server.getPackRepository();
        repository.reload();
        List<String> selected = new ArrayList<>(repository.getSelectedIds());
        server.reloadResources(selected).join();
        long hashAfter = RulesReloadListener.contentHash();
        ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(stock.getItem());
        List<ResourceLocation> slotsAfter = Domains.assemblySlots(outputId);
        if (!check(helper, hashAfter != 0L && slotsAfter.size() == 2
                        && slotsAfter.contains(ResourceLocation.parse("minecraft:candle"))
                        && slotsAfter.contains(ResourceLocation.parse("minecraft:cyan_dye")),
                "binding reload lost cyan candle assembly slots=" + slotsAfter
                        + " hash=" + hashBefore + "->" + hashAfter)) {
            return;
        }
        var previewAfterReload = plan.preview();
        String previewBase = candidateDifference(previewAfterReload.base(), fixture.expectedBase, "previewBase");
        String previewFinish = candidateDifference(previewAfterReload.finish(), fixture.expectedFinish,
                "previewFinish");
        if (!check(helper, previewBase == null && previewFinish == null,
                "preview changed across reload " + previewBase + " " + previewFinish)) {
            return;
        }
        if (!check(helper, sameStack(sourceBefore, stock), "reload changed source")) {
            return;
        }
        var separated = plan.commit(stock, true).orElse(null);
        if (!check(helper, separated != null, "pre-reload plan failed after reload")) {
            return;
        }
        if (!check(helper, sameStack(sourceBefore.copyWithCount(2), stock),
                "post-reload commit source mismatch " + describe(stock))) {
            return;
        }
        String baseError = candidateDifference(separated.base(), fixture.expectedBase, "base");
        String finishError = candidateDifference(separated.finish(), fixture.expectedFinish, "finish");
        if (!check(helper, baseError == null && finishError == null,
                "post-reload output mismatch " + baseError + " " + finishError)) {
            return;
        }
        ItemStack after = stock.copy();
        if (!check(helper, plan.commit(stock, true).isEmpty() && sameStack(after, stock),
                "pre-reload plan committed twice after reload")) {
            return;
        }
        var freshPlan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, freshPlan != null, "fresh plan missing after reload")) {
            return;
        }
        var separateAgain = freshPlan.commit(stock, true).orElse(null);
        if (!check(helper, separateAgain != null
                        && candidateDifference(separateAgain.base(), fixture.expectedBase, "freshBase") == null
                        && candidateDifference(separateAgain.finish(), fixture.expectedFinish, "freshFinish") == null
                        && sameStack(sourceBefore.copyWithCount(1), stock),
                "fresh plan failed after reload")) {
            return;
        }
        record("binding_reload", "selectedPacks=" + selected.size() + " hashBefore=" + hashBefore
                + " hashAfter=" + hashAfter + " slots=" + slotsAfter
                + " preReloadPlanCommitted=true freshPlanCommitted=true");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_h1_drop_separation_save_source_first")
    public static void sourceSaveBeforeProductsLosesProductsInRealWorld(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SeparationFixture fixture = fixture();
        BlockPos sourcePos = helper.absolutePos(new BlockPos(2, 2, 2)).offset(32768, 0, 32768);
        BlockPos targetPos = sourcePos.offset(16, 0, 0);
        ChunkPos sourceChunk = new ChunkPos(sourcePos);
        ChunkPos targetChunk = new ChunkPos(targetPos);
        level.setBlockAndUpdate(sourcePos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(targetPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(sourcePos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(targetPos, Blocks.CHEST.defaultBlockState());
        if (!(level.getBlockEntity(sourcePos) instanceof Container sourceChest)
                || !(level.getBlockEntity(targetPos) instanceof Container targetChest)) {
            helper.fail("save-order chests missing");
            return;
        }
        sourceChest.setItem(0, fixture.assembled.copyWithCount(2));
        targetChest.setItem(0, new ItemStack(Items.STONE, 7));
        targetChest.setItem(1, new ItemStack(Items.COBBLESTONE, 3));
        sourceChest.setChanged();
        targetChest.setChanged();
        level.getChunkSource().save(true);
        CompoundTag oldSource = level.getChunkSource().chunkMap.read(sourceChunk).join().orElse(null);
        CompoundTag oldTarget = level.getChunkSource().chunkMap.read(targetChunk).join().orElse(null);
        if (!check(helper, oldSource != null && oldTarget != null, "missing old chunk nbt")) {
            return;
        }
        List<ItemStack> targetBefore = snapshot(targetChest);
        ItemStack sourceStack = sourceChest.getItem(0);
        var plan = FormMaterializer.planSeparation(sourceStack).orElse(null);
        if (!check(helper, plan != null, "plan missing on source chest stack")) {
            return;
        }
        var separated = plan.commit(sourceStack, true).orElse(null);
        if (!check(helper, separated != null
                        && candidateDifference(separated.base(), fixture.expectedBase, "base") == null
                        && candidateDifference(separated.finish(), fixture.expectedFinish, "finish") == null,
                "source chest commit failed")) {
            return;
        }
        sourceChest.setChanged();
        if (!check(helper, sameStack(fixture.assembled.copyWithCount(1), sourceChest.getItem(0)),
                "source chest slot mismatch after commit " + describe(sourceChest.getItem(0)))) {
            return;
        }
        String targetDiff = inventoryDifference(targetBefore, snapshot(targetChest));
        if (!check(helper, targetDiff == null,
                "target chest changed before delivery: " + targetDiff)) {
            return;
        }
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(60, () -> {
            if (!check(helper, level.getChunkSource().getChunkNow(sourceChunk.x, sourceChunk.z) == null
                            && level.getChunkSource().getChunkNow(targetChunk.x, targetChunk.z) == null,
                    "save-order chunks did not unload")) {
                return;
            }
            level.getChunkAt(sourcePos);
            level.getChunkAt(targetPos);
            if (!(level.getBlockEntity(sourcePos) instanceof Container reloadedSource)
                    || !(level.getBlockEntity(targetPos) instanceof Container reloadedTarget)) {
                helper.fail("reloaded save-order chests missing");
                return;
            }
            ItemStack expectedSource = fixture.assembled.copyWithCount(1);
            List<ItemStack> expectedTarget = copyInventory(targetBefore);
            String sourceDiff = sameStack(expectedSource, reloadedSource.getItem(0)) ? null
                    : "source expected=" + describe(expectedSource)
                    + " actual=" + describe(reloadedSource.getItem(0));
            String reloadedTargetDiff = inventoryDifference(expectedTarget, snapshot(reloadedTarget));
            if (!check(helper, sourceDiff == null && reloadedTargetDiff == null,
                    "source-first reload mismatch source=" + sourceDiff + " target=" + reloadedTargetDiff)) {
                return;
            }
            boolean hasBase = containsStack(reloadedTarget, fixture.expectedBase);
            boolean hasFinish = containsStack(reloadedTarget, fixture.expectedFinish);
            record("save_source_first", "sourceAfterReload=" + describe(reloadedSource.getItem(0))
                    + " targetHasBase=" + hasBase + " targetHasFinish=" + hasFinish
                    + " atomic=false gap=sourceCommittedButProductsMissing");
            cleanupBlock(level, sourcePos);
            cleanupBlock(level, targetPos);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_h1_drop_separation_save_products_first")
    public static void productsSaveBeforeSourceDuplicatesSourceInRealWorld(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SeparationFixture fixture = fixture();
        BlockPos sourcePos = helper.absolutePos(new BlockPos(2, 2, 2)).offset(32800, 0, 32800);
        BlockPos targetPos = sourcePos.offset(16, 0, 0);
        ChunkPos sourceChunk = new ChunkPos(sourcePos);
        ChunkPos targetChunk = new ChunkPos(targetPos);
        level.setBlockAndUpdate(sourcePos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(targetPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(sourcePos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(targetPos, Blocks.CHEST.defaultBlockState());
        if (!(level.getBlockEntity(sourcePos) instanceof Container sourceChest)
                || !(level.getBlockEntity(targetPos) instanceof Container targetChest)) {
            helper.fail("products-first chests missing");
            return;
        }
        sourceChest.setItem(0, fixture.assembled.copyWithCount(2));
        targetChest.setItem(0, new ItemStack(Items.STONE, 7));
        targetChest.setItem(1, new ItemStack(Items.COBBLESTONE, 3));
        sourceChest.setChanged();
        targetChest.setChanged();
        level.getChunkSource().save(true);
        CompoundTag oldSource = level.getChunkSource().chunkMap.read(sourceChunk).join().orElse(null);
        CompoundTag oldTarget = level.getChunkSource().chunkMap.read(targetChunk).join().orElse(null);
        if (!check(helper, oldSource != null && oldTarget != null, "missing old chunk nbt")) {
            return;
        }
        List<ItemStack> targetBefore = snapshot(targetChest);
        ItemStack sourceStack = sourceChest.getItem(0);
        var plan = FormMaterializer.planSeparation(sourceStack).orElse(null);
        if (!check(helper, plan != null, "plan missing on products-first source")) {
            return;
        }
        var separated = plan.commit(sourceStack, true).orElse(null);
        if (!check(helper, separated != null, "products-first commit failed")) {
            return;
        }
        ItemStack baseLeft = HopperBlockEntity.addItem(null, targetChest,
                separated.base().copy(), null);
        ItemStack finishLeft = HopperBlockEntity.addItem(null, targetChest,
                separated.finish().copy(), null);
        if (!check(helper, baseLeft.isEmpty() && finishLeft.isEmpty(),
                "products-first delivery rejected base=" + baseLeft + " finish=" + finishLeft)) {
            return;
        }
        sourceChest.setChanged();
        targetChest.setChanged();
        List<ItemStack> targetAfter = snapshot(targetChest);
        String deliveredDiff = inventoryDifference(targetBefore, targetAfter);
        if (!check(helper, deliveredDiff != null, "products-first delivery left target unchanged")) {
            return;
        }
        if (!check(helper, containsStack(targetChest, fixture.expectedBase)
                        && containsStack(targetChest, fixture.expectedFinish),
                "products-first delivery missing candidates")) {
            return;
        }
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(60, () -> {
            if (!check(helper, level.getChunkSource().getChunkNow(sourceChunk.x, sourceChunk.z) == null
                            && level.getChunkSource().getChunkNow(targetChunk.x, targetChunk.z) == null,
                    "products-first chunks did not unload")) {
                return;
            }
            level.getChunkSource().chunkMap.write(sourceChunk, oldSource).join();
            level.getChunkAt(sourcePos);
            level.getChunkAt(targetPos);
            if (!(level.getBlockEntity(sourcePos) instanceof Container reloadedSource)
                    || !(level.getBlockEntity(targetPos) instanceof Container reloadedTarget)) {
                helper.fail("reloaded products-first chests missing");
                return;
            }
            ItemStack expectedSource = fixture.assembled.copyWithCount(2);
            List<ItemStack> expectedTarget = copyInventory(targetAfter);
            String sourceDiff = sameStack(expectedSource, reloadedSource.getItem(0)) ? null
                    : "source expected=" + describe(expectedSource)
                    + " actual=" + describe(reloadedSource.getItem(0));
            String targetDiff = inventoryDifference(expectedTarget, snapshot(reloadedTarget));
            boolean hasBase = containsStack(reloadedTarget, fixture.expectedBase);
            boolean hasFinish = containsStack(reloadedTarget, fixture.expectedFinish);
            if (!check(helper, sourceDiff == null && targetDiff == null
                            && hasBase && hasFinish,
                    "products-first reload mismatch source=" + sourceDiff
                            + " target=" + targetDiff + " hasBase=" + hasBase
                            + " hasFinish=" + hasFinish)) {
                return;
            }
            record("save_products_first", "sourceAfterReload=" + describe(reloadedSource.getItem(0))
                    + " targetHasBase=" + hasBase + " targetHasFinish=" + hasFinish
                    + " atomic=false gap=productsPersistedButSourceUnchanged");
            cleanupBlock(level, sourcePos);
            cleanupBlock(level, targetPos);
            helper.succeed();
        });
    }
}

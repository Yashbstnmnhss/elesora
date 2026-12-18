package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropFinishAssemblyGameTests {
    private static final String BATCH = "serial_h1_drop_finish_assembly";
    private static final List<String> LINES = new ArrayList<>();

    private H1DropFinishAssemblyGameTests() {
    }

    private record AssemblyOutput(ResourceLocation id, Item item, List<ResourceLocation> slots,
                                  Item baseItem, Item finishItem) {
    }

    private static synchronized void record(String tag, String line) {
        String text = tag + " | " + line;
        LINES.add(text);
        Elesora.LOGGER.info("H1DROPFINISH {}", text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-finish-assembly-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("H1DROPFINISH save failed {}", error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static List<AssemblyOutput> assemblyOutputs() {
        List<ResourceLocation> ids = new ArrayList<>(BuiltInRegistries.ITEM.keySet());
        Collections.sort(ids);
        List<AssemblyOutput> outputs = new ArrayList<>();
        for (ResourceLocation id : ids) {
            List<ResourceLocation> slots = Domains.assemblySlots(id);
            if (slots.size() != 2) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                continue;
            }
            Item base = BuiltInRegistries.ITEM.getOptional(slots.getFirst()).orElse(null);
            Item finish = BuiltInRegistries.ITEM.getOptional(slots.getLast()).orElse(null);
            if (base == null || finish == null) {
                continue;
            }
            outputs.add(new AssemblyOutput(id, item, List.copyOf(slots), base, finish));
        }
        return outputs;
    }

    private static boolean isCandleBase(Item item) {
        return item instanceof BlockItem blockItem && blockItem.getBlock() instanceof CandleBlock;
    }

    private static AssemblyOutput firstCandle(List<AssemblyOutput> outputs) {
        for (AssemblyOutput output : outputs) {
            if (isCandleBase(output.baseItem())) {
                return output;
            }
        }
        return null;
    }

    private static AssemblyOutput firstNonCandle(List<AssemblyOutput> outputs) {
        for (AssemblyOutput output : outputs) {
            if (!isCandleBase(output.baseItem())) {
                return output;
            }
        }
        return null;
    }

    private static CompositionData partData(String formula, List<ElementCount> counts, long hash) {
        return new CompositionData(formula, new SpeciesIdentity(counts, Optional.of(hash)));
    }

    private static CompositionData simpleBase() {
        return partData("B3", List.of(new ElementCount(0, 1, 2), new ElementCount(1, 0, 1)), 11L);
    }

    private static CompositionData simpleFinish() {
        return partData("F4", List.of(new ElementCount(0, 1, 3), new ElementCount(2, 0, 2)), 22L);
    }

    private static ItemStack partStack(Item item, CompositionData composition) {
        ItemStack stack = new ItemStack(item);
        stack.set(ElesoraComponents.COMPOSITION.get(), composition);
        return stack;
    }

    private static ItemStack assemble(Container grid, AssemblyOutput output) {
        ItemStack result = new ItemStack(output.item());
        if (!CraftingComposition.attachFinish(grid, result)) {
            return ItemStack.EMPTY;
        }
        return result;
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

    private static String text(ItemStack stack) {
        if (stack.isEmpty()) {
            return "EMPTY";
        }
        CompositionData composition = stack.get(ElesoraComponents.COMPOSITION.get());
        FinishAssembly parts = stack.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "x" + stack.getCount()
                + " composition=" + (composition == null ? "null"
                : composition.formula() + ":" + composition.counts()
                + "#" + composition.identity().structureHash())
                + " parts=" + (parts == null ? "null"
                : "[base=" + parts.base().formula() + ":" + parts.base().counts()
                + "#" + parts.base().identity().structureHash()
                + ",finish=" + parts.finish().formula() + ":" + parts.finish().counts()
                + "#" + parts.finish().identity().structureHash()
                + ",inputs=" + parts.inputs() + "]");
    }

    private static ServerPlayer addTickedPlayer(ServerLevel level, BlockPos pos) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "h1-drop-finish-assembly");
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile,
                ClientInformation.createDefault());
        player.setGameMode(GameType.SURVIVAL);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie);
        player.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        level.players().add(player);
        return player;
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void legacyComponentWithoutInputsReadsButCannotSeparate(GameTestHelper helper) {
        AssemblyOutput candle = firstCandle(assemblyOutputs());
        if (!check(helper, candle != null, "no candle assembly output found")) {
            return;
        }
        CompositionData base = simpleBase();
        CompositionData finish = simpleFinish();
        ItemStack assembled = assemble(new SimpleContainer(
                partStack(candle.baseItem(), base), partStack(candle.finishItem(), finish)), candle);
        if (!check(helper, !assembled.isEmpty(), "legacy fixture missing")) {
            return;
        }
        var registry = helper.getLevel().registryAccess();
        CompoundTag saved = (CompoundTag) assembled.save(registry);
        CompoundTag components = saved.getCompound("components");
        String key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(ElesoraComponents.FINISH_ASSEMBLY.get()).toString();
        if (!check(helper, components.contains(key), "saved component key missing: " + key + " in " + components)) {
            return;
        }
        CompoundTag legacy = components.getCompound(key).copy();
        legacy.remove("inputs");
        components.put(key, legacy);
        saved.put("components", components);
        ItemStack loaded = ItemStack.parse(registry, saved).orElse(ItemStack.EMPTY);
        FinishAssembly parts = loaded.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        if (!check(helper, !loaded.isEmpty() && parts != null && parts.inputs().isEmpty()
                        && parts.base().equals(base) && parts.finish().equals(finish)
                        && parts.base().identity().structureHash().equals(Optional.of(11L))
                        && parts.finish().identity().structureHash().equals(Optional.of(22L)),
                "legacy component without inputs did not load: " + text(loaded))) {
            return;
        }
        ItemStack stock = loaded.copyWithCount(3);
        ItemStack before = stock.copy();
        boolean planned = FormMaterializer.planSeparation(stock).isPresent();
        var separated = FormMaterializer.separateOne(stock);
        if (!check(helper, !planned && separated.isEmpty() && sameStack(before, stock)
                        && stock.getCount() == 3,
                "legacy component was separated or mutated: " + text(stock))) {
            return;
        }
        record("legacy_component", "item=" + candle.id() + " slots=" + candle.slots()
                + " loaded=" + text(loaded) + " stockCount=" + stock.getCount()
                + " planned=" + planned + " separated=" + separated.isPresent());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void networkStreamCodecRoundTripsAssemblyComponent(GameTestHelper helper) {
        AssemblyOutput candle = firstCandle(assemblyOutputs());
        if (!check(helper, candle != null, "no candle assembly output found")) {
            return;
        }
        CompositionData base = simpleBase();
        CompositionData finish = simpleFinish();
        ItemStack assembled = assemble(new SimpleContainer(
                partStack(candle.baseItem(), base), partStack(candle.finishItem(), finish)), candle);
        if (!check(helper, !assembled.isEmpty(), "network fixture missing")) {
            return;
        }
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                helper.getLevel().registryAccess());
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, assembled);
        int encodedBytes = buffer.readableBytes();
        ItemStack decoded = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
        FinishAssembly original = assembled.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        FinishAssembly restored = decoded.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        if (!check(helper, buffer.readableBytes() == 0 && sameStack(assembled, decoded)
                        && original != null && original.equals(restored)
                        && restored.base().identity().structureHash().equals(Optional.of(11L))
                        && restored.finish().identity().structureHash().equals(Optional.of(22L)),
                "network round trip changed assembly: " + text(assembled) + " -> " + text(decoded))) {
            return;
        }
        FriendlyByteBuf raw = new FriendlyByteBuf(Unpooled.buffer());
        FinishAssembly.STREAM_CODEC.encode(raw, original);
        FinishAssembly rawDecoded = FinishAssembly.STREAM_CODEC.decode(raw);
        if (!check(helper, raw.readableBytes() == 0 && original.equals(rawDecoded),
                "raw stream codec round trip changed assembly")) {
            return;
        }
        record("network_roundtrip", "item=" + candle.id() + " encodedBytes=" + encodedBytes
                + " decoded=" + text(decoded));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void wrongDomainInputIdsRejectedAndStackUnchanged(GameTestHelper helper) {
        List<AssemblyOutput> outputs = assemblyOutputs();
        AssemblyOutput candle = firstCandle(outputs);
        AssemblyOutput other = firstNonCandle(outputs);
        if (!check(helper, candle != null && other != null, "assembly domains missing")) {
            return;
        }
        CompositionData base = simpleBase();
        CompositionData finish = simpleFinish();
        Container validCandleGrid = new SimpleContainer(
                partStack(candle.baseItem(), base), partStack(candle.finishItem(), finish));
        ItemStack wrongDomain = new ItemStack(other.item());
        ItemStack wrongDomainBefore = wrongDomain.copy();
        boolean wrongAttached = CraftingComposition.attachFinish(validCandleGrid, wrongDomain);
        if (!check(helper, !wrongAttached && sameStack(wrongDomainBefore, wrongDomain)
                        && !wrongDomain.has(ElesoraComponents.COMPOSITION.get())
                        && !wrongDomain.has(ElesoraComponents.FINISH_ASSEMBLY.get()),
                "candle inputs attached to other domain: " + text(wrongDomain))) {
            return;
        }
        ItemStack stackedResult = new ItemStack(candle.item(), 3);
        ItemStack stackedBefore = stackedResult.copy();
        boolean stackedAttached = CraftingComposition.attachFinish(validCandleGrid, stackedResult);
        if (!check(helper, !stackedAttached && sameStack(stackedBefore, stackedResult)
                        && stackedResult.getCount() == 3,
                "non-single result was mutated: " + text(stackedResult))) {
            return;
        }
        Container wrongGrid = new SimpleContainer(
                partStack(candle.baseItem(), base), partStack(other.finishItem(), finish));
        ItemStack wrongGridResult = new ItemStack(candle.item());
        ItemStack wrongGridBefore = wrongGridResult.copy();
        boolean wrongGridAttached = CraftingComposition.attachFinish(wrongGrid, wrongGridResult);
        if (!check(helper, !wrongGridAttached && sameStack(wrongGridBefore, wrongGridResult),
                "wrong finish input accepted: " + text(wrongGridResult))) {
            return;
        }
        FinishAssembly forgedParts = new FinishAssembly(
                partData("OB", List.of(new ElementCount(0, 1, 1)), 33L),
                partData("OF", List.of(new ElementCount(1, 0, 1)), 44L), other.slots());
        ItemStack forged = new ItemStack(candle.item(), 2);
        forged.set(ElesoraComponents.COMPOSITION.get(),
                new CompositionData("OT", forgedParts.counts()));
        forged.set(ElesoraComponents.FINISH_ASSEMBLY.get(), forgedParts);
        ItemStack forgedBefore = forged.copy();
        boolean forgedPlanned = FormMaterializer.planSeparation(forged).isPresent();
        var forgedSeparated = FormMaterializer.separateOne(forged);
        if (!check(helper, !forgedPlanned && forgedSeparated.isEmpty() && sameStack(forgedBefore, forged)
                        && forged.getCount() == 2,
                "forged cross-domain inputs were accepted: " + text(forged))) {
            return;
        }
        FinishAssembly candleParts = new FinishAssembly(base, finish, candle.slots());
        ItemStack movedParts = new ItemStack(other.item(), 2);
        movedParts.set(ElesoraComponents.COMPOSITION.get(),
                new CompositionData("T", candleParts.counts()));
        movedParts.set(ElesoraComponents.FINISH_ASSEMBLY.get(), candleParts);
        ItemStack movedBefore = movedParts.copy();
        boolean movedPlanned = FormMaterializer.planSeparation(movedParts).isPresent();
        var movedSeparated = FormMaterializer.separateOne(movedParts);
        if (!check(helper, !movedPlanned && movedSeparated.isEmpty() && sameStack(movedBefore, movedParts)
                        && movedParts.getCount() == 2,
                "parts moved to another domain were accepted: " + text(movedParts))) {
            return;
        }
        record("wrong_domain", "candle=" + candle.id() + " other=" + other.id()
                + " wrongDomainAttached=" + wrongAttached + " stackedAttached=" + stackedAttached
                + " wrongGridAttached=" + wrongGridAttached
                + " forgedPlanned=" + forgedPlanned + " movedPlanned=" + movedPlanned
                + " forged=" + text(forged) + " moved=" + text(movedParts));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void structureHashIdentityPreservedThroughAssemblyAndSeparation(GameTestHelper helper) {
        AssemblyOutput candle = firstCandle(assemblyOutputs());
        if (!check(helper, candle != null, "no candle assembly output found")) {
            return;
        }
        CompositionData base = partData("K3",
                List.of(new ElementCount(0, 1, 2), new ElementCount(1, 0, 1)), 11L);
        CompositionData finish = partData("D4",
                List.of(new ElementCount(0, 1, 3), new ElementCount(2, 0, 2)), 22L);
        ItemStack baseStack = partStack(candle.baseItem(), base);
        ItemStack finishStack = partStack(candle.finishItem(), finish);
        Container grid = new SimpleContainer(baseStack, finishStack);
        ItemStack assembled = assemble(grid, candle);
        if (!check(helper, !assembled.isEmpty(), "structure fixture missing")) {
            return;
        }
        FinishAssembly parts = assembled.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        CompositionData total = assembled.get(ElesoraComponents.COMPOSITION.get());
        if (!check(helper, parts != null && total != null
                        && parts.inputs().equals(candle.slots())
                        && parts.base().equals(base) && parts.finish().equals(finish)
                        && parts.base().identity().structureHash().equals(Optional.of(11L))
                        && parts.finish().identity().structureHash().equals(Optional.of(22L))
                        && total.counts().equals(parts.counts())
                        && total.identity().structureHash().isEmpty()
                        && baseStack.getCount() == 1 && finishStack.getCount() == 1,
                "assembly lost structure hash or changed inputs: " + text(assembled))) {
            return;
        }
        ItemStack encoded = ItemStack.parse(helper.getLevel().registryAccess(),
                assembled.save(helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
        FinishAssembly encodedParts = encoded.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        if (!check(helper, sameStack(assembled, encoded) && encodedParts != null
                        && encodedParts.base().identity().structureHash().equals(Optional.of(11L))
                        && encodedParts.finish().identity().structureHash().equals(Optional.of(22L)),
                "nbt round trip lost structure hash: " + text(encoded))) {
            return;
        }
        ItemStack original = assembled.copy();
        var separated = FormMaterializer.separateOne(assembled);
        if (!check(helper, separated.isPresent() && assembled.isEmpty(),
                "separation failed: " + text(assembled))) {
            return;
        }
        ItemStack outBase = separated.get().base();
        ItemStack outFinish = separated.get().finish();
        if (!check(helper, outBase.is(candle.baseItem()) && outFinish.is(candle.finishItem())
                        && base.equals(outBase.get(ElesoraComponents.COMPOSITION.get()))
                        && finish.equals(outFinish.get(ElesoraComponents.COMPOSITION.get()))
                        && base.identity().structureHash().equals(Optional.of(11L))
                        && finish.identity().structureHash().equals(Optional.of(22L))
                        && !outBase.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                        && !outFinish.has(ElesoraComponents.FINISH_ASSEMBLY.get()),
                "separated parts lost structure hash: " + text(outBase) + " / " + text(outFinish))) {
            return;
        }
        ItemStack reassembled = assemble(new SimpleContainer(outBase, outFinish), candle);
        if (!check(helper, sameStack(original, reassembled),
                "reassembly changed identity: " + text(original) + " -> " + text(reassembled))) {
            return;
        }
        record("structure_hash", "item=" + candle.id()
                + " parts=" + text(original)
                + " separatedBase=" + text(outBase)
                + " separatedFinish=" + text(outFinish)
                + " reassembled=" + text(reassembled));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void splitOutputsRecombineAndConserveCounts(GameTestHelper helper) {
        AssemblyOutput candle = firstCandle(assemblyOutputs());
        if (!check(helper, candle != null, "no candle assembly output found")) {
            return;
        }
        CompositionData base = simpleBase();
        CompositionData finish = simpleFinish();
        List<ElementCount> expected = List.of(new ElementCount(0, 1, 5),
                new ElementCount(1, 0, 1), new ElementCount(2, 0, 2));
        ItemStack assembled = assemble(new SimpleContainer(
                partStack(candle.baseItem(), base), partStack(candle.finishItem(), finish)), candle);
        if (!check(helper, !assembled.isEmpty(), "split fixture missing")) {
            return;
        }
        FinishAssembly parts = assembled.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        CompositionData total = assembled.get(ElesoraComponents.COMPOSITION.get());
        if (!check(helper, parts != null && total != null
                        && parts.counts().equals(expected) && total.counts().equals(expected)
                        && parts.base().equals(base) && parts.finish().equals(finish),
                "combined counts not conserved: " + text(assembled))) {
            return;
        }
        ItemStack stock = assembled.copyWithCount(2);
        ItemStack original = assembled.copy();
        var separated = FormMaterializer.separateOne(stock);
        if (!check(helper, separated.isPresent() && stock.getCount() == 1
                        && sameStack(original, stock),
                "split count not decremented exactly once: " + text(stock))) {
            return;
        }
        ItemStack outBase = separated.get().base();
        ItemStack outFinish = separated.get().finish();
        if (!check(helper, base.equals(outBase.get(ElesoraComponents.COMPOSITION.get()))
                        && finish.equals(outFinish.get(ElesoraComponents.COMPOSITION.get()))
                        && outBase.getCount() == 1 && outFinish.getCount() == 1,
                "split parts mismatch: " + text(outBase) + " / " + text(outFinish))) {
            return;
        }
        ItemStack reassembled = assemble(new SimpleContainer(outBase, outFinish), candle);
        if (!check(helper, sameStack(original, reassembled)
                        && reassembled.get(ElesoraComponents.COMPOSITION.get()).counts().equals(expected),
                "recombined item mismatch: " + text(reassembled))) {
            return;
        }
        record("split_recombine", "item=" + candle.id() + " total=" + total.counts()
                + " base=" + base.counts() + " finish=" + finish.counts()
                + " sourceAfter=" + stock.getCount()
                + " reassembled=" + text(reassembled));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void failurePathsKeepStackQuantityAndComponents(GameTestHelper helper) {
        AssemblyOutput candle = firstCandle(assemblyOutputs());
        if (!check(helper, candle != null, "no candle assembly output found")) {
            return;
        }
        CompositionData base = simpleBase();
        CompositionData finish = simpleFinish();
        ItemStack assembled = assemble(new SimpleContainer(
                partStack(candle.baseItem(), base), partStack(candle.finishItem(), finish)), candle);
        if (!check(helper, !assembled.isEmpty(), "failure fixture missing")) {
            return;
        }
        ItemStack stock = assembled.copyWithCount(4);
        var plan = FormMaterializer.planSeparation(stock).orElse(null);
        if (!check(helper, plan != null, "failure plan missing")) {
            return;
        }
        ItemStack stockBefore = stock.copy();
        boolean refused = plan.commit(stock, false).isPresent();
        if (!check(helper, !refused && sameStack(stockBefore, stock) && stock.getCount() == 4,
                "refused commit changed stock: " + text(stock))) {
            return;
        }
        ItemStack countChanged = stock.copyWithCount(2);
        ItemStack countBefore = countChanged.copy();
        boolean stale = plan.commit(countChanged, true).isPresent();
        if (!check(helper, !stale && sameStack(countBefore, countChanged)
                        && countChanged.getCount() == 2
                        && sameStack(stockBefore, stock) && stock.getCount() == 4,
                "stale commit changed stack quantity: " + text(countChanged))) {
            return;
        }
        ItemStack hashedTotal = assembled.copyWithCount(3);
        CompositionData total = hashedTotal.get(ElesoraComponents.COMPOSITION.get());
        hashedTotal.set(ElesoraComponents.COMPOSITION.get(),
                new CompositionData(total.formula(),
                        new SpeciesIdentity(total.counts(), Optional.of(99L))));
        ItemStack hashedBefore = hashedTotal.copy();
        boolean hashedPlanned = FormMaterializer.planSeparation(hashedTotal).isPresent();
        var hashedSeparated = FormMaterializer.separateOne(hashedTotal);
        if (!check(helper, !hashedPlanned && hashedSeparated.isEmpty()
                        && sameStack(hashedBefore, hashedTotal) && hashedTotal.getCount() == 3,
                "hashed total path changed stack: " + text(hashedTotal))) {
            return;
        }
        ItemStack missingTotal = assembled.copyWithCount(3);
        missingTotal.remove(ElesoraComponents.COMPOSITION.get());
        ItemStack missingBefore = missingTotal.copy();
        var missingSeparated = FormMaterializer.separateOne(missingTotal);
        if (!check(helper, missingSeparated.isEmpty() && sameStack(missingBefore, missingTotal)
                        && missingTotal.getCount() == 3,
                "missing total path changed stack: " + text(missingTotal))) {
            return;
        }
        record("failure_paths", "item=" + candle.id()
                + " refused=" + refused + " stale=" + stale
                + " hashedPlanned=" + hashedPlanned
                + " stock=" + text(stock) + " countChanged=" + text(countChanged)
                + " hashed=" + text(hashedTotal) + " missingTotal=" + text(missingTotal));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void allCandleAndWaxedOutputsPreservePartsAndRejectFailures(GameTestHelper helper) {
        List<AssemblyOutput> outputs = assemblyOutputs();
        int candleCount = 0;
        int otherCount = 0;
        int index = 0;
        for (AssemblyOutput output : outputs) {
            index++;
            CompositionData base = partData("B" + index,
                    List.of(new ElementCount(0, 1, 3), new ElementCount(1, 0, 1)), 1000L + index);
            CompositionData finish = partData("F" + index,
                    List.of(new ElementCount(0, 1, 4), new ElementCount(2, 0, 2)), 2000L + index);
            ItemStack gridBase = partStack(output.baseItem(), base);
            ItemStack gridFinish = partStack(output.finishItem(), finish);
            Container grid = new SimpleContainer(gridBase, gridFinish);
            ItemStack result = new ItemStack(output.item());
            boolean attached = CraftingComposition.attachFinish(grid, result);
            FinishAssembly parts = result.get(ElesoraComponents.FINISH_ASSEMBLY.get());
            CompositionData total = result.get(ElesoraComponents.COMPOSITION.get());
            if (!check(helper, attached && parts != null && total != null
                            && parts.inputs().equals(output.slots())
                            && parts.base().equals(base) && parts.finish().equals(finish)
                            && parts.base().identity().structureHash().equals(Optional.of(1000L + index))
                            && parts.finish().identity().structureHash().equals(Optional.of(2000L + index))
                            && parts.counts().equals(total.counts())
                            && total.identity().structureHash().isEmpty()
                            && gridBase.getCount() == 1 && gridFinish.getCount() == 1,
                    "shape assembly mismatch id=" + output.id() + " slots=" + output.slots()
                            + " result=" + text(result))) {
                return;
            }
            ItemStack overStack = new ItemStack(output.item(), 3);
            ItemStack overBefore = overStack.copy();
            boolean overAttached = CraftingComposition.attachFinish(grid, overStack);
            if (!check(helper, !overAttached && sameStack(overBefore, overStack)
                            && overStack.getCount() == 3
                            && !overStack.has(ElesoraComponents.COMPOSITION.get())
                            && !overStack.has(ElesoraComponents.FINISH_ASSEMBLY.get()),
                    "shape failure changed stack id=" + output.id() + " stack=" + text(overStack))) {
                return;
            }
            ItemStack partial = new ItemStack(output.item(), 2);
            ItemStack partialBefore = partial.copy();
            boolean partialAttached = CraftingComposition.attachFinish(
                    new SimpleContainer(partStack(output.baseItem(), base)), partial);
            if (!check(helper, !partialAttached && sameStack(partialBefore, partial)
                            && partial.getCount() == 2,
                    "shape partial grid changed stack id=" + output.id())) {
                return;
            }
            ItemStack original = result.copy();
            var separated = FormMaterializer.separateOne(result);
            if (!check(helper, separated.isPresent() && result.isEmpty(),
                    "shape separation failed id=" + output.id() + " result=" + text(result))) {
                return;
            }
            ItemStack outBase = separated.get().base();
            ItemStack outFinish = separated.get().finish();
            if (!check(helper, outBase.is(output.baseItem()) && outFinish.is(output.finishItem())
                            && base.equals(outBase.get(ElesoraComponents.COMPOSITION.get()))
                            && finish.equals(outFinish.get(ElesoraComponents.COMPOSITION.get()))
                            && outBase.getCount() == 1 && outFinish.getCount() == 1,
                    "shape separated parts mismatch id=" + output.id()
                            + " base=" + text(outBase) + " finish=" + text(outFinish))) {
                return;
            }
            ItemStack reassembled = assemble(new SimpleContainer(outBase, outFinish), output);
            if (!check(helper, sameStack(original, reassembled),
                    "shape reassembly mismatch id=" + output.id()
                            + " original=" + text(original) + " reassembled=" + text(reassembled))) {
                return;
            }
            ItemStack hashed = original.copyWithCount(2);
            CompositionData hashedTotal = hashed.get(ElesoraComponents.COMPOSITION.get());
            hashed.set(ElesoraComponents.COMPOSITION.get(),
                    new CompositionData(hashedTotal.formula(),
                            new SpeciesIdentity(hashedTotal.counts(), Optional.of(99L))));
            ItemStack hashedBefore = hashed.copy();
            var hashedSeparated = FormMaterializer.separateOne(hashed);
            if (!check(helper, FormMaterializer.planSeparation(hashed).isEmpty()
                            && hashedSeparated.isEmpty() && sameStack(hashedBefore, hashed)
                            && hashed.getCount() == 2,
                    "shape hashed total path changed stack id=" + output.id())) {
                return;
            }
            if (isCandleBase(output.baseItem())) {
                candleCount++;
            } else {
                otherCount++;
            }
            record("shape", "id=" + output.id() + " slots=" + output.slots()
                    + " candle=" + isCandleBase(output.baseItem())
                    + " parts=" + parts.base().counts() + "+" + parts.finish().counts()
                    + " total=" + total.counts()
                    + " overStackCount=" + overStack.getCount()
                    + " partialCount=" + partial.getCount());
        }
        if (!check(helper, candleCount == 16 && otherCount > 0 && outputs.size() == candleCount + otherCount,
                "assembly output coverage mismatch candles=" + candleCount
                        + " other=" + otherCount + " total=" + outputs.size())) {
            return;
        }
        record("shape_summary", "candles=" + candleCount + " waxed=" + otherCount
                + " total=" + outputs.size());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void realCraftingTableClickDeliversComponentsToInventory(GameTestHelper helper) {
        AssemblyOutput candle = firstCandle(assemblyOutputs());
        if (!check(helper, candle != null, "no candle assembly output found")) {
            return;
        }
        ServerLevel level = helper.getLevel();
        ServerPlayer player = null;
        BlockPos tablePos = helper.absolutePos(new BlockPos(2, 2, 2));
        CraftingMenu menu = null;
        try {
            level.setBlockAndUpdate(tablePos, Blocks.CRAFTING_TABLE.defaultBlockState());
            player = addTickedPlayer(level, tablePos);
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            ContainerLevelAccess access = new ContainerLevelAccess() {
                @Override
                public <T> Optional<T> evaluate(BiFunction<Level, BlockPos, T> function) {
                    return Optional.of(function.apply(level, tablePos));
                }
            };
            menu = new CraftingMenu(0, player.getInventory(), access);
            CompositionData base = simpleBase();
            CompositionData finish = simpleFinish();
            ItemStack baseStack = partStack(candle.baseItem(), base);
            ItemStack finishStack = partStack(candle.finishItem(), finish);
            menu.getSlot(1).set(baseStack);
            menu.getSlot(2).set(finishStack);
            ItemStack result = menu.getSlot(0).getItem().copy();
            if (!check(helper, !result.isEmpty() && result.is(candle.item()) && result.getCount() == 1,
                    "crafting table did not produce result: " + text(result) + " expected=" + candle.id())) {
                return;
            }
            menu.clicked(0, 0, ClickType.PICKUP, player);
            ItemStack crafted = menu.getCarried().copy();
            FinishAssembly carriedParts = crafted.get(ElesoraComponents.FINISH_ASSEMBLY.get());
            if (!check(helper, !crafted.isEmpty() && crafted.is(candle.item())
                            && carriedParts != null
                            && carriedParts.inputs().equals(candle.slots())
                            && carriedParts.base().equals(base)
                            && carriedParts.finish().equals(finish)
                            && carriedParts.base().identity().structureHash().equals(Optional.of(11L))
                            && carriedParts.finish().identity().structureHash().equals(Optional.of(22L)),
                    "crafted pickup lost finish components: " + text(crafted))) {
                return;
            }
            menu.clicked(37, 0, ClickType.PICKUP, player);
            ItemStack delivered = player.getInventory().getItem(0);
            if (!check(helper, menu.getCarried().isEmpty() && sameStack(crafted, delivered)
                            && menu.getSlot(1).getItem().isEmpty() && menu.getSlot(2).getItem().isEmpty(),
                    "delivered inventory stack mismatch carried=" + text(crafted)
                            + " delivered=" + text(delivered))) {
                return;
            }
            record("real_crafting", "item=" + candle.id() + " result=" + text(result)
                    + " carried=" + text(crafted) + " delivered=" + text(delivered)
                    + " slot1=" + text(menu.getSlot(1).getItem())
                    + " slot2=" + text(menu.getSlot(2).getItem()));
        } finally {
            if (menu != null && player != null) {
                menu.removed(player);
            }
            if (player != null) {
                player.getInventory().clearContent();
                level.players().remove(player);
            }
            level.setBlockAndUpdate(tablePos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }
}

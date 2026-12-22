package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.zip.CRC32C;

final class LiquidJournal {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<ServerLevel, LiquidJournal> OPEN = new WeakHashMap<>();
    private static final int MAGIC = 0x454C4A31;
    static final int MAX_MEMBERS = 64;
    private static final int MAX_FRAME = 4 << 20;
    private static final long MAX_FILE = 64L << 20;
    private final Path file;
    private final Map<Long, List<Entry>> history = new TreeMap<>();
    private final Map<Long, List<Entry>> frameMembers = new TreeMap<>();
    private final Map<Long, Integer> unacknowledged = new TreeMap<>();
    private final Map<Long, Map<Long, Entry>> frames = new TreeMap<>();
    private final Map<Long, Long> frameEnds = new TreeMap<>();
    private record Owner(long pos, long generation) {}
    private final Map<Owner, Long> retired = new HashMap<>();
    private long startupSequence;
    private boolean acknowledged;
    private long observedSize;
    private long end;
    private long sequence;
    private boolean failed;

    record State(long generation, long revision, ContentCell cell) {}
    record Entry(long pos, State before, State after, boolean created) {}
    enum RecoveryStatus { READY, MISSING, CONFLICT, BUDGET, UNAVAILABLE }
    record RecoveryPlan(RecoveryStatus status, Map<BlockPos, State> updates, List<BlockPos> missing) {}

    static LiquidJournal get(ServerLevel level) {
        return OPEN.computeIfAbsent(level, key -> new LiquidJournal(DimensionType.getStorageFolder(
                key.dimension(), key.getServer().getWorldPath(LevelResource.ROOT))
                .resolve("data/elesora_liquid.wal")));
    }

    LiquidJournal(Path file) {
        this.file = file;
        if (Files.notExists(file)) {
            return;
        }
        try (var input = new RandomAccessFile(file.toFile(), "r")) {
            if (input.length() > MAX_FILE) {
                throw new IOException("Liquid journal over budget");
            }
            while (input.length() - end >= 16) {
                int magic = input.readInt();
                int size = input.readInt();
                int inverse = input.readInt();
                int checksum = input.readInt();
                if (magic != MAGIC || size != ~inverse || size <= 0 || size > MAX_FRAME) {
                    throw new IOException("Invalid liquid frame header");
                }
                if (input.length() - input.getFilePointer() < size) {
                    break;
                }
                byte[] payload = new byte[size];
                input.readFully(payload);
                if (checksum != checksum(payload)) {
                    throw new IOException("Liquid frame checksum mismatch");
                }
                try (var data = new DataInputStream(new ByteArrayInputStream(payload))) {
                    var frame = NbtIo.read(data, NbtAccounter.create(16L << 20));
                    if (data.available() != 0) {
                        throw new IOException("Trailing liquid frame data");
                    }
                    index(frame);
                }
                end = input.getFilePointer();
                frameEnds.put(sequence, end);
            }
            startupSequence = sequence;
            observedSize = input.length();
        } catch (IOException | RuntimeException error) {
            fail(error);
        }
    }

    private void fail(Exception error) {
        failed = true;
        LOG.error("Suspending cross-chunk liquid commits at {} offset {}", file, end, error);
    }

    private static int checksum(byte[] bytes) {
        var crc = new CRC32C();
        crc.update(bytes);
        return (int) crc.getValue();
    }

    private void index(CompoundTag frame) throws IOException {
        if (!frame.contains("id", Tag.TAG_LONG)
                || !(frame.get("cells") instanceof ListTag cells)
                || !cells.isEmpty() && cells.getElementType() != Tag.TAG_COMPOUND) {
            throw new IOException("Invalid liquid frame fields");
        }
        long id = frame.getLong("id");
        ListTag rows = frame.getList("cells", Tag.TAG_COMPOUND);
        if (id <= sequence || rows.isEmpty() || rows.size() > MAX_MEMBERS) {
            throw new IOException("Invalid liquid frame sequence or size");
        }
        var entries = new TreeMap<Long, Entry>();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            if (!row.contains("pos", Tag.TAG_LONG) || !row.contains("generation", Tag.TAG_LONG)
                    || !row.contains("previous", Tag.TAG_LONG) || !row.contains("before", Tag.TAG_COMPOUND)
                    || !row.contains("after", Tag.TAG_COMPOUND)
                    || !validCell(row.getCompound("before")) || !validCell(row.getCompound("after"))) {
                throw new IOException("Invalid liquid transaction fields");
            }
            long pos = row.getLong("pos");
            long generation = row.getLong("generation");
            var before = new State(generation, row.getLong("previous"), ContentField.readCell(row.getCompound("before")));
            var after = new State(generation, id, ContentField.readCell(row.getCompound("after")));
            boolean created = row.getBoolean("created");
            if (before.revision() >= id || after.cell().empty()
                    || created && (!before.cell().empty() || before.revision() != 0 || generation != id)
                    || entries.put(pos, new Entry(pos, before, after, created)) != null) {
                throw new IOException("Invalid liquid transaction member");
            }
        }
        for (var entry : entries.values()) {
            history.computeIfAbsent(entry.pos(), key -> new ArrayList<>()).add(entry);
            frameMembers.computeIfAbsent(entry.pos(), key -> new ArrayList<>()).add(entry);
        }
        frames.put(id, Map.copyOf(entries));
        unacknowledged.put(id, entries.size());
        sequence = id;
    }

    private static boolean validCell(CompoundTag cell) {
        if (!cell.contains("volume", Tag.TAG_DOUBLE) || !cell.contains("temperature", Tag.TAG_DOUBLE)
                || !(cell.get("species") instanceof ListTag species)
                || !species.isEmpty() && species.getElementType() != Tag.TAG_COMPOUND) {
            return false;
        }
        double volume = cell.getDouble("volume");
        if (!Double.isFinite(volume) || volume < 0.0 || volume > LiquidVolume.FULL
                || !Double.isFinite(cell.getDouble("temperature"))) {
            return false;
        }
        var identities = new HashSet<SpeciesIdentity>();
        for (int i = 0; i < species.size(); i++) {
            var part = species.getCompound(i);
            if (!part.contains("moles", Tag.TAG_DOUBLE) || !part.contains("formula", Tag.TAG_STRING)
                    || !(part.get("counts") instanceof ListTag counts)
                    || counts.isEmpty() || counts.getElementType() != Tag.TAG_COMPOUND
                    || part.contains("structure_hash") && !part.contains("structure_hash", Tag.TAG_LONG)) {
                return false;
            }
            if (!Double.isFinite(part.getDouble("moles")) || part.getDouble("moles") <= 0.0) {
                return false;
            }
            var atoms = new HashSet<Long>();
            for (int j = 0; j < counts.size(); j++) {
                var count = counts.getCompound(j);
                if (!count.contains("element", Tag.TAG_INT) || !count.contains("variant", Tag.TAG_INT)
                        || !count.contains("count", Tag.TAG_INT) || count.getInt("element") < 0
                        || count.getInt("variant") < 0 || count.getInt("count") <= 0) {
                    return false;
                }
                long key = ((long) count.getInt("element") << 32) | (count.getInt("variant") & 0xffffffffL);
                if (!atoms.add(key)) {
                    return false;
                }
            }
            try {
                if (!identities.add(LiquidSpeciesTag.read(part).identity())) {
                    return false;
                }
            } catch (RuntimeException invalid) {
                return false;
            }
        }
        return true;
    }

    boolean canForget(BlockPos pos, long generation) {
        return !failed && !tracks(pos.asLong(), generation);
    }

    private boolean tracks(long pos, long generation) {
        for (Entry entry : frameMembers.getOrDefault(pos, List.of())) {
            if (entry.after().generation() == generation) {
                return true;
            }
        }
        return false;
    }

    boolean retire(BlockPos pos, long generation, long revision, boolean loaded) {
        if (failed || revision <= 0 || generation < 0) {
            return false;
        }
        long raw = pos.asLong();
        var frame = frames.get(revision);
        Entry terminal = frame == null ? null : frame.get(raw);
        if (terminal == null || terminal.after().generation() != generation) {
            return false;
        }
        for (Entry entry : frameMembers.getOrDefault(raw, List.of())) {
            if (entry.after().generation() == generation && entry.after().revision() > revision) {
                return false;
            }
        }
        retired.put(new Owner(raw, generation), revision);
        if (loaded) {
            acknowledgeLoaded(pos, terminal.after());
        }
        return true;
    }

    private boolean retired(Entry entry) {
        return !retired.isEmpty() && retired.containsKey(new Owner(entry.pos(), entry.after().generation()));
    }

    void acknowledgeLoaded(BlockPos pos, State saved) {
        var entries = history.get(pos.asLong());
        if (entries == null || saved.revision() <= 0 || saved.revision() > startupSequence) {
            return;
        }
        if (entries.removeIf(entry -> {
            if (entry.after().generation() != saved.generation() || entry.after().revision() > saved.revision()) {
                return false;
            }
            unacknowledged.computeIfPresent(entry.after().revision(), (id, count) -> count - 1);
            return true;
        })) {
            acknowledged = true;
        }
        if (entries.isEmpty()) {
            history.remove(pos.asLong());
        }
    }

    private void verifyLength(RandomAccessFile current) throws IOException {
        if (current.length() != observedSize) {
            throw new IOException("Liquid journal changed externally");
        }
    }

    void compact() throws IOException {
        if (!acknowledged || failed) {
            return;
        }
        var retain = new TreeSet<Long>();
        retain.add(sequence);
        history.values().forEach(entries -> entries.forEach(entry -> retain.add(entry.after().revision())));
        var pending = new ArrayList<>(retain);
        for (int index = 0; index < pending.size() && !retired.isEmpty(); index++) {
            for (Entry member : frames.get(pending.get(index)).values()) {
                Long terminal = retired.get(new Owner(member.pos(), member.after().generation()));
                if (terminal != null && retain.add(terminal)) {
                    pending.add(terminal);
                }
            }
        }
        acknowledged = false;
        if (retain.size() == frameEnds.size()) {
            return;
        }
        Path temp = file.resolveSibling(file.getFileName() + ".compact");
        var offsets = new TreeMap<Long, Long>();
        try (var input = new RandomAccessFile(file.toFile(), "r");
             var output = new RandomAccessFile(temp.toFile(), "rw")) {
            verifyLength(input);
            output.setLength(0);
            long start = 0;
            for (var entry : frameEnds.entrySet()) {
                if (retain.contains(entry.getKey())) {
                    input.seek(start);
                    byte[] bytes = new byte[Math.toIntExact(entry.getValue() - start)];
                    input.readFully(bytes);
                    output.write(bytes);
                    offsets.put(entry.getKey(), output.getFilePointer());
                }
                start = entry.getValue();
            }
            output.getChannel().force(true);
        }
        Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        frameEnds.clear();
        frameEnds.putAll(offsets);
        frames.keySet().retainAll(retain);
        unacknowledged.keySet().retainAll(retain);
        frameMembers.values().forEach(entries -> entries.removeIf(entry -> !retain.contains(entry.after().revision())));
        frameMembers.values().removeIf(List::isEmpty);
        retired.keySet().removeIf(owner -> !tracks(owner.pos(), owner.generation()));
        end = offsets.lastEntry().getValue();
        observedSize = end;
    }

    long nextGeneration() {
        return sequence + 1;
    }

    RecoveryPlan planRecovery(BlockPos root, Map<BlockPos, State> available, int budget) {
        if (failed || root == null || available == null || available.get(root) == null) {
            return new RecoveryPlan(RecoveryStatus.UNAVAILABLE, Map.of(), List.of());
        }
        var positions = new TreeSet<BlockPos>();
        var pending = new TreeSet<BlockPos>();
        var selected = new TreeSet<Long>();
        var missing = new TreeSet<BlockPos>();
        positions.add(root);
        pending.add(root);
        while (!pending.isEmpty()) {
            BlockPos pos = pending.pollFirst();
            State saved = available.get(pos);
            if (saved == null) {
                missing.add(pos);
                continue;
            }
            for (var entry : frameMembers.getOrDefault(pos.asLong(), List.of())) {
                long id = entry.after().revision();
                if (retired(entry) || unacknowledged.getOrDefault(id, 0) == 0
                        || entry.before().generation() != saved.generation()
                        || !selected.add(id)) {
                    continue;
                }
                if (selected.size() > budget) {
                    return new RecoveryPlan(RecoveryStatus.BUDGET, Map.of(), List.of());
                }
                var frame = frames.get(id);
                if (frame == null) {
                    return new RecoveryPlan(RecoveryStatus.UNAVAILABLE, Map.of(), List.of());
                }
                for (var row : frame.values()) {
                    if (retired(row)) {
                        continue;
                    }
                    var member = BlockPos.of(row.pos());
                    if (positions.add(member)) {
                        pending.add(member);
                    }
                }
            }
        }
        if (!missing.isEmpty()) {
            return new RecoveryPlan(RecoveryStatus.MISSING, Map.of(), List.copyOf(missing));
        }
        var result = new TreeMap<BlockPos, State>();
        for (var pos : positions) {
            result.put(pos, available.get(pos));
        }
        for (long id : selected) {
            for (var entry : frames.get(id).values()) {
                if (retired(entry)) {
                    continue;
                }
                var pos = BlockPos.of(entry.pos());
                var current = result.get(pos);
                if (current == null || current.generation() != entry.before().generation()) {
                    return new RecoveryPlan(RecoveryStatus.CONFLICT, Map.of(), List.of());
                }
                if (current.revision() >= id) {
                    continue;
                }
                if (!current.equals(entry.before())) {
                    return new RecoveryPlan(RecoveryStatus.CONFLICT, Map.of(), List.of());
                }
                result.put(pos, entry.after());
            }
        }
        return new RecoveryPlan(RecoveryStatus.READY, Map.copyOf(result), List.of());
    }

    State recover(BlockPos pos, State saved) {
        if (failed) {
            return saved;
        }
        State result = saved;
        for (var entry : history.getOrDefault(pos.asLong(), List.of())) {
            if (retired(entry) || entry.after().revision() <= result.revision() || entry.before().generation() != result.generation()) {
                continue;
            }
            if (!entry.before().equals(result)) {
                LOG.warn("Liquid recovery conflict at {} revision {}, retaining saved inventory", pos, result.revision());
                return saved;
            }
            result = entry.after();
        }
        return result;
    }

    Entry pendingCreation(BlockPos pos) {
        Entry creation = null;
        for (var entry : frameMembers.getOrDefault(pos.asLong(), List.of())) {
            if (retired(entry) || unacknowledged.getOrDefault(entry.after().revision(), 0) == 0) {
                continue;
            }
            if (creation == null) {
                if (!entry.created()) {
                    return null;
                }
                creation = entry;
            } else if (entry.before().generation() != creation.before().generation()) {
                return null;
            }
        }
        return creation;
    }

    long commit(Map<BlockPos, State> before, Map<BlockPos, ContentCell> after) {
        return commit(before, after, Set.of());
    }

    long commit(Map<BlockPos, State> before, Map<BlockPos, ContentCell> after, Set<BlockPos> created) {
        if (!before.keySet().containsAll(created)) {
            return 0;
        }
        if (failed || before.isEmpty() || before.size() > MAX_MEMBERS || !before.keySet().equals(after.keySet())) {
            return 0;
        }
        var rows = new ListTag();
        for (var entry : new TreeMap<>(before).entrySet()) {
            var pos = entry.getKey();
            var state = entry.getValue();
            if (state.revision() > sequence || after.get(pos).empty()
                    || retired.containsKey(new Owner(pos.asLong(), state.generation()))) {
                return 0;
            }
            var previous = history.get(pos.asLong());
            if (previous != null && !previous.isEmpty()) {
                var latest = previous.getLast().after();
                if (latest.generation() == state.generation() && latest.revision() > state.revision()) {
                    return 0;
                }
            }
            var row = new CompoundTag();
            row.putLong("pos", pos.asLong());
            row.putLong("generation", state.generation());
            row.putLong("previous", state.revision());
            if (created.contains(pos)) {
                if (!state.cell().empty() || state.revision() != 0 || state.generation() != sequence + 1) {
                    return 0;
                }
                row.putBoolean("created", true);
            }
            var beforeCell = ContentField.writeCell(state.cell());
            var afterCell = ContentField.writeCell(after.get(pos));
            if (!validCell(beforeCell) || !validCell(afterCell)) {
                return 0;
            }
            row.put("before", beforeCell);
            row.put("after", afterCell);
            rows.add(row);
        }
        var frame = new CompoundTag();
        frame.putLong("id", sequence + 1);
        frame.put("cells", rows);
        try {
            var bytes = new ByteArrayOutputStream();
            try (var data = new DataOutputStream(bytes)) {
                NbtIo.write(frame, data);
            }
            byte[] payload = bytes.toByteArray();
            if (end >= MAX_FRAME) {
                compact();
            }
            if (payload.length > MAX_FRAME || end + 16 + payload.length > MAX_FILE) {
                throw new IOException("Liquid journal budget exhausted");
            }
            Files.createDirectories(file.getParent());
            try (var output = new RandomAccessFile(file.toFile(), "rw")) {
                verifyLength(output);
                output.setLength(end);
                output.seek(end);
                output.writeInt(MAGIC);
                output.writeInt(payload.length);
                output.writeInt(~payload.length);
                output.writeInt(checksum(payload));
                output.write(payload);
                output.getChannel().force(true);
                end = output.getFilePointer();
                observedSize = end;
            }
            index(frame);
            frameEnds.put(sequence, end);
            return sequence;
        } catch (IOException | RuntimeException error) {
            fail(error);
            return 0;
        }
    }
}

package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;

import com.agsl.elesora.container.FieldManager;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ReservoirBody {
    private static final int MAX_BLOCKS = 2048;
    private static final long STALE_TICKS = 20L;
    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, SectionUnionFind> UNIONS = new ConcurrentHashMap<>();
    private static final Map<String, Map<Long, Long>> STAMPS = new ConcurrentHashMap<>();
    private static final Map<String, Map<Long, Integer>> SIGNATURES = new ConcurrentHashMap<>();
    private static final Map<String, Long> VERSIONS = new ConcurrentHashMap<>();
    private static final Set<String> DIRTY = ConcurrentHashMap.newKeySet();
    private static long floods;

    private record Cached(Body body, long tick, long section, int mask, long version) {
    }

    public record Body(String key, String partition, List<BlockPos> members, boolean large,
                       int minY, int maxY) {
    }

    private ReservoirBody() {
    }

    public static int floodCount() {
        return (int) Math.min(Integer.MAX_VALUE, floods);
    }

    public static void resetFloodCount() {
        floods = 0L;
    }

    public static void invalidate(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.hasChunkAt(pos)) {
            return;
        }
        boolean touchesFluid = !level.getFluidState(pos).isEmpty();
        if (!touchesFluid) {
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pos.relative(direction);
                if (level.hasChunkAt(neighbor) && !level.isOutsideBuildHeight(neighbor)
                        && !level.getFluidState(neighbor).isEmpty()) {
                    touchesFluid = true;
                    break;
                }
            }
        }
        if (touchesFluid) {
            DIRTY.add(level.dimension().location().toString());
            VERSIONS.merge(level.dimension().location().toString(), 1L, Long::sum);
        }
    }

    private static void flushDirty(String dimension) {
        if (DIRTY.remove(dimension)) {
            UNIONS.clear();
            STAMPS.clear();
            CACHE.clear();
        }
    }

    public static Body body(ServerLevel level, BlockPos pos, ReservoirRules.Entry entry) {
        if (level == null || pos == null || entry == null || !level.hasChunkAt(pos)) {
            return new Body(entry == null ? "" : entry.fluid(), "", List.of(), true, 0, 0);
        }
        long now = level.getGameTime();
        String dimension = level.dimension().location().toString();
        flushDirty(dimension);
        long version = VERSIONS.getOrDefault(dimension, 0L);
        String cacheKey = dimension + "|" + pos.asLong();
        Cached cached = CACHE.get(cacheKey);
        if (cached != null && cached.version() != version) {
            CACHE.clear();
            UNIONS.clear();
            STAMPS.clear();
            SIGNATURES.clear();
            cached = null;
        }
        if (cached != null && now >= cached.tick() && now - cached.tick() < STALE_TICKS
                && (cached.section() < 0
                || sectionHash(level, entry, cached.section()) == cached.mask())) {
            return cached.body();
        }
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        List<BlockPos> members = new ArrayList<>();
        queue.add(pos.immutable());
        long anchor = Long.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        boolean large = false;
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            if (!level.hasChunkAt(current) || level.isOutsideBuildHeight(current)
                    || !Reservoir.matches(level.getFluidState(current), entry.fluid())) {
                continue;
            }
            if (!visited.add(current.asLong())) {
                continue;
            }
            if (members.size() >= MAX_BLOCKS) {
                large = true;
                break;
            }
            BlockPos immutable = current.immutable();
            members.add(immutable);
            anchor = Math.min(anchor, immutable.asLong());
            minY = Math.min(minY, immutable.getY());
            maxY = Math.max(maxY, immutable.getY());
            for (Direction direction : Direction.values()) {
                queue.add(immutable.relative(direction));
            }
        }
        String partition = SectionPos.asLong(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getY()),
                SectionPos.blockToSectionCoord(pos.getZ())) + "";
        long section = -1L;
        int mask = -1;
        String key;
        if (large || anchor == Long.MAX_VALUE) {
            String bucket = level.dimension().location() + "|" + entry.fluid();
            SectionUnionFind union = UNIONS.computeIfAbsent(bucket,
                    ignored -> new SectionUnionFind());
            Map<Long, Long> stamps = STAMPS.computeIfAbsent(bucket,
                    ignored -> new ConcurrentHashMap<>());
            Map<Long, Integer> signatures = SIGNATURES.computeIfAbsent(bucket,
                    ignored -> new ConcurrentHashMap<>());
            section = SectionPos.asLong(SectionPos.blockToSectionCoord(pos.getX()),
                    SectionPos.blockToSectionCoord(pos.getY()),
                    SectionPos.blockToSectionCoord(pos.getZ()));
            mask = sectionHash(level, entry, section);
            Integer previous = signatures.get(section);
            Long stamp = stamps.get(section);
            boolean changed = previous == null || previous != mask;
            if (changed || stamp == null || now - stamp >= STALE_TICKS || now < stamp) {
                if (changed) {
                    union.clear();
                    stamps.clear();
                    signatures.clear();
                    CACHE.clear();
                }
                flood(level, entry, section, union, stamps, now, signatures);
                signatures.put(section, mask);
            }
            long root = union.find(section);
            key = entry.fluid() + "|body:" + SectionPos.x(root) + ","
                    + SectionPos.y(root) + "," + SectionPos.z(root);        } else {
            key = entry.fluid() + "|" + anchor;
        }
        Body body = new Body(key, partition, List.copyOf(members), large,
                minY == Integer.MAX_VALUE ? pos.getY() : minY,
                maxY == Integer.MIN_VALUE ? pos.getY() : maxY);
        if (CACHE.size() > 16384) {
            CACHE.clear();
        }
        CACHE.put(cacheKey, new Cached(body, now, section, mask, version));
        return body;
    }

    public static String key(ServerLevel level, BlockPos pos, ReservoirRules.Entry entry) {
        return body(level, pos, entry).key();
    }

    public static double averagePressure(ServerLevel level, ReservoirRules.Entry entry,
                                         ReservoirBody.Body body) {
        if (level == null || entry == null || body == null || body.members().isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        double top = body.maxY() + 1.0;
        for (BlockPos member : body.members()) {
            double column = Math.max(0.0, top - (member.getY() + 1.0))
                    * entry.columnPressure();
            total += FieldManager.state(level)
                    .gasPressureAt(member.getX() + 0.5, member.getY() + 0.5,
                            member.getZ() + 0.5) + column;
        }
        return total / body.members().size();
    }

    public static void clear() {
        CACHE.clear();
        UNIONS.clear();
        STAMPS.clear();
        SIGNATURES.clear();
        VERSIONS.clear();
        DIRTY.clear();
    }

    private static int sectionHash(ServerLevel level, ReservoirRules.Entry entry, long section) {
        int baseX = SectionPos.sectionToBlockCoord(SectionPos.x(section));
        int baseY = SectionPos.sectionToBlockCoord(SectionPos.y(section));
        int baseZ = SectionPos.sectionToBlockCoord(SectionPos.z(section));
        if (!level.hasChunkAt(new BlockPos(baseX, baseY, baseZ))) {
            return 0;
        }
        int hash = 1;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    BlockPos pos = new BlockPos(baseX + x, baseY + y, baseZ + z);
                    if (!level.isOutsideBuildHeight(pos)
                            && Reservoir.matches(level.getFluidState(pos), entry.fluid())) {
                        hash = hash * 31 + (x << 8 | y << 4 | z);
                    }
                }
            }
        }
        return hash;
    }

    private static void flood(ServerLevel level, ReservoirRules.Entry entry, long start,
                              SectionUnionFind union, Map<Long, Long> stamps, long now,
                              Map<Long, Integer> signatures) {
        floods++;
        ArrayDeque<Long> queue = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            long current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            stamps.put(current, now);
            signatures.put(current, sectionHash(level, entry, current));
            int sectionX = SectionPos.x(current);
            int sectionY = SectionPos.y(current);
            int sectionZ = SectionPos.z(current);
            for (Direction direction : Direction.values()) {
                if (!faceConnected(level, entry, sectionX, sectionY, sectionZ, direction)) {
                    continue;
                }
                long next = SectionPos.asLong(sectionX + direction.getStepX(),
                        sectionY + direction.getStepY(),
                        sectionZ + direction.getStepZ());
                union.union(current, next);
                if (!seen.contains(next)) {
                    queue.add(next);
                }
            }
        }
    }

    private static boolean faceConnected(ServerLevel level, ReservoirRules.Entry entry,
                                         int sectionX, int sectionY, int sectionZ,
                                         Direction direction) {
        int baseX = SectionPos.sectionToBlockCoord(sectionX);
        int baseY = SectionPos.sectionToBlockCoord(sectionY);
        int baseZ = SectionPos.sectionToBlockCoord(sectionZ);
        int stepX = direction.getStepX();
        int stepY = direction.getStepY();
        int stepZ = direction.getStepZ();
        for (int first = 0; first < 16; first++) {
            for (int second = 0; second < 16; second++) {
                BlockPos inner;
                if (stepX != 0) {
                    int x = stepX > 0 ? baseX + 15 : baseX;
                    inner = new BlockPos(x, baseY + first, baseZ + second);
                } else if (stepY != 0) {
                    int y = stepY > 0 ? baseY + 15 : baseY;
                    inner = new BlockPos(baseX + first, y, baseZ + second);
                } else {
                    int z = stepZ > 0 ? baseZ + 15 : baseZ;
                    inner = new BlockPos(baseX + first, baseY + second, z);
                }
                BlockPos outer = inner.offset(stepX, stepY, stepZ);
                if (level.hasChunkAt(inner) && level.hasChunkAt(outer)
                        && !level.isOutsideBuildHeight(inner) && !level.isOutsideBuildHeight(outer)
                        && Reservoir.matches(level.getFluidState(inner), entry.fluid())
                        && Reservoir.matches(level.getFluidState(outer), entry.fluid())) {
                    return true;
                }
            }
        }
        return false;
    }
}

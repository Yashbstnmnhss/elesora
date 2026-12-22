package com.agsl.elesora.container;

import com.agsl.elesora.substance.compound.SpeciesIdentity;

import com.agsl.elesora.Config;
import net.minecraft.core.registries.BuiltInRegistries;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.content.GasParticleOptions;
import com.agsl.elesora.materialize.gas.engine.*;
import com.agsl.elesora.materialize.gas.presentation.GasHazePayload;
import com.agsl.elesora.materialize.gas.presentation.GasRenderPayload;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;

public final class FieldState {
    private static final int SCAN_INTERVAL = 40;
    private static final int SCAN_RADIUS = 8;
    private static final int[][] GAS_DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private final ServerLevel level;
    private final HeatField heat = new HeatField();
    private final HeatField systemHeat = new HeatField();
    private final GasGrid gas = new GasGrid();
    private final Set<BlockPos> scanned = new HashSet<>();
    private final Map<Long, Seal> sealedCache = new HashMap<>();
    private final Map<Long, Long> sealedExpiry = new HashMap<>();
    private final Map<Long, ThermalProbe> thermalProbes = new HashMap<>();
    private final Map<BlockState, Boolean> plasmaAnchors = new HashMap<>();
    private BindingRules plasmaAnchorRules;
    private Ambient ambient;
    private int scanTimer;
    private int thermalBudget;
    private int thermalCursor;

    private record ThermalProbe(boolean insulated, long expires) {}

    FieldState(ServerLevel level) {
        this.level = level;
        this.ambient = AmbientSampler.sample(level, level.getSharedSpawnPos());
        gas.refreshAvailability(this::unavailable);
        GasSavedData.get(level).bind(gas);
    }

    public Map<GasSubstance, Double> collectGas(BlockPos pos, double radius, String formula,
                                                 double amount) {
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        gas.absorb(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, radius,
                formula, amount, collected);
        return collected;
    }

    public boolean inject(GasSubstance species, double x, double y, double z, double amount,
                       double temperature) {
        return gas.inject(species, x, y, z, amount, temperature);
    }

    private static double shapeVolume(VoxelShape shape) {
        double volume = 0.0;
        for (AABB box : shape.toAabbs()) {
            volume += (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
        }
        return volume;
    }

    private static Direction direction(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();
        if (dx == 1 && dy == 0 && dz == 0) {
            return Direction.EAST;
        }
        if (dx == -1 && dy == 0 && dz == 0) {
            return Direction.WEST;
        }
        if (dx == 0 && dy == 1 && dz == 0) {
            return Direction.UP;
        }
        if (dx == 0 && dy == -1 && dz == 0) {
            return Direction.DOWN;
        }
        if (dx == 0 && dy == 0 && dz == 1) {
            return Direction.SOUTH;
        }
        if (dx == 0 && dy == 0 && dz == -1) {
            return Direction.NORTH;
        }
        return null;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double distanceSq(GasGrid.Node node, double x, double y, double z) {
        double dx = node.x() + 0.5 - x;
        double dy = node.y() + 0.5 - y;
        double dz = node.z() + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public GasGrid gasGrid() {
        return gas;
    }

    public void tick() {
        BlockPos anchor = anchor();
        ambient = AmbientSampler.sample(level, anchor);
        if (--scanTimer <= 0) {
            scan();
            scanTimer = SCAN_INTERVAL;
        }
        gas.setBudget(FieldManager.particleBudget());
        gas.refreshAvailability(this::unavailable);
        gas.configure(GasRulesHolder.get());
        displaceBlockedGas();
        thermalBudget = 2;
        prepareThermalProbes();
        thermalBudget = 0;
        gas.tick(ambient.temperature(), this::conductance, this::freeVolume,
                node -> temperatureAt(node.x() + 0.5, node.y() + 0.5, node.z() + 0.5),
                this::gasRelaxation);
        HeatLedger.addEnvironment(level, -gas.tickHeatExchange());
        double plasmaHeat = gas.advancePlasma(ElementTableHolder.get(), node -> temperatureAt(
                node.x() + 0.5, node.y() + 0.5, node.z() + 0.5), 0.0);
        HeatLedger.addEnvironment(level, -plasmaHeat);
        ventAndPush();
        renderGas();
        sendHaze();
        sendGasRender();
        systemHeat.clear();
    }

    private void ventAndPush() {
        var rules = GasRulesHolder.get();
        double decay = FieldManager.particleDecay();
        if (rules.boundaryVent() || decay > 0.0) {
            for (GasGrid.Body body : gas.transportBodies(this::conductance)) {
                if (sealOf(body) != Seal.OPEN) {
                    continue;
                }
                if (decay > 0.0) {
                    HeatLedger.addEnvironment(level, gas.ventBody(body, decay));
                }
                if (rules.boundaryVent()) {
                    HeatLedger.addEnvironment(level, gas.ventBoundary(body, rules.boundaryVentRate(), this::conductance));
                }
            }
        }
        pushAtNodes();
    }

    private void pushAtNodes() {
        double atmosphere = GasRulesHolder.get().atmosphereDensity();
        for (GasGrid.Node node : gas.nodes()) {
            double pressure = gas.pressureOf(node);
            if (pressure <= 1.6) {
                continue;
            }
            double light = Math.max(0.0, atmosphere - node.density()) * 0.0015;
            for (int[] direction : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0},
                    {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                int tx = node.x() + direction[0];
                int ty = node.y() + direction[1];
                int tz = node.z() + direction[2];
                double conductance = conductance(node.x(), node.y(), node.z(), tx, ty, tz);
                if (conductance <= 0.0) {
                    continue;
                }
                GasGrid.Node neighbor = gas.nodeAt(tx, ty, tz);
                double gradient = pressure - (neighbor == null ? 0.0
                        : gas.pressureOf(neighbor));
                if (gradient <= 0.4) {
                    continue;
                }
                double strength = Math.min(0.015, gradient * 0.002 * conductance);
                AABB box = new AABB(node.x(), node.y(), node.z(),
                        node.x() + 1.0, node.y() + 1.0, node.z() + 1.0);
                for (Entity entity : level.getEntitiesOfClass(Entity.class, box)) {
                    entity.push(direction[0] * strength, direction[1] * strength + light,
                            direction[2] * strength);
                    entity.hurtMarked = true;
                }
            }
        }
    }

    void invalidateSeals() {
        sealedCache.clear();
        sealedExpiry.clear();
        thermalProbes.clear();
    }

    private void prepareThermalProbes() {
        List<GasGrid.Node> nodes = gas.nodes();
        if (nodes.isEmpty()) {
            thermalCursor = 0;
            return;
        }
        int start = Math.floorMod(thermalCursor, nodes.size());
        int count = Math.min(2, nodes.size());
        for (int i = 0; i < count; i++) {
            gasRelaxation(nodes.get((start + i) % nodes.size()));
        }
        thermalCursor = (start + count) % nodes.size();
    }

    private double gasRelaxation(GasGrid.Node node) {
        var rules = HeatRules.Holder.get();
        double rate = rules.ambientRelax();
        BlockPos start = new BlockPos(node.x(), node.y(), node.z());
        long now = level.getGameTime();
        ThermalProbe cached = thermalProbes.get(start.asLong());
        if (cached != null && cached.expires() > now) {
            return cached.insulated() ? rate * Math.clamp(rules.insulationMultiplier(), 0.0, 1.0) : rate;
        }
        if (thermalBudget-- <= 0) {
            return rate;
        }
        boolean[] unknown = {false};
        EnclosureScanner.Probe probe = EnclosureScanner.probe(pos -> {
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) {
                unknown[0] = true;
                return true;
            }
            return solidForGas(pos);
        }, start, 512, 16);
        Enclosure enclosure = probe.enclosure();
        boolean insulated = enclosure.sealed() && !probe.truncated() && !probe.leak() && !unknown[0]
                && !enclosure.interior().isEmpty();
        if (insulated) {
            Set<BlockPos> interior = new HashSet<>(enclosure.interior());
            for (BlockPos pos : enclosure.interior()) {
                for (Direction direction : Direction.values()) {
                    BlockPos wall = pos.relative(direction);
                    if (interior.contains(wall)) {
                        continue;
                    }
                    if (level.isOutsideBuildHeight(wall) || !level.hasChunkAt(wall)
                            || !EnclosureThermal.isInsulating(level.getBlockState(wall))) {
                        insulated = false;
                        break;
                    }
                }
                if (!insulated) {
                    break;
                }
            }
        }
        if (thermalProbes.size() >= 4096) {
            thermalProbes.clear();
        }
        ThermalProbe result = new ThermalProbe(insulated, now + 20);
        if (insulated) {
            for (BlockPos pos : enclosure.interior()) {
                thermalProbes.put(pos.asLong(), result);
            }
        } else {
            thermalProbes.put(start.asLong(), result);
        }
        return insulated ? rate * Math.clamp(rules.insulationMultiplier(), 0.0, 1.0) : rate;
    }

    private Seal sealOf(GasGrid.Body body) {
        var origin = body.nodes().getFirst();
        BlockPos center = new BlockPos(origin.x(), origin.y(), origin.z());
        long key = center.asLong();
        long now = level.getGameTime();
        Long expiry = sealedExpiry.get(key);
        if (expiry != null && now < expiry) {
            return sealedCache.getOrDefault(key, Seal.OPEN);
        }
        int distance = 48;
        EnclosureScanner.Probe probe = EnclosureScanner.probe(this::solidForGas, center, 8192,
                distance);
        Seal value;
        if (probe.enclosure().sealed()) {
            value = Seal.SEALED;
        } else if (!probe.sawSolid() || probe.leak()) {
            value = Seal.OPEN;
        } else {
            value = Seal.LARGE;
        }
        if (sealedCache.size() >= gas.budget()) {
            invalidateSeals();
        }
        sealedCache.put(key, value);
        sealedExpiry.put(key, now + 20);
        return value;
    }

    private boolean blocked(double x, double y, double z) {
        return solidForGas(BlockPos.containing(x, y, z));
    }

    private boolean unavailable(int x, int y, int z) {
        return level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null;
    }

    private boolean solidForGas(BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return true;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock
                || state.getBlock() instanceof TrapDoorBlock
                || state.getBlock() instanceof FenceGateBlock) {
            return !state.getValue(BlockStateProperties.OPEN);
        }
        return state.isCollisionShapeFullBlock(level, pos);
    }

    private void displaceBlockedGas() {
        for (GasGrid.Node node : gas.nodes()) {
            BlockPos pos = new BlockPos(node.x(), node.y(), node.z());
            if (!solidForGas(pos)) {
                continue;
            }
            for (int[] direction : GAS_DIRECTIONS) {
                int tx = node.x() + direction[0];
                int ty = node.y() + direction[1];
                int tz = node.z() + direction[2];
                if (!solidForGas(new BlockPos(tx, ty, tz))) {
                    gas.relocate(node.x(), node.y(), node.z(), tx, ty, tz);
                    break;
                }
            }
        }
    }

    private double freeVolume(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return 1.0;
        }
        double volume = shapeVolume(state.getCollisionShape(level, pos));
        if (volume <= 0.0) {
            volume = shapeVolume(state.getShape(level, pos));
        }
        if (volume <= 0.0) {
            volume = shapeVolume(state.getVisualShape(level, pos, CollisionContext.empty()));
        }
        if (volume <= 0.0) {
            return 1.0;
        }
        return Math.max(0.02, Math.min(1.0, 1.0 - volume));
    }

    private double conductance(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        BlockPos from = new BlockPos(fromX, fromY, fromZ);
        BlockPos to = new BlockPos(toX, toY, toZ);
        if (solidForGas(from) || solidForGas(to)) {
            return 0.0;
        }
        Direction direction = direction(from, to);
        if (direction == null) {
            return 0.0;
        }
        double gapFrom = 1.0 - coverage(level.getBlockState(from), from, direction);
        double gapTo = 1.0 - coverage(level.getBlockState(to), to, direction.getOpposite());
        return Math.max(0.0, gapFrom * gapTo);
    }

    public boolean gasPassage(BlockPos from, BlockPos to) {
        return !level.isOutsideBuildHeight(from) && !level.isOutsideBuildHeight(to)
                && level.hasChunkAt(from) && level.hasChunkAt(to)
                && conductance(from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ()) > 0.0;
    }

    private double coverage(BlockState state, BlockPos pos, Direction direction) {
        if (solidForGas(pos)) {
            return 1.0;
        }
        VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty()) {
            return 0.0;
        }
        double area = 0.0;
        for (AABB box : shape.toAabbs()) {
            area += switch (direction.getAxis()) {
                case X -> box.getYsize() * box.getZsize();
                case Y -> box.getXsize() * box.getZsize();
                case Z -> box.getXsize() * box.getYsize();
            };
        }
        return Math.min(1.0, area);
    }

    private boolean pointBlocked(double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty()) {
            return false;
        }
        double localX = x - pos.getX();
        double localY = y - pos.getY();
        double localZ = z - pos.getZ();
        for (AABB box : shape.toAabbs()) {
            if (localX >= box.minX && localX <= box.maxX
                    && localY >= box.minY && localY <= box.maxY
                    && localZ >= box.minZ && localZ <= box.maxZ) {
                return true;
            }
        }
        return false;
    }

    private double[] freePoint(GasGrid.Node node) {
        double[][] offsets = {
                {0.5, 0.5, 0.5}, {0.5, 0.75, 0.5}, {0.5, 0.95, 0.5},
                {0.25, 0.25, 0.25}, {0.75, 0.25, 0.75}, {0.25, 0.25, 0.75},
                {0.75, 0.25, 0.25}, {0.75, 0.75, 0.25}, {0.25, 0.75, 0.75}
        };
        for (double[] offset : offsets) {
            double x = node.x() + offset[0];
            double y = node.y() + offset[1];
            double z = node.z() + offset[2];
            if (!pointBlocked(x, y, z)) {
                return new double[]{x, y, z};
            }
        }
        return null;
    }

    private void renderGas() {
        if (gas.size() == 0) {
            return;
        }
        float alphaScale = Config.GAS_RENDER_ALPHA.get().floatValue();
        for (GasGrid.Body body : gas.bodies()) {
            if (body.amount() < 0.01 || body.nodes().isEmpty()) {
                continue;
            }
            double concentration = body.amount() / Math.max(1, body.volume());
            float alpha = (float) Math.min(0.50, alphaScale * (0.16 + concentration * 0.6));
            int argb = (((int) (alpha * 255.0F)) << 24) | (body.color() & 0xFFFFFF);
            float scale = (float) Math.min(0.72, 0.28 + concentration * 0.35);
            int samples = Math.min(12, Math.max(3, (int) Math.round(body.amount() * 2)));
            for (int i = 0; i < samples; i++) {
                GasGrid.Node node = body.nodes().get(level.random.nextInt(body.nodes().size()));
                if (GasGrid.ionizedFraction(node) > 0.02 || isPlasmaAnchor(node)) {
                    continue;
                }
                double x = node.x() + 0.5 + (level.random.nextDouble() - 0.5) * 0.24;
                double y = node.y() + 0.5 + (level.random.nextDouble() - 0.5) * 0.24;
                double z = node.z() + 0.5 + (level.random.nextDouble() - 0.5) * 0.24;
                if (pointBlocked(x, y, z)) {
                    double[] free = freePoint(node);
                    if (free == null) {
                        continue;
                    }
                    x = free[0];
                    y = free[1];
                    z = free[2];
                }
                float driftY = (float) ((GasRulesHolder.get().atmosphereDensity()
                        - node.density()) * 0.03);
                double[] velocity = gas.velocityAt(node.x(), node.y(), node.z());
                if (velocity != null) {
                    driftY = (float) (velocity[1] * 0.35);
                }
                float driftX = (float) ((level.random.nextDouble() - 0.5) * 0.006);
                float driftZ = (float) ((level.random.nextDouble() - 0.5) * 0.006);
                GasParticleOptions particle = new GasParticleOptions(
                        ((argb >> 16) & 0xFF) / 255.0F,
                        ((argb >> 8) & 0xFF) / 255.0F,
                        (argb & 0xFF) / 255.0F,
                        alpha, scale, driftX, driftY, driftZ);
                level.sendParticles(particle, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    private void sendHaze() {
        if (level.getGameTime() % 5 != 0) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            GasGrid.Body best = null;
            double bestDistance = 36.0;
            for (GasGrid.Body body : gas.bodies()) {
                if (body.amount() < 0.01) {
                    continue;
                }
                double dx = clamp(player.getX(), body.minX(), body.maxX()) - player.getX();
                double dy = clamp(player.getY(), body.minY(), body.maxY()) - player.getY();
                double dz = clamp(player.getZ(), body.minZ(), body.maxZ()) - player.getZ();
                double distance = dx * dx + dy * dy + dz * dz;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = body;
                }
            }
            if (best == null) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                        new GasHazePayload(1.0F, 1.0F, 1.0F, 0.0F));
                continue;
            }
            double local = gas.sampleAmount(player.getX(), player.getY() + 1.0,
                    player.getZ(), 3.0);
            float alpha = (float) Math.min(0.45, 0.5 * local / (2.0 + local));
            int color = best.color();
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new GasHazePayload(((color >> 16) & 0xFF) / 255.0F,
                            ((color >> 8) & 0xFF) / 255.0F,
                            (color & 0xFF) / 255.0F, alpha));
        }
    }

    private void sendGasRender() {
        if (level.getGameTime() % 2 != 0) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            double px = player.getX();
            double py = player.getY();
            double pz = player.getZ();
            List<GasGrid.Node> nearby = new ArrayList<>();
            for (GasGrid.Node node : gas.nodes()) {
                if (node.amount() < 0.004) {
                    continue;
                }
                double dx = node.x() + 0.5 - px;
                double dy = node.y() + 0.5 - py;
                double dz = node.z() + 0.5 - pz;
                if (dx * dx + dy * dy + dz * dz <= 32.0 * 32.0) {
                    nearby.add(node);
                }
            }
            nearby.sort(Comparator.comparingDouble(node -> distanceSq(node, px, py, pz)));
            int limit = 192;
            List<GasRenderPayload.Cell> cells = new ArrayList<>();
            for (int i = 0; i < nearby.size() && cells.size() < limit; i++) {
                GasGrid.Node node = nearby.get(i);
                if (isPlasmaAnchor(node)) {
                    continue;
                }
                float alpha = (float) Math.min(0.30, 0.05 + node.amount() * 0.12);
                cells.add(new GasRenderPayload.Cell(node.x(), node.y(), node.z(), node.color(),
                        alpha, (float) Math.min(1.6, 0.9 + node.amount() * 0.3),
                        (float) GasGrid.ionizedFraction(node)));
            }
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new GasRenderPayload(List.copyOf(cells)));
        }
    }

    private boolean isPlasmaAnchor(GasGrid.Node node) {
        return isPlasmaAnchor(new BlockPos(node.x(), node.y(), node.z()));
    }

    private boolean isPlasmaAnchor(BlockPos pos) {
        BindingRules current = BindingRulesHolder.get();
        if (plasmaAnchorRules != current) {
            plasmaAnchors.clear();
            plasmaAnchorRules = current;
        }
        BlockState state = level.getBlockState(pos);
        return plasmaAnchors.computeIfAbsent(state, BindingSolver::plasmaAnchorOf);
    }

    public Optional<PlasmaView> plasmaAt(BlockPos pos) {
        if (pos == null || unavailable(pos.getX(), pos.getY(), pos.getZ())) {
            return Optional.empty();
        }
        return Optional.of(PlasmaView.of(isPlasmaAnchor(pos),
                gas.inventoryNodeAt(pos.getX(), pos.getY(), pos.getZ())));
    }

    public void addSystemHeat(double x, double y, double z, double power, double falloff) {
        systemHeat.add(new HeatSource(x, y, z, power, falloff));
    }

    private BlockPos anchor() {
        var players = level.players();
        if (!players.isEmpty()) {
            return players.getFirst().blockPosition();
        }
        return level.getSharedSpawnPos();
    }

    private void scan() {
        heat.clear();
        scanned.clear();
        for (ServerPlayer player : level.players()) {
            BlockPos center = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(
                    center.offset(-SCAN_RADIUS, -SCAN_RADIUS, -SCAN_RADIUS),
                    center.offset(SCAN_RADIUS, SCAN_RADIUS, SCAN_RADIUS))) {
                if (!level.hasChunkAt(pos) || !scanned.add(pos.immutable())) {
                    continue;
                }
                HeatSpec spec = BindingSolver.heatOf(level.getBlockState(pos));
                if (spec == null) {
                    continue;
                }
                heat.add(new HeatSource(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        spec.power(), spec.falloff()));
            }
        }
    }

    public double temperatureAt(double x, double y, double z) {
        return heat.temperatureAt(ambient.temperature(), x, y, z)
                + systemHeat.temperatureAt(0.0, x, y, z);
    }

    public double ambientTemperature() {
        return ambient.temperature();
    }

    public double gasAmountAt(double x, double y, double z, double radius) {
        return gas.sampleAmount(x, y, z, radius);
    }

    public double gasPressureAt(double x, double y, double z) {
        return gas.pressureAt(x, y, z);
    }

    public double gasTemperatureAt(double x, double y, double z, double radius) {
        return gas.sampleTemperature(x, y, z, radius);
    }

    public String gasFormulaAt(double x, double y, double z, double radius) {
        return gas.dominantFormula(x, y, z, radius);
    }

    public Map<String, Double> gasSpeciesAt(double x, double y, double z,
                                                      double radius) {
        return gas.speciesAt(x, y, z, radius);
    }

    public double gasPartialPressure(double x, double y, double z, double radius,
                                     String formula) {
        return gas.partialPressure(x, y, z, radius, formula);
    }

    public double absorbGas(double x, double y, double z, double radius, String formula,
                            double amount) {
        return gas.absorb(x, y, z, radius, formula, amount);
    }

    public double absorbGasExact(double x, double y, double z, double radius, String formula,
                                 double amount) {
        return gas.absorbExact(x, y, z, radius, formula, amount);
    }

    public double absorbGasIdentityExact(double x, double y, double z, double radius,
                                        SpeciesIdentity identity,
                                        double amount) {
        return gas.absorbIdentityExact(x, y, z, radius, identity, amount);
    }

    public boolean inject(double x, double y, double z, double amount, double temperature) {
        return gas.inject(x, y, z, amount, temperature);
    }

    public boolean inject(double x, double y, double z, double amount, double temperature,
                       int color, double density) {
        return gas.inject(x, y, z, amount, temperature, color, density);
    }

    public boolean inject(double x, double y, double z, String formula, double amount,
                       double temperature) {
        ElementTable table = ElementTableHolder.get();
        return gas.inject(table, x, y, z, GasFormula.parse(table, formula), amount, temperature);
    }

    public void clearGas() {
        gas.clear();
    }

    public List<GasGrid.Node> gasNodes() {
        return gas.nodes();
    }

    public int bodyCount() {
        return gas.bodies().size();
    }

    public String bodySummary() {
        List<GasGrid.Body> bodies = gas.bodies();
        if (bodies.isEmpty()) {
            return "body=-";
        }
        GasGrid.Body body = bodies.getFirst();
        return String.format(Locale.ROOT, "body amt=%.1f dens=%.2f y=%.1f",
                body.amount(), body.density(), body.centerY());
    }

    public List<GasGrid.Body> gasBodies() {
        return gas.bodies();
    }

    public GasCompartmentGraph.Graph compartments(BlockPos center, int radius) {
        return GasCompartmentGraph.build(cells(), center.getX() - radius, center.getY() - radius,
                center.getZ() - radius, center.getX() + radius, center.getY() + radius,
                center.getZ() + radius);
    }

    public List<GasCompartmentGraph.Contact> gasContacts() {
        return GasCompartmentGraph.contacts(gas.nodes(), cells());
    }

    private GasCompartmentGraph.Cells cells() {
        return new GasCompartmentGraph.Cells() {
            @Override
            public boolean blocked(int x, int y, int z) {
                return solidForGas(new BlockPos(x, y, z));
            }

            @Override
            public double conductance(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
                return FieldState.this.conductance(fromX, fromY, fromZ, toX, toY, toZ);
            }

            @Override
            public String material(int x, int y, int z) {
                BlockPos pos = new BlockPos(x, y, z);
                return BuiltInRegistries.BLOCK
                        .getKey(level.getBlockState(pos).getBlock()).toString();
            }
        };
    }

    public int particleCount() {
        return gas.size();
    }

    public int sourceCount() {
        return heat.size();
    }

    private enum Seal {
        SEALED, OPEN, LARGE
    }
}

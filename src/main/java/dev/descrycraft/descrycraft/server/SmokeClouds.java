package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.network.SmokePayload;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class SmokeClouds {
    private static final int VOLUME = SmokePayload.VOLUME;
    private static final Map<ServerLevel, List<SmokeClouds>> ACTIVE = new IdentityHashMap<>();
    private final Set<ServerPlayer> sent = new HashSet<>();
    private final BlockPos origin;
    private final Set<BlockPos> seen = new HashSet<>();
    private final PriorityQueue<BlockPos> frontier;
    private final List<BlockPos> cells = new ArrayList<>();
    private final LongOpenHashSet occupied = new LongOpenHashSet();
    private int ticks = 300;
    private double radiusSquared;

    public SmokeClouds(BlockPos origin) {
        this.origin = origin;
        frontier = new PriorityQueue<>(Comparator.comparingDouble((BlockPos p) -> p.distSqr(origin))
                .thenComparing(Comparator.naturalOrder()));
        frontier.add(origin);
        seen.add(origin);
    }

    // Only expand through face-connected air. Prefer cells nearest the origin even around obstacles.
    public boolean fill(Predicate<BlockPos> open) {
        for (int budget = 4096; budget > 0 && !frontier.isEmpty() && cells.size() < VOLUME; budget--) {
            BlockPos pos = frontier.remove();
            if (open.test(pos)) {
                cells.add(pos);
                occupied.add(pos.asLong());
                radiusSquared = Math.max(radiusSquared, pos.distSqr(origin));
            } else if (pos.equals(origin)) {
                // A partial collision shape can leave the centre inside a non-air cell.
                // Pick one connected side so a closed wall never seeds both rooms.
                for (Direction direction : Direction.values()) {
                    BlockPos seed = pos.relative(direction);
                    if (open.test(seed)) {
                        frontier.add(seed);
                        seen.add(seed);
                        break;
                    }
                }
                continue;
            } else {
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (seen.add(next)) frontier.add(next);
            }
        }
        if (cells.size() < VOLUME && !frontier.isEmpty()) return false;
        frontier.clear();
        seen.clear();
        return true;
    }

    public List<BlockPos> cells() {
        return Collections.unmodifiableList(cells);
    }

    public static void release(ServerLevel level, BlockPos at) {
        ACTIVE.computeIfAbsent(level, key -> new ArrayList<>()).add(new SmokeClouds(at));
    }

    public static boolean active(ServerLevel level) {
        return ACTIVE.containsKey(level);
    }

    private static boolean contains(ServerLevel level, long cell) {
        var clouds = ACTIVE.get(level);
        if (clouds == null) return false;
        for (var cloud : clouds) if (cloud.occupied.contains(cell)) return true;
        return false;
    }

    public static boolean inside(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level) || !active(level)) return false;
        return occupiedAt(level, entity.blockPosition(), entity.getEyeY());
    }

    private static boolean occupiedAt(ServerLevel level, BlockPos feet, double eyeY) {
        int y = net.minecraft.util.Mth.floor(eyeY);
        return contains(level, feet.asLong()) || (feet.getY() != y
                && contains(level, BlockPos.asLong(feet.getX(), y, feet.getZ())));
    }

    public static boolean blocksNode(Mob mob, int x, int y, int z) {
        if (!(mob.level() instanceof ServerLevel level) || !active(level)) return false;
        // Path.getEntityPosAtNode offsets wide mobs from the node's lower corner.
        int offset = (int) (mob.getBbWidth() + 1) / 2;
        return occupiedAt(level, new BlockPos(x + offset, y, z + offset), y + mob.getEyeHeight());
    }

    public static boolean crosses(Mob mob, Vec3 delta) {
        if (!(mob.level() instanceof ServerLevel level) || !active(level)) return false;
        Vec3 feet = mob.position();
        Vec3 eyes = mob.getEyePosition();
        return intersects(level, feet, feet.add(delta)) || intersects(level, eyes, eyes.add(delta));
    }

    private static boolean intersects(ServerLevel level, Vec3 from, Vec3 to) {
        if (BlockPos.containing(from).equals(BlockPos.containing(to))) return false;
        return BlockGetter.traverseBlocks(from, to, level,
                (world, pos) -> contains(world, pos.asLong()) ? Boolean.TRUE : null, world -> false);
    }

    private boolean tick(ServerLevel level) {
        if (!frontier.isEmpty() && !fill(pos -> level.isInWorldBounds(pos) && level.hasChunkAt(pos)
                && level.getWorldBorder().isWithinBounds(pos) && level.getBlockState(pos).isAir())) return false;
        if (cells.isEmpty()) return true;
        if (ticks % 10 == 0) {
            sent.retainAll(level.players());
            double range = Math.sqrt(radiusSquared) + 64 + ReconDroneEntity.maxLinkRange();
            for (ServerPlayer player : level.players()) {
                if (sent.contains(player)) continue;
                var camera = player.getCamera().position();
                if (origin.distToCenterSqr(camera) <= range * range) {
                    PacketDistributor.sendToPlayer(player, new SmokePayload(cells(), ticks));
                    sent.add(player);
                }
            }
        }
        return --ticks <= 0;
    }

    @SubscribeEvent
    public static void tickLevel(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) advance(level);
    }

    static void advance(ServerLevel level) {
        var clouds = ACTIVE.get(level);
        if (clouds == null) return;
        boolean expanded = false;
        for (var it = clouds.iterator(); it.hasNext();) {
            var cloud = it.next();
            int before = cloud.cells.size();
            if (cloud.tick(level)) it.remove();
            expanded |= before != cloud.cells.size();
        }
        if (clouds.isEmpty()) ACTIVE.remove(level);
        else if (expanded) SmokeAi.refresh(level);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }
}

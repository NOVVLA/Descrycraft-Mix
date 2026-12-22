package dev.descrycraft.descrycraft.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.GogglePayload;
import dev.descrycraft.descrycraft.network.GogglePayload.Sample;
import dev.descrycraft.descrycraft.network.GogglePayload.Splat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One recent, visible surface per column. No heightmap or underground queries. */
public final class SurfaceSurvey {
    public static final int UNKNOWN = -2048;
    public static final int LIMIT = 512;
    public record Tile(BlockPos pos, Identifier block, int rgb) {
        public static final Codec<Tile> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Tile::pos),
                Identifier.CODEC.fieldOf("block").forGetter(Tile::block),
                Codec.INT.fieldOf("color").forGetter(Tile::rgb)).apply(i, Tile::new));
    }
    public record Log(String dimension, List<Tile> tiles) {
        public static final Codec<Log> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("dimension").forGetter(Log::dimension),
                Tile.CODEC.listOf(0, LIMIT).fieldOf("tiles").forGetter(Log::tiles)).apply(i, Log::new));
    }

    private final Map<Long, Tile> recent = new LinkedHashMap<>();
    private String dimension = "";
    private int cursor, sweep, scan;

    public Log snapshot() {
        return new Log(dimension, List.copyOf(recent.values()));
    }

    public void restore(Log log) {
        recent.clear();
        dimension = log.dimension();
        log.tiles().forEach(this::record);
    }

    private void record(Tile tile) {
        long key = ((long) tile.pos().getX() << 32) ^ (tile.pos().getZ() & 0xffffffffL);
        recent.remove(key);
        recent.put(key, tile);
        if (recent.size() > LIMIT) recent.remove(recent.keySet().iterator().next());
    }

    public void sample(ServerLevel level, ReconDroneEntity drone) {
        sample(level, drone, false);
    }

    public List<Sample> sample(ServerLevel level, ReconDroneEntity drone, boolean feed) {
        if (drone.isAttackDrone() || !drone.hasBattery() || drone.isDestroyed()) return List.of();
        List<Sample> batch = feed ? new ArrayList<>(56) : List.of();
        String here = level.dimension().identifier().toString();
        if (!here.equals(dimension)) {
            recent.clear();
            dimension = here;
        }
        boolean enhanced = drone.hasModule(DroneModules.SURVEY);
        int depth = enhanced ? 64 : 32;
        int side = enhanced ? 17 : 11;
        Vec3 eye = drone.position().add(0, 0.05, 0);
        for (int i = 0; i < (enhanced ? 24 : 12); i++) {
            // A nadir sample every pass, then interlace the downward camera's field of view.
            int index = i == 0 ? side * side / 2 : Math.floorMod(cursor++ * 37, side * side);
            int dx = index % side - side / 2, dz = index / side - side / 2;
            Vec3 end = eye.add(dx * 2, -depth, dz * 2);
            trace(level, drone, eye, end, enhanced, false, feed, batch);
        }
        if (feed && enhanced && !drone.hasModule(DroneModules.GAUSSIAN)) {
            Vec3 origin = drone.getEyePosition();
            Vec3 forward = drone.getViewVector(1);
            Vec3 up = drone.getUpVector(1);
            Vec3 right = forward.cross(up);
            for (int i = 0; i < 32; i++) {
                int cell = i == 0 ? 144 : Math.floorMod(sweep++ * 89, 289);
                Vec3 ray = forward.add(right.scale((cell % 17 - 8) / 8.0))
                        .add(up.scale((cell / 17 - 8) / 12.0)).normalize();
                trace(level, drone, origin, origin.add(ray.scale(depth)), true, true, true, batch);
            }
        }
        return batch;
    }

    public static Vec3 loadedEnd(ServerLevel level, Vec3 eye, Vec3 end) {
        BlockPos a = BlockPos.containing(eye), b = BlockPos.containing(end);
        // A distant unloaded chunk must not hide a wall immediately in front of the camera.
        while (!level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()))) {
            if (end.distanceToSqr(eye) < 1) return eye;
            end = eye.lerp(end, 0.5);
            b = BlockPos.containing(end);
        }
        return end;
    }

    private void trace(ServerLevel level, ReconDroneEntity drone, Vec3 eye, Vec3 end,
                       boolean enhanced, boolean forward, boolean feed, List<Sample> batch) {
        end = loadedEnd(level, eye, end);
        if (end == eye) return;
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, drone));
        if (hit.getType() != HitResult.Type.BLOCK || hit.isInside()) return;
        BlockPos p = hit.getBlockPos();
        var state = level.getBlockState(p);
        if (state.isAir()) return;
        int color = state.getMapColor(level, p).col;
        BlockPos observed = enhanced ? p : new BlockPos(p.getX(), UNKNOWN, p.getZ());
        if (!forward) record(new Tile(observed, BuiltInRegistries.BLOCK.getKey(state.getBlock()), color));
        if (feed) batch.add(Sample.of(observed, color, hit.getLocation(), forward));
    }

    private static final int NEAR = 24, FAR = 64;
    private double halfWidth = 1, halfHeight = 0.68;

    public void setLens(int degrees, double aspect) {
        halfHeight = Math.tan(Math.toRadians(Math.clamp(degrees, 1, 120)) * 0.5);
        halfWidth = Math.min(3, halfHeight * Math.clamp(aspect, 0.5, 3.0));
    }

    /** Four sweeps per second. Fixed angular budgets naturally give nearby surfaces more hits. */
    public List<Splat> splats(ServerLevel level, ReconDroneEntity drone) {
        if (!drone.hasModule(DroneModules.GAUSSIAN) || !drone.hasBattery() || drone.isDestroyed()) return List.of();
        if (!drone.isPiloted()) setLens(70, 16.0 / 9);
        Vec3 eye = drone.getEyePosition(), forward = drone.getViewVector(1), up = drone.getUpVector(1);
        Vec3 right = forward.cross(up);
        var bodies = new ArrayList<LivingEntity>();
        level.getEntities(EntityTypeTest.forClass(LivingEntity.class), new AABB(eye, eye).inflate(FAR),
                e -> e.isAlive() && !e.isSpectator() && !e.isInvisible() && e.getId() != drone.getPilotId()
                        && !e.getBoundingBox().contains(eye), bodies, 24);
        var batch = new ArrayList<Splat>(GogglePayload.MAX_SPLATS);
        int pass = scan++ & 0xFFFF;
        // Rotate a Fibonacci sphere and interlace the lens with a low-discrepancy sequence.
        for (int i = 0; i < 128; i++) {
            double y = 1 - 2 * (i + (pass * 0.618034 + 0.5) % 1) / 128;
            double r = Math.sqrt(1 - y * y), angle = i * 2.39996323 + pass * 1.618034;
            Vec3 ray = new Vec3(r * Math.cos(angle), y, r * Math.sin(angle));
            observe(level, drone, eye, ray.scale(NEAR), false, bodies, batch);
        }
        for (int i = 0; i < 512; i++) {
            int n = pass * 512 + i;
            double x = i == 0 ? 0 : (n * 0.754877666 % 1) * 2 - 1;
            double y = i == 0 ? 0 : (n * 0.569840291 % 1) * 2 - 1;
            // Concentrate a quarter of the lens budget near the reticle for small distant details.
            double scale = i < 128 ? 0.22 : 1;
            Vec3 ray = forward.add(right.scale(x * scale * halfWidth)).add(up.scale(y * scale * halfHeight)).normalize();
            observe(level, drone, eye, ray.scale(FAR), true, bodies, batch);
        }
        // Small moving silhouettes would rarely intercept a sparse sweep. Test actual sightlines.
        for (int i = 0; i < 64 && !bodies.isEmpty(); i++) {
            AABB box = bodies.get((pass * 64 + i) % bodies.size()).getBoundingBox();
            int n = pass * 64 + i;
            Vec3 delta = box.getCenter().add(right.scale((n * 0.754877666 % 1 - 0.5) * box.getXsize() * 0.9))
                    .add(0, (n * 0.569840291 % 1 - 0.5) * box.getYsize() * 0.94, 0).subtract(eye);
            double z = delta.dot(forward);
            boolean focus = z > 0 && Math.abs(delta.dot(right)) <= z * halfWidth && Math.abs(delta.dot(up)) <= z * halfHeight;
            if (delta.length() <= (focus ? FAR : NEAR)) observe(level, drone, eye, delta, focus, bodies, batch);
        }
        return batch;
    }

    private static void observe(ServerLevel level, ReconDroneEntity drone, Vec3 eye, Vec3 delta,
                                boolean focus, List<LivingEntity> bodies, List<Splat> batch) {
        Vec3 end = loadedEnd(level, eye, eye.add(delta));
        if (end == eye) return;
        var hit = ScanFilter.clip(level, new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, drone),
                drone.scanOptions());
        if (hit.isInside()) return;
        Vec3 nearest = hit.getLocation();
        int living = -1;
        for (var body : bodies) {
            var intersection = body.getBoundingBox().clip(eye, nearest);
            if (intersection.isPresent()) {
                nearest = intersection.get();
                living = body.getId();
            }
        }
        if (living >= 0) {
            if ((drone.scanOptions() & ScanFilter.ENABLED) == 0 || ScanFilter.selected(drone.scanOptions()) == 0)
                batch.add(Splat.of(BlockPos.containing(nearest), nearest, null, false, focus, false, living));
        } else if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            var state = level.getBlockState(pos);
            if (!ScanFilter.accepts(drone.scanOptions(), state)) return;
            boolean full = Block.isShapeFullBlock(state.getShape(level, pos));
            batch.add(Splat.of(pos, nearest, hit.getDirection(), full, focus,
                    !state.getCollisionShape(level, pos).isEmpty(), -1));
        }
    }
}

package dev.descrycraft.descrycraft.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.GogglePayload.Sample;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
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
    private int cursor, sweep;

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
        if (feed && enhanced) {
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

    private void trace(ServerLevel level, ReconDroneEntity drone, Vec3 eye, Vec3 end,
                       boolean enhanced, boolean forward, boolean feed, List<Sample> batch) {
        BlockPos a = BlockPos.containing(eye), b = BlockPos.containing(end);
        // A distant unloaded chunk must not hide a wall immediately in front of the camera.
        while (!level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()))) {
            if (end.distanceToSqr(eye) < 1) return;
            end = eye.lerp(end, 0.5);
            b = BlockPos.containing(end);
        }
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
}

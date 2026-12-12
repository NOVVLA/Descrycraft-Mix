package dev.descrycraft.descrycraft.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.descrycraft.descrycraft.item.DroneModules;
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
    private int cursor;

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
        if (drone.isAttackDrone() || !drone.hasBattery() || drone.isDestroyed()) return;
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
            BlockPos a = BlockPos.containing(eye), b = BlockPos.containing(end);
            if (!level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                    Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()))) continue;
            var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, drone));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            BlockPos p = hit.getBlockPos();
            var state = level.getBlockState(p);
            if (state.isAir()) continue;
            record(new Tile(enhanced ? p : new BlockPos(p.getX(), UNKNOWN, p.getZ()),
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()), state.getMapColor(level, p).col));
        }
    }
}

package dev.descrycraft.descrycraft.camera;

import com.google.common.primitives.ImmutableIntArray;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Exposure data only. No entity NBT, inventories, live references or world coordinates. */
public record Photograph(long time, List<Identifier> palette, ImmutableIntArray image, List<Subject> subjects) {
    public static final int WIDTH = 96, HEIGHT = 60, SIZE = WIDTH * HEIGHT, CAPACITY = 12;
    public static final int RANGE = 24;
    public static final double HALF_X = 0.8, HALF_Y = 0.5;
    public static final Photograph EMPTY = new Photograph(0, List.of(), ImmutableIntArray.of(), List.of());
    private static final Codec<ImmutableIntArray> PIXELS = Codec.INT_STREAM
            .xmap(ImmutableIntArray::copyOf, ImmutableIntArray::stream)
            .validate(p -> p.length() <= SIZE ? DataResult.success(p) : DataResult.error(() -> "Photo too large"));
    public static final Codec<Photograph> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("time").forGetter(Photograph::time),
            Identifier.CODEC.listOf(0, 256).fieldOf("palette").forGetter(Photograph::palette),
            PIXELS.fieldOf("image").forGetter(Photograph::image),
            Subject.CODEC.listOf(0, 64).fieldOf("subjects").forGetter(Photograph::subjects)
    ).apply(i, Photograph::new));
    public static final Codec<List<Photograph>> ALBUM = CODEC.listOf(0, CAPACITY);

    public record Plate(int remaining, Photograph exposure) {
        public static final int LIFE = 10 * 24000;
        public static final Plate NEW = new Plate(LIFE, EMPTY);
        public static final Codec<Plate> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, LIFE).fieldOf("remaining").forGetter(Plate::remaining),
                Photograph.CODEC.fieldOf("exposure").forGetter(Plate::exposure)
        ).apply(i, Plate::new));
    }

    public record Subject(Identifier type, String name, Vec3 center, Direction facing, float yaw, float pitch,
                          float width, float height, boolean baby, float health, String target, float opacity) {
        private static final Codec<Subject> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Subject::type),
                Codec.string(0, 64).fieldOf("name").forGetter(Subject::name),
                Vec3.CODEC.fieldOf("center").forGetter(Subject::center),
                Direction.CODEC.fieldOf("facing").forGetter(Subject::facing),
                Codec.FLOAT.fieldOf("yaw").forGetter(Subject::yaw),
                Codec.FLOAT.fieldOf("pitch").forGetter(Subject::pitch),
                Codec.FLOAT.fieldOf("width").forGetter(Subject::width),
                Codec.FLOAT.fieldOf("height").forGetter(Subject::height),
                Codec.BOOL.fieldOf("baby").forGetter(Subject::baby),
                Codec.FLOAT.fieldOf("hp").forGetter(Subject::health),
                Codec.string(0, 64).fieldOf("target").forGetter(Subject::target),
                Codec.floatRange(0, 1).fieldOf("alpha").forGetter(Subject::opacity)
        ).apply(i, Subject::new));

        static Subject capture(LivingEntity entity, Vec3 center, Direction facing, boolean copper) {
            var target = !copper && entity instanceof Mob mob ? mob.getTargetUnchecked() : null;
            return new Subject(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()),
                    copper ? "" : label(entity), center, facing, entity.yBodyRot, entity.getXRot(),
                    entity.getBbWidth(), entity.getBbHeight(), entity.isBaby(), copper ? 0 : entity.getHealth(),
                    target != null && target.isAlive() ? label(target) : "", copper ? 0.88F : 1);
        }

        private static String label(LivingEntity entity) {
            return entity.getName().getString(64);
        }

        Subject fade() {
            return new Subject(type, "", center, facing, yaw, pitch, width, height, baby, 0, "", opacity * 0.86F);
        }
    }

    /** One developed background and translucent latent images. No timeline or individual negatives. */
    static Photograph expose(Photograph old, int[] pixels, List<Subject> subjects) {
        var layers = new ArrayList<Subject>();
        if (old.image.length() == SIZE) {
            for (int i = 0; i < SIZE; i++) {
                int previous = old.image.get(i) & 255;
                pixels[i] = (pixels[i] & ~255) | (previous * 3 + (pixels[i] & 255)) / 4;
            }
            for (var ghost : old.subjects) if (ghost.opacity > 0.015F) layers.add(ghost.fade());
        }
        layers.addAll(subjects);
        return new Photograph(0, List.of(), ImmutableIntArray.copyOf(pixels),
                List.copyOf(layers.subList(Math.max(0, layers.size() - 64), layers.size())));
    }

    public record Basis(Vec3 right, Vec3 up, Vec3 forward) {
        public static Basis of(Direction face) {
            Vec3 forward = Vec3.atLowerCornerOf(face.getUnitVec3i());
            Vec3 up = face.getAxis().isVertical() ? new Vec3(0, 0, -face.getStepY()) : new Vec3(0, 1, 0);
            return new Basis(forward.cross(up), up, forward);
        }

        public Vec3 local(Vec3 relative) {
            return new Vec3(relative.dot(right), relative.dot(up), relative.dot(forward));
        }
    }
}

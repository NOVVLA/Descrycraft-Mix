package dev.descrycraft.descrycraft.camera;

import com.google.common.primitives.ImmutableIntArray;
import dev.descrycraft.descrycraft.camera.Photograph.Basis;
import dev.descrycraft.descrycraft.camera.Photograph.Subject;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static dev.descrycraft.descrycraft.camera.Photograph.*;

/** A dedicated server has no framebuffer. Record visible surfaces once, never query the live world during playback. */
final class SceneCapture implements CameraRay.Cells {
    private final ServerLevel level;
    private final BlockPos pos;
    private final Basis basis;
    private final Int2IntOpenHashMap cells = new Int2IntOpenHashMap();
    private final ArrayList<Identifier> palette = new ArrayList<>();
    private final int[] gray = new int[256];

    SceneCapture(ServerLevel level, BlockPos pos, Direction facing) {
        this.level = level;
        this.pos = pos;
        this.basis = Basis.of(facing);
        cells.defaultReturnValue(-1);
    }

    @Override
    public int at(int index) {
        int saved = cells.get(index);
        if (saved != -1) return saved;
        int x = (index & 63) - 32, y = (index >> 6 & 63) - 32, z = index >> 12;
        Vec3 offset = basis.right().scale(x).add(basis.up().scale(y)).add(basis.forward().scale(z));
        BlockPos p = pos.offset((int) offset.x, (int) offset.y, (int) offset.z);
        int result = 0;
        if (level.isInWorldBounds(p) && level.hasChunkAt(p)) {
            var state = level.getBlockState(p);
            if (!state.isAir() && !state.is(Blocks.GLASS) && !state.is(Blocks.GLASS_PANE)
                    && (state.canOcclude() || !state.getFluidState().isEmpty() || state.is(net.minecraft.tags.BlockTags.LEAVES))) {
                var block = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                int material = palette.indexOf(block);
                if (material < 0 && palette.size() < 256) {
                    material = palette.size();
                    palette.add(block);
                    int rgb = state.getMapColor(level, p).col;
                    gray[material] = (77 * (rgb >> 16 & 255) + 150 * (rgb >> 8 & 255) + 29 * (rgb & 255)) >> 8;
                }
                BlockPos lit = p.offset(-Integer.signum((int) offset.x), -Integer.signum((int) offset.y),
                        -Integer.signum((int) offset.z));
                int light = level.hasChunkAt(lit) ? level.getMaxLocalRawBrightness(lit) : 0;
                result = index | Math.max(0, material) << 17 | Math.clamp(light, 0, 15) << 25;
            }
        }
        cells.put(index, result);
        return result;
    }

    Photograph capture(boolean copper, Photograph prior, List<Subject> subjects) {
        var rays = new CameraRay();
        var visible = new IntOpenHashSet();
        int[] pixels = copper ? new int[SIZE] : null;
        int sky = Math.clamp(175 - 12 * level.getSkyDarken(), 32, 175);
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int code = rays.trace(this, copper, (x + 0.5 - WIDTH / 2) / HEIGHT, (HEIGHT / 2 - y - 0.5) / HEIGHT);
                if (!copper) {
                    if (code != 0) visible.add(code);
                } else {
                    int value = code == 0 ? sky : 12 + gray[code >> 17 & 255] * (10 + (code >> 25)) / 27;
                    pixels[x + y * WIDTH] = value | (int) (rays.depth * 128) << 8;
                }
            }
        }
        if (copper) return Photograph.expose(prior, pixels, subjects);
        return new Photograph(level.getOverworldClockTime(), List.copyOf(palette),
                ImmutableIntArray.copyOf(visible.toIntArray()), List.copyOf(subjects));
    }
}

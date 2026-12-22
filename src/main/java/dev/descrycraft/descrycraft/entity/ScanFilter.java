package dev.descrycraft.descrycraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Gameplay reflectance classes, deliberately independent of lighting and map color. */
public final class ScanFilter {
    public static final int IGNORE_GRASS = 1, ENABLED = 2;
    public static final int CLASSES = 5;

    private ScanFilter() {}

    public static int sanitize(int value) { return value & 3 | Math.clamp(value >>> 2, 0, CLASSES - 1) << 2; }
    public static int selected(int value) { return sanitize(value) >>> 2; }

    public static boolean grass(BlockState state) {
        return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.DEAD_BUSH) || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS);
    }

    public static int reflectance(BlockState state) {
        if (!state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || grass(state)
                || state.is(BlockTags.WOOL)) return 0;
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.DIRT)) return 1;
        if (state.is(Blocks.GLASS) || state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SNOW)
                || state.is(Blocks.QUARTZ_BLOCK)) return 4;
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                && (state.is(Blocks.IRON_BLOCK) || state.is(Blocks.GOLD_BLOCK)
                || state.is(Blocks.DIAMOND_BLOCK)
                || state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.NETHERITE_BLOCK)
                || state.is(BlockTags.COPPER))) return 3;
        return 2;
    }

    public static boolean accepts(int options, BlockState state) {
        return ((options & IGNORE_GRASS) == 0 || !grass(state))
                && ((options & ENABLED) == 0 || reflectance(state) == selected(options));
    }

    public static net.minecraft.world.phys.BlockHitResult clip(BlockGetter level, net.minecraft.world.level.ClipContext context,
                                                               int options) {
        // Ignored grass is transparent to the scanner. Reflectance only rejects the return,
        // so opaque low-reflectance walls never reveal things behind them.
        return level.clip(new net.minecraft.world.level.ClipContext(context.getFrom(), context.getTo(),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.ANY,
                net.minecraft.world.phys.shapes.CollisionContext.empty()) {
            @Override public net.minecraft.world.phys.shapes.VoxelShape getBlockShape(BlockState state, BlockGetter world, BlockPos pos) {
                return (options & IGNORE_GRASS) != 0 && grass(state)
                        ? net.minecraft.world.phys.shapes.Shapes.empty() : super.getBlockShape(state, world, pos);
            }
        });
    }
}

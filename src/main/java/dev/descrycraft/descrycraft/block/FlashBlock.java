package dev.descrycraft.descrycraft.block;

import dev.descrycraft.descrycraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class FlashBlock extends AirBlock {
    public FlashBlock(Properties props) { super(props); }

    public static void light(ServerLevel level, BlockPos pos, int ticks) {
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.isEmptyBlock(pos)) return;
        var light = ModBlocks.FLASH.get();
        if (level.setBlock(pos, light.defaultBlockState(), 3)) level.scheduleTick(pos, light, ticks);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockState(pos).is(this)) level.removeBlock(pos, false);
    }
}

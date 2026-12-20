package dev.descrycraft.aiming.block;

import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.aiming.server.MG15ScopeSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.server.level.ServerLevel;

public final class MG15Block extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty PART = BooleanProperty.create("part");
    private static final java.util.Set<BlockPos> UNLINKING = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public MG15Block(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> states) {
        states.add(FACING, PART);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection().getOpposite();
        var end = context.getClickedPos().relative(facing);
        if (!context.getLevel().isEmptyBlock(end)) return null;
        return defaultBlockState().setValue(FACING, facing).setValue(PART, false);
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    @Override protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                            BlockPos pos, CollisionContext context) {
        return box(1, 0, 1, 15, 13, 15);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) ? null : new MG15Entity(pos, state);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        BlockPos root = state.getValue(PART) ? pos.relative(state.getValue(FACING).getOpposite()) : pos;
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
            MG15ScopeSessions.toggle(serverPlayer, root);
        return InteractionResult.SUCCESS;
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return null;
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide()) {
            var end = pos.relative(state.getValue(FACING));
            level.setBlock(end, state.setValue(PART, true), 3);
        }
    }

    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos,
                                                          boolean movedByPiston) {
        if (state.is(this) && !UNLINKING.contains(pos)) {
            var other = state.getValue(PART) ? pos.relative(state.getValue(FACING).getOpposite())
                    : pos.relative(state.getValue(FACING));
            var otherState = level.getBlockState(other);
            if (otherState.is(this) && otherState.getValue(PART) != state.getValue(PART)) {
                UNLINKING.add(other);
                try { level.removeBlock(other, false); } finally { UNLINKING.remove(other); }
            }
        }
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }
}

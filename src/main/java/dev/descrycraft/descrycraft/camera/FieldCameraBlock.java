package dev.descrycraft.descrycraft.camera;

import dev.descrycraft.descrycraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class FieldCameraBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    private final boolean copper;

    public FieldCameraBlock(Properties properties, boolean copper) {
        super(properties);
        this.copper = copper;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {
        states.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction front = copper || context.isSecondaryUseActive() ? context.getClickedFace() : context.getHorizontalDirection();
        return defaultBlockState().setValue(FACING, front);
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!copper) return super.getShape(state, level, pos, context);
        return switch (state.getValue(FACING)) {
            case NORTH -> box(4, 4, 8, 12, 12, 16);
            case SOUTH -> box(4, 4, 0, 12, 12, 8);
            case EAST -> box(0, 4, 4, 8, 12, 12);
            case WEST -> box(8, 4, 4, 16, 12, 12);
            case UP -> box(4, 0, 4, 12, 8, 12);
            case DOWN -> box(4, 8, 4, 12, 16, 12);
        };
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !copper || !level.getBlockState(pos.relative(state.getValue(FACING).getOpposite())).isAir();
    }

    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction side, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FieldCamera(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ModBlocks.CAMERA_ENTITY.get(), FieldCamera::tick);
    }

    public static boolean behind(Vec3 eye, BlockPos pos, Direction front) {
        return eye.subtract(Vec3.atCenterOf(pos)).dot(front.getUnitVec3()) < -0.5;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        if (player.isSpectator()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer viewer && level.getBlockEntity(pos) instanceof FieldCamera camera) {
            Direction front = state.getValue(FACING);
            if (copper) {
                if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
                var item = camera.takePlate();
                if (level.removeBlock(pos, false)) player.getInventory().placeItemBackInInventory(item, Prediction.SERVER_ONLY);
            } else {
                var lenses = CameraArray.find(viewer.level(), pos, front);
                if (lenses.size() > 1 || (hit.getDirection() == front.getOpposite()
                        && behind(player.getEyePosition(), pos, front))) camera.open(viewer, front, lenses);
                else player.sendOverlayMessage(Component.translatable("camera.descrycraft.rear"));
            }
        }
        return InteractionResult.SUCCESS;
    }
}

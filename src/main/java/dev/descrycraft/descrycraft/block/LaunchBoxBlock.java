package dev.descrycraft.descrycraft.block;

import dev.descrycraft.descrycraft.item.DroneModules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public final class LaunchBoxBlock extends BaseEntityBlock {
    public LaunchBoxBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LaunchBox(pos, state);
    }

    public boolean fits(Level level, BlockPos pos) {
        boolean above = level.getBlockState(pos.above()).is(this);
        boolean below = level.getBlockState(pos.below()).is(this);
        return !(above && below || above && level.getBlockState(pos.above(2)).is(this)
                || below && level.getBlockState(pos.below(2)).is(this));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!fits(level, pos)) return null;
        if (!level.isClientSide()) {
            for (BlockPos next : new BlockPos[]{pos.above(), pos.below()}) {
                if (level.getBlockEntity(next) instanceof LaunchBox box && !box.owns(context.getPlayer())) return null;
            }
        }
        return defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        if (!level.isClientSide() && by instanceof Player player && level.getBlockEntity(pos) instanceof LaunchBox box) {
            box.claim(player);
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                         Player player, InteractionHand hand, BlockHitResult hit) {
        if (!DroneModules.isDrone(stack)) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof LaunchBox box) box.insert(player, stack);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || DroneModules.isDrone(player.getOffhandItem())) return InteractionResult.PASS;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof LaunchBox box) box.take(player);
        return InteractionResult.SUCCESS;
    }
}

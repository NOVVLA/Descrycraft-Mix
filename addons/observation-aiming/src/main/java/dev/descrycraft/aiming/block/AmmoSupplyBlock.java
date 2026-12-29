package dev.descrycraft.aiming.block;

import dev.descrycraft.aiming.ObservationAiming;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class AmmoSupplyBlock extends BaseEntityBlock {
    private final int capacity;
    public AmmoSupplyBlock(Properties properties, int capacity) {
        super(properties);
        this.capacity = capacity;
    }
    public int capacity() { return capacity; }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,
            net.minecraft.world.level.BlockGetter world, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return capacity == AmmoSupplyEntity.CRATE_CAPACITY ? box(1, 0, 2, 15, 12, 14) : box(1, 0, 1, 15, 5, 15);
    }

    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (capacity != AmmoSupplyEntity.CRATE_CAPACITY || !stack.is(ObservationAiming.AMMO_BELT.get()))
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof AmmoSupplyEntity supply) {
            if (supply.reload()) stack.consume(1, player);
            player.sendOverlayMessage(Component.literal(supply.rounds() + " / " + capacity));
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof AmmoSupplyEntity supply)
            player.sendOverlayMessage(Component.literal(supply.rounds() + " / " + capacity));
        return InteractionResult.SUCCESS;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AmmoSupplyEntity(pos, state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) { return null; }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof AmmoSupplyEntity supply) {
            supply.applyComponentsFromItemStack(stack);
            supply.setChanged();
            if (!level.isClientSide()) level.sendBlockUpdated(pos, state, state, UPDATE_CLIENTS);
        }
    }
}

package dev.descrycraft.aiming.block;

import dev.descrycraft.aiming.ObservationAiming;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
